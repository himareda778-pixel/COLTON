package com.colton.wifimeter

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import java.util.Calendar

/** One immutable system read supplies the calendar, selected day, graph and week.
 * No foreground-activity heuristics or per-app names are used. */
object UsageStore {
    fun addDays(time: Long, count: Int): Long = Calendar.getInstance().apply {
        timeInMillis = time; add(Calendar.DAY_OF_YEAR, count)
    }.timeInMillis
    fun monthStart(time: Long): Long = Calendar.getInstance().apply {
        timeInMillis = UsageHistory.dayStartOf(time); set(Calendar.DAY_OF_MONTH, 1)
    }.timeInMillis
    fun addMonths(time: Long, count: Int): Long = Calendar.getInstance().apply {
        timeInMillis = monthStart(time); add(Calendar.MONTH, count)
    }.timeInMillis
    fun monthDays(month: Long): List<Long> {
        val end = addMonths(month, 1)
        return generateSequence(monthStart(month)) { addDays(it, 1) }.takeWhile { it < end }.toList()
    }
    data class Snapshot(val month: Long, val queriedAt: Long, val rows: List<UsageHistory.Row>) {
        private val dayCache = HashMap<Long, UsageHistory.DayData>()
        @Synchronized fun day(start: Long): UsageHistory.DayData = dayCache.getOrPut(start) {
            UsageHistory.DayData(start, UsageHistory.buildSlots(start, queriedAt, rows), emptyList())
        }
        fun prepare(): Snapshot {
            monthDays(month).filter { it <= UsageHistory.dayStartOf(queriedAt) }.forEach { day(it) }
            return this
        }
        fun totals(): Map<Long, UsageHistory.DayTotalRow> = monthDays(month)
            .filter { it <= UsageHistory.dayStartOf(queriedAt) }.associateWith { start ->
                val d = day(start)
                UsageHistory.DayTotalRow(UsageHistory.dayLabel(start), start, d.total, d.hasData)
            }
    }
    @Suppress("DEPRECATION")
    fun load(context: Context, month: Long): Snapshot {
        val now = System.currentTimeMillis()
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
        // Wider read retains full buckets crossing midnight or a month boundary.
        val stats = nsm.queryDetails(ConnectivityManager.TYPE_WIFI, null,
            addDays(monthStart(month), -2), addDays(addMonths(month, 1), 2))
        val bucket = NetworkStats.Bucket()
        val rows = ArrayList<UsageHistory.Row>()
        try {
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                rows.add(UsageHistory.Row(bucket.uid, bucket.startTimeStamp, bucket.endTimeStamp,
                    bucket.rxBytes + bucket.txBytes, bucket.tag,
                    bucket.state == NetworkStats.Bucket.STATE_ALL &&
                        bucket.metered == NetworkStats.Bucket.METERED_ALL &&
                        bucket.roaming == NetworkStats.Bucket.ROAMING_ALL &&
                        (android.os.Build.VERSION.SDK_INT < 28 || bucket.defaultNetworkStatus == NetworkStats.Bucket.DEFAULT_NETWORK_ALL),
                    "${bucket.state}:${bucket.metered}:${bucket.roaming}:" +
                        if (android.os.Build.VERSION.SDK_INT >= 28) bucket.defaultNetworkStatus else -1))
            }
        } finally { stats.close() }
        return Snapshot(monthStart(month), now, UsageHistory.sanitize(rows)).prepare()
    }
}

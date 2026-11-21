package com.colton.wifimeter

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Plain-text export of today's readings, for pasting next to Android's own numbers. No identifiers, no secrets. */
object Readings {
    fun text(day: NetStats.Day, direct: Long?, first: Long?, now: Long, tz: TimeZone, version: String): String {
        fun f(t: Long) = SimpleDateFormat("yyyy-MM-dd HH:mm:ss XXX", Locale.US).apply { timeZone = tz }.format(Date(t))
        fun hhmm(t: Long) = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = tz }.format(Date(t))
        val sb = StringBuilder()
        sb.append("COLTON $version readings\n")
        sb.append("Timezone: ${tz.id} (${SimpleDateFormat("XXX", Locale.US).apply { timeZone = tz }.format(Date(now))})\n")
        sb.append("Network: Wi-Fi only (device summary, all apps)\n")
        sb.append("Period: ${f(day.start)} to ${f(now)} (local midnight to now)\n")
        sb.append("Units: exact bytes\n")
        sb.append("First record by system: ${first?.let { f(it) } ?: "none"}\n")
        sb.append("Longest history bucket: ${day.bucketMs?.let { "${it / 60000} min" } ?: "unknown"}\n")
        sb.append("Single query total: ${direct?.toString() ?: "unavailable"} bytes\n")
        val sum = day.hours.mapNotNull { it.bytes }.let { if (it.isEmpty()) null else it.sum() }
        sb.append("Sum of hours: ${sum?.toString() ?: "unavailable"} bytes\n")
        sb.append("Hours split is an estimate: ${if (day.coarse) "yes (buckets longer than 1 h, split proportionally)" else "no"}\n")
        sb.append("Hours (start-end: bytes [flag]):\n")
        day.hours.forEach { h ->
            val flag = when {
                h.state == NetStats.State.FUTURE -> "future"
                h.bytes == null -> "unavailable (no record, not zero)"
                h.partial -> "partial (system recording began mid-hour)"
                day.coarse -> "estimated"
                h.state == NetStats.State.CURRENT -> "in progress"
                else -> "recorded"
            }
            sb.append("${hhmm(h.start)}-${hhmm(h.end)}: ${h.bytes?.toString() ?: "-"} [$flag]\n")
        }
        return sb.toString()
    }
}

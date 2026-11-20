package com.colton.wifimeter

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.ConnectivityManager
import java.util.Calendar

/**
 * سجل استهلاك الواي فاي لكل تطبيق، مقروء من إحصائيات النظام نفسها.
 *
 * شغلته وحدوده (مهم بصدق للمستخدم):
 * - الأرقام مجموع الواي فاي لكل تطبيق في الفترة المختارة، زي ما النظام بيسجله.
 * - «آخر استخدام» هو آخر وقت التطبيق كان في المقدمة فيه، من UsageStats.
 * - أندرويد مش بيوفر تفصيلة «التطبيق استخدم كام دقيقة في كل ساعة» بشكل موثوق،
 *   فمش بنعرض توقيتات وهمية - بنعرض الإجمالي وآخر استخدام بس.
 */
object UsageHistory {

    enum class Period { TODAY, WEEK, MONTH }

    data class AppRow(
        val label: String,
        val packageName: String,
        val icon: Drawable?,
        val wifiBytes: Long,
        val lastUsedMillis: Long
    )

    data class DayRow(
        val label: String,
        val wifiBytes: Long
    )

    data class Result(
        val apps: List<AppRow>,
        val days: List<DayRow>
    )

    fun periodStart(period: Period, now: Calendar): Long {
        val cal = now.clone() as Calendar
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        when (period) {
            Period.TODAY -> { /* بداية اليوم */ }
            Period.WEEK -> cal.add(Calendar.DAY_OF_YEAR, -6)
            Period.MONTH -> cal.set(Calendar.DAY_OF_MONTH, 1)
        }
        return cal.timeInMillis
    }

    /** أسماء الأيام بصيغة عربية بسيطة: «الجمعة ٢٠/١١» بأرقام لاتينية. */
    fun dayLabel(millis: Long): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis
        val days = arrayOf("الأحد", "الاتنين", "التلات", "الأربع", "الخميس", "الجمعة", "السبت")
        val name = days[cal.get(Calendar.DAY_OF_WEEK) - 1]
        return "$name ${cal.get(Calendar.DAY_OF_MONTH)}/${cal.get(Calendar.MONTH) + 1}"
    }

    /**
     * بيقرا السجل. لازم يتنادى من خيط خلفية (مش الـUI).
     * بيرمي SecurityException لو صلاحية الاستخدام مش متفعّلة.
     */
    fun load(context: Context, period: Period): Result {
        val now = Calendar.getInstance()
        val start = periodStart(period, now)
        val end = now.timeInMillis
        val pm = context.packageManager
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

        // آخر وقت استخدام لكل تطبيق في الفترة
        val lastUsedByPkg = HashMap<String, Long>()
        val statsInterval = when (period) {
            Period.MONTH -> UsageStatsManager.INTERVAL_MONTHLY
            else -> UsageStatsManager.INTERVAL_DAILY
        }
        try {
            val usageStats = usm.queryUsageStats(statsInterval, start, end) ?: emptyList()
            for (us in usageStats) {
                val prev = lastUsedByPkg[us.packageName] ?: 0L
                if (us.lastTimeUsed > prev) lastUsedByPkg[us.packageName] = us.lastTimeUsed
            }
        } catch (e: Exception) {
            // مش حرجة: من غيرها «آخر استخدام» بس هيبقى فاضي
        }

        // التطبيقات اللي ليها أيقونة في قائمة التطبيقات (اللي المستخدم يعرفها)
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(launchIntent, 0)
        val pkgToUid = LinkedHashMap<String, Int>()
        for (ri in resolved) {
            val pkg = ri.activityInfo.packageName
            if (!pkgToUid.containsKey(pkg)) {
                try {
                    pkgToUid[pkg] = pm.getApplicationInfo(pkg, 0).uid
                } catch (e: PackageManager.NameNotFoundException) { /* اتمسح */ }
            }
        }

        val bucket = NetworkStats.Bucket()
        val rows = ArrayList<AppRow>()
        for ((pkg, uid) in pkgToUid) {
            var bytes = 0L
            try {
                val stats = nsm.queryDetailsForUid(
                    ConnectivityManager.TYPE_WIFI, null, start, end, uid
                )
                while (stats.hasNextBucket()) {
                    stats.getNextBucket(bucket)
                    bytes += bucket.rxBytes + bucket.txBytes
                }
                stats.close()
            } catch (e: Exception) {
                continue // مفيش بيانات تفصيلية للتطبيق ده على الجهاز ده
            }
            if (bytes <= 0L) continue
            val label = try {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (e: Exception) { pkg }
            val icon = try { pm.getApplicationIcon(pkg) } catch (e: Exception) { null }
            rows.add(AppRow(label, pkg, icon, bytes, lastUsedByPkg[pkg] ?: 0L))
        }
        rows.sortByDescending { it.wifiBytes }

        // إجمالي كل يوم في الأسبوع (للعرض في تبويب ٧ أيام)
        val days = ArrayList<DayRow>()
        if (period == Period.WEEK) {
            val day = Calendar.getInstance()
            day.set(Calendar.HOUR_OF_DAY, 0)
            day.set(Calendar.MINUTE, 0)
            day.set(Calendar.SECOND, 0)
            day.set(Calendar.MILLISECOND, 0)
            day.add(Calendar.DAY_OF_YEAR, -6)
            for (i in 0 until 7) {
                val dayStart = day.timeInMillis
                day.add(Calendar.DAY_OF_YEAR, 1)
                val dayEnd = minOf(day.timeInMillis, end)
                var total = 0L
                try {
                    val summary = nsm.querySummaryForDevice(
                        ConnectivityManager.TYPE_WIFI, null, dayStart, dayEnd
                    )
                    total = summary.rxBytes + summary.txBytes
                } catch (e: Exception) { /* اليوم ده من غير رقم */ }
                days.add(DayRow(dayLabel(dayStart), total))
            }
        }

        return Result(rows, days)
    }
}

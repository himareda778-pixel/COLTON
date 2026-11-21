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
 * محرك قراءة استهلاك الواي فاي من سجلات النظام نفسها (NetworkStatsManager).
 *
 * بصدق وبدون تخمين:
 * - النظام بيسجل الاستهلاك في مجموعات زمنية (Buckets) دقتها في حدود الساعة.
 *   فالتقسيم «بالساعة» هنا حقيقي من سجل النظام، مش تقدير.
 * - يوم أو ساعة النظام مش محتفظ بيها (أقدم من مدة الاحتفاظ) بترجع صفر -
 *   وبنعرضها صفر، منملّاش الفراغ بأرقام متخيلة.
 * - إجمالي الساعة من queryDetails (كل العمليات)، وتفصيل التطبيقات من
 *   queryDetailsForUid للتطبيقات اللي ليها أيقونة. الفرق بينهم بنعرضه
 *   بصراحة كصف «النظام وخدماته».
 */
object UsageHistory {

    const val HOURS_IN_DAY = 24
    private const val DAY_MILLIS = 24L * 60 * 60 * 1000

    data class AppInfo(
        val label: String,
        val packageName: String,
        val icon: Drawable?,
        val uid: Int
    )

    /** فترة تسجيل فعلية من النظام: بدايتها ونهايتها بالدقيقة زي ما النظام سجلها. */
    data class BucketRec(val start: Long, val end: Long, val bytes: Long)

    /** بيانات يوم واحد: إجمالي كل ساعة + فترات التسجيل الفعلية + استهلاك كل تطبيق في كل ساعة. */
    data class DayData(
        val dayStart: Long,
        val hourTotals: LongArray,                    // 24 ساعة، كل العمليات
        val hourHasBucket: BooleanArray,              // هل النظام عنده تسجيل للساعة دي أصلا؟
        val appHours: List<Pair<AppInfo, LongArray>>, // لكل تطبيق 24 ساعة
        val lastUsedByPkg: Map<String, Long>,
        val buckets: List<BucketRec>                  // فترات النظام الفعلية (بدقتها الأصلية)
    ) {
        val total: Long get() = hourTotals.sum()
        /** هل في أي تسجيل لليوم ده؟ لو لأ: صفر مش مؤكد، ممكن بيانات مش متاحة. */
        val hasData: Boolean get() = hourHasBucket.any()
        fun appTotal(hours: LongArray): Long = hours.sum()
        /** اللي النظام وخدماته استهلكوه في الساعة دي (الإجمالي ناقص التطبيقات). */
        fun systemBytes(hour: Int): Long {
            var apps = 0L
            for ((_, hours) in appHours) apps += hours[hour]
            return (hourTotals[hour] - apps).coerceAtLeast(0)
        }
    }

    data class DayTotalRow(val label: String, val dayStart: Long, val bytes: Long, val hasData: Boolean)
    data class AppWeekRow(val app: AppInfo, val bytes: Long, val lastUsedMillis: Long)
    data class WeekData(
        val weekStart: Long,
        val days: List<DayTotalRow>,
        val apps: List<AppWeekRow>
    ) {
        val total: Long get() = days.sumOf { it.bytes }
    }

    fun dayStartOf(millis: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    /** كل أيام الشهر الحالي لحد النهاردة (بداية كل يوم بالمللي ثانية). */
    fun daysOfMonthUpToToday(): List<Long> {
        val today = dayStartOf(System.currentTimeMillis())
        val cal = Calendar.getInstance()
        cal.timeInMillis = today
        cal.set(Calendar.DAY_OF_MONTH, 1)
        val days = ArrayList<Long>()
        while (cal.timeInMillis <= today) {
            days.add(cal.timeInMillis)
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return days
    }

    /** أسابيع الشهر الحالي (1-7، 8-14، 15-21، 22-آخره) لحد النهاردة. */
    fun weeksOfMonthUpToToday(): List<Pair<Long, Long>> {
        val today = dayStartOf(System.currentTimeMillis())
        val cal = Calendar.getInstance()
        cal.timeInMillis = today
        cal.set(Calendar.DAY_OF_MONTH, 1)
        val weeks = ArrayList<Pair<Long, Long>>()
        while (cal.timeInMillis <= today) {
            val start = cal.timeInMillis
            cal.add(Calendar.DAY_OF_YEAR, 7)
            weeks.add(start to minOf(cal.timeInMillis, today + DAY_MILLIS))
        }
        return weeks
    }

    private val DAYS_AR = arrayOf("الأحد", "الاتنين", "التلات", "الأربع", "الخميس", "الجمعة", "السبت")

    /** اسم اليوم في الأسبوع بس: «السبت». */
    fun weekdayName(millis: Long): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis
        return DAYS_AR[cal.get(Calendar.DAY_OF_WEEK) - 1]
    }

    /** رقم اليوم في الشهر كنص: «21». */
    fun dayOfMonthLabel(millis: Long): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis
        return cal.get(Calendar.DAY_OF_MONTH).toString()
    }

    /** «الجمعة 20/11» بأرقام لاتينية زي باقي التطبيق. */
    fun dayLabel(millis: Long): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis
        val name = DAYS_AR[cal.get(Calendar.DAY_OF_WEEK) - 1]
        return "$name ${cal.get(Calendar.DAY_OF_MONTH)}/${cal.get(Calendar.MONTH) + 1}"
    }

    /** «1 - 7/11» */
    fun weekLabel(start: Long, endExclusive: Long): String {
        val a = Calendar.getInstance().apply { timeInMillis = start }
        val b = Calendar.getInstance().apply { timeInMillis = endExclusive - 1 }
        return "${a.get(Calendar.DAY_OF_MONTH)} - ${b.get(Calendar.DAY_OF_MONTH)}/${b.get(Calendar.MONTH) + 1}"
    }

    private val MONTHS_AR = arrayOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )

    /** «نوفمبر 2026» - اسم الشهر والسنة واضحين فوق الفترة المعروضة. */
    fun monthYearLabel(millis: Long): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis
        return "${MONTHS_AR[cal.get(Calendar.MONTH)]} ${cal.get(Calendar.YEAR)}"
    }

    /** عنوان الشهر لفترة ممتدة: نفس الشهر «نوفمبر 2026»، بين شهرين «أكتوبر - نوفمبر 2026». */
    fun monthYearLabel(start: Long, endExclusive: Long): String {
        val a = Calendar.getInstance().apply { timeInMillis = start }
        val b = Calendar.getInstance().apply { timeInMillis = maxOf(start, endExclusive - 1) }
        return if (a.get(Calendar.MONTH) == b.get(Calendar.MONTH) &&
            a.get(Calendar.YEAR) == b.get(Calendar.YEAR)
        ) {
            monthYearLabel(start)
        } else if (a.get(Calendar.YEAR) == b.get(Calendar.YEAR)) {
            "${MONTHS_AR[a.get(Calendar.MONTH)]} - ${MONTHS_AR[b.get(Calendar.MONTH)]} ${a.get(Calendar.YEAR)}"
        } else {
            "${MONTHS_AR[a.get(Calendar.MONTH)]} ${a.get(Calendar.YEAR)} - " +
                "${MONTHS_AR[b.get(Calendar.MONTH)]} ${b.get(Calendar.YEAR)}"
        }
    }

    /** «1 ص» / «2 م» بصيغة 12 ساعة. */
    fun hourLabel(hour: Int): String {
        val h12 = when (hour % 12) { 0 -> 12; else -> hour % 12 }
        return if (hour < 12) "$h12 ص" else "$h12 م"
    }

    /** «من 12 لـ 1 ص» - اللاحقة مرة واحدة لو الفترة كلها في نفس الوقت (ص/م)، ومرتين لو بتعبر الضهر. */
    fun hourRangeLabel(hour: Int): String {
        val next = (hour + 1) % HOURS_IN_DAY
        val h12 = when (hour % 12) { 0 -> 12; else -> hour % 12 }
        return if ((hour < 12) == (next < 12)) {
            "من $h12 لـ ${hourLabel(next)}"
        } else {
            "من ${hourLabel(hour)} لـ ${hourLabel(next)}"
        }
    }

    /** «1:05 ص» - وقت بالدقائق بصيغة 12 ساعة. */
    fun minuteLabel(millis: Long): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis
        val h = cal.get(Calendar.HOUR_OF_DAY)
        val h12 = when (h % 12) { 0 -> 12; else -> h % 12 }
        val suffix = if (h < 12) "ص" else "م"
        return String.format(java.util.Locale.US, "%d:%02d %s", h12, cal.get(Calendar.MINUTE), suffix)
    }

    /** «من 12:00 ص لـ 1:00 ص» - مدى فترة التسجيل الفعلية بالدقائق. */
    fun bucketRangeLabel(start: Long, end: Long): String =
        "من ${minuteLabel(start)} لـ ${minuteLabel(end)}"

    private fun launcherApps(context: Context): List<AppInfo> {
        val pm = context.packageManager
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(launchIntent, 0)
        val seen = HashSet<String>()
        val apps = ArrayList<AppInfo>()
        for (ri in resolved) {
            val pkg = ri.activityInfo.packageName
            if (!seen.add(pkg)) continue
            try {
                val info = pm.getApplicationInfo(pkg, 0)
                val label = pm.getApplicationLabel(info).toString()
                val icon = try { pm.getApplicationIcon(pkg) } catch (e: Exception) { null }
                apps.add(AppInfo(label, pkg, icon, info.uid))
            } catch (e: PackageManager.NameNotFoundException) { /* اتمسح */ }
        }
        return apps
    }

    private fun lastUsed(context: Context, start: Long, end: Long): Map<String, Long> {
        val map = HashMap<String, Long>()
        try {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end) ?: return map
            for (us in stats) {
                val prev = map[us.packageName] ?: 0L
                if (us.lastTimeUsed > prev) map[us.packageName] = us.lastTimeUsed
            }
        } catch (e: Exception) { /* غير حرجة */ }
        return map
    }

    private fun hourIndexOf(dayStart: Long, bucketStart: Long): Int {
        val cal = Calendar.getInstance()
        cal.timeInMillis = bucketStart
        return cal.get(Calendar.HOUR_OF_DAY)
    }

    /**
     * يقرا يوم كامل بالساعة. لازم يتنادى من خيط خلفية.
     * بيرمي SecurityException لو صلاحية الاستخدام مش متفعّلة.
     */
    @Suppress("DEPRECATION")
    fun loadDay(context: Context, dayStart: Long): DayData {
        val now = System.currentTimeMillis()
        val end = minOf(dayStart + DAY_MILLIS, now)
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
        val bucket = NetworkStats.Bucket()

        // إجمالي كل ساعة (كل العمليات على الواي فاي) + علم وجود تسجيل
        val hourTotals = LongArray(HOURS_IN_DAY)
        val hourHasBucket = BooleanArray(HOURS_IN_DAY)
        val buckets = ArrayList<BucketRec>()
        try {
            val stats = nsm.queryDetails(ConnectivityManager.TYPE_WIFI, null, dayStart, end)
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                val h = hourIndexOf(dayStart, bucket.startTimeStamp)
                val bytes = bucket.rxBytes + bucket.txBytes
                hourTotals[h] += bytes
                hourHasBucket[h] = true
                buckets.add(BucketRec(bucket.startTimeStamp, bucket.endTimeStamp, bytes))
            }
            stats.close()
        } catch (e: Exception) { /* مفيش بيانات إجمالية: غير متاحة، مش صفر مؤكد */ }

        // تفصيل كل تطبيق بالساعة
        val appHours = ArrayList<Pair<AppInfo, LongArray>>()
        for (app in launcherApps(context)) {
            val hours = LongArray(HOURS_IN_DAY)
            try {
                val stats = nsm.queryDetailsForUid(
                    ConnectivityManager.TYPE_WIFI, null, dayStart, end, app.uid
                )
                while (stats.hasNextBucket()) {
                    stats.getNextBucket(bucket)
                    hours[hourIndexOf(dayStart, bucket.startTimeStamp)] += bucket.rxBytes + bucket.txBytes
                }
                stats.close()
            } catch (e: Exception) {
                continue
            }
            if (hours.sum() > 0L) appHours.add(app to hours)
        }
        appHours.sortByDescending { it.second.sum() }

        return DayData(dayStart, hourTotals, hourHasBucket, appHours, lastUsed(context, dayStart, end), buckets)
    }

    /** يقرا أسبوع: إجمالي كل يوم + إجمالي كل تطبيق في الفترة. خيط خلفية. */
    @Suppress("DEPRECATION")
    fun loadWeek(context: Context, weekStart: Long, weekEndExclusive: Long): WeekData {
        val now = System.currentTimeMillis()
        val end = minOf(weekEndExclusive, now)
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
        val bucket = NetworkStats.Bucket()

        // إجمالي كل يوم + علم وجود تسجيل (queryDetails عشان نفرّق بين صفر مؤكد وبيانات مش متاحة)
        val days = ArrayList<DayTotalRow>()
        var d = weekStart
        while (d < end) {
            val dEnd = minOf(d + DAY_MILLIS, end)
            var total = 0L
            var hasData = false
            try {
                val stats = nsm.queryDetails(ConnectivityManager.TYPE_WIFI, null, d, dEnd)
                while (stats.hasNextBucket()) {
                    stats.getNextBucket(bucket)
                    total += bucket.rxBytes + bucket.txBytes
                    hasData = true
                }
                stats.close()
            } catch (e: Exception) { /* اليوم ده من غير بيانات */ }
            days.add(DayTotalRow(dayLabel(d), d, total, hasData))
            d += DAY_MILLIS
        }

        // إجمالي كل تطبيق في الأسبوع
        val apps = ArrayList<AppWeekRow>()
        for (app in launcherApps(context)) {
            var bytes = 0L
            try {
                val stats = nsm.queryDetailsForUid(
                    ConnectivityManager.TYPE_WIFI, null, weekStart, end, app.uid
                )
                while (stats.hasNextBucket()) {
                    stats.getNextBucket(bucket)
                    bytes += bucket.rxBytes + bucket.txBytes
                }
                stats.close()
            } catch (e: Exception) {
                continue
            }
            if (bytes > 0L) apps.add(AppWeekRow(app, bytes, 0L))
        }
        val lastUsed = lastUsed(context, weekStart, end)
        val rows = apps.map { it.copy(lastUsedMillis = lastUsed[it.app.packageName] ?: 0L) }
            .sortedByDescending { it.bytes }

        return WeekData(weekStart, days, rows)
    }
}

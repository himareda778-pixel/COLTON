package com.colton.wifimeter

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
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

    /**
     * خانة زمنية في اليوم: إما فترة تسجيل فعلية من النظام بمداها الأصلي بالدقيقة (start..end)،
     * أو ساعة النظام مش محتفظ بتسجيلها (recorded=false). مفيش توزيع على دقائق متخيلة:
     * لو النظام سجّل فترة أطول من ساعة بتظهر بمداها الحقيقي مرة واحدة.
     */
    data class Slot(
        val start: Long,
        val end: Long,                      // نهاية الفترة زي ما النظام سجلها
        val recorded: Boolean,
        val bytes: Long,                    // إجمالي النظام للفترة دي (كل العمليات)
        val appBytes: Map<Int, Long>,       // استهلاك كل UID في نفس الفترة بالضبط
        val displayEnd: Long,               // min(end, الآن): الفترة الجارية متتحسبش لقدام
        val ongoing: Boolean
    ) {
        val appsSum: Long get() = appBytes.values.sum()
        /** النظام وخدماته = إجمالي الفترة ناقص التطبيقات المعروفة (لو التطبيقات أكبر: مفيش رقم مخترع). */
        val systemBytes: Long get() = (bytes - appsSum).coerceAtLeast(0L)
        /** مجموع التطبيقات أكبر من إجمالي النظام بفارق ملحوظ: فرق في سجل النظام نفسه، بنقوله. */
        val appsExceedTotal: Boolean get() = recorded && appsSum > bytes + 1024L
    }

    /** بيانات يوم واحد: الخانات الزمنية المتتابعة + التطبيقات (UID واحد = صف واحد). */
    data class DayData(
        val dayStart: Long,
        val slots: List<Slot>,
        val apps: List<AppInfo>
    ) {
        val total: Long get() = slots.filter { it.recorded }.sumOf { it.bytes }
        val hasData: Boolean get() = slots.any { it.recorded }
        fun appTotal(uid: Int): Long = slots.sumOf { it.appBytes[uid] ?: 0L }
        /** المدى الفعلي المسجل: من بداية أول فترة مسجلة لنهاية آخر فترة (محدودة بالآن). */
        val rangeStart: Long? get() = slots.firstOrNull { it.recorded }?.start
        val rangeEnd: Long? get() = slots.lastOrNull { it.recorded }?.displayEnd
        fun appRows(): List<Pair<AppInfo, Long>> =
            apps.map { it to appTotal(it.uid) }.filter { it.second > 0L }.sortedByDescending { it.second }
    }

    data class DayTotalRow(val label: String, val dayStart: Long, val bytes: Long, val hasData: Boolean)
    data class AppWeekRow(val app: AppInfo, val bytes: Long)
    data class WeekData(
        val weekStart: Long,
        val rangeEnd: Long,                 // نهاية المدى المحسوب فعلا (محدودة بالآن)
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

    /** «20/11» */
    fun shortDate(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return "${cal.get(Calendar.DAY_OF_MONTH)}/${cal.get(Calendar.MONTH) + 1}"
    }

    /** وقت بالدقيقة، ومعاه التاريخ لو مش في اليوم المرجعي. */
    fun stampLabel(millis: Long, refDayStart: Long): String =
        if (dayStartOf(millis) == refDayStart) minuteLabel(millis)
        else "${shortDate(millis)} ${minuteLabel(millis)}"

    /** «من 12:00 ص لـ 9:10 ص» (مع التاريخ لو الطرف خارج اليوم). */
    fun explicitRange(start: Long, end: Long, refDayStart: Long): String =
        "من ${stampLabel(start, refDayStart)} لـ ${stampLabel(end, refDayStart)}"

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

    /** تطبيقات الإطلاق مجمّعة بالـUID: تطبيقات بتشارك UID بنفس الأرقام فمتتكررش ولا تتجمع مرتين. */
    private fun appsByUid(context: Context): List<AppInfo> {
        val groups = LinkedHashMap<Int, MutableList<AppInfo>>()
        for (a in launcherApps(context)) groups.getOrPut(a.uid) { ArrayList() }.add(a)
        return groups.values.map { list ->
            if (list.size == 1) list[0]
            else list[0].copy(label = list[0].label + " +" + (list.size - 1))
        }
    }

    /**
     * تجميع خام لفترات النظام: المفتاح هو (البداية، النهاية) الأصليين من النظام.
     * أي صفوف بنفس المدى بتتجمع (مثلا اتجاهات/وسوم)، ومفيش تقسيم لفترة على ساعات.
     */
    data class RawBucket(val start: Long, val end: Long, val bytes: Long)

    /** يبني خانات اليوم من فترات الجهاز وفترات كل UID. دالة نقية قابلة للاختبار. */
    fun buildSlots(
        dayStart: Long,
        now: Long,
        deviceBuckets: List<RawBucket>,
        uidBuckets: Map<Int, List<RawBucket>>
    ): List<Slot> {
        val limit = minOf(dayStart + DAY_MILLIS, now)
        val keys = java.util.TreeSet<Pair<Long, Long>>(compareBy({ it.first }, { it.second }))
        val device = HashMap<Pair<Long, Long>, Long>()
        for (b in deviceBuckets) {
            val k = b.start to b.end
            keys.add(k); device[k] = (device[k] ?: 0L) + b.bytes
        }
        val perUid = HashMap<Pair<Long, Long>, HashMap<Int, Long>>()
        for ((uid, list) in uidBuckets) for (b in list) {
            if (b.bytes <= 0L) continue
            val k = b.start to b.end
            keys.add(k)
            val m = perUid.getOrPut(k) { HashMap() }
            m[uid] = (m[uid] ?: 0L) + b.bytes
        }
        val periods = keys.filter { it.second > dayStart && it.first < limit }
        val emitted = HashSet<Pair<Long, Long>>()
        val out = ArrayList<Slot>()
        val cal = Calendar.getInstance().apply { timeInMillis = dayStart }
        while (cal.timeInMillis < limit) {
            val hs = cal.timeInMillis
            cal.add(Calendar.HOUR_OF_DAY, 1)
            val he = cal.timeInMillis
            val covering = periods.filter { it.first < he && it.second > hs }
            if (covering.isEmpty()) {
                out.add(Slot(hs, he, false, 0L, emptyMap(), minOf(he, now), he > now))
                continue
            }
            for (k in covering) {
                if (!emitted.add(k)) continue
                val total = device[k]
                val apps = perUid[k] ?: emptyMap<Int, Long>()
                val bytes = total ?: apps.values.sum()
                out.add(Slot(k.first, k.second, true, bytes, apps, minOf(k.second, now), k.second > now))
            }
        }
        return out
    }

    private fun readBuckets(stats: NetworkStats): List<RawBucket> {
        val list = ArrayList<RawBucket>()
        val bucket = NetworkStats.Bucket()
        while (stats.hasNextBucket()) {
            stats.getNextBucket(bucket)
            list.add(RawBucket(bucket.startTimeStamp, bucket.endTimeStamp, bucket.rxBytes + bucket.txBytes))
        }
        stats.close()
        return list
    }

    /**
     * يقرا يوم كامل بفترات النظام الفعلية. لازم يتنادى من خيط خلفية.
     * بيرمي SecurityException لو صلاحية الاستخدام مش متفعّلة.
     */
    @Suppress("DEPRECATION")
    fun loadDay(context: Context, dayStart: Long): DayData {
        val now = System.currentTimeMillis()
        val end = minOf(dayStart + DAY_MILLIS, now)
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager

        var device: List<RawBucket> = emptyList()
        try {
            device = readBuckets(nsm.queryDetails(ConnectivityManager.TYPE_WIFI, null, dayStart, end))
        } catch (e: Exception) { /* مفيش بيانات إجمالية: غير متاحة، مش صفر مؤكد */ }

        val apps = appsByUid(context)
        val uidBuckets = HashMap<Int, List<RawBucket>>()
        val kept = ArrayList<AppInfo>()
        for (app in apps) {
            try {
                val list = readBuckets(
                    nsm.queryDetailsForUid(ConnectivityManager.TYPE_WIFI, null, dayStart, end, app.uid)
                )
                if (list.any { it.bytes > 0L }) { uidBuckets[app.uid] = list; kept.add(app) }
            } catch (e: Exception) { continue }
        }
        return DayData(dayStart, buildSlots(dayStart, now, device, uidBuckets), kept)
    }

    /** يقرا أسبوع: إجمالي كل يوم + إجمالي كل تطبيق في نفس المدى بالظبط. خيط خلفية. */
    @Suppress("DEPRECATION")
    fun loadWeek(context: Context, weekStart: Long, weekEndExclusive: Long): WeekData {
        val now = System.currentTimeMillis()
        val end = minOf(weekEndExclusive, now)
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
        val bucket = NetworkStats.Bucket()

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

        val rows = ArrayList<AppWeekRow>()
        for (app in appsByUid(context)) {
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
            } catch (e: Exception) { continue }
            if (bytes > 0L) rows.add(AppWeekRow(app, bytes))
        }
        rows.sortByDescending { it.bytes }
        return WeekData(weekStart, end, days, rows)
    }
}

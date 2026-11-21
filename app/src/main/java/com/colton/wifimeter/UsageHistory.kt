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

    /** صف خام من النظام: UID + مدى فترته الأصلي + بايتاته. بتيجي كلها من استعلام واحد فمفيش مطابقة حدود بين استعلامين. */
    data class Row(
        val uid: Int, val start: Long, val end: Long, val bytes: Long,
        val tag: Int = 0,            // TAG_NONE = 0
        val isAll: Boolean = true    // الحالة/الميتر/الرومنج كلها «ALL» (صف مجمّع مش جزء من تفصيل)
    )

    /**
     * حماية من العد المزدوج: صفوف الوسوم (tag != 0) بتتشال، ولو لنفس (UID، المدى) في صف مجمّع (ALL) وصفوف تفصيل
     * بنستخدم المجمّع بس. الحالة العادية (صف واحد لكل UID/مدى، ALL) بتعدّي زي ما هي.
     */
    fun sanitize(rows: List<Row>): List<Row> {
        val untagged = rows.filter { it.tag == 0 }
        val keysWithAll = untagged.filter { it.isAll }.map { Triple(it.uid, it.start, it.end) }.toHashSet()
        return untagged.filter { it.isAll || Triple(it.uid, it.start, it.end) !in keysWithAll }
    }

    /**
     * خانة زمنية في اليوم: فترة تسجيل فعلية من النظام بمداها الأصلي، أو ساعة النظام مش محتفظ بتسجيلها.
     * مفيش توزيع على دقائق ولا تقسيم نسبي: الفترة اللي بتعدي حد اليوم بتتعرض لوحدها (crossesDay)
     * ومش داخلة في إجمالي اليوم ولا في جدول التطبيقات.
     */
    data class Slot(
        val start: Long,
        val end: Long,
        val recorded: Boolean,
        val appBytes: Map<Int, Long>,       // كل UID ظهر في الفترة دي بالظبط
        val displayEnd: Long,               // min(end, الآن)
        val ongoing: Boolean,
        val crossesDay: Boolean = false,    // بتبدأ قبل اليوم أو بتنتهي بعده
        val overlapsOthers: Boolean = false // النظام سجّل فترات حدودها مختلفة وبتتداخل مع دي
    ) {
        val bytes: Long get() = appBytes.values.sum()
        /** تدخل في إجمالي اليوم وأقواس الحلقة. */
        val inDay: Boolean get() = recorded && !crossesDay
    }

    /** بيانات يوم واحد: الخانات المتتابعة + كل UID ظهر فيها (اسمه من النظام، من غير تسمية «نظام» مؤكدة). */
    data class DayData(
        val dayStart: Long,
        val slots: List<Slot>,
        val apps: List<AppInfo>
    ) {
        val total: Long get() = slots.filter { it.inDay }.sumOf { it.bytes }
        val hasData: Boolean get() = slots.any { it.inDay }
        val hasOverlap: Boolean get() = slots.any { it.overlapsOthers }
        fun appTotal(uid: Int): Long = slots.filter { it.inDay }.sumOf { it.appBytes[uid] ?: 0L }
        /** المدى الفعلي لفترات اليوم الكاملة المحسوبة (محدود بالآن). */
        val rangeStart: Long? get() = slots.firstOrNull { it.inDay }?.start
        val rangeEnd: Long? get() = slots.lastOrNull { it.inDay }?.end
        val gapHours: Int get() = slots.count { !it.recorded }
        val hasOngoing: Boolean get() = slots.any { it.inDay && it.ongoing }
        fun appRows(): List<Pair<AppInfo, Long>> =
            apps.map { it to appTotal(it.uid) }.filter { it.second > 0L }.sortedByDescending { it.second }
    }

    data class DayTotalRow(val label: String, val dayStart: Long, val bytes: Long, val hasData: Boolean)
    data class AppWeekRow(val app: AppInfo, val bytes: Long)
    data class WeekData(
        val weekStart: Long,
        val rangeEnd: Long,                 // نهاية المدى المعروض (محدودة بالآن)
        val days: List<DayTotalRow>,
        val apps: List<AppWeekRow>,
        val crossDayBytes: Long             // فترات كاملة بتعدي منتصف الليل: داخل الأسبوع، مش تابعة ليوم واحد
    ) {
        val total: Long get() = days.sumOf { it.bytes } + crossDayBytes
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
        else "${minuteLabel(millis)} (${shortDate(millis)})"

    /** «10:00 م (19/11/2026)»: تاريخ كامل بالسنة على الطرف، للفترات اللي بتعدي حد يوم. */
    fun fullStamp(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return "${minuteLabel(millis)} (${cal.get(Calendar.DAY_OF_MONTH)}/${cal.get(Calendar.MONTH) + 1}/${cal.get(Calendar.YEAR)})"
    }

    /** «من 10:00 م (19/11/2026) لـ 1:00 ص (20/11/2026)» */
    fun datedRange(start: Long, end: Long): String = "من ${fullStamp(start)} لـ ${fullStamp(end)}"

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

    private const val UID_REMOVED = -4
    private const val UID_TETHERING = -5

    /**
     * اسم أي UID ظهر في سجل النظام: تطبيق إطلاق، أو أي حزمة بالـUID ده، أو اسم خاص.
     * مفيش تسمية «نظام وخدماته» مؤكدة: اللي ملوش حزمة معروفة بيتسمى «غير معروف».
     */
    fun resolveUids(context: Context, uids: Collection<Int>): List<AppInfo> {
        val pm = context.packageManager
        val launcher = HashMap<Int, MutableList<AppInfo>>()
        for (a in launcherApps(context)) launcher.getOrPut(a.uid) { ArrayList() }.add(a)
        return uids.map { uid ->
            val l = launcher[uid]
            when {
                l != null && l.size == 1 -> l[0]
                l != null -> l[0].copy(label = l[0].label + " +" + (l.size - 1))
                uid == UID_REMOVED -> AppInfo("تطبيقات اتمسحت", "removed", null, uid)
                uid == UID_TETHERING -> AppInfo("مشاركة النت (هوت سبوت)", "tethering", null, uid)
                else -> {
                    val pkgs = try { pm.getPackagesForUid(uid) } catch (e: Exception) { null }
                    if (pkgs != null && pkgs.isNotEmpty()) {
                        val first = pkgs[0]
                        val label = try { pm.getApplicationLabel(pm.getApplicationInfo(first, 0)).toString() }
                        catch (e: Exception) { first }
                        val icon = try { pm.getApplicationIcon(first) } catch (e: Exception) { null }
                        AppInfo(if (pkgs.size > 1) label + " +" + (pkgs.size - 1) else label, first, icon, uid)
                    } else AppInfo("غير معروف (UID $uid)", "uid$uid", null, uid)
                }
            }
        }
    }

    /** يبني خانات اليوم من صفوف النظام. دالة نقية قابلة للاختبار. */
    fun buildSlots(dayStart: Long, now: Long, rows: List<Row>): List<Slot> {
        val dayEnd = dayStart + DAY_MILLIS
        val limit = minOf(dayEnd, now)
        val byRange = java.util.TreeMap<Pair<Long, Long>, HashMap<Int, Long>>(
            compareBy({ it.first }, { it.second })
        )
        for (r in rows) {
            if (r.end <= dayStart || r.start >= limit || r.bytes <= 0L) continue
            val m = byRange.getOrPut(r.start to r.end) { HashMap() }
            m[r.uid] = (m[r.uid] ?: 0L) + r.bytes
        }
        val ranges = byRange.keys.toList()
        fun overlaps(k: Pair<Long, Long>) =
            ranges.any { it != k && it.first < k.second && it.second > k.first }
        fun build(k: Pair<Long, Long>) = Slot(
            k.first, k.second, true, byRange[k]!!, minOf(k.second, now), k.second > now,
            crossesDay = k.first < dayStart || k.second > dayEnd,
            overlapsOthers = overlaps(k)
        )
        val emitted = HashSet<Pair<Long, Long>>()
        val out = ArrayList<Slot>()
        val cal = Calendar.getInstance().apply { timeInMillis = dayStart }
        while (cal.timeInMillis < limit) {
            val hs = cal.timeInMillis
            cal.add(Calendar.HOUR_OF_DAY, 1)
            val he = cal.timeInMillis
            val covering = ranges.filter { it.first < he && it.second > hs }
            if (covering.isEmpty()) {
                out.add(Slot(hs, he, false, emptyMap(), minOf(he, now), he > now))
                continue
            }
            for (k in covering) if (emitted.add(k)) out.add(build(k))
        }
        return out
    }

    @Suppress("DEPRECATION")
    private fun readRows(nsm: NetworkStatsManager, from: Long, to: Long): List<Row> {
        val list = ArrayList<Row>()
        val bucket = NetworkStats.Bucket()
        val stats = nsm.queryDetails(ConnectivityManager.TYPE_WIFI, null, from, to)
        try {
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                val all = bucket.state == NetworkStats.Bucket.STATE_ALL &&
                    bucket.metered == NetworkStats.Bucket.METERED_ALL &&
                    bucket.roaming == NetworkStats.Bucket.ROAMING_ALL
                list.add(Row(bucket.uid, bucket.startTimeStamp, bucket.endTimeStamp,
                    bucket.rxBytes + bucket.txBytes, bucket.tag, all))
            }
        } finally { stats.close() }
        return list
    }

    /**
     * Android بيرجّع بس الفترات اللي بتقع كاملة جوه نافذة الاستعلام (من غير تقسيم نسبي).
     * عشان كده بنستعلم بنافذة أوسع من اليوم بيوم على كل جنب، ونصنّف بأنفسنا: فترة كاملة جوه اليوم، أو بتعدي الحد.
     * صفوف كل الـUIDs بتيجي من نفس الاستعلام فمفيش حاجة بتتسقط بسبب اختلاف حدود.
     * لازم يتنادى من خيط خلفية. بيرمي SecurityException لو صلاحية الاستخدام مش متفعّلة.
     */
    fun loadDay(context: Context, dayStart: Long): DayData {
        val now = System.currentTimeMillis()
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
        var rows: List<Row> = emptyList()
        try {
            rows = readRows(nsm, dayStart - DAY_MILLIS, dayStart + 2 * DAY_MILLIS)
        } catch (e: SecurityException) { throw e } catch (e: Exception) { /* غير متاحة، مش صفر */ }
        val slots = buildSlots(dayStart, now, sanitize(rows))
        val uids = slots.flatMap { it.appBytes.keys }.toSortedSet()
        return DayData(dayStart, slots, resolveUids(context, uids))
    }

    /** أسبوع: كل يوم وكل تطبيق من نفس الصفوف، فمجموع الأيام + عابر الحدود = مجموع التطبيقات بالظبط. */
    fun loadWeek(context: Context, weekStart: Long, weekEndExclusive: Long): WeekData {
        val now = System.currentTimeMillis()
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
        var rows: List<Row> = emptyList()
        try {
            rows = readRows(nsm, weekStart - DAY_MILLIS, weekEndExclusive + DAY_MILLIS)
        } catch (e: SecurityException) { throw e } catch (e: Exception) { }
        return buildWeek(weekStart, weekEndExclusive, now, sanitize(rows)) { uids -> resolveUids(context, uids) }
    }

    /**
     * إجماليات أيام فترة (لخلايا كالندر الشهر): مجموع الفترات الكاملة جوه كل يوم.
     * نفس قاعدة الأسبوع: الفترة اللي بتعدي حد اليوم مش بتتحسب فيه، واليوم اللي مفيش فترات كاملة فيه hasData=false (مش صفر مؤكد).
     * دالة نقية قابلة للاختبار.
     */
    fun buildDaysTotals(firstDay: Long, lastDay: Long, rows: List<Row>): List<DayTotalRow> {
        val days = ArrayList<DayTotalRow>()
        var d = firstDay
        while (d <= lastDay) {
            val dEnd = d + DAY_MILLIS
            var total = 0L
            var has = false
            for (r in rows) {
                if (r.bytes > 0L && r.start >= d && r.end <= dEnd) {
                    total += r.bytes
                    has = true
                }
            }
            days.add(DayTotalRow(dayLabel(d), d, total, has))
            d = dEnd
        }
        return days
    }

    /** إجماليات أيام الشهر الحالي لحد النهاردة من استعلام واحد. لازم يتنادى من خيط خلفية. */
    fun loadMonthTotals(context: Context): List<DayTotalRow> {
        val days = daysOfMonthUpToToday()
        if (days.isEmpty()) return emptyList()
        val today = dayStartOf(System.currentTimeMillis())
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
        var rows: List<Row> = emptyList()
        try {
            rows = readRows(nsm, days.first() - DAY_MILLIS, today + 2 * DAY_MILLIS)
        } catch (e: SecurityException) { throw e } catch (e: Exception) { /* غير متاحة، مش صفر */ }
        return buildDaysTotals(days.first(), days.last(), sanitize(rows))
    }

    fun buildWeek(
        weekStart: Long, weekEndExclusive: Long, now: Long, rows: List<Row>,
        resolve: (Collection<Int>) -> List<AppInfo>
    ): WeekData {
        val end = minOf(weekEndExclusive, now)
        val days = ArrayList<DayTotalRow>()
        val perUid = HashMap<Int, Long>()
        var crossing = 0L
        val seen = HashSet<Triple<Int, Long, Long>>()
        val inWeek = rows.filter { it.bytes > 0L && it.start >= weekStart && it.end <= weekEndExclusive + DAY_MILLIS && it.start < end }
        var d = weekStart
        while (d < end) {
            val dEnd = d + DAY_MILLIS
            var total = 0L
            var has = false
            for (r in inWeek) {
                if (r.start >= d && r.end <= dEnd && seen.add(Triple(r.uid, r.start, r.end))) {
                    total += r.bytes; has = true
                    perUid[r.uid] = (perUid[r.uid] ?: 0L) + r.bytes
                }
            }
            days.add(DayTotalRow(dayLabel(d), d, total, has))
            d = dEnd
        }
        for (r in inWeek) if (seen.add(Triple(r.uid, r.start, r.end))) {
            // بتعدي منتصف ليل جوه الأسبوع: كاملة وجوه الأسبوع، مش تابعة ليوم واحد
            if (r.end <= weekEndExclusive) { crossing += r.bytes; perUid[r.uid] = (perUid[r.uid] ?: 0L) + r.bytes }
        }
        val infos = resolve(perUid.keys.toList()).associateBy { it.uid }
        val apps = perUid.entries.mapNotNull { (uid, b) -> infos[uid]?.let { AppWeekRow(it, b) } }
            .sortedByDescending { it.bytes }
        return WeekData(weekStart, end, days, apps, crossing)
    }
}

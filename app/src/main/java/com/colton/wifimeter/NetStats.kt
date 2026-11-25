package com.colton.wifimeter

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.os.Process
import java.util.Calendar

/**
 * مصدر البيانات الوحيد: إحصائيات الشبكة اللي بيسجلها نظام أندرويد نفسه (NetworkStatsManager)
 * لشبكة الواي فاي على مستوى الجهاز، وده نفس المصدر اللي بتعرضه شاشة استهلاك البيانات في الإعدادات.
 * مفيش أرقام تقديرية ولا عشوائية: لو النظام ما سجلش الفترة بتتعرض «غير متاح» مش صفر.
 */
object NetStats {

    enum class State { RECORDED, CURRENT, FUTURE, UNAVAILABLE, NO_ACCESS }

    /** خانة ساعة [start, end). bytes null لو مفيش بيانات مسجلة. partial = النظام بدأ التسجيل في منتصف الساعة. */
    data class Hour(val start: Long, val end: Long, val bytes: Long?, val state: State, val partial: Boolean = false)

    /** total = استعلام واحد لليوم كله. مجموع الساعات = total بالظبط (فروق تراكمية، من غير تقريب ولا عد مزدوج). */
    data class Day(val start: Long, val hours: List<Hour>, val total: Long?, val bucketMs: Long?, val incomplete: Boolean = false) {
        val hasUnavailable: Boolean get() = hours.any { it.state == State.UNAVAILABLE || it.partial }
        /** لو النظام بيقسّم السجل لفترات أطول من ساعة، توزيع الساعات تقريبي (النظام بيوزع الفترة بالتناسب). */
        val coarse: Boolean get() = (bucketMs ?: 0L) > 3_600_000L + 1000
    }

    /** للاختبارات فقط: مصدر بديل. في التشغيل العادي دايماً null. */
    @Volatile var override: Source? = null

    fun hasAccess(ctx: Context): Boolean {
        override?.let { return it.access() }
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (android.os.Build.VERSION.SDK_INT >= 29)
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        else @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun nsm(ctx: Context) = ctx.getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager

    /** مجموع الواي فاي (استلام + إرسال) للجهاز كله في فترة، بنفس طريقة النظام. null لو مفيش صلاحية. */
    @Suppress("DEPRECATION")
    fun rawTotal(ctx: Context, start: Long, end: Long): Long? = override?.total(start, end) ?: try {
        val b = nsm(ctx).querySummaryForDevice(ConnectivityManager.TYPE_WIFI, null, start, end)
        b.rxBytes + b.txBytes
    } catch (e: SecurityException) { null } catch (e: Exception) { null }

    /** أول لحظة النظام عنده فيها سجل للواي فاي. قبلها = غير متاح. */
    @Suppress("DEPRECATION")
    fun firstRecorded(ctx: Context, now: Long = System.currentTimeMillis()): Long? = override?.let { return it.first(now) } ?: try {
        val s = nsm(ctx).querySummary(ConnectivityManager.TYPE_WIFI, null, 0L, now)
        val b = NetworkStats.Bucket()
        var min = Long.MAX_VALUE
        try { while (s.hasNextBucket()) { s.getNextBucket(b); if (b.startTimeStamp < min) min = b.startTimeStamp } }
        finally { s.close() }
        if (min == Long.MAX_VALUE) null else min
    } catch (e: Exception) { null }

    fun dayStart(t: Long): Long = Calendar.getInstance().apply {
        timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun addDays(t: Long, n: Int): Long = Calendar.getInstance().apply { timeInMillis = t; add(Calendar.DAY_OF_YEAR, n) }.timeInMillis
    fun addMonths(t: Long, n: Int): Long = Calendar.getInstance().apply { timeInMillis = t; set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, n) }.timeInMillis
    fun monthStart(t: Long): Long = dayStart(Calendar.getInstance().apply { timeInMillis = t; set(Calendar.DAY_OF_MONTH, 1) }.timeInMillis)
    /** بداية الأسبوع: السبت (الأسبوع المصري). */
    fun weekStart(t: Long): Long {
        val c = Calendar.getInstance().apply { timeInMillis = dayStart(t) }
        val back = (c.get(Calendar.DAY_OF_WEEK) - Calendar.SATURDAY + 7) % 7
        c.add(Calendar.DAY_OF_YEAR, -back)
        return c.timeInMillis
    }

    private val cache = HashMap<Long, Day>()
    private var cachedFirst: Long? = null
    private var cachedFirstAt = 0L

    fun clearCache() { synchronized(cache) { cache.clear() }; cachedFirstAt = 0L }

    /** أطول فترة تجميع (بالمللي ثانية) في سجل النظام لفترة معينة. */
    @Suppress("DEPRECATION")
    fun bucketSpan(ctx: Context, start: Long, end: Long): Long? = override?.let { return it.span(start, end) } ?: try {
        val st = nsm(ctx).querySummary(ConnectivityManager.TYPE_WIFI, null, start, end)
        val b = NetworkStats.Bucket(); var max = 0L; var n = 0
        try { while (st.hasNextBucket()) { st.getNextBucket(b); n++; max = maxOf(max, b.endTimeStamp - b.startTimeStamp) } } finally { st.close() }
        if (n == 0) null else max
    } catch (e: Exception) { null }

    /**
     * يوم كامل. الإجمالي استعلام واحد من أول تسجيل لحد دلوقتي. كل ساعة = الفرق بين قراءتين تراكميتين،
     * فمجموع الساعات = إجمالي اليوم بالبايت بالظبط. الساعات اللي قبل أول تسجيل «غير متاح» مش صفر.
     */
    /** مصدر القراءات: النظام الحقيقي افتراضياً، أو بيانات ثابتة في الاختبارات. */
    interface Source { fun access(): Boolean; fun total(start: Long, end: Long): Long?; fun first(now: Long): Long?; fun span(start: Long, end: Long): Long? }
    class SystemSource(private val ctx: Context) : Source {
        override fun access() = hasAccess(ctx)
        override fun total(start: Long, end: Long) = rawTotal(ctx, start, end)
        override fun first(now: Long) = firstRecorded(ctx, now)
        override fun span(start: Long, end: Long) = bucketSpan(ctx, start, end)
    }

    fun day(ctx: Context, start: Long, now: Long = System.currentTimeMillis()): Day {
        val today = dayStart(now)
        if (start < today) synchronized(cache) { cache[start]?.let { return it } }
        val d = compute(SystemSource(ctx), start, now, cached = true)
        if (shouldCache(d, start, today, hasAccess(ctx))) synchronized(cache) { cache[start] = d }
        return d
    }

    /** A past day is cached only when every query behind it succeeded; a transient failure must not freeze «غير متاح» for the day. */
    fun shouldCache(d: Day, start: Long, today: Long, access: Boolean) = start < today && access && !d.incomplete

    fun compute(src: Source, start: Long, now: Long, cached: Boolean = false): Day {
        val access = src.access()
        val dayEnd = addDays(start, 1)
        val first = if (!access) null else if (!cached) src.first(now) else {
            if (now - cachedFirstAt > 60_000) { cachedFirst = src.first(now); cachedFirstAt = now }
            cachedFirst
        }
        val bounds = ArrayList<Long>(); bounds.add(start)
        run { var h = start; while (h < dayEnd) { val c = Calendar.getInstance().apply { timeInMillis = h; add(Calendar.HOUR_OF_DAY, 1) }; h = minOf(c.timeInMillis, dayEnd); bounds.add(h) } }
        val hours = ArrayList<Hour>(24)
        var base: Long? = null            // بداية القياس التراكمي
        var prev = 0L
        var total: Long? = null
        var incomplete = false
        for (i in 0 until bounds.size - 1) {
            val hs = bounds[i]; val he = bounds[i + 1]
            hours.add(when {
                !access -> Hour(hs, he, null, State.NO_ACCESS)
                hs >= now -> Hour(hs, he, null, State.FUTURE)
                first == null || he <= first -> Hour(hs, he, null, State.UNAVAILABLE)
                else -> {
                    val from = maxOf(hs, first)
                    if (base == null) base = from
                    val upTo = minOf(he, now)
                    val cum = src.total(base!!, upTo)
                    if (cum == null) { incomplete = true; Hour(hs, he, null, State.UNAVAILABLE) } else {
                        val b = (cum - prev).coerceAtLeast(0L); prev = cum; total = cum
                        Hour(hs, he, b, if (he > now) State.CURRENT else State.RECORDED, partial = first > hs)
                    }
                }
            })
        }
        val eng = UsageEngine.day(src, start, now)
        if (access && eng is UsageEngine.Usage.Bytes) total = eng.bytes
        return Day(start, hours, total, if (access && base != null) src.span(base!!, minOf(dayEnd, now)) else null, incomplete || (access && first == null && start < dayStart(now)))
    }
}

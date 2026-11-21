package com.colton.wifimeter

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import android.view.ViewGroup
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * معاينة بصرية حقيقية البكسلات للواجهة الفعلية (نفس الـlayout ونفس كود العرض)
 * ببيانات تجريبية واضحة أنها fixture - ليست لقطة من جهاز حقيقي.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-ldrtl-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UsageUiRenderTest {

    private val MB = 1024L * 1024
    private val H = 3_600_000L

    private val yt = UsageHistory.AppInfo("YouTube", "com.google.android.youtube", null, 1001)
    private val wa = UsageHistory.AppInfo("WhatsApp", "com.whatsapp", null, 1002)
    private val tt = UsageHistory.AppInfo("TikTok", "com.zhiliaoapp.musically", null, 1003)
    private val ch = UsageHistory.AppInfo("Chrome", "com.android.chrome", null, 1004)

    /** فترات خام كأنها جاية من النظام: ساعات عادية + فترة طويلة 2-5 + ساعات ملهاش تسجيل. تمر بنفس buildSlots الإنتاجي. */
    private fun buildFixture(dayStart: Long, now: Long, lastHour: Int): UsageHistory.DayData {
        val device = ArrayList<UsageHistory.RawBucket>()
        val uids = HashMap<Int, ArrayList<UsageHistory.RawBucket>>()
        fun add(start: Long, end: Long, total: Long, parts: Map<Int, Double>) {
            device.add(UsageHistory.RawBucket(start, end, total))
            for ((uid, f) in parts) uids.getOrPut(uid) { ArrayList() }
                .add(UsageHistory.RawBucket(start, end, (total * f).toLong()))
        }
        val plan = mapOf(0 to 300L, 1 to 120L, 9 to 85L, 10 to 240L, 13 to 1100L, 14 to 1900L, 15 to 950L, 20 to 2400L, 21 to 3100L, 22 to 1200L)
        for ((h, mb) in plan) {
            if (h > lastHour) continue
            val s = dayStart + h * H
            add(s, s + H, mb * MB, mapOf(1001 to 0.30 + 0.05 * (h % 4), 1003 to 0.12 + 0.04 * (h % 3),
                1002 to 0.08 + 0.03 * (h % 5), 1004 to if (h == 13) 0.20 else 0.03))
        }
        if (lastHour >= 5) add(dayStart + 2 * H, dayStart + 5 * H, 400 * MB, mapOf(1002 to 0.5, 1001 to 0.2))
        return UsageHistory.DayData(dayStart, UsageHistory.buildSlots(dayStart, now, device, uids),
            listOf(yt, tt, wa, ch))
    }

    private fun fixtureDay(): UsageHistory.DayData {
        val now = System.currentTimeMillis()
        val dayStart = UsageHistory.dayStartOf(now) - 86_400_000L
        return buildFixture(dayStart, dayStart + 86_400_000L + H, 23)
    }

    private fun fixtureToday(): UsageHistory.DayData {
        val now = System.currentTimeMillis()
        val dayStart = UsageHistory.dayStartOf(now)
        val cur = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        // آخر فترة مسجلة هي الساعة الجارية (نهايتها بعد الآن): لازم تتقص عند الآن وتتعلّم جارية
        val device = ArrayList<UsageHistory.RawBucket>()
        val uids = HashMap<Int, ArrayList<UsageHistory.RawBucket>>()
        for (h in 0..cur) {
            val s = dayStart + h * H
            val total = (90L + h * 25) * MB
            device.add(UsageHistory.RawBucket(s, s + H, total))
            uids.getOrPut(1001) { ArrayList() }.add(UsageHistory.RawBucket(s, s + H, total / 3))
            uids.getOrPut(1004) { ArrayList() }.add(UsageHistory.RawBucket(s, s + H, total / 5))
        }
        return UsageHistory.DayData(dayStart, UsageHistory.buildSlots(dayStart, now, device, uids), listOf(yt, ch))
    }

    private fun fixtureWeek(): UsageHistory.WeekData {
        val now = System.currentTimeMillis()
        val today = UsageHistory.dayStartOf(now)
        fun gb(g: Double) = (g * 1024 * 1024 * 1024).toLong()
        val days = (6 downTo 0).map { back ->
            val d = today - back * 86_400_000L
            UsageHistory.DayTotalRow(UsageHistory.dayLabel(d), d, gb(0.8 + (6 - back) * 0.5), true)
        }
        val apps = listOf(
            UsageHistory.AppWeekRow(yt, gb(9.5)),
            UsageHistory.AppWeekRow(tt, gb(6.2)),
            UsageHistory.AppWeekRow(wa, gb(2.1))
        )
        return UsageHistory.WeekData(days.first().dayStart, now, days, apps)
    }

    private fun renderToPng(activity: MainActivity, file: File) {
        // تنفيذ المهام المؤجلة (زي تمرير فهرس الأيام لليوم المختار) قبل الالتقاط
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        val root: View = activity.findViewById(R.id.drawerLayout)
        // RTL صريح زي ما بيحصل على موبايل عربي (supportsRtl=true في المانيفست)
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        // عرض حقيقي لموبايل 360dp بكثافة xxhdpi؛ الارتفاع ممدود لالتقاط كل المحتوى في المعاينة
        val w = 1080; val h = 5600
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        root.draw(canvas)
        // شريط توضيحي: بيانات تجريبية للمعاينة - مش لقطة جهاز
        val band = Paint().apply { color = Color.argb(220, 0, 0, 0) }
        val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 34f; textAlign = Paint.Align.CENTER }
        canvas.drawRect(0f, 0f, w.toFloat(), 64f, band)
        canvas.drawText("UI PREVIEW - FIXTURE DATA / بيانات تجريبية", w / 2f, 45f, txt)
        file.parentFile?.mkdirs()
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun setPrivate(target: Any, name: String, value: Any?) {
        val f = MainActivity::class.java.getDeclaredField(name)
        f.isAccessible = true
        f.set(target, value)
    }

    private fun callPrivate(target: Any, name: String, arg: Any) {
        val m = MainActivity::class.java.declaredMethods.first { it.name == name }
        m.isAccessible = true
        m.invoke(target, arg)
    }

    /** تطبيق الثيم الحقيقي مباشرة: نفس كود ThemeManager المستخدم في التطبيق. */
    private fun applyThemeDirectly(activity: MainActivity) {
        ThemeManager.apply(
            activity,
            activity.findViewById(R.id.rootLayout),
            activity.findViewById(R.id.gauge),
            activity.findViewById(R.id.bottomNav),
            activity.findViewById(R.id.drawerPanel),
            activity.findViewById(R.id.btnMenu),
            activity.findViewById(R.id.hourChart)
        )
        callPrivateNoArg(activity, "styleModeButtons")
        callPrivateNoArg(activity, "buildSelectorChips")
    }

    private fun callPrivateNoArg(target: Any, name: String) {
        val m = MainActivity::class.java.declaredMethods.first { it.name == name && it.parameterCount == 0 }
        m.isAccessible = true
        m.invoke(target)
    }

    /** تجهيز نشاط بيانات يوم كاملة وعرضها، ومزامنة اليوم المختار مع بيانات الـfixture. */
    private fun showDay(theme: String, day: UsageHistory.DayData): MainActivity {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        ctx.getSharedPreferences("colton_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("theme_id", theme).commit()
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        setPrivate(activity, "selectedDayStart", day.dayStart)
        applyThemeDirectly(activity)
        activity.findViewById<View>(R.id.usageSection).visibility = View.VISIBLE
        activity.findViewById<View>(R.id.speedSection).visibility = View.GONE
        activity.findViewById<View>(R.id.permissionCard).visibility = View.GONE
        activity.findViewById<View>(R.id.usageDataContainer).visibility = View.VISIBLE
        setPrivate(activity, "cachedDay", day)
        callPrivate(activity, "renderDay", day)
        return activity
    }

    /** نفس مسار الإنتاج: الدوس على قوس الحلقة بيستدعي onSliceClick زي اللمس بالظبط. */
    private fun clickArc(activity: MainActivity, hour: Int) {
        activity.findViewById<DayRingView>(R.id.dayRing).onSliceClick?.invoke(hour)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    private fun keyOf(day: UsageHistory.DayData, hour: Int): Int {
        val cal = java.util.Calendar.getInstance()
        return day.slots.indexOfFirst { cal.timeInMillis = it.start; cal.get(java.util.Calendar.HOUR_OF_DAY) == hour }
    }

    @Test
    fun renderUsageDayGta6() {
        val day = fixtureDay()
        val a = showDay("gta6", day)
        callPrivate(a, "renderDay", day)
        a.findViewById<DayRingView>(R.id.dayRing).flowPhase = 0.55f
        renderToPng(a, File("/home/sandbox/COLTON/build/uitest/usage-day-gta6.png"))
    }

    @Test
    fun renderUsageDayGta6Expanded() {
        val day = fixtureDay()
        val activity = showDay("gta6", day)
        activity.findViewById<DayRingView>(R.id.dayRing).flowPhase = 0.30f
        clickArc(activity, keyOf(day, 13))
        renderToPng(activity, File("/home/sandbox/COLTON/build/uitest/usage-day-gta6-expanded.png"))
    }

    @Test
    fun renderUsageLongBucket() {
        // الفترة 2-5 اتسجلت كوحدة واحدة: بتظهر بمداها الحقيقي ومن غير تكرار ساعات 3 و4
        val day = fixtureDay()
        val activity = showDay("gta6", day)
        clickArc(activity, keyOf(day, 2))
        renderToPng(activity, File("/home/sandbox/COLTON/build/uitest/usage-day-long-bucket.png"))
    }

    @Test
    fun renderUsageDayGta6Unavailable() {
        val day = fixtureDay()
        val activity = showDay("gta6", day)
        // مسار الإنتاج الحقيقي: الدوس على فقاعة الفترة اللي ملهاش تسجيل
        val idx = day.slots.indexOfFirst { !it.recorded }
        activity.findViewById<FlowLayout>(R.id.hourPills).getChildAt(idx).performClick()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        renderToPng(activity, File("/home/sandbox/COLTON/build/uitest/usage-day-gta6-unavailable.png"))
    }

    @Test
    fun renderUsageTodayGta6() {
        val today = fixtureToday()
        val activity = showDay("gta6", today)
        val k = today.slots.indexOfLast { it.ongoing }
        if (k >= 0) clickArc(activity, k)
        renderToPng(activity, File("/home/sandbox/COLTON/build/uitest/usage-today-gta6.png"))
    }

    @Test
    fun renderUsageWeekGta6() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        ctx.getSharedPreferences("colton_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("theme_id", "gta6").commit()
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        // النمط يتعيّن قبل بناء الأزرار والرقائق عشان تعكس حالة الأسبوع زي مسار setMode الطبيعي
        setPrivate(activity, "mode", Class.forName("com.colton.wifimeter.MainActivity\$Mode").enumConstants!![1])
        applyThemeDirectly(activity)
        activity.findViewById<View>(R.id.usageSection).visibility = View.VISIBLE
        activity.findViewById<View>(R.id.speedSection).visibility = View.GONE
        activity.findViewById<View>(R.id.permissionCard).visibility = View.GONE
        activity.findViewById<View>(R.id.usageDataContainer).visibility = View.VISIBLE
        val week = fixtureWeek()
        setPrivate(activity, "cachedWeek", week)
        callPrivate(activity, "renderWeek", week)
        renderToPng(activity, File("/home/sandbox/COLTON/build/uitest/usage-week-gta6.png"))
    }

    @Test
    fun renderUsageDayAllThemes() {
        for (palette in ThemeManager.palettes) {
            val activity = showDay(palette.id, fixtureDay())
            renderToPng(activity, File("/home/sandbox/COLTON/build/uitest/usage-day-theme-" + palette.id + ".png"))
        }
    }
}

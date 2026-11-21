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

    /** صفوف خام كأنها جاية من النظام (uid + مدى + بايتات): ساعات عادية + فترة طويلة 2-5 + ساعات ملهاش تسجيل. تمر بنفس buildSlots الإنتاجي. */
    private fun buildFixture(dayStart: Long, now: Long, lastHour: Int): UsageHistory.DayData {
        val rows = ArrayList<UsageHistory.Row>()
        val plan = mapOf(0 to 300L, 1 to 120L, 9 to 85L, 10 to 240L, 13 to 1100L, 14 to 1900L, 15 to 950L, 20 to 2400L, 21 to 3100L, 22 to 1200L)
        for ((h, mb) in plan) {
            if (h > lastHour) continue
            val s = dayStart + h * H
            val total = mb * MB
            val f = mapOf(1001 to 0.30 + 0.05 * (h % 4), 1003 to 0.12 + 0.04 * (h % 3),
                1002 to 0.08 + 0.03 * (h % 5), 1004 to if (h == 13) 0.20 else 0.03)
            for ((uid, x) in f) rows.add(UsageHistory.Row(uid, s, s + H, (total * x).toLong()))
            rows.add(UsageHistory.Row(1000, s, s + H, (total * 0.05).toLong()))
        }
        if (lastHour >= 5) {
            rows.add(UsageHistory.Row(1002, dayStart + 2 * H, dayStart + 5 * H, 200 * MB))
            rows.add(UsageHistory.Row(1001, dayStart + 2 * H, dayStart + 5 * H, 80 * MB))
        }
        val sys = UsageHistory.AppInfo("نظام أندرويد", "android", null, 1000)
        return UsageHistory.DayData(dayStart, UsageHistory.buildSlots(dayStart, now, rows),
            listOf(yt, tt, wa, ch, sys))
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
        // آخر فترة هي الساعة الجارية (نهايتها بعد الآن): بتتعلّم جارية وبتتقص للعرض بس
        val rows = ArrayList<UsageHistory.Row>()
        for (h in 0..cur) {
            val s = dayStart + h * H
            val total = (90L + h * 25) * MB
            rows.add(UsageHistory.Row(1001, s, s + H, total / 3))
            rows.add(UsageHistory.Row(1004, s, s + H, total / 5))
        }
        return UsageHistory.DayData(dayStart, UsageHistory.buildSlots(dayStart, now, rows), listOf(yt, ch))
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
        return UsageHistory.WeekData(days.first().dayStart, now, days, apps, 0L)
    }

    private fun renderToPng(activity: MainActivity, file: File, cropTo: View? = null) {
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
        if (cropTo != null) {
            val r = android.graphics.Rect(0, 0, cropTo.width, cropTo.height)
            (root as ViewGroup).offsetDescendantRectToMyCoords(cropTo, r)
            val top = (r.top - 220).coerceAtLeast(0)
            val bottom = (r.bottom + 160).coerceAtMost(h)
            val crop = Bitmap.createBitmap(bmp, 0, top, w, bottom - top)
            FileOutputStream(File(file.parentFile, file.nameWithoutExtension + "-detail.png"))
                .use { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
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
        renderToPng(a, File("/home/sandbox/COLTON/build/uitest/usage-day-gta6.png"))
    }

    @Test
    fun renderUsageDayGta6Expanded() {
        val day = fixtureDay()
        val activity = showDay("gta6", day)
        clickArc(activity, keyOf(day, 13))
        renderToPng(activity, File("/home/sandbox/COLTON/build/uitest/usage-day-gta6-expanded.png"), activity.findViewById(R.id.hourDetailPanel))
    }

    @Test
    fun renderUsageLongBucket() {
        // الفترة 2-5 اتسجلت كوحدة واحدة: بتظهر بمداها الحقيقي ومن غير تكرار ساعات 3 و4
        val day = fixtureDay()
        val activity = showDay("gta6", day)
        clickArc(activity, keyOf(day, 2))
        renderToPng(activity, File("/home/sandbox/COLTON/build/uitest/usage-day-long-bucket.png"), activity.findViewById(R.id.hourDetailPanel))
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
        renderToPng(activity, File("/home/sandbox/COLTON/build/uitest/usage-today-gta6.png"), activity.findViewById(R.id.hourDetailPanel))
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

    @Test
    fun renderCrossingAndOverlapDetail() {
        // فترة بتعدي منتصف الليل + فترات حدودها مختلفة: عرض صريح بدون إسقاط ولا تحويل لـ«نظام»
        val now = System.currentTimeMillis()
        val dayStart = UsageHistory.dayStartOf(now) - 86_400_000L
        val rows = listOf(
            UsageHistory.Row(1001, dayStart - 2 * H, dayStart + H, 90 * MB),
            UsageHistory.Row(1001, dayStart + 9 * H, dayStart + 10 * H, 100 * MB),
            UsageHistory.Row(1002, dayStart + 9 * H, dayStart + 11 * H, 200 * MB),
            UsageHistory.Row(1003, dayStart + 10 * H, dayStart + 11 * H, 50 * MB)
        )
        val day = UsageHistory.DayData(dayStart, UsageHistory.buildSlots(dayStart, dayStart + 2 * 86_400_000L, rows), listOf(yt, wa, tt))
        val activity = showDay("gta6", day)
        val k = day.slots.indexOfFirst { it.overlapsOthers && it.appBytes.containsKey(1002) }
        activity.findViewById<FlowLayout>(R.id.hourPills).getChildAt(k).performClick()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        renderToPng(activity, File("/home/sandbox/COLTON/build/uitest/usage-day-overlap.png"), activity.findViewById(R.id.hourDetailPanel))
        val kc = day.slots.indexOfFirst { it.crossesDay }
        activity.findViewById<FlowLayout>(R.id.hourPills).getChildAt(kc).performClick()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        renderToPng(activity, File("/home/sandbox/COLTON/build/uitest/usage-day-crossing.png"), activity.findViewById(R.id.hourDetailPanel))
    }

    @Test
    fun flowAnimatesAcrossFramesAndPausesWithLifecycle() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        ctx.getSharedPreferences("colton_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("theme_id", "gta6").commit()
        val day = fixtureDay()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup().visible()
        val activity = controller.get()
        setPrivate(activity, "selectedDayStart", day.dayStart)
        applyThemeDirectly(activity)
        activity.findViewById<View>(R.id.usageSection).visibility = View.VISIBLE
        activity.findViewById<View>(R.id.speedSection).visibility = View.GONE
        activity.findViewById<View>(R.id.permissionCard).visibility = View.GONE
        activity.findViewById<View>(R.id.usageDataContainer).visibility = View.VISIBLE
        setPrivate(activity, "cachedDay", day)
        callPrivate(activity, "renderDay", day)
        val ring = activity.findViewById<DayRingView>(R.id.dayRing)
        val looper = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
        looper.idle()
        // تخطيط حقيقي عشان نقدر نرسم الحلقة وحدها
        val root: View = activity.findViewById(R.id.drawerLayout)
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(5600, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, 1080, 5600)
        fun frame(name: String): Int {
            val b = Bitmap.createBitmap(ring.width, ring.height, Bitmap.Config.ARGB_8888)
            ring.draw(Canvas(b))
            File("/home/sandbox/COLTON/build/uitest/flow").mkdirs()
            FileOutputStream(File("/home/sandbox/COLTON/build/uitest/flow/$name.png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
            return px.contentHashCode()
        }
        org.junit.Assert.assertTrue("flow should run while visible/resumed: attached=${ring.isAttachedToWindow} shown=${ring.isShown} vis=${ring.visibility} winVis=${ring.windowVisibility} enabled=${android.animation.ValueAnimator.areAnimatorsEnabled()} slices=${ring.slices.size} fe=${ring.flowEnabled} phase=${ring.flowPhase}", ring.isFlowRunning)
        val hashes = ArrayList<Int>()
        val phases = ArrayList<Float>()
        for (i in 0 until 8) {
            hashes.add(frame("frame-$i")); phases.add(ring.flowPhase)
            looper.idleFor(java.time.Duration.ofMillis(650))
        }
        org.junit.Assert.assertTrue("phase must advance: $phases", phases.zipWithNext().count { (a, b) -> b != a } >= 6)
        org.junit.Assert.assertTrue("frames must differ: $hashes", hashes.toSet().size >= 6)
        // إيقاف: onPause بيوقف الحركة والحلقة ترجع ثابتة
        controller.pause()
        looper.idleFor(java.time.Duration.ofMillis(300))
        org.junit.Assert.assertFalse("paused: no animator", ring.isFlowRunning)
        val h1 = frame("paused-a"); looper.idleFor(java.time.Duration.ofMillis(900)); val h2 = frame("paused-b")
        org.junit.Assert.assertEquals("paused ring must be static", h1, h2)
        controller.resume()
        looper.idleFor(java.time.Duration.ofMillis(100))
        org.junit.Assert.assertTrue("resumed: running again", ring.isFlowRunning)
        // إخفاء الحلقة بيوقفها
        ring.visibility = View.GONE
        org.junit.Assert.assertFalse("hidden: stopped", ring.isFlowRunning)
        ring.visibility = View.VISIBLE
        org.junit.Assert.assertTrue("visible again: running", ring.isFlowRunning)
        // بعد الفصل مفيش animator يتسرب
        controller.pause().stop().destroy()
        org.junit.Assert.assertFalse("destroyed: stopped", ring.isFlowRunning)
    }
}

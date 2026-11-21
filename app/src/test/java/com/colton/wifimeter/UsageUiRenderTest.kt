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
    private val sys = UsageHistory.AppInfo("نظام أندرويد", "android", null, 1000)
    private val fixtureApps get() = listOf(yt, tt, wa, ch, sys)

    /** صفوف اليوم المختار الخام (نفس الخطة في كل مكان عشان الخلية والحلقة يطلعوا من نفس السجلات). */
    private fun fixtureDayRows(dayStart: Long, lastHour: Int): List<UsageHistory.Row> {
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
        return rows
    }

    private fun buildFixture(dayStart: Long, now: Long, lastHour: Int): UsageHistory.DayData =
        UsageHistory.DayData(dayStart, UsageHistory.buildSlots(dayStart, now, fixtureDayRows(dayStart, lastHour)), fixtureApps)

    /** مدى الشهر الحالي: أول يوم لحد النهاردة. */
    private fun monthRange(): Pair<Long, Long> {
        val today = UsageHistory.dayStartOf(System.currentTimeMillis())
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = today; set(java.util.Calendar.DAY_OF_MONTH, 1) }
        return cal.timeInMillis to today
    }

    /**
     * صفوف شهر كامل كأنها رد النظام على استعلام واحد: اليوم المختار بتوزيعه الكامل،
     * وكل يوم تاني فترة واحدة 9-10 ص. نفس الصفوف بتغذي خلية الشهر وبيانات اليوم -
     * زي الإنتاج بالظبط (loadMonthTotals و loadDay بيقرأوا نفس سجل النظام).
     */
    private fun fixtureMonthRows(selectedDayStart: Long): List<UsageHistory.Row> {
        val (first, today) = monthRange()
        val rows = ArrayList<UsageHistory.Row>()
        var d = first
        var i = 0
        while (d <= today) {
            if (d == selectedDayStart) rows.addAll(fixtureDayRows(d, 23))
            else rows.add(UsageHistory.Row(1001, d + 9 * H, d + 10 * H, (100 + i * 37) * MB))
            d += 86_400_000L
            i++
        }
        return rows
    }

    /** بيانات اليوم المختار مبنية من نفس صفوف الشهر (زي loadDay من نفس السجل). */
    private fun fixtureDayFromMonth(rows: List<UsageHistory.Row>, selectedDayStart: Long): UsageHistory.DayData {
        val now = System.currentTimeMillis()
        return UsageHistory.DayData(selectedDayStart,
            UsageHistory.buildSlots(selectedDayStart, now, UsageHistory.sanitize(rows)), fixtureApps)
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
        // آخر فترة هي الساعة الجارية (نهايتها بعد الآن): بتتعلّم غير نهائية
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
        return UsageHistory.WeekData(days.first().dayStart, now, days, emptyList(), 300 * MB)
    }

    private fun renderToPng(activity: MainActivity, file: File, cropTo: View? = null) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        val root: View = activity.findViewById(R.id.drawerLayout)
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val w = 1080; val h = 5600
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        root.draw(canvas)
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

    private fun callPrivateNoArg(target: Any, name: String) {
        val m = MainActivity::class.java.declaredMethods.first { it.name == name && it.parameterCount == 0 }
        m.isAccessible = true
        m.invoke(target)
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

    @Test
    fun renderUsageDayIntervalsTab() {
        // التبويب الافتراضي: قائمة الفترات بمداها الفعلي + حالاتها
        val day = fixtureDay()
        val a = showDay("sea", day)
        renderToPng(a, File("/home/sandbox/COLTON/build/uitest/usage-day-intervals.png"),
            a.findViewById(R.id.intervalsContainer))
    }

    @Test
    fun renderUsageDayTimelineTab() {
        // تبويب الرسم الزمني: بلوكات الفترات على محور ٢٤ ساعة
        val day = fixtureDay()
        val a = showDay("sea", day)
        a.findViewById<View>(R.id.btnTabTimeline).performClick()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        renderToPng(a, File("/home/sandbox/COLTON/build/uitest/usage-day-timeline.png"),
            a.findViewById(R.id.dayTimeline))
    }

    @Test
    fun renderUsageTodayOngoing() {
        // فترة جارية: شريحة «غير نهائية» ومدى كامل + ملاحظة
        val today = fixtureToday()
        val a = showDay("sea", today)
        renderToPng(a, File("/home/sandbox/COLTON/build/uitest/usage-today-ongoing.png"),
            a.findViewById(R.id.intervalsContainer))
        a.findViewById<View>(R.id.btnTabTimeline).performClick()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        renderToPng(a, File("/home/sandbox/COLTON/build/uitest/usage-today-timeline.png"),
            a.findViewById(R.id.dayTimeline))
    }

    @Test
    fun renderUsageWeek() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        ctx.getSharedPreferences("colton_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("theme_id", "sea").commit()
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        setPrivate(activity, "mode", Class.forName("com.colton.wifimeter.MainActivity\$Mode").enumConstants!![1])
        applyThemeDirectly(activity)
        activity.findViewById<View>(R.id.usageSection).visibility = View.VISIBLE
        activity.findViewById<View>(R.id.speedSection).visibility = View.GONE
        activity.findViewById<View>(R.id.permissionCard).visibility = View.GONE
        activity.findViewById<View>(R.id.usageDataContainer).visibility = View.VISIBLE
        val week = fixtureWeek()
        setPrivate(activity, "cachedWeek", week)
        callPrivate(activity, "renderWeek", week)
        renderToPng(activity, File("/home/sandbox/COLTON/build/uitest/usage-week.png"))
    }

    /** حقن إجماليات الشهر زي مسار ensureMonthTotals بالظبط، من نفس الصفوف اللي بقت بيانات اليوم. */
    private fun injectMonthTotals(a: MainActivity, rows: List<UsageHistory.Row>) {
        val (first, today) = monthRange()
        val totals = UsageHistory.buildDaysTotals(first, today, UsageHistory.sanitize(rows))
            .associateBy { it.dayStart }
        setPrivate(a, "monthTotals", totals)
        callPrivateNoArg(a, "buildCalendarGrid")
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    @Test
    fun calendarCellMatchesSelectedDayTotal() {
        // اختبار رجعي: خلية الشهر وإجمالي اليوم المختار لازم يطلعوا نفس الرقم من نفس السجلات،
        // وإلا شاشة الكالندر تبقى بتكذب على المستخدم.
        val now = System.currentTimeMillis()
        val selected = UsageHistory.dayStartOf(now) - 86_400_000L
        val rows = fixtureMonthRows(selected)
        val day = fixtureDayFromMonth(rows, selected)
        val (first, today) = monthRange()
        val cell = UsageHistory.buildDaysTotals(first, today, UsageHistory.sanitize(rows))
            .first { it.dayStart == selected }
        org.junit.Assert.assertTrue(cell.hasData)
        org.junit.Assert.assertEquals(day.total, cell.bytes)
        org.junit.Assert.assertTrue(day.total > 0L)
    }

    @Test
    fun renderCalendarCellsWithTotals() {
        // إجماليات الخلايا من نفس سجلات اليوم المختار: رقم الخلية = رقم الحلقة بالظبط
        val selected = UsageHistory.dayStartOf(System.currentTimeMillis()) - 86_400_000L
        val rows = fixtureMonthRows(selected)
        val a = showDay("sea", fixtureDayFromMonth(rows, selected))
        injectMonthTotals(a, rows)
        renderToPng(a, File("/home/sandbox/COLTON/build/uitest/usage-calendar-totals.png"),
            a.findViewById(R.id.selectorCalendar))
    }

    @Test
    fun renderUsageDayAllThemes() {
        // كل الثيمات (الستة الأصلية + الجديدة) على نفس الشاشة، والكالندر بإجمالياته من نفس سجلات اليوم
        for (palette in ThemeManager.palettes) {
            val selected = UsageHistory.dayStartOf(System.currentTimeMillis()) - 86_400_000L
            val rows = fixtureMonthRows(selected)
            val activity = showDay(palette.id, fixtureDayFromMonth(rows, selected))
            injectMonthTotals(activity, rows)
            renderToPng(activity, File("/home/sandbox/COLTON/build/uitest/usage-day-theme-" + palette.id + ".png"))
        }
    }

    @Test
    fun renderDrawerOpenRight() {
        // قائمة الثيمات بتفتح من ناحية اليمين (نفس ناحية زرار المنيو)
        val selected = UsageHistory.dayStartOf(System.currentTimeMillis()) - 86_400_000L
        val rows = fixtureMonthRows(selected)
        val a = showDay("sky", fixtureDayFromMonth(rows, selected))
        injectMonthTotals(a, rows)
        a.findViewById<androidx.drawerlayout.widget.DrawerLayout>(R.id.drawerLayout)
            .openDrawer(android.view.Gravity.RIGHT, false)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        renderToPng(a, File("/home/sandbox/COLTON/build/uitest/usage-drawer-right.png"))
    }

    @Test
    fun renderCrossingAndOverlapIntervals() {
        // فترة بتعدي منتصف الليل + فترات متداخلة: قسم «خارج إجمالي اليوم» + ملاحظات صريحة
        val now = System.currentTimeMillis()
        val dayStart = UsageHistory.dayStartOf(now) - 86_400_000L
        val rows = listOf(
            UsageHistory.Row(1001, dayStart - 2 * H, dayStart + H, 90 * MB),
            UsageHistory.Row(1001, dayStart + 9 * H, dayStart + 10 * H, 100 * MB),
            UsageHistory.Row(1002, dayStart + 9 * H, dayStart + 11 * H, 200 * MB),
            UsageHistory.Row(1003, dayStart + 10 * H, dayStart + 11 * H, 50 * MB)
        )
        val day = UsageHistory.DayData(dayStart, UsageHistory.buildSlots(dayStart, dayStart + 2 * 86_400_000L, rows), listOf(yt, wa, tt))
        val a = showDay("midnight", day)
        renderToPng(a, File("/home/sandbox/COLTON/build/uitest/usage-day-crossing.png"),
            a.findViewById(R.id.intervalsContainer))
        a.findViewById<View>(R.id.btnTabTimeline).performClick()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        renderToPng(a, File("/home/sandbox/COLTON/build/uitest/usage-day-crossing-timeline.png"),
            a.findViewById(R.id.dayTimeline))
    }

    @Test
    fun bubblesAnimateAcrossFramesAndPauseWithLifecycle() {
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
        val root: View = activity.findViewById(R.id.drawerLayout)
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(5600, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, 1080, 5600)
        fun frame(name: String): Int {
            val b = Bitmap.createBitmap(ring.width, ring.height, Bitmap.Config.ARGB_8888)
            ring.draw(Canvas(b))
            File("/home/sandbox/COLTON/build/uitest/bubbles").mkdirs()
            FileOutputStream(File("/home/sandbox/COLTON/build/uitest/bubbles/$name.png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
            return px.contentHashCode()
        }
        org.junit.Assert.assertTrue("bubbles should run while visible/resumed: attached=${ring.isAttachedToWindow} shown=${ring.isShown} vis=${ring.visibility} winVis=${ring.windowVisibility} enabled=${android.animation.ValueAnimator.areAnimatorsEnabled()} slices=${ring.slices.size} fe=${ring.flowEnabled} phase=${ring.flowPhase}", ring.isFlowRunning)
        val hashes = ArrayList<Int>()
        val phases = ArrayList<Float>()
        for (i in 0 until 8) {
            hashes.add(frame("frame-$i")); phases.add(ring.flowPhase)
            looper.idleFor(java.time.Duration.ofMillis(650))
        }
        org.junit.Assert.assertTrue("bubbles frames must differ while running", hashes.toSet().size > 1)
        org.junit.Assert.assertTrue("phase must advance", phases.toSet().size > 1)
        controller.pause()
        org.junit.Assert.assertFalse(ring.flowEnabled)
    }
}

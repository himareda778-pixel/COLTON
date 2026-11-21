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

    private fun fixtureDay(): UsageHistory.DayData {
        val now = System.currentTimeMillis()
        val dayStart = UsageHistory.dayStartOf(now) - 86_400_000L
        val hourTotals = LongArray(24)
        val has = BooleanArray(24)
        fun gb(g: Double) = (g * 1024 * 1024 * 1024).toLong()
        fun mb(m: Double) = (m * 1024 * 1024).toLong()
        val totals = mapOf(0 to mb(300.0), 1 to mb(120.0), 9 to mb(85.0), 10 to mb(240.0),
            13 to gb(1.1), 14 to gb(1.9), 15 to mb(950.0), 20 to gb(2.4), 21 to gb(3.1), 22 to gb(1.2))
        for ((h, v) in totals) { hourTotals[h] = v; has[h] = true }
        // فترتان لكل ساعة، كلتاهما تبدأن داخل الساعة، ومجموعها = إجمالي الساعة بالضبط
        val buckets = ArrayList<UsageHistory.BucketRec>()
        for ((h, v) in totals) {
            val s = dayStart + h * 3600_000L
            buckets.add(UsageHistory.BucketRec(s, s + 35 * 60_000L, (v * 0.55).toLong()))
            buckets.add(UsageHistory.BucketRec(s + 35 * 60_000L, s + 3600_000L, (v * 0.45).toLong()))
        }
        val yt = UsageHistory.AppInfo("YouTube", "com.google.android.youtube", null, 1001)
        val wa = UsageHistory.AppInfo("WhatsApp", "com.whatsapp", null, 1002)
        val tt = UsageHistory.AppInfo("TikTok", "com.zhiliaoapp.musically", null, 1003)
        val gh = UsageHistory.AppInfo("GitHub", "com.github.android", null, 1004)
        fun hoursFor(f: (Int) -> Long): LongArray {
            val a = LongArray(24)
            for (h in totals.keys) a[h] = f(h)
            return a
        }
        // نسب مختلفة من ساعة لساعة عمدًا، عشان المعاينة ما توحيش بتوزيع ثابت مفيش في كود الإنتاج
        val appHours = listOf(
            yt to hoursFor { h -> (hourTotals[h] * (0.30 + 0.05 * (h % 4))).toLong() },
            tt to hoursFor { h -> (hourTotals[h] * (0.12 + 0.04 * (h % 3))).toLong() },
            wa to hoursFor { h -> (hourTotals[h] * (0.08 + 0.03 * (h % 5))).toLong() },
            gh to hoursFor { h -> (hourTotals[h] * (0.04 + 0.01 * (h % 2))).toLong() }
        )
        val lastUsed = mapOf("com.whatsapp" to now - 600_000L, "com.google.android.youtube" to now - 3600_000L)
        return UsageHistory.DayData(dayStart, hourTotals, has, appHours, lastUsed, buckets)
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
            UsageHistory.AppWeekRow(UsageHistory.AppInfo("YouTube", "com.google.android.youtube", null, 1001), gb(9.5), now - 3600_000L),
            UsageHistory.AppWeekRow(UsageHistory.AppInfo("TikTok", "com.zhiliaoapp.musically", null, 1003), gb(6.2), now - 7200_000L),
            UsageHistory.AppWeekRow(UsageHistory.AppInfo("WhatsApp", "com.whatsapp", null, 1002), gb(2.1), now - 600_000L)
        )
        return UsageHistory.WeekData(days.first().dayStart, days, apps)
    }

    private fun renderToPng(activity: MainActivity, file: File) {
        // تنفيذ المهام المؤجلة (زي تمرير فهرس الأيام لليوم المختار) قبل الالتقاط
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        val root: View = activity.findViewById(R.id.drawerLayout)
        // RTL صريح زي ما بيحصل على موبايل عربي (supportsRtl=true في المانيفست)
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        // عرض حقيقي لموبايل 360dp بكثافة xxhdpi؛ الارتفاع ممدود لالتقاط كل المحتوى في المعاينة
        val w = 1080; val h = 4400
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

    @Test
    fun renderUsageDayGta6() {
        showDay("gta6", fixtureDay())
        renderToPng(Robolectric.buildActivity(MainActivity::class.java).create().get().let { showDay("gta6", fixtureDay()) },
            File("/home/sandbox/COLTON/build/uitest/usage-day-gta6.png"))
    }

    @Test
    fun renderUsageDayGta6Expanded() {
        val activity = showDay("gta6", fixtureDay())
        clickArc(activity, 13)
        renderToPng(activity, File("/home/sandbox/COLTON/build/uitest/usage-day-gta6-expanded.png"))
    }

    @Test
    fun renderUsageDayGta6Unavailable() {
        // فترة النظام مش محتفظ بتسجيلها: الفقاعة باهتة والتفاصيل بتقولها صراحة مش صفر
        val activity = showDay("gta6", fixtureDay())
        clickArc(activity, 5)
        renderToPng(activity, File("/home/sandbox/COLTON/build/uitest/usage-day-gta6-unavailable.png"))
    }

    @Test
    fun renderUsageTodayGta6() {
        // يوم النهاردة: الفقاعات بتقف عند الساعة الحالية بس
        val now = System.currentTimeMillis()
        val dayStart = UsageHistory.dayStartOf(now)
        val curHour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val hourTotals = LongArray(24)
        val has = BooleanArray(24)
        fun mb(m: Double) = (m * 1024 * 1024).toLong()
        for (h in 0..curHour step 2) { hourTotals[h] = mb(120.0 + h * 40); has[h] = true }
        val buckets = ArrayList<UsageHistory.BucketRec>()
        for (h in 0..curHour step 2) {
            val st = dayStart + h * 3600_000L
            buckets.add(UsageHistory.BucketRec(st, st + 40 * 60_000L, hourTotals[h]))
        }
        val today = UsageHistory.DayData(dayStart, hourTotals, has, emptyList(), emptyMap(), buckets)
        showDay("gta6", today)
        renderToPng(showDay("gta6", today), File("/home/sandbox/COLTON/build/uitest/usage-today-gta6.png"))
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

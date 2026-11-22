package com.colton.wifimeter

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import com.google.android.material.bottomnavigation.BottomNavigationView
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xxhdpi")
class ShotTest {
    // بيانات ثابتة لأغراض المعاينة البصرية فقط (مش بتتشحن في التطبيق)
    private class Demo : NetStats.Source {
        val first = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -40) }.timeInMillis
        private fun rate(t: Long): Double { val h = Calendar.getInstance().apply { timeInMillis = t }.get(Calendar.HOUR_OF_DAY); return if (h in 1..5) 0.02 else 1.2 + (h % 7) * 0.9 }
        override fun access() = true
        override fun first(now: Long) = first
        override fun span(start: Long, end: Long) = 3_600_000L
        override fun total(start: Long, end: Long): Long {
            var t = maxOf(start, first); var sum = 0.0
            while (t < end) { val nx = minOf(end, (t / 3_600_000L + 1) * 3_600_000L); sum += (nx - t) * rate(t) * 1000.0; t = nx }
            return sum.toLong()
        }
    }
    private fun settle() { ShadowLooper.idleMainLooper(); Thread.sleep(500); ShadowLooper.idleMainLooper() }
    private var synthetic = true
    private fun shot(a: android.app.Activity, name: String) {
        val v = a.window.decorView; v.measure(View.MeasureSpec.makeMeasureSpec(1170, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2532, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, 1170, 2532)
        // الشريط الأحمر يُرسم في مساحة إضافية أسفل المحتوى حتى لا يغطي شريط التنقل
        val extra = if (synthetic) 120 else 0
        val bmp = Bitmap.createBitmap(1170, 2532 + extra, Bitmap.Config.ARGB_8888); v.draw(Canvas(bmp))
        if (synthetic) { val c = Canvas(bmp); c.translate(0f, 2532f); val pa = android.graphics.Paint().apply { color = android.graphics.Color.RED }; c.drawRect(0f, 0f, 1170f, 120f, pa); pa.color = android.graphics.Color.WHITE; pa.textSize = 44f; pa.textAlign = android.graphics.Paint.Align.CENTER; c.drawText("SYNTHETIC TEST DATA - NOT REAL USAGE", 585f, 78f, pa) }
        File("/tmp/shots").mkdirs(); File("/tmp/shots/$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun nav(v: View): BottomNavigationView? { if (v is BottomNavigationView) return v; if (v is android.view.ViewGroup) for (i in 0 until v.childCount) nav(v.getChildAt(i))?.let { return it }; return null }

    private fun open(): MainActivity { val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); settle(); return a }

    @Test fun shots() {
        NetStats.override = Demo(); synthetic = true
        Theme.set(RuntimeEnvironment.getApplication(), "vice")
        val a = open()
        shot(a, "1_home")
        val bn = nav(a.window.decorView)!!
        bn.selectedItemId = 1; settle(); shot(a, "2_usage_month")
        // أسبوع
        bn.selectedItemId = 1
        val today = NetStats.dayStart(System.currentTimeMillis())
        a.openUsageDay(today); settle(); shot(a, "3_day")
        a.push(HourScreen(NetStats.day(a, today, System.currentTimeMillis()), 10)); settle(); shot(a, "4_hour")
        a.pop(); a.push(VerifyScreen()); settle(); shot(a, "4b_readings")
        bn.selectedItemId = 2; settle(); shot(a, "5_speed")
        bn.selectedItemId = 3; settle(); shot(a, "6_settings")
        NetStats.override = null
    }

    @Test fun westShots() {
        NetStats.override = Demo(); synthetic = true
        Theme.set(RuntimeEnvironment.getApplication(), "west")
        val a = open()
        shot(a, "w1_west_home")
        val bn = nav(a.window.decorView)!!
        bn.selectedItemId = 3; settle(); shot(a, "w2_west_settings")
        NetStats.override = null
    }

    @Test fun menuAndIcon() {
        NetStats.override = Demo(); synthetic = true
        Theme.set(RuntimeEnvironment.getApplication(), "sea_light")
        val a = open()
        fun find(v: View, t: String): View? { if (v is android.widget.TextView && v.text.toString() == t) return v; if (v is android.view.ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i), t)?.let { return it }; return null }
        find(a.window.decorView, "\u2630")!!.performClick(); settle(); shot(a, "m_menu_sea_light")
        Theme.set(RuntimeEnvironment.getApplication(), "vice")
        val b = open(); find(b.window.decorView, "\u2630")!!.performClick(); settle(); shot(b, "m_menu_vice")
        val ctx = RuntimeEnvironment.getApplication()
        val d = androidx.core.content.res.ResourcesCompat.getDrawable(ctx.resources, R.mipmap.ic_launcher, null)!!
        val bmp = Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888); val c = Canvas(bmp); c.drawColor(android.graphics.Color.rgb(120, 120, 120))
        d.setBounds(0, 0, 432, 432); d.draw(c)
        File("/tmp/shots/icon.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        NetStats.override = null
    }

    @Test fun themes() {
        NetStats.override = Demo(); synthetic = true
        Theme.all.forEach { t -> Theme.set(RuntimeEnvironment.getApplication(), t.id); val a = open(); shot(a, "theme_${t.id}") }
        NetStats.override = null
    }

    @Test fun weekView() {
        NetStats.override = Demo(); synthetic = true
        Theme.set(RuntimeEnvironment.getApplication(), "sea")
        val a = open(); val bn = nav(a.window.decorView)!!; bn.selectedItemId = 1; settle()
        // زر «الأسبوع»: أول ابن فيه الـ segmented
        fun findText(v: View, t: String): View? { if (v is android.widget.TextView && v.text.toString() == t) return v; if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findText(v.getChildAt(i), t)?.let { return it }; return null }
        findText(a.window.decorView, "الأسبوع")!!.performClick(); settle(); shot(a, "7_week")
        NetStats.override = null
    }

    @Test fun noPermissionAndNoRecords() {
        synthetic = false
        Theme.set(RuntimeEnvironment.getApplication(), "sea")
        NetStats.override = object : NetStats.Source { override fun access() = false; override fun total(s: Long, e: Long): Long? = null; override fun first(n: Long): Long? = null; override fun span(s: Long, e: Long): Long? = null }
        var a = open(); shot(a, "8_no_permission_home")
        val bn = nav(a.window.decorView)!!; bn.selectedItemId = 1; settle(); shot(a, "8b_no_permission_usage")
        NetStats.override = object : NetStats.Source { override fun access() = true; override fun total(s: Long, e: Long): Long? = 0L; override fun first(n: Long): Long? = null; override fun span(s: Long, e: Long): Long? = null }
        a = open(); shot(a, "9_no_records_home")
        val b2 = nav(a.window.decorView)!!; b2.selectedItemId = 1; settle()
        a.openUsageDay(NetStats.dayStart(System.currentTimeMillis())); settle(); shot(a, "9b_no_records_day")
        NetStats.override = null
    }

    @Test fun speedStates() {
        NetStats.override = Demo(); synthetic = true
        Theme.set(RuntimeEnvironment.getApplication(), "vice")
        val a = open(); val bn = nav(a.window.decorView)!!
        var l: SpeedTest.Listener? = null
        var calls = 0; SpeedTest.override = { l = it; calls++; println("GOCALL " + calls) }
        bn.selectedItemId = 2; settle()
        fun findText(v: View, t: String): View? { if (v is android.widget.TextView && v.text.toString().startsWith(t)) return v; if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findText(v.getChildAt(i), t)?.let { return it }; return null }
        findText(a.window.decorView, "ابدأ الاختبار")!!.performClick()
        val d = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()
        if (d != null) d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick()
        settle(); shot(a, "7_speed_idle_or_started")
        l!!.onPing(23); l!!.onDownloadProgress(61.4f); settle(); shot(a, "7a_speed_running_download")
        l!!.onUploadProgress(18.2f); settle(); shot(a, "7b_speed_running_upload")
        l!!.onDone(SpeedTest.Result(23, 74.3f, 19.6f)); settle(); shot(a, "7c_speed_done")
        fun has(t: String) = findText(a.window.decorView, t) != null
        org.junit.Assert.assertTrue("rows show final download", has("74.3 ميغابت/ث"))
        org.junit.Assert.assertTrue("rows show final upload", has("19.6 ميغابت/ث"))
        org.junit.Assert.assertFalse("no stale progress value", has("61.4 ميغابت/ث") || has("18.2 ميغابت/ث"))
        val saved = a.getSharedPreferences("colton", android.content.Context.MODE_PRIVATE).getString("last_speed", "")!!
        org.junit.Assert.assertTrue("saved result matches", saved.contains("74.3") && saved.contains("19.6"))
        org.junit.Assert.assertTrue("last line shows saved", has("آخر اختبار أُجري:") && findText(a.window.decorView, "آخر اختبار أُجري:")!!.let { (it as android.widget.TextView).text.contains("74.3") && it.text.contains("19.6") })
        findText(a.window.decorView, "أعد الاختبار")!!.performClick()
        settle(); org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()?.getButton(android.app.AlertDialog.BUTTON_POSITIVE)?.performClick(); settle()
        l!!.onError("x"); println("AFTERERR " + calls); settle(); println("AFTERSETTLE " + calls); fun btns(v: View, o: MutableList<String>) { if (v is android.widget.Button) o.add(v.text.toString()); if (v is android.view.ViewGroup) for (i in 0 until v.childCount) btns(v.getChildAt(i), o) }; val bl = mutableListOf<String>(); btns(a.window.decorView, bl); println("ERRBTNS " + bl.map { it.map { c -> c.code.toString(16) }.joinToString(" ") }); println("ERRSTATE status=" + (findText(a.window.decorView,"الاختبار فشل") != null) + " done=" + (findText(a.window.decorView,"خلص") != null) + " btn=" + (findText(a.window.decorView,"جرّب") != null) + " running=" + (findText(a.window.decorView,"جاري") != null)); shot(a, "7d_speed_error")
        org.junit.Assert.assertTrue("previous result kept and labeled after error", has("آخر اختبار أُجري:") && (findText(a.window.decorView, "آخر اختبار أُجري:") as android.widget.TextView).text.contains("74.3"))
        org.junit.Assert.assertFalse("no ellipsis left after error", has("…") && findText(a.window.decorView, "…") .let { (it as android.widget.TextView).text.toString() == "…" })
        org.junit.Assert.assertFalse("rows do not present old values as current", has("74.3 ميغابت/ث") || has("19.6 ميغابت/ث"))
        SpeedTest.override = null; NetStats.override = null
    }

    @Test fun calmThemeScreens() {
        NetStats.override = Demo(); synthetic = true
        listOf("ocean_dark", "misty_forest", "sands_dark", "vice_light").forEach { id ->
            Theme.set(RuntimeEnvironment.getApplication(), id); val a = open(); val bn = nav(a.window.decorView)!!
            bn.selectedItemId = 1; settle(); shot(a, "c_${id}_usage")
            bn.selectedItemId = 3; settle(); shot(a, "c_${id}_settings")
        }
        NetStats.override = null
    }

    @Test fun englishUi() {
        NetStats.override = Demo(); synthetic = true
        Theme.set(RuntimeEnvironment.getApplication(), "sea")
        Lang.setEn(RuntimeEnvironment.getApplication(), true)
        val a = open()
        shot(a, "e1_home_en")
        val bn = nav(a.window.decorView)!!
        bn.selectedItemId = 1; settle(); shot(a, "e2_usage_en")
        bn.selectedItemId = 2; settle(); shot(a, "e3_speed_en")
        bn.selectedItemId = 3; settle(); shot(a, "e4_settings_en")
        Lang.setEn(RuntimeEnvironment.getApplication(), false)
        NetStats.override = null
    }

    @Test fun calmUnitTypography() {
        NetStats.override = Demo(); synthetic = true
        Theme.set(RuntimeEnvironment.getApplication(), "sea")
        val a = open()
        shot(a, "u1_home_calm_unit")
        NetStats.override = null
    }

    /** لقطة بلغة نظام عربية فعلية حتى يُظهر Formatter وحدة عربية («جيجابايت») وليست GB. */
    @Test
    @Config(sdk = [33], qualifiers = "ar-w390dp-h844dp-xxhdpi")
    fun arabicLocaleUnit() {
        NetStats.override = Demo(); synthetic = true
        Theme.set(RuntimeEnvironment.getApplication(), "sea")
        val a = open()
        shot(a, "a1_home_ar_locale")
        fun texts(v: View, o: MutableList<String>) { if (v is android.widget.TextView) o.add(v.text.toString()); if (v is android.view.ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i), o) }
        val all = mutableListOf<String>(); texts(a.window.decorView, all)
        org.junit.Assert.assertTrue("Arabic-locale unit visible: $all", all.any { it.contains("بايت") })
        NetStats.override = null
    }
}
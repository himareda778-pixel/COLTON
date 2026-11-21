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
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi")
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
        val bmp = Bitmap.createBitmap(1170, 2532, Bitmap.Config.ARGB_8888); v.draw(Canvas(bmp))
        if (synthetic) { val c = Canvas(bmp); val pa = android.graphics.Paint().apply { color = android.graphics.Color.RED }; c.drawRect(0f, 2400f, 1170f, 2532f, pa); pa.color = android.graphics.Color.WHITE; pa.textSize = 44f; pa.textAlign = android.graphics.Paint.Align.CENTER; c.drawText("SYNTHETIC TEST DATA - NOT REAL USAGE", 585f, 2480f, pa) }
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
}

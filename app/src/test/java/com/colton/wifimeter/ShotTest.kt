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
    private fun shot(a: android.app.Activity, name: String) {
        val v = a.window.decorView; v.measure(View.MeasureSpec.makeMeasureSpec(1170, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2532, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, 1170, 2532)
        val bmp = Bitmap.createBitmap(1170, 2532, Bitmap.Config.ARGB_8888); v.draw(Canvas(bmp))
        File("/tmp/shots").mkdirs(); File("/tmp/shots/$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun nav(v: View): BottomNavigationView? { if (v is BottomNavigationView) return v; if (v is android.view.ViewGroup) for (i in 0 until v.childCount) nav(v.getChildAt(i))?.let { return it }; return null }

    @Test fun shots() {
        NetStats.override = Demo()
        Theme.set(RuntimeEnvironment.getApplication(), "vice")
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); settle()
        shot(a, "1_home")
        val bn = nav(a.window.decorView)!!
        bn.selectedItemId = 1; settle(); shot(a, "2_usage_month")
        val today = NetStats.dayStart(System.currentTimeMillis())
        a.openUsageDay(today); settle(); shot(a, "3_day")
        a.push(HourScreen(NetStats.day(a, today, System.currentTimeMillis()), 10)); settle(); shot(a, "4_hour")
        bn.selectedItemId = 2; settle(); shot(a, "5_speed")
        bn.selectedItemId = 3; settle(); shot(a, "6_settings")
        NetStats.override = null
    }
}

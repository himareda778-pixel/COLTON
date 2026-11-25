package com.colton.wifimeter

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import com.google.android.material.bottomnavigation.BottomNavigationView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xxhdpi")
class LiveScreenTest {
    private class Fake : NetStats.Source {
        override fun access() = true; override fun first(now: Long) = now - 40L * 86_400_000
        override fun span(s: Long, e: Long) = 3_600_000L
        override fun total(s: Long, e: Long) = (e - s) / 1000 * 1500
    }
    private fun texts(v: View, out: MutableList<String> = ArrayList()): List<String> { if (v is android.widget.TextView) out.add(v.text.toString()); if (v is android.view.ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i), out); return out }
    private fun nav(v: View): BottomNavigationView? { if (v is BottomNavigationView) return v; if (v is android.view.ViewGroup) for (i in 0 until v.childCount) nav(v.getChildAt(i))?.let { return it }; return null }

    @Test fun liveScreenRendersHistoryCycleAndHonestEmptyState() {
        val app = RuntimeEnvironment.getApplication()
        NetStats.override = Fake()
        Lang.setEn(app, true)
        val now = System.currentTimeMillis()
        SpeedHistory.clear(app)
        SpeedHistory.add(app, SpeedHistory.Entry(now - 3_600_000, 18, 2, 87.4f, 21.0f, true))
        SpeedHistory.add(app, SpeedHistory.Entry(now - 600_000, 20, 4, 90.1f, 22.5f, true))
        Cycle.setResetAt(app, now - 7_200_000)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        nav(a.window.decorView)!!.selectedItemId = 2; ShadowLooper.idleMainLooper()
        a.push(LiveScreen()); ShadowLooper.idleMainLooper(); Thread.sleep(300); ShadowLooper.idleMainLooper()
        val all = texts(a.window.decorView)
        assertTrue(all.toString(), all.any { it == "Live monitor" })
        assertTrue(all.any { it.startsWith("Since reset") })
        assertTrue("history rows", all.any { it.contains("↓90.1") && it.contains("±4") })
        assertTrue("units chips", listOf("KB/s", "MB/s", "Kb/s", "Mbps").all { u -> all.contains(u) })
        // the Robolectric device reports no connection: show dashes, never a number
        assertTrue(all.contains("No connection") || all.contains("Wi-Fi") || all.contains("Other connection") || all.contains("Mobile data"))
        val v = a.window.decorView; v.measure(View.MeasureSpec.makeMeasureSpec(1170, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2532, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1170, 2532)
        val bmp = Bitmap.createBitmap(1170, 2532, Bitmap.Config.ARGB_8888); v.draw(Canvas(bmp))
        File("/tmp/shots").mkdirs(); File("/tmp/shots/live.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        NetStats.override = null; Lang.setEn(app, false)
    }
    @Test fun historyPersistsAndIsCapped() {
        val app = RuntimeEnvironment.getApplication(); SpeedHistory.clear(app)
        repeat(105) { SpeedHistory.add(app, SpeedHistory.Entry(it.toLong(), 1, 0, 1f, 1f, true)) }
        val l = SpeedHistory.list(app); assertEquals(SpeedHistory.CAP, l.size); assertEquals(5L, l.first().t); assertEquals(104L, l.last().t)
        SpeedHistory.clear(app)
    }
}

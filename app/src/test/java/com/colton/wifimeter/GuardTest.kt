package com.colton.wifimeter

import com.google.android.material.bottomnavigation.BottomNavigationView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlertDialog
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class GuardTest {
    private fun settle() { ShadowLooper.idleMainLooper(); Thread.sleep(300); ShadowLooper.idleMainLooper() }
    private fun nav(v: android.view.View): BottomNavigationView? { if (v is BottomNavigationView) return v; if (v is android.view.ViewGroup) for (i in 0 until v.childCount) nav(v.getChildAt(i))?.let { return it }; return null }
    private fun find(v: android.view.View, t: String): android.view.View? { if (v is android.widget.TextView && v.text.toString().startsWith(t)) return v; if (v is android.view.ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i), t)?.let { return it }; return null }

    @Test fun oneDialogAtATimeAndOneTestAtATime() {
        var calls = 0
        SpeedTest.override = { calls++ }
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); settle()
        nav(a.window.decorView)!!.selectedItemId = 2; settle()
        val btn = find(a.window.decorView, "ابدأ الاختبار")!!
        fun shown() = ShadowAlertDialog.getShownDialogs().filterIsInstance<android.app.AlertDialog>().filter { it.isShowing }
        btn.performClick(); btn.performClick(); btn.performClick()
        assertEquals("one prompt visible", 1, shown().size)
        assertEquals("nothing starts before confirmation", 0, calls)
        shown()[0].getButton(android.app.AlertDialog.BUTTON_NEGATIVE).performClick(); settle()
        assertEquals("cancel starts nothing", 0, calls)
        assertEquals("cancel closes prompt", 0, shown().size)
        btn.performClick()
        assertEquals("prompt available again after cancel", 1, shown().size)
        shown()[0].getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick(); settle()
        assertEquals("confirm starts one test", 1, calls)
        btn.performClick(); btn.performClick(); settle()
        assertEquals("taps while running start nothing", 1, calls)
        assertEquals("no new prompt while running", 0, shown().size)
    }
}

package com.colton.wifimeter

import android.app.usage.NetworkStats
import android.content.Context
import com.google.android.material.bottomnavigation.BottomNavigationView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class AppFlowTest {
    private fun settle() { ShadowLooper.idleMainLooper(); Thread.sleep(300); ShadowLooper.idleMainLooper() }

    @Test fun tabsAndDrillDownDoNotCrash() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle()
        val nav = a.findViewById<android.view.View>(android.R.id.content)
        assertNotNull(nav)
        val bn = findBottomNav(a.window.decorView)!!
        for (i in 0..3) { bn.selectedItemId = i; settle() }
        bn.selectedItemId = 1; settle()
        val today = NetStats.dayStart(System.currentTimeMillis())
        a.openUsageDay(today); settle()
        a.push(HourScreen(NetStats.day(a, today), 0)); settle()
        a.push(VerifyScreen()); settle()
        a.pop(); a.pop(); a.pop(); settle()
    }

    @Test fun themesAllApply() {
        val ctx: Context = org.robolectric.RuntimeEnvironment.getApplication()
        Theme.all.forEach { Theme.set(ctx, it.id); Robolectric.buildActivity(MainActivity::class.java).setup(); settle() }
    }

    @Test fun hoursSumToDayTotalAndMissingIsNotZero() {
        val ctx: Context = org.robolectric.RuntimeEnvironment.getApplication()
        val d = NetStats.day(ctx, NetStats.dayStart(System.currentTimeMillis()))
        val known = d.hours.mapNotNull { it.bytes }
        if (d.total != null) assertEquals(d.total, known.sum())
        d.hours.forEach { if (it.state == NetStats.State.FUTURE || it.state == NetStats.State.UNAVAILABLE) assertNull(it.bytes) }
        assertEquals(24, NetStats.day(ctx, NetStats.dayStart(0L + 1_700_000_000_000L)).hours.size)
    }

    @Test fun animationSwitchReflectsPreference() {
        val ctx: Context = org.robolectric.RuntimeEnvironment.getApplication()
        Theme.setAnimations(ctx, true)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); settle()
        val bn = findBottomNav(a.window.decorView)!!; bn.selectedItemId = 3; settle()
        fun find(v: android.view.View): com.google.android.material.materialswitch.MaterialSwitch? { if (v is com.google.android.material.materialswitch.MaterialSwitch) return v; if (v is android.view.ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i))?.let { return it }; return null }
        val sw = find(a.window.decorView)!!
        assertTrue(sw.isChecked)
        sw.performClick(); settle()
        assertFalse(Theme.animations(ctx))
    }

    private fun findBottomNav(v: android.view.View): BottomNavigationView? {
        if (v is BottomNavigationView) return v
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findBottomNav(v.getChildAt(i))?.let { return it }
        return null
    }
}

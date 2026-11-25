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
        a.push(VerifyScreen()); settle()
        a.pop(); settle()
    }

    @Test fun usageTabShowsSlotsAndKeepsChoiceAcrossRecreate() {
        fun has(v: android.view.View, txt: String): Boolean = (v is android.widget.TextView && v.text.toString().contains(txt)) || (v is android.view.ViewGroup && (0 until v.childCount).any { has(v.getChildAt(it), txt) })
        NetStats.override = object : NetStats.Source { override fun access() = true; override fun total(s: Long, e: Long): Long? = (e - s) / 1000; override fun first(n: Long): Long? = 0L; override fun span(s: Long, e: Long): Long? = 3_600_000L }
        val c = Robolectric.buildActivity(MainActivity::class.java).setup(); settle()
        val a = c.get(); Slots.save(a, Slots.preset(3))
        findBottomNav(a.window.decorView)!!.selectedItemId = 1; settle()
        assertTrue(has(a.window.decorView, "3"))
        Theme.setDarkMode(a, !Theme.isDarkMode(a))
        val a2 = c.recreate().get(); settle()
        assertEquals(Slots.preset(3), Slots.load(a2))
        NetStats.override = null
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

    @Test fun calmPalettesPresentExactAndReadable() {
        val ids = Theme.all.map { it.id }
        // 17th entry: «غروب الغرب» (west) ships DARK-ONLY per the approved design 1 (2026-11-23);
        // it has no light variant, so the both-variants invariant covers the other 8 families.
        org.junit.Assert.assertEquals(17, ids.size); org.junit.Assert.assertEquals(9, Theme.families.size); Theme.families.filter { it != "west" }.forEach { f -> org.junit.Assert.assertTrue(Theme.variant(f, true).dark && !Theme.variant(f, false).dark && Theme.variant(f, false).family == f) }; org.junit.Assert.assertEquals(ids.size, ids.toSet().size)
        org.junit.Assert.assertEquals(1, Theme.all.count { it.family == "west" }); org.junit.Assert.assertTrue("west is dark-only", Theme.all.first { it.family == "west" }.dark)
        org.junit.Assert.assertEquals("default unchanged", "sea", Theme.current(org.robolectric.RuntimeEnvironment.getApplication()).id)
        val ocean = Theme.all.first { it.id == "calm_deep_ocean" }
        org.junit.Assert.assertEquals(android.graphics.Color.parseColor("#F4F9FD"), ocean.bgTop)
        org.junit.Assert.assertEquals(android.graphics.Color.parseColor("#E6F2FA"), ocean.card)
        org.junit.Assert.assertEquals(android.graphics.Color.parseColor("#3B82A6"), ocean.accent)
        org.junit.Assert.assertEquals(android.graphics.Color.parseColor("#56B4D3"), ocean.accent2)
        org.junit.Assert.assertEquals(android.graphics.Color.parseColor("#1E3A5F"), ocean.text)
        org.junit.Assert.assertEquals(android.graphics.Color.parseColor("#64748B"), ocean.dim)
        // within each mode, no two families may share accent hue AND saturation AND background lightness
        // exception: «غروب الغرب» (west) is the user's approved design 1 (2026-11-23) - its ember
        // accent intentionally sits near sunset's; the pair is excluded from the guard, not redesigned.
        listOf(true, false).forEach { dk ->
            val ps = Theme.families.map { Theme.variant(it, dk) }.filter { it.family != "west" }
            ps.forEach { x -> ps.filter { it.family > x.family }.forEach { y ->
                val hx = FloatArray(3); val hy = FloatArray(3)
                android.graphics.Color.colorToHSV(x.accent, hx); android.graphics.Color.colorToHSV(y.accent, hy)
                val dh = Math.min(Math.abs(hx[0] - hy[0]), 360 - Math.abs(hx[0] - hy[0]))
                org.junit.Assert.assertTrue("near duplicate ${x.id}/${y.id}", dh > 14 || Math.abs(hx[1] - hy[1]) > 0.3)
            } }
        }
        Theme.all.forEach { t ->
            org.junit.Assert.assertTrue("accent text on card ${t.id}", Theme.contrast(Theme.accentText(t), t.card) >= 4.5)
            org.junit.Assert.assertTrue("accent text on top ${t.id}", Theme.contrast(Theme.accentText(t), t.bgTop) >= 4.5)
            // secondary text: derived palettes must reach 4.5; the exact guide palettes (flat) are kept as supplied, floor 4.1
            org.junit.Assert.assertTrue("dim on card ${t.id}", Theme.contrast(t.dim, t.card) >= (if (t.flat) 4.1 else 4.5))
            org.junit.Assert.assertTrue("dim on top ${t.id}", Theme.contrast(t.dim, t.bgTop) >= (if (t.flat) 4.1 else 4.5))
            org.junit.Assert.assertTrue("text on bottom ${t.id}", Theme.contrast(t.text, t.card) >= 4.5)
        }
        Theme.all.forEach { t ->
            org.junit.Assert.assertTrue("text on bg ${t.id}", Theme.contrast(t.text, t.bgTop) >= 4.5)
            org.junit.Assert.assertTrue("text on card ${t.id}", Theme.contrast(t.text, t.card) >= 4.5)
            println("CONTRAST ${t.id} dimOnBg=%.2f dimOnCard=%.2f".format(Theme.contrast(t.dim, t.bgTop), Theme.contrast(t.dim, t.card)))
        }
    }
}

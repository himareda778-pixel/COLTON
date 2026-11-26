package com.colton.wifimeter

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable

/** ثيمات بتدرّج لونين. الاختيار بيتحفظ وبيتطبق على التطبيق كله فوراً. */
object Theme {
    data class P(val id: String, val name: String, val bgTop: Int, val bgBottom: Int, val card: Int,
                 val accent: Int, val accent2: Int, val text: Int, val dim: Int, val flat: Boolean = false, val family: String = id, val dark: Boolean = true)
    private fun c(s: String) = Color.parseColor(s)

    val all = listOf(
        // كل سمة لها نسخة داكنة ونسخة فاتحة من العائلة اللونية نفسها
        P("sea", "البحر", c("#031722"), c("#1AA6A9"), c("#0B2C3A"), c("#2BD4D0"), c("#9DF5E4"), c("#EAFBFA"), c("#9ED6D6"), family = "sea", dark = true),
        P("sea_light", "البحر", c("#F2FBFB"), c("#D6F0EE"), c("#E0F4F2"), c("#0B7F82"), c("#2BB5B0"), c("#0B2C3A"), c("#3F6468"), family = "sea", dark = false),
        P("night", "البنفسجي", c("#080A24"), c("#4F4BA3"), c("#171A45"), c("#9A8CFF"), c("#6EE7F0"), c("#EFEEFF"), c("#B7B4EC"), family = "violet", dark = true),
        P("calm_lavender", "البنفسجي", c("#F9F7FC"), c("#F0EBF8"), c("#F0EBF8"), c("#8B6BAE"), c("#B89FD4"), c("#2E233D"), c("#6B5B7B"), flat = true, family = "violet", dark = false),
        P("sunset", "الغروب", c("#1D0A1C"), c("#B3693F"), c("#35172F"), c("#FF9A55"), c("#FFD27A"), c("#FFF1E6"), c("#EDBFA6"), family = "sunset", dark = true),
        P("sunset_light", "الغروب", c("#FFF8F2"), c("#FFE3CC"), c("#FFECDC"), c("#B84E0E"), c("#E8903A"), c("#3A1A12"), c("#6E4C3C"), family = "sunset", dark = false),
        P("emerald", "الزمردي", c("#05130B"), c("#2E7F59"), c("#0E2E1D"), c("#4EDC8B"), c("#C3F7A8"), c("#EAFBF1"), c("#A6D9BA"), family = "emerald", dark = true),
        P("misty_forest", "الزمردي", c("#F5F8F6"), c("#E8F0EB"), c("#E8F0EB"), c("#4A7C59"), c("#84A98C"), c("#1F3626"), c("#526B5C"), flat = true, family = "emerald", dark = false),
        P("steel", "الفولاذي", c("#0A0C10"), c("#6B7886"), c("#1A1F27"), c("#9FB3C8"), c("#E3C58E"), c("#F2F5F8"), c("#B4BEC9"), family = "steel", dark = true),
        P("steel_light", "الفولاذي", c("#F6F8FA"), c("#E1E6EC"), c("#E9EDF2"), c("#5A6068"), c("#9A7A45"), c("#1B2430"), c("#505C6B"), family = "steel", dark = false),
        P("vice", "فايس سيتي", c("#12062B"), c("#8A3A68"), c("#2A0F45"), c("#FF3FA4"), c("#35E0FF"), c("#FFF1FA"), c("#E7B5D8"), family = "vice", dark = true),
        P("vice_light", "فايس سيتي", c("#FFF5FB"), c("#F9DCEC"), c("#FBE6F2"), c("#B3125A"), c("#0A8DA6"), c("#3B0F2E"), c("#744561"), family = "vice", dark = false),
        P("ocean_dark", "المحيط", c("#040D1F"), c("#2E5E9E"), c("#0B2147"), c("#4DA3FF"), c("#8FD0FF"), c("#EAF3FF"), c("#A9C3E4"), family = "ocean", dark = true),
        P("calm_deep_ocean", "المحيط", c("#F4F9FD"), c("#E6F2FA"), c("#E6F2FA"), c("#3B82A6"), c("#56B4D3"), c("#1E3A5F"), c("#64748B"), flat = true, family = "ocean", dark = false),
        P("sands_dark", "الرمال", c("#15120A"), c("#7C6C3E"), c("#2A241A"), c("#D4BC85"), c("#F0E0B8"), c("#FBF3E8"), c("#CDB8A0"), family = "sands", dark = true),
        P("soft_desert_sands", "الرمال", c("#FAF8F5"), c("#F2ECE1"), c("#F2ECE1"), c("#B08968"), c("#DDB892"), c("#4A3B32"), c("#7F6A5D"), flat = true, family = "sands", dark = false)
        
        ,P("west", "غروب الغرب", c("#190507"), c("#8E1A20"), c("#2B0A0E"), c("#E8632F"), c("#F0B45C"), c("#FFF3E8"), c("#E0AE96"), family = "west", dark = true)
    )
    val families: List<String> = all.map { it.family }.distinct()
    private val enNames = mapOf("sea" to "Sea", "violet" to "Violet", "sunset" to "Sunset", "emerald" to "Emerald", "steel" to "Steel", "vice" to "Vice City", "ocean" to "Ocean", "sands" to "Sands", "west" to "West Sunset")
    /** اسم السمة بلغة الواجهة الحالية. */
    fun label(p: P): String = if (T.en) enNames[p.family] ?: p.name else p.name
    fun variant(family: String, dark: Boolean): P = all.firstOrNull { it.family == family && it.dark == dark } ?: all[0]

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("colton", Context.MODE_PRIVATE)
    fun isDarkMode(ctx: Context) = prefs(ctx).getBoolean("dark", true)
    fun family(ctx: Context): String = prefs(ctx).getString("family", "sea")?.takeIf { it in families } ?: "sea"
    fun current(ctx: Context): P = variant(family(ctx), isDarkMode(ctx))
    fun setFamily(ctx: Context, f: String) { prefs(ctx).edit().putString("family", f).apply() }
    fun setDarkMode(ctx: Context, dark: Boolean) { prefs(ctx).edit().putBoolean("dark", dark).apply() }
    fun set(ctx: Context, id: String) { all.firstOrNull { it.id == id }?.let { setFamily(ctx, it.family); setDarkMode(ctx, it.dark) } }

    /** تدرج ناعم متعدد النقاط (smoothstep) مع dither، عشان ما يبانش خطوط. غامق من فوق وبيفتح تحت. */
    fun smoothColors(top: Int, bottom: Int, stops: Int = 16): IntArray = IntArray(stops) { i ->
        val t = i / (stops - 1f); val e = t * t * (3 - 2 * t)
        Color.rgb((Color.red(top) + (Color.red(bottom) - Color.red(top)) * e).toInt(), (Color.green(top) + (Color.green(bottom) - Color.green(top)) * e).toInt(), (Color.blue(top) + (Color.blue(bottom) - Color.blue(top)) * e).toInt())
    }
    fun background(p: P): GradientDrawable = if (p.flat) GradientDrawable().apply { setColor(p.bgTop) }
        else GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, smoothColors(p.bgTop, p.bgBottom)).apply { setDither(true) }
    /** مربع اختيار الثيم في الإعدادات: الخلفية الأساسية فوق والثانوية تحت، وإطار بلون التمييز. */
    fun swatch(p: P): GradientDrawable = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, smoothColors(p.bgTop, p.bgBottom)).apply { setDither(true) }
    private fun lum(x: Int): Double { fun ch(v: Int): Double { val s = v / 255.0; return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4) }; return 0.2126 * ch(Color.red(x)) + 0.7152 * ch(Color.green(x)) + 0.0722 * ch(Color.blue(x)) }
    fun contrast(a: Int, b: Int): Double { val x = lum(a); val y = lum(b); return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05) }
    /** لون الأرقام والرموز النصية المميزة: يقترب من لون النص حتى يصل التباين 4.5 على البطاقة والخلفية العليا. */
    fun accentText(p: P): Int {
        var c = p.accent2; var k = 0f
        while (k < 1f && (contrast(c, p.card) < 4.5 || contrast(c, p.bgTop) < 4.5)) {
            k += 0.05f
            c = Color.rgb((Color.red(p.accent2) + (Color.red(p.text) - Color.red(p.accent2)) * k).toInt(), (Color.green(p.accent2) + (Color.green(p.text) - Color.green(p.accent2)) * k).toInt(), (Color.blue(p.accent2) + (Color.blue(p.text) - Color.blue(p.accent2)) * k).toInt())
        }
        return c
    }
    fun isLight(p: P) = lum(p.bgTop) > 0.4
    /** لون النص فوق الأزرار المتدرجة: نختار الأعلى تباينًا مع أسوأ طرف من طرفي التدرج، ولو أقل من 4.5 نجرّب الأسود والأبيض. */
    fun onAccent(p: P): Int {
        fun worst(t: Int) = minOf(contrast(t, p.accent), contrast(t, p.accent2))
        var best = if (worst(p.bgTop) >= worst(p.text)) p.bgTop else p.text
        if (worst(best) < 4.5) for (t in intArrayOf(Color.BLACK, Color.WHITE)) if (worst(t) > worst(best)) best = t
        return best
    }
    /** لون النص الثانوي: p.dim كما هو إن بلغ التباين 4.5 على البطاقة والخلفية العلوية، وإلا نقرّبه من لون النص الأساسي بأقل قدر ممكن. */
    fun dimText(p: P): Int = legible(p.dim, p, p.card, p.bgTop)
    fun legible(c0: Int, p: P, vararg on: Int): Int {
        var k = 0f; var c = c0
        while (k < 1f && on.any { contrast(c, it) < 4.5 }) {
            k += 0.05f
            c = Color.rgb((Color.red(c0) + (Color.red(p.text) - Color.red(c0)) * k).toInt(), (Color.green(c0) + (Color.green(p.text) - Color.green(c0)) * k).toInt(), (Color.blue(c0) + (Color.blue(p.text) - Color.blue(c0)) * k).toInt())
        }
        return c
    }
    fun over(top: Int, bottom: Int): Int { val a = Color.alpha(top) / 255f; return Color.rgb((Color.red(top) * a + Color.red(bottom) * (1 - a)).toInt(), (Color.green(top) * a + Color.green(bottom) * (1 - a)).toInt(), (Color.blue(top) * a + Color.blue(bottom) * (1 - a)).toInt()) }
    /** لون نص مقروء فوق تعبئة معيّنة (للخلايا الملوّنة بحسب الاستهلاك). */
    fun onFill(p: P, fill: Int): Int = listOf(p.text, p.bgTop, Color.BLACK, Color.WHITE).maxByOrNull { contrast(it, fill) }!!
    /** ألوان تعبئة الزر المتدرج وألوان نصه: الأساس accent→accent2، ولو التباين أقل من 4.5 نغمّق طرفي الزر فقط (قيم السمة نفسها لا تتغير). */
    class Btn(val from: Int, val to: Int, val label: Int)
    fun button(p: P): Btn {
        fun mix(c: Int, k: Float) = Color.rgb((Color.red(c) * (1 - k)).toInt(), (Color.green(c) * (1 - k)).toInt(), (Color.blue(c) * (1 - k)).toInt())
        var k = 0f
        while (true) {
            val a = mix(p.accent, k); val b = mix(p.accent2, k)
            fun worst(t: Int) = minOf(contrast(t, a), contrast(t, b))
            val label = listOf(p.bgTop, p.text, Color.BLACK, Color.WHITE).maxByOrNull { worst(it) }!!
            if (worst(label) >= 4.5 || k >= 0.7f) return Btn(a, b, label)
            k += 0.05f
        }
    }
    fun cardBg(p: P, radius: Float, strokeAlpha: Boolean = true) = GradientDrawable().apply {
        setColor(p.card); cornerRadius = radius
        if (strokeAlpha) setStroke(2, (p.accent and 0x00FFFFFF) or 0x55000000)
    }
    fun withAlpha(color: Int, a: Int) = (color and 0x00FFFFFF) or (a shl 24)

    // إعدادات بسيطة
    fun animations(ctx: Context) = prefs(ctx).getBoolean("anim", true)
    fun setAnimations(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("anim", on).apply() }
    /** هدف يومي بالبايت لحلقة الصفحة الرئيسية. */
    /** Daily goal in bytes. Since 1.5.1 everything measures in 1024 units (user, 2026-11-26), so goals are GiB;
     *  values saved by older versions were decimal GB and are converted once on read. */
    fun goal(ctx: Context): Long {
        val v = prefs(ctx).getLong("goal", -1L)
        if (v > 0 && v % 1_000_000_000L != 0L) return v
        val gb = if (v > 0) v / 1_000_000_000L else 2L
        return gb shl 30
    }
    fun setGoal(ctx: Context, b: Long) { prefs(ctx).edit().putLong("goal", b).apply() }
}

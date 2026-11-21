package com.colton.wifimeter

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable

/** ثيمات بتدرّج لونين. الاختيار بيتحفظ وبيتطبق على التطبيق كله فوراً. */
object Theme {
    data class P(val id: String, val name: String, val bgTop: Int, val bgBottom: Int, val card: Int,
                 val accent: Int, val accent2: Int, val text: Int, val dim: Int, val flat: Boolean = false)
    private fun c(s: String) = Color.parseColor(s)

    val all = listOf(
        // الستة الأصليين: كل واحد من عيلة لون مختلفة، غامق من فوق ويفتح تدريجي لتحت
        P("sea", "بحر", c("#031722"), c("#1AA6A9"), c("#0B2C3A"), c("#2BD4D0"), c("#9DF5E4"), c("#EAFBFA"), c("#9ED6D6")),
        P("night", "ليل", c("#080A24"), c("#6A5CF0"), c("#171A45"), c("#9A8CFF"), c("#6EE7F0"), c("#EFEEFF"), c("#B7B4EC")),
        P("sunset", "غروب", c("#1D0A1C"), c("#F2782E"), c("#35172F"), c("#FF9A55"), c("#FFD27A"), c("#FFF1E6"), c("#EDBFA6")),
        P("emerald", "زمرد", c("#05130B"), c("#35B26B"), c("#0E2E1D"), c("#4EDC8B"), c("#C3F7A8"), c("#EAFBF1"), c("#A6D9BA")),
        P("steel", "فولاذ", c("#0A0C10"), c("#6B7886"), c("#1A1F27"), c("#9FB3C8"), c("#E3C58E"), c("#F2F5F8"), c("#B4BEC9")),
        P("vice", "فايس سيتي", c("#12062B"), c("#C2185B"), c("#2A0F45"), c("#FF3FA4"), c("#35E0FF"), c("#FFF1FA"), c("#E7B5D8")),
        P("calm_deep_ocean", "أعماق المحيط الهادئ", c("#F4F9FD"), c("#E6F2FA"), c("#E6F2FA"), c("#3B82A6"), c("#56B4D3"), c("#1E3A5F"), c("#64748B"), flat = true),
        P("misty_forest", "ضباب الغابة", c("#F5F8F6"), c("#E8F0EB"), c("#E8F0EB"), c("#4A7C59"), c("#84A98C"), c("#1F3626"), c("#526B5C"), flat = true),
        P("obsidian_sky", "سماء الليل الأوبسيديان", c("#12161F"), c("#1B2230"), c("#1B2230"), c("#60A5FA"), c("#7DD3FC"), c("#F1F5F9"), c("#94A3B8"), flat = true),
        P("soft_desert_sands", "رمال الصحراء الناعمة", c("#FAF8F5"), c("#F2ECE1"), c("#F2ECE1"), c("#B08968"), c("#DDB892"), c("#4A3B32"), c("#7F6A5D"), flat = true),
        P("misty_mountains", "ضباب الجبال", c("#F6F8FA"), c("#EBF0F5"), c("#EBF0F5"), c("#5C768D"), c("#8FA8BE"), c("#243442"), c("#607282"), flat = true),
        P("soft_aurora", "الشفق القطبي الهادئ", c("#131822"), c("#1D2432"), c("#1D2432"), c("#4ADE80"), c("#C084FC"), c("#F1F5F9"), c("#94A3B8"), flat = true),
        P("calm_lavender", "حقول اللافندر الناعمة", c("#F9F7FC"), c("#F0EBF8"), c("#F0EBF8"), c("#8B6BAE"), c("#B89FD4"), c("#2E233D"), c("#6B5B7B"), flat = true),
        P("matcha_zen", "الشاي الأخضر الياباني", c("#F7F9F4"), c("#EBF0E4"), c("#EBF0E4"), c("#6B8E55"), c("#A3B899"), c("#283322"), c("#5C6B54"), flat = true),
        P("arctic_glacier", "الأنهار الجليدية", c("#F8FAFC"), c("#EFF6FF"), c("#EFF6FF"), c("#4B9CD3"), c("#7CC6FE"), c("#1E293B"), c("#64748B"), flat = true),
        P("volcanic_ash", "الرماد البركاني", c("#18181B"), c("#27272A"), c("#27272A"), c("#A1A1AA"), c("#D4A373"), c("#F4F4F5"), c("#A1A1AA"), flat = true),
        P("vaporwave_pastel", "غروب الباستيل", c("#191624"), c("#242033"), c("#242033"), c("#E07A9B"), c("#76C7D6"), c("#F3EFFA"), c("#B4A9C9"), flat = true)
    )

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("colton", Context.MODE_PRIVATE)
    fun current(ctx: Context): P = all.firstOrNull { it.id == prefs(ctx).getString("theme", "sea") } ?: all[0]
    fun set(ctx: Context, id: String) { prefs(ctx).edit().putString("theme", id).apply() }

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
    fun isLight(p: P) = lum(p.bgTop) > 0.4
    /** لون النص فوق الأزرار المتدرجة: الأعلى تباينًا مع متوسط لوني الزر بين لون الخلفية ولون النص. */
    fun onAccent(p: P): Int {
        val mid = Color.rgb((Color.red(p.accent) + Color.red(p.accent2)) / 2, (Color.green(p.accent) + Color.green(p.accent2)) / 2, (Color.blue(p.accent) + Color.blue(p.accent2)) / 2)
        return if (contrast(p.bgTop, mid) >= contrast(p.text, mid)) p.bgTop else p.text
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
    fun goal(ctx: Context): Long = prefs(ctx).getLong("goal", 2_000_000_000L)
    fun setGoal(ctx: Context, b: Long) { prefs(ctx).edit().putLong("goal", b).apply() }
}

package com.colton.wifimeter

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable

/** ثيمات بتدرّج لونين. الاختيار بيتحفظ وبيتطبق على التطبيق كله فوراً. */
object Theme {
    data class P(val id: String, val name: String, val bgTop: Int, val bgBottom: Int, val card: Int,
                 val accent: Int, val accent2: Int, val text: Int, val dim: Int)
    private fun c(s: String) = Color.parseColor(s)

    val all = listOf(
        P("sea", "بحر", c("#06202E"), c("#0E5468"), c("#0E3A4E"), c("#29B6D1"), c("#7CF2E3"), c("#EAF6FA"), c("#9CCBDA")),
        P("night", "ليل", c("#0B0D1A"), c("#3A2A6E"), c("#181D38"), c("#8B7CF6"), c("#6EE7F0"), c("#EEEEFC"), c("#A7ABD6")),
        P("sunset", "غروب", c("#211310"), c("#6E3524"), c("#3A221B"), c("#FF8A5C"), c("#FFC46B"), c("#FBEEE6"), c("#D9B4A2")),
        P("emerald", "زمرد", c("#071710"), c("#1E5C46"), c("#113022"), c("#3ECF8E"), c("#9BEFC0"), c("#E9F8F0"), c("#9CD3B8")),
        P("rose", "ورد", c("#1C0E18"), c("#5E2A50"), c("#341A28"), c("#F06EA9"), c("#C9A2FF"), c("#FBEBF3"), c("#D8A6C0")),
        P("vice", "فايس سيتي", c("#12062B"), c("#C2185B"), c("#2A0F45"), c("#FF3FA4"), c("#35E0FF"), c("#FFF1FA"), c("#E7B5D8"))
    )

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("colton", Context.MODE_PRIVATE)
    fun current(ctx: Context): P = all.firstOrNull { it.id == prefs(ctx).getString("theme", "sea") } ?: all[0]
    fun set(ctx: Context, id: String) { prefs(ctx).edit().putString("theme", id).apply() }

    fun background(p: P) = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(p.bgTop, p.bgBottom))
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

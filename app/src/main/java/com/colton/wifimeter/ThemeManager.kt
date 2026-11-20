package com.colton.wifimeter

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView

/**
 * إدارة الثيمات: لوحات ألوان جاهزة بتتطبق على الشاشة كلها بدون إعادة تشغيل.
 * الاختيار متخزن في SharedPreferences وبيفضل محفوظ بين الجلسات.
 */
object ThemeManager {

    data class Palette(
        val id: String,
        val nameRes: Int,
        val deep: Int,
        val dark: Int,
        val card: Int,
        val track: Int,
        val accent: Int,
        val accentDark: Int,
        val text: Int,
        val textDim: Int,
        val tick: Int
    )

    val palettes = listOf(
        Palette("sea", R.string.theme_sea,
            Color.parseColor("#06202E"), Color.parseColor("#0A2E40"),
            Color.parseColor("#0E3A4E"), Color.parseColor("#123E52"),
            Color.parseColor("#29B6D1"), Color.parseColor("#1E88A8"),
            Color.parseColor("#EAF6FA"), Color.parseColor("#9CCBDA"),
            Color.parseColor("#3F7288")),
        Palette("midnight", R.string.theme_midnight,
            Color.parseColor("#0B0D1A"), Color.parseColor("#12162B"),
            Color.parseColor("#181D38"), Color.parseColor("#22284A"),
            Color.parseColor("#8B7CF6"), Color.parseColor("#6B5CD6"),
            Color.parseColor("#EEEEFC"), Color.parseColor("#A7ABD6"),
            Color.parseColor("#3A4170")),
        Palette("sunset", R.string.theme_sunset,
            Color.parseColor("#211310"), Color.parseColor("#2E1A15"),
            Color.parseColor("#3A221B"), Color.parseColor("#4A2C22"),
            Color.parseColor("#FF8A5C"), Color.parseColor("#E06A3D"),
            Color.parseColor("#FBEEE6"), Color.parseColor("#D9B4A2"),
            Color.parseColor("#6B4536")),
        Palette("emerald", R.string.theme_emerald,
            Color.parseColor("#071710"), Color.parseColor("#0C241A"),
            Color.parseColor("#113022"), Color.parseColor("#16402C"),
            Color.parseColor("#3ECF8E"), Color.parseColor("#2AA56D"),
            Color.parseColor("#E9F8F0"), Color.parseColor("#9CD3B8"),
            Color.parseColor("#2F5C44")),
        Palette("rose", R.string.theme_rose,
            Color.parseColor("#1C0E18"), Color.parseColor("#28131F"),
            Color.parseColor("#341A28"), Color.parseColor("#462335"),
            Color.parseColor("#F06EA9"), Color.parseColor("#C94E86"),
            Color.parseColor("#FBEBF3"), Color.parseColor("#D8A6C0"),
            Color.parseColor("#5C3649"))
    )

    private const val PREFS = "colton_prefs"
    private const val KEY_THEME = "theme_id"

    fun current(context: Context): Palette {
        val id = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_THEME, "sea")
        return palettes.firstOrNull { it.id == id } ?: palettes[0]
    }

    fun select(context: Context, palette: Palette) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_THEME, palette.id).apply()
    }

    /** خريطة من قيمة لون لدورها، مبنية من كل اللوحات عشان نعرف نبدّل أي لون قديم. */
    private val roleByColor: Map<Int, String> by lazy {
        val map = HashMap<Int, String>()
        for (p in palettes) {
            map[p.deep] = "deep"; map[p.dark] = "dark"; map[p.card] = "card"
            map[p.track] = "track"; map[p.accent] = "accent"
            map[p.accentDark] = "accentDark"; map[p.text] = "text"
            map[p.textDim] = "textDim"; map[p.tick] = "tick"
        }
        map
    }

    private fun roleColor(p: Palette, role: String): Int = when (role) {
        "deep" -> p.deep; "dark" -> p.dark; "card" -> p.card
        "track" -> p.track; "accent" -> p.accent; "accentDark" -> p.accentDark
        "text" -> p.text; "textDim" -> p.textDim; else -> p.tick
    }

    fun apply(activity: Activity, root: View, gauge: GaugeView, bottomNav: BottomNavigationView) {
        val p = current(activity)
        activity.window.statusBarColor = p.deep
        activity.window.navigationBarColor = p.deep
        root.setBackgroundColor(p.deep)
        recolor(root, p)
        bottomNav.setBackgroundColor(p.dark)
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val colors = intArrayOf(p.accent, p.textDim)
        bottomNav.itemIconTintList = ColorStateList(states, colors)
        bottomNav.itemTextColor = ColorStateList(states, colors)
        gauge.setPaletteColors(p.track, p.accent, p.accentDark, p.text, p.textDim, p.tick)
    }

    private fun recolor(view: View, p: Palette) {
        if (view is TextView) {
            roleByColor[view.textColors?.defaultColor]?.let { view.setTextColor(roleColor(p, it)) }
        }
        if (view is MaterialCardView) {
            view.cardBackgroundColor?.defaultColor?.let { old ->
                roleByColor[old]?.let { view.setCardBackgroundColor(roleColor(p, it)) }
            }
        }
        if (view is MaterialButton) {
            view.backgroundTintList?.defaultColor?.let { old ->
                roleByColor[old]?.let { view.backgroundTintList = ColorStateList.valueOf(roleColor(p, it)) }
            }
            view.strokeColor?.defaultColor?.let { old ->
                roleByColor[old]?.let { view.setStrokeColor(ColorStateList.valueOf(roleColor(p, it))) }
            }
        }
        (view.background as? ColorDrawable)?.color?.let { old ->
            roleByColor[old]?.let { view.setBackgroundColor(roleColor(p, it)) }
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) recolor(view.getChildAt(i), p)
        }
    }

    /**
     * صف اختيار الثيم: دايرة ملونة باسم الثيم تحتها لكل لوحة.
     * onPicked بتتنادى بعد حفظ الاختيار عشان الشاشة تطبق اللوحة الجديدة.
     */
    fun buildChips(
        context: Context,
        container: LinearLayout,
        onPicked: () -> Unit
    ) {
        container.removeAllViews()
        val selected = current(context)
        for (palette in palettes) {
            val chip = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val size = (34 * context.resources.displayMetrics.density).toInt()
            val ring = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(palette.accent)
                if (palette.id == selected.id) {
                    setStroke((3 * context.resources.displayMetrics.density).toInt(), palette.text)
                }
            }
            val dot = View(context).apply {
                background = ring
                layoutParams = LinearLayout.LayoutParams(size, size)
            }
            val label = TextView(context).apply {
                text = context.getString(palette.nameRes)
                textSize = 11f
                setTextColor(if (palette.id == selected.id) selected.text else selected.textDim)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (6 * context.resources.displayMetrics.density).toInt() }
            }
            chip.addView(dot)
            chip.addView(label)
            chip.setOnClickListener {
                select(context, palette)
                onPicked()
            }
            container.addView(chip)
        }
    }
}

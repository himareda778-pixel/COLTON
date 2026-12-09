package com.colton.wifimeter

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import androidx.appcompat.content.res.AppCompatResources
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView

/**
 * إدارة الثيمات: كل ثيم له خلفية متدرجة من لونين (gradA → gradB)
 * وبتتطبق على الشاشة كلها بدون إعادة تشغيل.
 * الاختيار متخزن في SharedPreferences وبيفضل محفوظ بين الجلسات.
 */
object ThemeManager {

    data class Palette(
        val id: String,
        val nameRes: Int,
        val gradA: Int,
        val gradB: Int,
        val gradC: Int,
        val deep: Int,
        val dark: Int,
        val card: Int,
        val track: Int,
        val accent: Int,
        val accentDark: Int,
        val accent2: Int,
        val text: Int,
        val textDim: Int,
        val tick: Int
    )

    val palettes = listOf(
        Palette("sea", R.string.theme_sea,
            Color.parseColor("#06202E"), Color.parseColor("#123E52"), Color.parseColor("#0E5468"),
            Color.parseColor("#06202E"), Color.parseColor("#0A2E40"),
            Color.parseColor("#0E3A4E"), Color.parseColor("#123E52"),
            Color.parseColor("#29B6D1"), Color.parseColor("#1E88A8"), Color.parseColor("#7CF2E3"),
            Color.parseColor("#EAF6FA"), Color.parseColor("#9CCBDA"),
            Color.parseColor("#3F7288")),
        Palette("midnight", R.string.theme_midnight,
            Color.parseColor("#0B0D1A"), Color.parseColor("#22284A"), Color.parseColor("#3A2A6E"),
            Color.parseColor("#0B0D1A"), Color.parseColor("#12162B"),
            Color.parseColor("#181D38"), Color.parseColor("#22284A"),
            Color.parseColor("#8B7CF6"), Color.parseColor("#6B5CD6"), Color.parseColor("#6EE7F0"),
            Color.parseColor("#EEEEFC"), Color.parseColor("#A7ABD6"),
            Color.parseColor("#3A4170")),
        Palette("sunset", R.string.theme_sunset,
            Color.parseColor("#211310"), Color.parseColor("#4A2C22"), Color.parseColor("#6E3524"),
            Color.parseColor("#211310"), Color.parseColor("#2E1A15"),
            Color.parseColor("#3A221B"), Color.parseColor("#4A2C22"),
            Color.parseColor("#FF8A5C"), Color.parseColor("#E06A3D"), Color.parseColor("#FFC46B"),
            Color.parseColor("#FBEEE6"), Color.parseColor("#D9B4A2"),
            Color.parseColor("#6B4536")),
        Palette("emerald", R.string.theme_emerald,
            Color.parseColor("#071710"), Color.parseColor("#16402C"), Color.parseColor("#1E5C46"),
            Color.parseColor("#071710"), Color.parseColor("#0C241A"),
            Color.parseColor("#113022"), Color.parseColor("#16402C"),
            Color.parseColor("#3ECF8E"), Color.parseColor("#2AA56D"), Color.parseColor("#9BEFC0"),
            Color.parseColor("#E9F8F0"), Color.parseColor("#9CD3B8"),
            Color.parseColor("#2F5C44")),
        Palette("rose", R.string.theme_rose,
            Color.parseColor("#1C0E18"), Color.parseColor("#462335"), Color.parseColor("#5E2A50"),
            Color.parseColor("#1C0E18"), Color.parseColor("#28131F"),
            Color.parseColor("#341A28"), Color.parseColor("#462335"),
            Color.parseColor("#F06EA9"), Color.parseColor("#C94E86"), Color.parseColor("#C9A2FF"),
            Color.parseColor("#FBEBF3"), Color.parseColor("#D8A6C0"),
            Color.parseColor("#5C3649")),
        Palette("gta6", R.string.theme_gta6,
            Color.parseColor("#170C36"), Color.parseColor("#571A86"), Color.parseColor("#8A1E9E"),
            Color.parseColor("#170C36"), Color.parseColor("#21104A"),
            Color.parseColor("#2A1557"), Color.parseColor("#3C2070"),
            Color.parseColor("#FF3CAC"), Color.parseColor("#C9188C"), Color.parseColor("#35E0E6"),
            Color.parseColor("#FFF4FB"), Color.parseColor("#C9A9E0"),
            Color.parseColor("#5A3A92")),
        Palette("sky", R.string.theme_sky,
            Color.parseColor("#061626"), Color.parseColor("#0E3350"), Color.parseColor("#14507A"),
            Color.parseColor("#061626"), Color.parseColor("#0A2438"),
            Color.parseColor("#0E2C44"), Color.parseColor("#123C5C"),
            Color.parseColor("#38BDF8"), Color.parseColor("#1D87C4"), Color.parseColor("#A5E8FF"),
            Color.parseColor("#EBF6FD"), Color.parseColor("#9CC6E0"),
            Color.parseColor("#2E5E84")),
        Palette("cocoa", R.string.theme_cocoa,
            Color.parseColor("#1A120C"), Color.parseColor("#3A2718"), Color.parseColor("#57371F"),
            Color.parseColor("#1A120C"), Color.parseColor("#241811"),
            Color.parseColor("#2E1F14"), Color.parseColor("#3D2A1B"),
            Color.parseColor("#E0A458"), Color.parseColor("#B97F3A"), Color.parseColor("#FFD9A0"),
            Color.parseColor("#F9F0E4"), Color.parseColor("#D4B696"),
            Color.parseColor("#6B4E33")),
        Palette("gold", R.string.theme_gold,
            Color.parseColor("#171204"), Color.parseColor("#33270A"), Color.parseColor("#4D3A10"),
            Color.parseColor("#171204"), Color.parseColor("#211A08"),
            Color.parseColor("#2A210B"), Color.parseColor("#3A2E10"),
            Color.parseColor("#F2C14E"), Color.parseColor("#C99A2E"), Color.parseColor("#FFE9A8"),
            Color.parseColor("#FBF5E2"), Color.parseColor("#D9C89A"),
            Color.parseColor("#6B5730"))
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
        // A colour value can serve two roles (gradA == deep in every palette, gradB == track in five), so a plain
        // map let whichever palette came last decide the role. First role wins now, deterministically.
        val map = HashMap<Int, String>()
        fun put(c: Int, role: String) { if (!map.containsKey(c)) map[c] = role }
        for (p in palettes) {
            put(p.gradA, "gradA"); put(p.gradB, "gradB"); put(p.gradC, "gradC")
            put(p.deep, "deep"); put(p.dark, "dark"); put(p.card, "card")
            put(p.track, "track"); put(p.accent, "accent")
            put(p.accentDark, "accentDark"); put(p.accent2, "accent2"); put(p.text, "text")
            put(p.textDim, "textDim"); put(p.tick, "tick")
        }
        map
    }

    private fun roleColor(p: Palette, role: String): Int = when (role) {
        "gradA" -> p.gradA; "gradB" -> p.gradB
        "deep" -> p.deep; "dark" -> p.dark; "card" -> p.card
        "track" -> p.track; "accent" -> p.accent; "accentDark" -> p.accentDark
        "accent2" -> p.accent2; "text" -> p.text; "textDim" -> p.textDim; else -> p.tick
    }

    fun apply(
        activity: Activity,
        root: View,
        gauge: GaugeView,
        bottomNav: BottomNavigationView,
        drawerPanel: View,
        menuButton: ImageButton,
        hourChart: HourChartView?
    ) {
        val p = current(activity)
        activity.window.statusBarColor = p.deep
        activity.window.navigationBarColor = p.deep
        // خلفية الشاشة بتدرج من 3 درجات في كل الثيمات، مش لونين بس
        val gradient = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(p.gradA, p.gradB, p.gradC)
        )
        if (p.id == "gta6") {
            // لمسة جيتا 6: ظلال نخيل خفيفة فوق تدرج الليل النيون (رسم أصلي، مش أصول اللعبة)
            val palms = AppCompatResources.getDrawable(activity, R.drawable.bg_palms)
            root.background = if (palms != null) LayerDrawable(arrayOf(gradient, palms)) else gradient
        } else {
            root.background = gradient
        }
        drawerPanel.setBackgroundColor(p.dark)
        menuButton.setColorFilter(p.accent)
        recolor(root, p)
        recolor(drawerPanel, p)
        bottomNav.setBackgroundColor(p.dark)
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val colors = intArrayOf(p.accent, p.textDim)
        bottomNav.itemIconTintList = ColorStateList(states, colors)
        bottomNav.itemTextColor = ColorStateList(states, colors)
        bottomNav.itemActiveIndicatorColor = ColorStateList.valueOf(p.accentDark)
        gauge.setPaletteColors(p.track, p.accent, p.accentDark, p.text, p.textDim, p.tick)
        hourChart?.setColors(p.track, p.accent, p.textDim, p.accent2)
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
     * قائمة الثيمات في القائمة الجانبية: صف لكل ثيم فيه عينة متدرجة من لونيه
     * بإطار واضح، والثيم المختار بإطار أفتح واسمه بلون النص الكامل.
     */
    fun buildChips(
        context: Context,
        container: LinearLayout,
        onPicked: () -> Unit
    ) {
        container.removeAllViews()
        val selected = current(context)
        val density = context.resources.displayMetrics.density
        for (palette in palettes) {
            val isSel = palette.id == selected.id
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((8 * density).toInt(), (9 * density).toInt(), (8 * density).toInt(), (9 * density).toInt())
            }
            val swatch = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(palette.gradA, palette.gradB)
            ).apply {
                cornerRadius = 10 * density
                setStroke(
                    (if (isSel) 3 else 1) * density.toInt().coerceAtLeast(1),
                    if (isSel) palette.text else palette.accent
                )
            }
            val dot = View(context).apply {
                background = swatch
                layoutParams = LinearLayout.LayoutParams(
                    (46 * density).toInt(), (36 * density).toInt()
                )
            }
            // نقطة بلون الثيم المميز فوق التدرج
            val label = TextView(context).apply {
                text = context.getString(palette.nameRes)
                textSize = 14f
                setTextColor(if (isSel) selected.text else selected.textDim)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = (12 * density).toInt() }
            }
            row.addView(dot)
            row.addView(label)
            row.setOnClickListener {
                select(context, palette)
                onPicked()
            }
            container.addView(row)
        }
    }

    /** تدرج العناوين والعناصر المميزة: من لون الثيم للون الثانوي. */
    fun accentGradient(p: Palette): IntArray = intArrayOf(p.accent, p.accent2)

    /** إطار البطاقات المتدرج: من لون الثيم للون الثانوي. */
    fun cardStrokeGradient(p: Palette): IntArray = intArrayOf(p.accentDark, p.accent2)
}

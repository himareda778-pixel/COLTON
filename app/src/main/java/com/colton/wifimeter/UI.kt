package com.colton.wifimeter

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*

/** الخط الرسمي للتطبيق: IBM Plex Sans Arabic (ترخيص SIL OFL 1.1)، عادي وغامق. */
object Fonts {
    fun regular(c: Context): Typeface = c.resources.getFont(R.font.plex_regular)
    fun bold(c: Context): Typeface = c.resources.getFont(R.font.plex_bold)
    /** خط اسم التطبيق: Quantico Bold (ترخيص SIL OFL 1.1) — اختيار المستخدم ٢٢ نوفمبر. */
    fun wordmark(c: Context): Typeface = c.resources.getFont(R.font.quantico_bold)
}

val mainHandler = Handler(Looper.getMainLooper())
fun bg(work: () -> Unit) { Thread(work).start() }
fun ui(work: () -> Unit) { mainHandler.post(work) }

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

fun Context.text(s: String, sizeSp: Float, color: Int, bold: Boolean = false, gravity: Int = Gravity.START): TextView = TextView(this).apply {
    text = s; setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp); setTextColor(color)
    typeface = if (bold) Fonts.bold(this@text) else Fonts.regular(this@text); this.gravity = gravity
    layoutDirection = Lang.dir(); textDirection = Lang.textDir()
}

fun Context.column(p: Theme.P, pad: Int = 16, card: Boolean = true): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(pad), dp(pad), dp(pad), dp(pad))
    if (card) background = Theme.cardBg(p, dp(18).toFloat())
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, dp(12)) }
}

fun Context.pill(p: Theme.P, label: String, filled: Boolean = true, onClick: () -> Unit): Button = Button(this).apply {
    text = label; setTextColor(if (filled) Theme.button(p).label else p.text); isAllCaps = false
    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f); typeface = Fonts.bold(this@pill)
    background = (if (filled) GradientDrawable(GradientDrawable.Orientation.RIGHT_LEFT, Theme.button(p).let { intArrayOf(it.from, it.to) }) else GradientDrawable()).apply {
        cornerRadius = dp(24).toFloat()
        if (!filled) { setColor(Theme.withAlpha(p.card, 150)); setStroke(dp(2), Theme.withAlpha(p.text, 150)) }
    }
    minHeight = dp(48); minimumHeight = dp(48)
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, dp(8)) }
    setOnClickListener { onClick() }; pressable()
}

fun Context.row(p: Theme.P, left: String, right: String, onClick: (() -> Unit)? = null): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL; layoutDirection = Lang.dir()
    setPadding(dp(16), dp(16), dp(16), dp(16)); gravity = Gravity.CENTER_VERTICAL
    background = Theme.cardBg(p, dp(18).toFloat())
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, dp(10)) }
    addView(text(left, 16f, p.text).apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) })
    addView(text(right, 16f, Theme.accentText(p), true))
    if (onClick != null) { isClickable = true; isFocusable = true; setOnClickListener { onClick() }; pressable() }
}

fun Context.hourRow(p: Theme.P, left: String, right: String, fraction: Float, onClick: () -> Unit): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL; layoutDirection = Lang.dir()
    setPadding(dp(16), dp(14), dp(16), dp(14))
    background = Theme.cardBg(p, dp(18).toFloat())
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, dp(10)) }
    val top = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = Lang.dir(); gravity = Gravity.CENTER_VERTICAL }
    top.addView(text(left, 16f, p.text).apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) })
    top.addView(text(right, 16f, Theme.accentText(p), true))
    addView(top)
    addView(object : View(context) {
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: android.graphics.Canvas) {
            paint.color = Theme.withAlpha(p.text, 24); c.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), height / 2f, height / 2f, paint)
            if (fraction > 0f) { paint.shader = android.graphics.LinearGradient(width.toFloat(), 0f, 0f, 0f, p.accent, p.accent2, android.graphics.Shader.TileMode.CLAMP)
                c.drawRoundRect(width * (1 - fraction), 0f, width.toFloat(), height.toFloat(), height / 2f, height / 2f, paint); paint.shader = null }
        }
    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(5)).apply { topMargin = dp(8) })
    isClickable = true; isFocusable = true; setOnClickListener { onClick() }
}

/** حركة ضغط: ينكمش العنصر قليلًا عند اللمس ويعود عند الرفع. لا تمنع النقر. */
@android.annotation.SuppressLint("ClickableViewAccessibility")
fun View.pressable() {
    setOnTouchListener { v, e ->
        if (Theme.animations(v.context)) when (e.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(90).start()
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
        }
        false
    }
}

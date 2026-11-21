package com.colton.wifimeter

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.View

/** Visual length encodes bytes, never elapsed time. */
class AmountBar(context: Context) : View(context) {
    private var value = 0L
    private var max = 1L
    private var track = 0
    private var a = 0
    private var b = 0
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    fun set(bytes: Long, maximum: Long, trackColor: Int, accent: Int, accent2: Int) {
        value = bytes; max = maximum.coerceAtLeast(1); track = trackColor; a = accent; b = accent2
        contentDescription = "${String.format(java.util.Locale.US, "%.1f", value / 1048576.0)} ميجا"
        invalidate()
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val top = height * .3f
        val bottom = height * .7f
        rect.set(0f, top, width.toFloat(), bottom)
        paint.color = track; paint.shader = null
        canvas.drawRoundRect(rect, height / 4f, height / 4f, paint)
        if (value <= 0L) return
        val barWidth = (value.toDouble() / max * width).toFloat().coerceAtLeast(2f)
        rect.set(width - barWidth, top, width.toFloat(), bottom)
        paint.shader = LinearGradient(rect.left, 0f, rect.right, 0f, a, b, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(rect, height / 4f, height / 4f, paint)
        paint.shader = null
    }
}

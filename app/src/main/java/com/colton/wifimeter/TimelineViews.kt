package com.colton.wifimeter

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.View

/**
 * شريط الخط الزمني جنب كل فترة: خط رأسي متدرج اللون ونقطة في النص.
 * بيرسم من أقصى أعلى لأقصى أسفل الصف، فالخط بيبقى متصل بين الأسطر مهما كان ارتفاعها.
 */
class TimelineStripView(context: Context) : View(context) {

    var connectTop = true
    var connectBottom = true
    var dotColor = 0xFFFF3CAC.toInt()
    var lineColorA = 0xFF35E0E6.toInt()
    var lineColorB = 0xFFFF3CAC.toInt()

    private val density = resources.displayMetrics.density
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val lineW = 2.5f * density
        linePaint.shader = LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            lineColorA, lineColorB, Shader.TileMode.CLAMP
        )
        val top = if (connectTop) 0f else cy
        val bottom = if (connectBottom) height.toFloat() else cy
        canvas.drawRect(cx - lineW / 2, top, cx + lineW / 2, bottom, linePaint)
        ringPaint.color = dotColor
        ringPaint.alpha = 90
        ringPaint.strokeWidth = 2f * density
        canvas.drawCircle(cx, cy, 6.5f * density, ringPaint)
        dotPaint.color = dotColor
        canvas.drawCircle(cx, cy, 3.5f * density, dotPaint)
    }
}

/** عمود مصغر لاستهلاك تطبيق داخل الفترة المفتوحة: مسار خافت وتعبئة ملونة بنسبة حقيقية. */
class MiniBarView(context: Context) : View(context) {

    var ratio = 0f
    var fillColor = 0xFFFF3CAC.toInt()
    var trackColor = 0x335A3A92

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val r = height / 2f
        trackPaint.color = trackColor
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(rect, r, r, trackPaint)
        val w = width * ratio.coerceIn(0f, 1f)
        if (w > 0f) {
            fillPaint.color = fillColor
            rect.set(0f, 0f, maxOf(w, height.toFloat()), height.toFloat())
            canvas.drawRoundRect(rect, r, r, fillPaint)
        }
    }
}

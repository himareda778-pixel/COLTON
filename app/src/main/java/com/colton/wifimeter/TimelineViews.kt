package com.colton.wifimeter

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.View

/** عمود مصغر لاستهلاك تطبيق داخل الفترة المفتوحة: مسار خافت وتعبئة ملونة بنسبة حقيقية. */
class MiniBarView(context: Context) : View(context) {

    var ratio = 0f
    var fillColor = 0xFFFF3CAC.toInt()
    var gradientToColor: Int? = null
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
            val fw = maxOf(w, height.toFloat())
            // عمود متدرج من لون التطبيق للون الثيم الثانوي (تدرجات في كل الثيمات)
            val to = gradientToColor
            if (to != null) {
                fillPaint.shader = LinearGradient(0f, 0f, fw, 0f, fillColor, to, Shader.TileMode.CLAMP)
            } else {
                fillPaint.shader = null
                fillPaint.color = fillColor
            }
            rect.set(0f, 0f, fw, height.toFloat())
            canvas.drawRoundRect(rect, r, r, fillPaint)
        }
    }
}

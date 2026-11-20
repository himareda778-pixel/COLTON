package com.colton.wifimeter

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

/**
 * رسم بياني بسيط لاستهلاك الواي فاي بالساعة: 24 عمود،
 * أعلى ساعة بتتلون باللون الكامل والباقي أفتح درجة.
 */
class HourChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var hours = LongArray(24)
    private var trackColor = Color.parseColor("#123E52")
    private var accentColor = Color.parseColor("#29B6D1")
    private var dimColor = Color.parseColor("#9CCBDA")

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val peakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 9f * resources.displayMetrics.density
    }
    private val rect = RectF()

    fun setHours(data: LongArray) {
        hours = data.copyOf(24)
        invalidate()
    }

    fun setColors(track: Int, accent: Int, dim: Int) {
        trackColor = track
        accentColor = accent
        dimColor = dim
        barPaint.color = withAlpha(accent, 170)
        peakPaint.color = accent
        stubPaint.color = track
        labelPaint.color = dim
        invalidate()
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val n = 24
        val labelSpace = 34f
        val baseline = height - labelSpace
        val usableH = baseline - 12f
        if (usableH <= 0f) return
        val slotW = width.toFloat() / n
        val barW = slotW * 0.52f
        val radius = barW / 3f
        val maxV = hours.maxOrNull() ?: 0L

        for (h in 0 until n) {
            val v = hours[h]
            val cx = h * slotW + slotW / 2f
            if (v <= 0L) {
                // ساعة صفر: خط صغير بس من لون المسار
                rect.set(cx - barW / 2f, baseline - 4f, cx + barW / 2f, baseline)
                canvas.drawRoundRect(rect, radius, radius, stubPaint)
            } else {
                val bh = (v.toFloat() / maxV) * usableH
                rect.set(cx - barW / 2f, baseline - bh, cx + barW / 2f, baseline)
                canvas.drawRoundRect(rect, radius, radius, if (v == maxV) peakPaint else barPaint)
            }
        }

        // علامات ساعات: 12 ص - 6 ص - 12 م - 6 م
        val marks = intArrayOf(0, 6, 12, 18)
        for (m in marks) {
            val cx = m * slotW + slotW / 2f
            canvas.drawText(UsageHistory.hourLabel(m), cx, height - 8f, labelPaint)
        }
    }
}

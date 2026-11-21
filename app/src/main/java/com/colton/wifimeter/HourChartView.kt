package com.colton.wifimeter

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

/**
 * رسم بياني للاستهلاك: أعمدة بعدد الفترات المعروضة
 * (24 ساعة في نمط اليوم، 7 أيام في نمط الأسبوع).
 * أعلى عمود بيتلون باللون الكامل والباقي أفتح درجة.
 */
class HourChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var bars = LongArray(24)
    private var labels: List<String>? = null
    private var trackColor = Color.parseColor("#123E52")
    private var accentColor = Color.parseColor("#29B6D1")
    private var accent2Color = Color.parseColor("#7CF2E3")
    private var dimColor = Color.parseColor("#9CCBDA")

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val peakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 9f * resources.displayMetrics.density
    }
    private val rect = RectF()

    /** نمط اليوم: 24 ساعة بعلامات ثابتة. */
    fun setHours(data: LongArray) {
        bars = data.copyOf(24)
        labels = null
        invalidate()
    }

    /** أي عدد فترات مع علامة تحت كل عمود. */
    fun setBars(values: LongArray, barLabels: List<String>) {
        bars = values.copyOf()
        labels = barLabels
        invalidate()
    }

    fun setColors(track: Int, accent: Int, dim: Int, accent2: Int = accent) {
        trackColor = track
        accentColor = accent
        accent2Color = accent2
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
        val n = bars.size
        if (n == 0) return
        val labelSpace = 34f
        val baseline = height - labelSpace
        val usableH = baseline - 12f
        if (usableH <= 0f) return
        val slotW = width.toFloat() / n
        val barW = slotW * if (n <= 8) 0.46f else 0.52f
        val radius = barW / 3f
        val maxV = bars.maxOrNull() ?: 0L

        for (i in 0 until n) {
            val v = bars[i]
            val cx = i * slotW + slotW / 2f
            if (v <= 0L) {
                rect.set(cx - barW / 2f, baseline - 4f, cx + barW / 2f, baseline)
                canvas.drawRoundRect(rect, radius, radius, stubPaint)
            } else {
                val bh = (v.toFloat() / maxV) * usableH
                rect.set(cx - barW / 2f, baseline - bh, cx + barW / 2f, baseline)
                // عمود متدرج رأسيا من لون الثيم للون الثانوي (تدرجات في كل الثيمات)
                val paint = if (v == maxV) peakPaint else barPaint
                paint.shader = LinearGradient(
                    0f, baseline - bh, 0f, baseline,
                    accent2Color, accentColor, Shader.TileMode.CLAMP
                )
                paint.alpha = if (v == maxV) 255 else 200
                canvas.drawRoundRect(rect, radius, radius, paint)
                paint.shader = null
                paint.alpha = 255
            }
        }

        val custom = labels
        if (custom != null) {
            for (i in custom.indices) {
                val cx = i * slotW + slotW / 2f
                canvas.drawText(custom[i], cx, height - 8f, labelPaint)
            }
        } else {
            // علامات ساعات: 12 ص - 6 ص - 12 م - 6 م
            val marks = intArrayOf(0, 6, 12, 18)
            for (m in marks) {
                if (m >= n) break
                val cx = m * slotW + slotW / 2f
                canvas.drawText(UsageHistory.hourLabel(m), cx, height - 8f, labelPaint)
            }
        }
    }
}

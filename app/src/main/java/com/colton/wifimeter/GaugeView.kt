package com.colton.wifimeter

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * عداد دائري (Gauge) بيرسم سرعة النت بمؤشر متحرك.
 */
class GaugeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var maxSpeed = 100f
    private var targetSpeed = 0f
    private var displaySpeed = 0f
    private var animator: ValueAnimator? = null

    private val startAngle = 135f
    private val sweepAngle = 270f
    private val rect = RectF()

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 26f
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#123E52")
    }

    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 26f
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#29B6D1")
    }

    private val needlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 7f
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#EAF6FA")
    }

    private val hubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E88A8")
    }

    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#3F7288")
        strokeWidth = 4f
        strokeCap = Paint.Cap.ROUND
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#9CCBDA")
        textSize = 24f
        textAlign = Paint.Align.CENTER
    }

    private val speedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 58f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#9CCBDA")
        textSize = 26f
        textAlign = Paint.Align.CENTER
    }


    /** تحديث ألوان العداد لما الثيم يتغير. */
    fun setPaletteColors(track: Int, accent: Int, accentDark: Int, text: Int, textDim: Int, tick: Int) {
        trackPaint.color = track
        progressPaint.color = accent
        hubPaint.color = accentDark
        needlePaint.color = text
        labelPaint.color = textDim
        unitPaint.color = textDim
        tickPaint.color = tick
        invalidate()
    }

    /** مقياس جديد من الأول: العداد كان بيفضل على 1000 ميجا بعد أي اختبار سريع، فالقراءة الصغيرة تبقى شرطة. */
    fun resetScale() {
        maxSpeed = 100f
        animator?.cancel()
        displaySpeed = 0f
        targetSpeed = 0f
        invalidate()
    }

    /** بيحرك المؤشر لسرعة جديدة بالميجابت/ثانية. */
    fun setSpeed(mbps: Float, animate: Boolean = true) {
        if (mbps > maxSpeed) {
            maxSpeed = when {
                mbps <= 100f -> 100f
                mbps <= 250f -> 250f
                mbps <= 500f -> 500f
                else -> 1000f
            }
        }
        targetSpeed = mbps.coerceAtLeast(0f)
        animator?.cancel()
        if (animate) {
            animator = ValueAnimator.ofFloat(displaySpeed, targetSpeed).apply {
                duration = 300
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    displaySpeed = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            displaySpeed = targetSpeed
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h * 0.56f
        val radius = min(w / 2f - 56f, h * 0.52f)
        if (radius <= 0f) return

        rect.set(cx - radius, cy - radius, cx + radius, cy + radius)

        // الخلفية والتقدم
        canvas.drawArc(rect, startAngle, sweepAngle, false, trackPaint)
        val frac = (displaySpeed / maxSpeed).coerceIn(0f, 1f)
        canvas.drawArc(rect, startAngle, sweepAngle * frac, false, progressPaint)

        // العلامات الصغيرة
        val tickCount = 9
        for (i in 0..tickCount) {
            val angle = Math.toRadians((startAngle + sweepAngle * i / tickCount).toDouble())
            val inner = radius - 30f
            val outer = radius - 12f
            canvas.drawLine(
                (cx + inner * cos(angle)).toFloat(),
                (cy + inner * sin(angle)).toFloat(),
                (cx + outer * cos(angle)).toFloat(),
                (cy + outer * sin(angle)).toFloat(),
                tickPaint
            )
        }

        // الأرقام على الأطراف
        val mid = maxSpeed / 2f
        drawLabel(canvas, cx, cy, radius, 0f, "0")
        drawLabel(canvas, cx, cy, radius, 0.5f, mid.toInt().toString())
        drawLabel(canvas, cx, cy, radius, 1f, maxSpeed.toInt().toString())

        // المؤشر
        val needleAngle = Math.toRadians((startAngle + sweepAngle * frac).toDouble())
        val needleLen = radius - 44f
        canvas.drawLine(
            cx, cy,
            (cx + needleLen * cos(needleAngle)).toFloat(),
            (cy + needleLen * sin(needleAngle)).toFloat(),
            needlePaint
        )
        canvas.drawCircle(cx, cy, 14f, hubPaint)

        // القراءة الحالية + الوحدة تحتها
        val valueBaseline = cy + radius * 0.60f
        canvas.drawText(String.format("%.1f", displaySpeed), cx, valueBaseline, speedPaint)
        canvas.drawText("Mbps", cx, valueBaseline + 34f, unitPaint)
    }

    private fun drawLabel(canvas: Canvas, cx: Float, cy: Float, radius: Float, frac: Float, text: String) {
        val angle = Math.toRadians((startAngle + sweepAngle * frac).toDouble())
        val r = radius + 26f
        canvas.drawText(
            text,
            (cx + r * cos(angle)).toFloat(),
            (cy + r * sin(angle)).toFloat() + 4f,
            labelPaint
        )
    }
}

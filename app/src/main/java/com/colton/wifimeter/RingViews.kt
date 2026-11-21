package com.colton.wifimeter

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * حاوية بتلف العناصر في أسطر متتابعة (زي فقاعات الفترات تحت الحلقة)،
 * وبتراعي اتجاه الواجهة: من اليمين للشمال في العربي.
 */
class FlowLayout @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : ViewGroup(context, attrs) {

    var horizontalGap = 0
    var verticalGap = 0

    private val rtl get() = layoutDirection == LAYOUT_DIRECTION_RTL

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val availW = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        var x = 0
        var y = paddingTop
        var rowH = 0
        var maxW = 0
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child.visibility == GONE) continue
            measureChild(child, widthMeasureSpec, heightMeasureSpec)
            val cw = child.measuredWidth
            val ch = child.measuredHeight
            if (x > 0 && x + cw > availW) {
                y += rowH + verticalGap
                x = 0
                rowH = 0
            }
            x += cw + horizontalGap
            rowH = maxOf(rowH, ch)
            maxW = maxOf(maxW, x - horizontalGap)
        }
        val totalH = y + rowH + paddingBottom
        val totalW = maxW + paddingLeft + paddingRight
        setMeasuredDimension(
            resolveSize(totalW, widthMeasureSpec),
            resolveSize(totalH, heightMeasureSpec)
        )
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val availW = r - l - paddingLeft - paddingRight
        var x = 0
        var y = paddingTop
        var rowH = 0
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child.visibility == GONE) continue
            val cw = child.measuredWidth
            val ch = child.measuredHeight
            if (x > 0 && x + cw > availW) {
                y += rowH + verticalGap
                x = 0
                rowH = 0
            }
            val left = if (rtl) r - paddingRight - x - cw else l + paddingLeft + x
            child.layout(left, y, left + cw, y + ch)
            x += cw + horizontalGap
            rowH = maxOf(rowH, ch)
        }
    }
}

/**
 * إطار متدرج اللون حوالين بطاقة: تعبئة بلون البطاقة وحد خارجي بتدرج ألوان الثيم.
 * بيخلي البطاقات الأساسية مميزة في كل الثيمات من غير ما نغير هيكل الشاشة.
 */
class GradientStrokeDrawable(
    private val fillColor: Int,
    private val strokeColors: IntArray,
    private val strokeWidthPx: Float,
    private val cornerPx: Float
) : Drawable() {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillColor }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokeWidthPx
    }
    private val rect = RectF()

    override fun onBoundsChange(bounds: android.graphics.Rect) {
        strokePaint.shader = LinearGradient(
            bounds.left.toFloat(), bounds.top.toFloat(),
            bounds.right.toFloat(), bounds.bottom.toFloat(),
            strokeColors, null, Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        rect.set(bounds)
        canvas.drawRoundRect(rect, cornerPx, cornerPx, fillPaint)
        val inset = strokeWidthPx / 2f
        rect.set(bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset)
        canvas.drawRoundRect(rect, cornerPx, cornerPx, strokePaint)
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        strokePaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * حلقة اليوم: قوس لكل فترة فيها تسجيل، طول القوس = نصيب الفترة من إجمالي استهلاك اليوم
 * (نصيب من البايتات مش من المدة). كل قوس بتدرج لوني بيمتد للون الفترة اللي بعده.
 * اختيار فترة بيخلي قوسها أسمن ويباهت الباقي. الدوس على قوس بيختار فترته.
 */
class DayRingView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    data class Slice(val key: Int, val bytes: Long, val color: Int)

    var slices: List<Slice> = emptyList()
        set(value) {
            field = value
            computeAngles()
            updateFlow()
            invalidate()
        }

    var selectedHour: Int = -1
        set(value) {
            field = value
            invalidate()
        }

    var trackColor: Int = 0x335A3A92
        set(value) {
            field = value
            invalidate()
        }

    var onSliceClick: ((Int) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val baseStroke = 20f * density
    private val selStroke = 30f * density
    private val gapDeg = 3f

    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val oval = RectF()

    /**
     * فقاعات زخرفية بتطلع لفوق في مساحة الحلقة بألوان أقواسها (0..1).
     * مجرد حركة شكلية: مش بتمثل سرعة نت لحظية ولا استهلاك ولا بتغير أي رقم.
     */
    var flowPhase: Float = -1f
        private set
    private var flowActive = false
    private var flowStart = 0L
    private val flowPeriodMs = 5200L

    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** الشاشة نفسها بتوقفه في onPause (النشاط مش قدام المستخدم). */
    var flowEnabled: Boolean = true
        set(value) { field = value; updateFlow() }

    private var windowVisible = true

    /** شغال فعلا؟ (للاختبار والتحقق) */
    val isFlowRunning: Boolean get() = flowActive

    private fun shouldFlow(): Boolean =
        flowEnabled && isAttachedToWindow && windowVisible && isShown &&
            slices.any { it.bytes > 0L } &&
            android.animation.ValueAnimator.areAnimatorsEnabled()

    private fun updateFlow() {
        if (shouldFlow()) {
            if (!flowActive) {
                flowActive = true
                flowStart = android.os.SystemClock.uptimeMillis()
                postInvalidateOnAnimation()
            }
        } else if (flowActive || flowPhase >= 0f) {
            flowActive = false
            flowPhase = -1f
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateFlow()
    }

    override fun onDetachedFromWindow() {
        flowActive = false
        flowPhase = -1f
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        windowVisible = visibility == VISIBLE
        updateFlow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updateFlow()
    }

    private fun lighten(c: Int, t: Float): Int {
        val r = (android.graphics.Color.red(c) + (255 - android.graphics.Color.red(c)) * t).toInt()
        val g = (android.graphics.Color.green(c) + (255 - android.graphics.Color.green(c)) * t).toInt()
        val b = (android.graphics.Color.blue(c) + (255 - android.graphics.Color.blue(c)) * t).toInt()
        return android.graphics.Color.rgb(r, g, b)
    }

    /**
     * فقاعات صاعدة في كامل مربع العرض (مش محبوسة جوه إطار الحلقة): كل فقاعة ليها موضع وسرعة
     * وحجم ثابتين مشتقين من رقمها، فالإطار الواحد حتمي والحركة متواصلة مع الوقت.
     * ألوانها من أقواس الفترات المسجلة مفتوحة، وشفافيتها بتدخل وتخرج بنعومة.
     */
    private fun drawBubbles(canvas: Canvas) {
        if (flowPhase < 0f) return
        val w = width.toFloat()
        val hgt = height.toFloat()
        if (w <= 0f || hgt <= 0f) return
        val colors = slices.filter { it.bytes > 0L }.map { it.color }
        val elapsed = android.os.SystemClock.uptimeMillis() - flowStart
        val travel = hgt + 24f * density
        val n = 12
        for (i in 0 until n) {
            val seed = (i * 2654435761L) and 0xFFFFFFFFL
            val x0 = ((seed % 1000L) / 1000f) * w
            val speed = 0.000045f + (((seed / 1000L) % 100L) / 100f) * 0.000055f
            val off = ((seed / 100000L) % 1000L) / 1000f
            val r = (3f + (((seed / 100000000L) % 100L) / 100f) * 6f) * density
            val p = (elapsed * speed + off) % 1f
            val y = hgt + r - p * travel
            val x = x0 + sin(p * 2 * Math.PI + i).toFloat() * 8f * density
            val alpha = (sin(p * Math.PI) * 130).toInt().coerceIn(0, 150)
            val base = if (colors.isNotEmpty()) colors[i % colors.size] else trackColor
            bubblePaint.color = (lighten(base, 0.35f) and 0x00FFFFFF) or (alpha shl 24)
            canvas.drawCircle(x, y, r, bubblePaint)
            // لمعة صغيرة فوق شمال الفقاعة
            bubblePaint.color = (lighten(base, 0.7f) and 0x00FFFFFF) or ((alpha * 2 / 3) shl 24)
            canvas.drawCircle(x - r * 0.3f, y - r * 0.3f, r * 0.35f, bubblePaint)
        }
    }

    // زاوية البداية والمسح لكل شريحة (من فوق، مع عقارب الساعة)
    private var angles: FloatArray = FloatArray(0)

    private fun computeAngles() {
        val total = slices.sumOf { it.bytes }.coerceAtLeast(1L)
        val list = slices.filter { it.bytes > 0L }
        angles = FloatArray(slices.size * 2)
        if (list.isEmpty()) return
        val gapTotal = if (list.size > 1) gapDeg * list.size else 0f
        val usable = 360f - gapTotal
        var start = -90f
        slices.forEachIndexed { i, s ->
            if (s.bytes <= 0L) {
                angles[i * 2] = start
                angles[i * 2 + 1] = 0f
                return@forEachIndexed
            }
            val sweep = usable * (s.bytes.toFloat() / total.toFloat())
            angles[i * 2] = start
            angles[i * 2 + 1] = sweep
            start += sweep + gapDeg
        }
    }

    private fun pointAt(cx: Float, cy: Float, r: Float, deg: Float): Pair<Float, Float> {
        val rad = Math.toRadians(deg.toDouble())
        return (cx + r * cos(rad).toFloat()) to (cy + r * sin(rad).toFloat())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val maxStroke = selStroke
        val r = min(cx, cy) - maxStroke / 2f - 2f * density
        if (r <= 0f) return
        oval.set(cx - r, cy - r, cx + r, cy + r)

        // مسار خافت للحلقة كلها تحت الأقواس
        trackPaint.color = trackColor
        trackPaint.strokeWidth = baseStroke * 0.55f
        canvas.drawOval(oval, trackPaint)

        // الفقاعات الزخرفية ورا الأقواس عشان الأقواس تفضل واضحة
        if (flowActive) {
            flowPhase = ((android.os.SystemClock.uptimeMillis() - flowStart) % flowPeriodMs).toFloat() / flowPeriodMs
            drawBubbles(canvas)
        }

        val hasSelection = selectedHour >= 0
        slices.forEachIndexed { i, s ->
            val sweep = angles.getOrElse(i * 2 + 1) { 0f }
            if (sweep <= 0f) return@forEachIndexed
            val start = angles[i * 2]
            val isSel = s.key == selectedHour
            val (x1, y1) = pointAt(cx, cy, r, start)
            val (x2, y2) = pointAt(cx, cy, r, start + sweep)
            val nextColor = slices.getOrNull(i + 1)?.color ?: s.color
            arcPaint.shader = LinearGradient(
                x1, y1, x2, y2, s.color, nextColor, Shader.TileMode.CLAMP
            )
            arcPaint.alpha = when {
                !hasSelection -> 255
                isSel -> 255
                else -> 70
            }
            arcPaint.strokeWidth = if (isSel) selStroke else baseStroke
            canvas.drawArc(oval, start, sweep, false, arcPaint)
        }
        arcPaint.shader = null
        arcPaint.alpha = 255
        if (flowActive) postInvalidateOnAnimation()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) return true
        if (event.action != MotionEvent.ACTION_UP) return super.onTouchEvent(event)
        val cx = width / 2f
        val cy = height / 2f
        val dx = event.x - cx
        val dy = event.y - cy
        val dist = sqrt(dx * dx + dy * dy)
        val r = min(cx, cy) - selStroke / 2f - 2f * density
        // اللمس لازم يقع في نطاق الحلقة نفسها
        if (dist < r - selStroke || dist > r + selStroke) return false
        var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
        // تحويل لنظام الحلقة: -90 فوق، مع عقارب الساعة، من 0 لـ 360
        deg = (deg + 90f + 360f) % 360f
        slices.forEachIndexed { i, s ->
            val sweep = angles.getOrElse(i * 2 + 1) { 0f }
            if (sweep <= 0f) return@forEachIndexed
            val start = (angles[i * 2] + 90f + 360f) % 360f
            val end = start + sweep
            val hit = if (end <= 360f) deg in start..end else deg >= start || deg <= end - 360f
            if (hit) {
                onSliceClick?.invoke(s.key)
                return true
            }
        }
        return false
    }
}

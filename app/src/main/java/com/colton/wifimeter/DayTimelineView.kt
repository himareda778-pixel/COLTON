package com.colton.wifimeter

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/**
 * الرسم الزمني لليوم: محور ٢٤ ساعة رأسي، وكل فترة تسجيل فعلية بلوك في مكانها الزمني الحقيقي
 * (بدايتها ونهايتها زي ما النظام سجلها بالظبط - مفيش توزيع ولا تقسيم).
 * - الفترة الجارية: مخططة وبإطار مميز، ومداها الكامل زي ما النظام سجله.
 * - الفترة العابرة لحد اليوم: إطار متقطع، بتتقص عند حد اليوم في الرسم بس، وأرقامها كاملة في قائمة الفترات.
 * - الفراغ = النظام مش محتفظ بتسجيل، مش صفر مؤكد.
 * بيانات عرض فقط - التفاصيل الرقمية في تبويب «الفترات».
 */
class DayTimelineView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    enum class Status { COMPLETE, ONGOING, CROSSING }

    /** مدى بالدقائق من بداية اليوم (متقص 0..1440 للرسم فقط) + حالته + إجمالي الفترة الحقيقي للعرض. */
    data class Block(val startMin: Int, val endMin: Int, val status: Status, val label: String? = null)

    var blocks: List<Block> = emptyList()
        set(value) { field = value; invalidate() }

    private val density = resources.displayMetrics.density

    private var gridColor = 0x33FFFFFF
    private var blockA = 0xFF29B6D1.toInt()
    private var blockB = 0xFF7CF2E3.toInt()
    private var frameColor = 0xFF9CCBDA.toInt()
    private var labelColor = 0xFF9CCBDA.toInt()

    /** ألوان الثيم: track للشبكة، accent/accent2 للبلوكات، textDim للعلامات. */
    fun setColors(track: Int, accent: Int, accent2: Int, textDim: Int) {
        gridColor = (track and 0x00FFFFFF) or 0x66000000
        blockA = accent
        blockB = accent2
        frameColor = accent2
        labelColor = textDim
        invalidate()
    }

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }
    private val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        pathEffect = DashPathEffect(floatArrayOf(8f, 7f), 0f)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val rect = RectF()
    private val clipPath = Path()

    private fun yFor(minute: Int, top: Float, usableH: Float): Float =
        top + usableH * (minute.coerceIn(0, 1440) / 1440f)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val labelW = 34f * density
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val areaL = if (rtl) paddingLeft.toFloat() else paddingLeft + labelW
        val areaR = if (rtl) width - paddingRight - labelW else width - paddingRight.toFloat()
        if (areaR - areaL < 10f) return
        val top = paddingTop + 4f * density
        val bottom = height - paddingBottom - 4f * density
        val usableH = bottom - top
        if (usableH <= 0f) return

        labelPaint.textSize = 10f * density
        labelPaint.color = labelColor
        gridPaint.color = gridColor

        // خط وعلامة كل ٣ ساعات: 12ص 3ص 6ص 9ص 12م 3م 6م 9م
        for (h in 0..24 step 3) {
            val y = yFor(h * 60, top, usableH)
            canvas.drawLine(areaL, y, areaR, y, gridPaint)
            if (h < 24) {
                val lx = if (rtl) width - paddingRight - labelW / 2f else paddingLeft + labelW / 2f
                canvas.drawText(UsageHistory.hourLabel(h), lx, y + labelPaint.textSize * 0.9f, labelPaint)
            }
        }

        val corner = 5f * density
        for (b in blocks) {
            if (b.endMin - b.startMin < 1) continue
            val y1 = yFor(b.startMin, top, usableH)
            val y2 = yFor(b.endMin, top, usableH)
            if (y2 - y1 < 3f * density) {
                // فترة قصيرة جدا: شريط رفيع ظاهر بدل ما يختفي
                rect.set(areaL, y1, areaR, y1 + 3f * density)
            } else {
                rect.set(areaL, y1, areaR, y2)
            }
            when (b.status) {
                Status.COMPLETE -> {
                    fillPaint.shader = LinearGradient(
                        0f, rect.top, 0f, rect.bottom, blockA, blockB, Shader.TileMode.CLAMP
                    )
                    canvas.drawRoundRect(rect, corner, corner, fillPaint)
                    fillPaint.shader = null
                }
                Status.ONGOING -> {
                    // تخطيط مائل: الفترة جارية وأرقامها لحد آخر تحديث
                    fillPaint.color = (blockA and 0x00FFFFFF) or 0x33000000
                    canvas.drawRoundRect(rect, corner, corner, fillPaint)
                    clipPath.reset()
                    clipPath.addRoundRect(rect, corner, corner, Path.Direction.CW)
                    canvas.save()
                    canvas.clipPath(clipPath)
                    stripePaint.color = (blockB and 0x00FFFFFF) or 0xAA000000.toInt()
                    val step = 9f * density
                    var x = rect.left - rect.height()
                    while (x < rect.right) {
                        canvas.drawLine(x, rect.bottom, x + rect.height(), rect.top, stripePaint)
                        x += step
                    }
                    canvas.restore()
                    stripePaint.color = frameColor
                    canvas.drawRoundRect(rect, corner, corner, stripePaint)
                }
                Status.CROSSING -> {
                    fillPaint.color = (blockA and 0x00FFFFFF) or 0x14000000
                    canvas.drawRoundRect(rect, corner, corner, fillPaint)
                    dashPaint.color = frameColor
                    canvas.drawRoundRect(rect, corner, corner, dashPaint)
                }
            }
            // إجمالي الفترة الحقيقي جوه البلوك لما يكون في مكان كافي: الرسم بقى بيعرض الاستهلاك مش المدة بس.
            // (العابرة لحد اليوم: القيمة كاملة زي قائمة الفترات حتى لو الرسم متقص عند الحد.)
            val lbl = b.label
            if (lbl != null && rect.height() >= 15f * density) {
                valuePaint.textSize = 10f * density
                valuePaint.color = 0xFFFFFFFF.toInt()
                valuePaint.setShadowLayer(2f * density, 0f, 1f * density, 0x99000000.toInt())
                canvas.drawText(lbl, rect.centerX(), rect.centerY() + valuePaint.textSize * 0.35f, valuePaint)
                valuePaint.clearShadowLayer()
            }
        }
    }
}

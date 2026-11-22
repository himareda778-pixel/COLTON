package com.colton.wifimeter

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.min
import kotlin.random.Random

/** حلقة التقدّم: تدرّج لونين بيتدفق حوالين الحلقة باستمرار (لو الحركة مفعّلة). */
class RingView(ctx: Context, private val p: Theme.P, private val animate: Boolean) : View(ctx) {
    var fraction = 0f; set(v) { field = v.coerceIn(0f, 1f); invalidate() }
    var big = ""; set(v) { field = v; invalidate() }
    var small = ""; set(v) { field = v; invalidate() }
    private var phase = 0f
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; color = Theme.withAlpha(p.text, 30) }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val tBig = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.text; textAlign = Paint.Align.CENTER; typeface = Fonts.bold(ctx) }
    private val tSmall = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Theme.dimText(p); textAlign = Paint.Align.CENTER; typeface = Fonts.regular(ctx) }
    private var anim: ValueAnimator? = null
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (animate) anim = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 6000; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
            addUpdateListener { phase = it.animatedValue as Float; invalidate() }; start()
        }
    }
    override fun onDetachedFromWindow() { anim?.cancel(); super.onDetachedFromWindow() }
    override fun onMeasure(w: Int, h: Int) { val s = MeasureSpec.getSize(w); setMeasuredDimension(s, s) }
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val sw = w * 0.085f
        track.strokeWidth = sw; arc.strokeWidth = sw
        val r = RectF(sw, sw, w - sw, w - sw)
        c.drawArc(r, 0f, 360f, false, track)
        val sweep = 360f * fraction
        if (sweep > 0.5f) {
            arc.shader = SweepGradient(w / 2, w / 2, intArrayOf(p.accent, p.accent2, p.accent), floatArrayOf(0f, 0.5f, 1f))
            c.save(); c.rotate(-90f + phase, w / 2, w / 2)
            c.drawArc(r, 0f, sweep, false, arc)
            c.restore()
        }
        tBig.textSize = w * 0.16f; tSmall.textSize = w * 0.065f
        c.drawText(big, w / 2, w / 2 + tBig.textSize * 0.2f, tBig)
        c.drawText(small, w / 2, w / 2 + tBig.textSize * 0.2f + tSmall.textSize * 1.6f, tSmall)
    }
}

/** أعمدة: قيمة لكل عمود (null = غير متاح). الضغط على عمود بيرجّع رقمه. */
class BarsView(ctx: Context, private val p: Theme.P) : View(ctx) {
    var values: List<Long?> = emptyList(); set(v) { field = v; invalidate() }
    var labels: List<String> = emptyList(); set(v) { field = v; invalidate() }
    var onPick: ((Int) -> Unit)? = null
    var selected = -1; set(v) { field = v; invalidate() }
    var line = false; set(v) { field = v; invalidate() }
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    private val na = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Theme.withAlpha(p.text, 28) }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Theme.dimText(p); textAlign = Paint.Align.CENTER; typeface = Fonts.regular(ctx) }
    private val rects = ArrayList<RectF>()
    override fun onDraw(c: Canvas) {
        rects.clear()
        val n = values.size; if (n == 0) return
        val gap = width * 0.012f; val bw = (width - gap * (n + 1)) / n
        val labelH = height * 0.16f; val top = height * 0.05f; val ch = height - labelH - top
        val max = (values.filterNotNull().maxOrNull() ?: 0L).coerceAtLeast(1L)
        val shown = labels.filter { it.isNotEmpty() }
        val span = if (shown.isEmpty()) 1f else n.toFloat() / shown.size
        // الملصق لازم يتسع بين الملصقات وكمان عند حافتي الرسم (المركز على بعد gap+bw/2 من الحافة)
        val allowed = minOf((bw + gap) * span - gap, 2 * gap + bw)
        txt.textSize = height * 0.1f
        val widest = shown.maxOfOrNull { txt.measureText(it) } ?: 0f
        if (widest > allowed && widest > 0f) txt.textSize = txt.textSize * allowed / widest
        val rtl = Lang.dir() == View.LAYOUT_DIRECTION_RTL
        fun barX(i: Int) = if (rtl) width - gap - (i + 1) * bw - i * gap else gap + i * bw + i * gap
        if (line) {
            val path = Path(); var started = false; val pts = ArrayList<PointF>()
            for (i in 0 until n) {
                val x = barX(i) + bw / 2
                rects.add(RectF(x - bw / 2 - gap / 2, 0f, x + bw / 2 + gap / 2, height.toFloat()))
                val v = values[i]
                if (v == null) { started = false; if (i < labels.size && labels[i].isNotEmpty()) c.drawText(labels[i], x, height - labelH * 0.25f, txt); continue }
                val y = top + ch - ch * (v.toFloat() / max)
                if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y)
                pts.add(PointF(x, y))
                if (i < labels.size && labels[i].isNotEmpty()) c.drawText(labels[i], x, height - labelH * 0.25f, txt)
            }
            val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = height * 0.02f; color = p.accent2; strokeJoin = Paint.Join.ROUND }
            c.drawPath(path, lp)
            val dp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.accent }
            pts.forEach { c.drawCircle(it.x, it.y, height * 0.022f, dp) }
            return
        }
        for (i in 0 until n) {
            // الاتجاه: العمود الأول على اليمين في العربية وعلى اليسار في الإنجليزية
            val x = barX(i)
            val v = values[i]
            val hh = if (v == null) ch * 0.06f else (ch * (v.toFloat() / max)).coerceAtLeast(ch * 0.03f)
            val r = RectF(x, top + ch - hh, x + bw, top + ch)
            rects.add(RectF(x - gap / 2, 0f, x + bw + gap / 2, height.toFloat()))
            if (v == null) c.drawRoundRect(r, bw / 3, bw / 3, na) else {
                bar.shader = LinearGradient(0f, r.top, 0f, r.bottom, p.accent2, p.accent, Shader.TileMode.CLAMP)
                bar.alpha = if (selected == -1 || selected == i) 255 else 110
                c.drawRoundRect(r, bw / 3, bw / 3, bar)
            }
            if (i < labels.size && labels[i].isNotEmpty()) c.drawText(labels[i], x + bw / 2, height - labelH * 0.25f, txt)
        }
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_UP) {
            rects.indexOfFirst { e.x >= it.left && e.x <= it.right }.takeIf { it >= 0 }?.let { selected = it; onPick?.invoke(it); performClick() }
        }
        return e.action == MotionEvent.ACTION_DOWN || e.action == MotionEvent.ACTION_UP
    }
    override fun performClick(): Boolean = super.performClick()
}

/** فقاعات هادية بتطلع لفوق في الخلفية. */
class BubblesView(ctx: Context, private val p: Theme.P, private val animate: Boolean) : View(ctx) {
    private class B(var x: Float, var y: Float, val r: Float, val v: Float, val drift: Float)
    private val bubbles = ArrayList<B>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var anim: ValueAnimator? = null
    private var last = 0L
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        bubbles.clear(); val rnd = Random(7)
        repeat(16) { bubbles.add(B(rnd.nextFloat() * w, rnd.nextFloat() * h, w * (0.012f + rnd.nextFloat() * 0.03f), h * (0.02f + rnd.nextFloat() * 0.04f), rnd.nextFloat() * 6.28f)) }
    }
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (animate) { last = System.nanoTime(); anim = ValueAnimator.ofFloat(0f, 1f).apply { duration = 1000; repeatCount = ValueAnimator.INFINITE
            addUpdateListener {
                val now = System.nanoTime(); val dt = (now - last) / 1e9f; last = now
                bubbles.forEach { b -> b.y -= b.v * dt; b.x += Math.sin((b.y / 90f + b.drift).toDouble()).toFloat() * 0.3f; if (b.y + b.r < 0) { b.y = height + b.r } }
                invalidate() }; start() } }
    }
    override fun onDetachedFromWindow() { anim?.cancel(); super.onDetachedFromWindow() }
    override fun onDraw(c: Canvas) {
        bubbles.forEach { b ->
            paint.style = Paint.Style.FILL; paint.color = Theme.withAlpha(p.accent2, 22); c.drawCircle(b.x, b.y, b.r, paint)
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 2f; paint.color = Theme.withAlpha(p.accent2, 70); c.drawCircle(b.x, b.y, b.r, paint)
        }
    }
}

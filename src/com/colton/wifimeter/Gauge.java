package com.colton.wifimeter;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * Speed gauge. The scale is recalculated per reading and only shrinks when the value stays well
 * below it, so a single fast test no longer leaves small readings as a stub (defect 12 in the log).
 */
public class Gauge extends View {
    private static final float START = 150f;
    private static final float SWEEP = 240f;
    private static final double[] PRESETS = {10, 25, 50, 100, 200, 300, 500, 750, 1000, 2000, 5000, 10000};

    private final Paint pTrack = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pValue = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pTick = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pNeedle = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();

    private double value;
    private double shown;
    private double scale = 50;
    private String unit = "Mbps";
    private String phase = "";
    private ValueAnimator animator;

    public Gauge(Context c) {
        super(c);
        pTrack.setStyle(Paint.Style.STROKE);
        pTrack.setStrokeWidth(dp(14));
        pTrack.setStrokeCap(Paint.Cap.ROUND);
        pValue.setStyle(Paint.Style.STROKE);
        pValue.setStrokeWidth(dp(14));
        pValue.setStrokeCap(Paint.Cap.ROUND);
        pTick.setStyle(Paint.Style.STROKE);
        pTick.setStrokeWidth(dp(2));
        pText.setTextAlign(Paint.Align.CENTER);
        pNeedle.setStyle(Paint.Style.STROKE);
        pNeedle.setStrokeWidth(dp(3));
        pNeedle.setStrokeCap(Paint.Cap.ROUND);
        applyTheme();
    }

    private float dp(float v) {
        return Ui.dp(getContext(), v);
    }

    public void applyTheme() {
        pTrack.setColor(Theme.track());
        pValue.setColor(Theme.accent());
        pTick.setColor(Theme.alpha(Theme.textDim(), 0x88));
        pText.setColor(Theme.textDim());
        pNeedle.setColor(Theme.accent2());
        invalidate();
    }

    public void setPhase(String phase) {
        this.phase = phase == null ? "" : phase;
        invalidate();
    }

    public void setUnit(String unit) {
        this.unit = unit;
        invalidate();
    }

    public double scale() { return scale; }

    /** Animated setter for live readings. */
    public void setValue(double v) {
        if (v < 0) v = 0;
        value = v;
        if (v > scale) scale = nextScale(v);
        else if (v < scale * 0.35 && scale > 10) scale = nextScale(v);
        if (animator != null) animator.cancel();
        animator = ValueAnimator.ofFloat((float) shown, (float) v);
        animator.setDuration(600);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                shown = ((Float) a.getAnimatedValue()).doubleValue();
                invalidate();
            }
        });
        animator.start();
    }

    /** Jump with no animation, used when a run starts so the needle begins at zero. */
    public void reset() {
        if (animator != null) animator.cancel();
        value = 0;
        shown = 0;
        scale = 50;
        invalidate();
    }

    private double nextScale(double v) {
        double target = Math.max(10, v * 1.15);
        for (double p : PRESETS) if (p >= target) return p;
        return PRESETS[PRESETS.length - 1];
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        float cx = w / 2f;
        float cy = h * 0.62f;
        float r = Math.min(w * 0.42f, h * 0.52f);
        oval.set(cx - r, cy - r, cx + r, cy + r);

        canvas.drawArc(oval, START, SWEEP, false, pTrack);

        float frac = (float) Math.max(0, Math.min(1, shown / scale));
        if (frac > 0.001f) canvas.drawArc(oval, START, SWEEP * frac, false, pValue);

        // ticks with their values
        pText.setTextSize(dp(11));
        pText.setTypeface(Ui.numFace());
        for (int i = 0; i <= 4; i++) {
            double a = Math.toRadians(START + SWEEP * i / 4.0);
            float x1 = cx + (float) Math.cos(a) * (r - dp(11));
            float y1 = cy + (float) Math.sin(a) * (r - dp(11));
            float x2 = cx + (float) Math.cos(a) * (r + dp(11));
            float y2 = cy + (float) Math.sin(a) * (r + dp(11));
            canvas.drawLine(x1, y1, x2, y2, pTick);
            double v = scale * i / 4.0;
            String label = v >= 1000 ? String.format(java.util.Locale.US, "%.1fk", v / 1000.0)
                    : String.format(java.util.Locale.US, "%.0f", v);
            float lx = cx + (float) Math.cos(a) * (r + dp(24));
            float ly = cy + (float) Math.sin(a) * (r + dp(24)) + dp(4);
            canvas.drawText(label, lx, ly, pText);
        }

        // needle
        double ang = Math.toRadians(START + SWEEP * frac);
        float nx = cx + (float) Math.cos(ang) * (r - dp(22));
        float ny = cy + (float) Math.sin(ang) * (r - dp(22));
        canvas.drawLine(cx, cy, nx, ny, pNeedle);
        Paint hub = new Paint(Paint.ANTI_ALIAS_FLAG);
        hub.setColor(Theme.accent2());
        canvas.drawCircle(cx, cy, dp(5), hub);

        // readout
        pText.setColor(Theme.text());
        pText.setTypeface(Ui.numFace());
        pText.setTextSize(dp(40));
        canvas.drawText(Fmt.mbpsText(shown), cx, cy - dp(14), pText);

        pText.setTypeface(android.graphics.Typeface.DEFAULT);
        pText.setTextSize(dp(12));
        pText.setColor(Theme.textDim());
        canvas.drawText(unit, cx, cy + dp(6), pText);
        if (!phase.isEmpty()) canvas.drawText(phase, cx, cy + dp(26), pText);
    }
}

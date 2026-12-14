package com.colton.wifimeter;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.util.List;

/**
 * Draws one row per time slot: label, bar, value. The heaviest slot is marked.
 * Carries the two animations the old build had on this view: bars grow in when the day is
 * drawn, and soft bubbles drift behind them (5.2 s cycle) while the screen is visible.
 */
public class SlotBars extends View {
    private static final long FLOW_PERIOD_MS = 5200L;
    private static final long GROW_MS = 600L;
    private static final int BUBBLES = 14;

    private final Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pBar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pBubble = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final DecelerateInterpolator ease = new DecelerateInterpolator();

    private List<long[]> slots;
    private long[] values = new long[0];
    private int heaviest = -1;
    private long max = 1;

    private long growStart = 0;
    private boolean flowActive;
    private long flowStart;

    public SlotBars(Context c) {
        super(c);
        pBar.setColor(Theme.track());
        pFill.setColor(Theme.accent());
        pBubble.setColor(Theme.accent2());
    }

    private float dp(float v) { return Ui.dp(getContext(), v); }

    public void setData(List<long[]> slots, long[] values, int heaviest) {
        this.slots = slots;
        this.values = values == null ? new long[0] : values;
        this.heaviest = heaviest;
        long m = 1;
        for (long v : this.values) m = Math.max(m, v);
        this.max = m;
        growStart = SystemClock.uptimeMillis();
        updateFlow();
        requestLayout();
        invalidate();
    }

    public void applyTheme() {
        pBar.setColor(Theme.track());
        pFill.setColor(Theme.accent());
        pBubble.setColor(Theme.accent2());
        invalidate();
    }

    private boolean shouldFlow() {
        return isAttachedToWindow() && isShown() && getWindowVisibility() == VISIBLE
                && slots != null && !slots.isEmpty()
                && ValueAnimator.areAnimatorsEnabled();
    }

    private void updateFlow() {
        if (shouldFlow()) {
            if (!flowActive) {
                flowActive = true;
                flowStart = SystemClock.uptimeMillis();
                postInvalidateOnAnimation();
            }
        } else if (flowActive) {
            flowActive = false;
            invalidate();
        }
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); updateFlow(); }

    @Override protected void onDetachedFromWindow() { flowActive = false; super.onDetachedFromWindow(); }

    @Override protected void onWindowVisibilityChanged(int visibility) { super.onWindowVisibilityChanged(visibility); updateFlow(); }

    @Override protected void onVisibilityChanged(View changedView, int visibility) { super.onVisibilityChanged(changedView, visibility); updateFlow(); }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int rows = slots == null ? 0 : slots.size();
        int h = (int) (rows * dp(34) + dp(4));
        int w = MeasureSpec.getSize(widthSpec);
        setMeasuredDimension(w, Math.max(h, (int) dp(10)));
    }

    /** Deterministic pseudo-random per bubble, so the motion is stable across frames. */
    private float rnd(int i, int salt) {
        int h = (i * 374761393 + salt * 668265263) ^ 0x5bf03635;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535f;
    }

    @Override protected void onDraw(Canvas canvas) {
        if (slots == null || slots.isEmpty()) return;

        if (flowActive) {
            float phase = ((SystemClock.uptimeMillis() - flowStart) % FLOW_PERIOD_MS) / (float) FLOW_PERIOD_MS;
            float h = getHeight();
            for (int i = 0; i < BUBBLES; i++) {
                float x = rnd(i, 1) * getWidth();
                float radius = dp(2 + rnd(i, 2) * 5);
                float speed = 0.55f + rnd(i, 3) * 0.9f;
                float p = (phase * speed + rnd(i, 4)) % 1f;
                float y = h - p * (h + dp(30));
                pBubble.setAlpha((int) (0x22 * (1f - Math.abs(p - 0.5f))));
                canvas.drawCircle(x, y, radius, pBubble);
            }
            postInvalidateOnAnimation();
        }

        float grow = 1f;
        if (growStart > 0) {
            long elapsed = SystemClock.uptimeMillis() - growStart;
            grow = elapsed >= GROW_MS ? 1f : ease.getInterpolation(elapsed / (float) GROW_MS);
        }

        float rowH = dp(34);
        float labelW = dp(96);
        float valueW = dp(78);
        float barLeft = labelW;
        float barRight = Math.max(barLeft + dp(30), getWidth() - valueW);

        for (int i = 0; i < slots.size(); i++) {
            long[] s = slots.get(i);
            long v = i < values.length ? values[i] : 0;
            float cy = i * rowH + rowH / 2f;

            pText.setTypeface(Ui.numFace());
            pText.setTextSize(dp(11));
            pText.setTextAlign(Paint.Align.LEFT);
            pText.setColor(Theme.textDim());
            canvas.drawText(UsageModel.slotLabel(s[0], s[1]), 0, cy + dp(4), pText);

            float bh = dp(10);
            rect.set(barLeft, cy - bh / 2f, barRight, cy + bh / 2f);
            pBar.setAlpha(i == heaviest ? 0xCC : 0x88);
            canvas.drawRoundRect(rect, bh / 2f, bh / 2f, pBar);

            float frac = max <= 0 ? 0f : (float) ((double) v / (double) max) * grow;
            if (frac > 0.002f) {
                pFill.setColor(i == heaviest ? Theme.accent2() : Theme.accent());
                rect.set(barLeft, cy - bh / 2f, barLeft + Math.max(bh, (barRight - barLeft) * frac), cy + bh / 2f);
                canvas.drawRoundRect(rect, bh / 2f, bh / 2f, pFill);
            }

            pText.setTypeface(Ui.numFace());
            pText.setTextSize(dp(12));
            pText.setTextAlign(Paint.Align.RIGHT);
            pText.setColor(i == heaviest ? Theme.accent2() : Theme.text());
            canvas.drawText(Fmt.bytes(v), getWidth(), cy + dp(4), pText);
        }

        if (grow < 1f) postInvalidateOnAnimation();
    }
}

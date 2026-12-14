package com.colton.wifimeter;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import java.util.List;

/** Draws one row per time slot: label, bar, value. The heaviest slot is marked. */
public class SlotBars extends View {
    private final Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pBar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private List<long[]> slots;
    private long[] values = new long[0];
    private int heaviest = -1;
    private long max = 1;

    public SlotBars(Context c) {
        super(c);
        pBar.setColor(Theme.track());
        pFill.setColor(Theme.accent());
    }

    private float dp(float v) { return Ui.dp(getContext(), v); }

    public void setData(List<long[]> slots, long[] values, int heaviest) {
        this.slots = slots;
        this.values = values == null ? new long[0] : values;
        this.heaviest = heaviest;
        long m = 1;
        for (long v : this.values) m = Math.max(m, v);
        this.max = m;
        requestLayout();
        invalidate();
    }

    public void applyTheme() {
        pBar.setColor(Theme.track());
        pFill.setColor(Theme.accent());
        invalidate();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int rows = slots == null ? 0 : slots.size();
        int h = (int) (rows * dp(34) + dp(4));
        int w = MeasureSpec.getSize(widthSpec);
        setMeasuredDimension(w, Math.max(h, (int) dp(10)));
    }

    @Override protected void onDraw(Canvas canvas) {
        if (slots == null || slots.isEmpty()) return;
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

            float h = dp(10);
            rect.set(barLeft, cy - h / 2f, barRight, cy + h / 2f);
            pBar.setAlpha(i == heaviest ? 0xCC : 0x88);
            canvas.drawRoundRect(rect, h / 2f, h / 2f, pBar);

            float frac = max <= 0 ? 0f : (float) ((double) v / (double) max);
            if (frac > 0.002f) {
                pFill.setColor(i == heaviest ? Theme.accent2() : Theme.accent());
                rect.set(barLeft, cy - h / 2f, barLeft + Math.max(h, (barRight - barLeft) * frac), cy + h / 2f);
                canvas.drawRoundRect(rect, h / 2f, h / 2f, pFill);
            }

            pText.setTypeface(Ui.numFace());
            pText.setTextSize(dp(12));
            pText.setTextAlign(Paint.Align.RIGHT);
            pText.setColor(i == heaviest ? Theme.accent2() : Theme.text());
            canvas.drawText(Fmt.bytes(v), getWidth(), cy + dp(4), pText);
        }
    }
}

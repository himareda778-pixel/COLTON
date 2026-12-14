package com.colton.wifimeter;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

/** Live-monitor graph: the last N samples of the current rate. */
public class Graph extends View {
    private final Paint pLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pGrid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path fillPath = new Path();
    private float[] data = new float[0];
    private float peak = 1f;

    public Graph(Context c) {
        super(c);
        pLine.setStyle(Paint.Style.STROKE);
        pLine.setStrokeWidth(Ui.dp(c, 2.5f));
        pLine.setStrokeCap(Paint.Cap.ROUND);
        pLine.setStrokeJoin(Paint.Join.ROUND);
        pGrid.setStyle(Paint.Style.STROKE);
        pGrid.setStrokeWidth(Ui.dp(c, 1));
        applyTheme();
    }

    public void applyTheme() {
        pLine.setColor(Theme.accent());
        pGrid.setColor(Theme.alpha(Theme.textDim(), 0x33));
        invalidate();
    }

    public void setData(float[] values) {
        data = values == null ? new float[0] : values;
        float m = 0.001f;
        for (float v : data) m = Math.max(m, v);
        peak = Math.max(m, peak * 0.7f);
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        canvas.drawLine(0, h - 1, w, h - 1, pGrid);
        if (data.length < 2) return;
        float stepX = (float) w / Math.max(1, data.length - 1);
        path.reset();
        fillPath.reset();
        for (int i = 0; i < data.length; i++) {
            float x = i * stepX;
            float y = h - Math.min(h, (data[i] / peak) * (h - Ui.dp(getContext(), 6)));
            if (i == 0) {
                path.moveTo(x, y);
                fillPath.moveTo(x, h);
                fillPath.lineTo(x, y);
            } else {
                path.lineTo(x, y);
                fillPath.lineTo(x, y);
            }
        }
        fillPath.lineTo((data.length - 1) * stepX, h);
        fillPath.close();
        pFill.setShader(new LinearGradient(0, 0, 0, h,
                Theme.alpha(Theme.accent(), 0x66), Theme.alpha(Theme.accent(), 0x00),
                Shader.TileMode.CLAMP));
        canvas.drawPath(fillPath, pFill);
        canvas.drawPath(path, pLine);
    }
}

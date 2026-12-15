package com.colton.wifimeter;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Frosted glass surface: a translucent white gradient, a diagonal sheen tinted by the theme's
 * second accent (so every theme has its own shine), a light top edge and a hairline border.
 * It sits over the animated background, so the translucency reads as glass without any blur cost.
 */
public final class GlassDrawable extends Drawable {
    private final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float radius;
    private final boolean strong;

    public GlassDrawable(float radiusPx, boolean strong) {
        this.radius = radiusPx;
        this.strong = strong;
        base.setDither(true);
        sheen.setDither(true);
        edge.setDither(true);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(Math.max(1f, radiusPx / 20f));
    }

    private int fillTop() {
        if (Theme.isDark()) return Theme.alpha(0xFFFFFFFF, strong ? 0x26 : 0x1C);
        return Theme.alpha(0xFFFFFFFF, strong ? 0xF0 : 0xE2);
    }

    private int fillBottom() {
        if (Theme.isDark()) return Theme.alpha(0xFFFFFFFF, strong ? 0x10 : 0x08);
        return Theme.alpha(0xFFFFFFFF, strong ? 0xD8 : 0xC4);
    }

    @Override protected void onBoundsChange(Rect b) {
        r.set(b.left, b.top, b.right, b.bottom);
        float h = Math.max(1, b.height());
        base.setShader(new LinearGradient(0, b.top, 0, b.bottom, fillTop(), fillBottom(), Shader.TileMode.CLAMP));
        int sheenColor = Theme.alpha(Theme.mix(0xFFFFFFFF, Theme.spec().accent2, 0.45f), Theme.isDark() ? 0x1A : 0x28);
        sheen.setShader(new LinearGradient(b.left, b.top, b.right, b.top + h * 0.75f,
                new int[]{sheenColor, 0x00FFFFFF}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        int edgeColor = Theme.isDark() ? Theme.alpha(0xFFFFFFFF, 0x66) : Theme.alpha(0xFFFFFFFF, 0xCC);
        edge.setShader(new LinearGradient(b.left, 0, b.right, 0,
                new int[]{0x00FFFFFF, edgeColor, 0x00FFFFFF}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        edge.setStrokeWidth(Math.max(1f, radius / 18f));
        border.setColor(Theme.isDark() ? Theme.alpha(0xFFFFFFFF, 0x30) : Theme.alpha(Theme.spec().accent, 0x3A));
        border.setStrokeWidth(Math.max(1f, radius / 20f));
    }

    @Override public void draw(Canvas canvas) {
        if (r.isEmpty()) return;
        canvas.drawRoundRect(r, radius, radius, base);
        canvas.drawRoundRect(r, radius, radius, sheen);
        int save = canvas.save();
        canvas.clipRect(r.left + radius * 0.8f, r.top, r.right - radius * 0.8f, r.top + Math.max(2f, radius / 9f));
        canvas.drawLine(r.left, r.top + Math.max(1f, radius / 18f), r.right, r.top + Math.max(1f, radius / 18f), edge);
        canvas.restoreToCount(save);
        canvas.drawRoundRect(r, radius, radius, border);
    }

    @Override public void setAlpha(int alpha) { }
    @Override public void setColorFilter(ColorFilter cf) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}

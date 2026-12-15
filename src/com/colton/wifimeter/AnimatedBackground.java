package com.colton.wifimeter;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;

/**
 * The living background: a multi-step gradient from a dark top to a lighter bottom, three soft
 * light blooms that drift on slow paths, and a few rising particles. Everything is drawn into a
 * small buffer (one third of the size) and scaled up, which keeps a full-screen animation cheap.
 * It stops whenever the drawable is not visible, and the activity pauses it when in the background.
 */
public final class AnimatedBackground extends Drawable implements Runnable {
    private static final long FRAME_MS = 33;
    private static final float PERIOD_MS = 18000f;
    private static final int PARTICLES = 12;

    private final Paint blit = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bloom = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);

    private Bitmap buffer;
    private final Rect bounds = new Rect();
    private boolean running;
    private boolean paused;
    private long startMs;

    @Override protected void onBoundsChange(Rect b) {
        bounds.set(b);
        int w = Math.max(1, b.width() / 3);
        int h = Math.max(1, b.height() / 3);
        if (buffer != null) buffer.recycle();
        buffer = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        fill.setDither(true);
        bloom.setDither(true);
        dot.setDither(true);
    }

    @Override public void draw(Canvas canvas) {
        if (bounds.isEmpty() || buffer == null) return;
        if (startMs == 0) startMs = SystemClock.uptimeMillis();
        render(SystemClock.uptimeMillis());
        blit.setFilterBitmap(true);
        canvas.drawBitmap(buffer, null, bounds, blit);
        if (running && !paused) scheduleSelf(this, SystemClock.uptimeMillis() + FRAME_MS);
    }

    private void render(long now) {
        Canvas c = new Canvas(buffer);
        float w = buffer.getWidth();
        float h = buffer.getHeight();

        int top = Theme.top(), mid = Theme.mid(), bottom = Theme.bottom();
        int[] colors = new int[9];
        float[] pos = new float[9];
        for (int i = 0; i < 9; i++) {
            float t = i / 8f;
            pos[i] = t;
            colors[i] = t <= 0.55f
                    ? Theme.mix(top, mid, t / 0.55f)
                    : Theme.mix(mid, bottom, (t - 0.55f) / 0.45f);
        }
        fill.setShader(new LinearGradient(0, 0, 0, h, colors, pos, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, fill);

        float phase = ((now - startMs) % (long) PERIOD_MS) / PERIOD_MS * (float) (Math.PI * 2);
        int accent = Theme.spec().accent, accent2 = Theme.spec().accent2;
        int a1 = Theme.isDark() ? 0x24 : 0x2A;
        int a2 = Theme.isDark() ? 0x16 : 0x1C;

        drawBloom(c, w, h, phase, 0.24f, 0.16f, 0.62f, 1.0f, 0.0f, accent, a1);
        drawBloom(c, w, h, phase, 0.80f, 0.38f, 0.52f, 1.35f, 2.1f, accent2, a2);
        drawBloom(c, w, h, phase, 0.46f, 0.88f, 0.70f, 0.8f, 4.0f, accent, a2);

        for (int i = 0; i < PARTICLES; i++) {
            float x = rnd(i, 11) * w;
            float speed = 0.35f + rnd(i, 12) * 0.5f;
            float p = (phase / (float) (Math.PI * 2) * speed + rnd(i, 13)) % 1f;
            float y = h - p * (h + h * 0.1f);
            float radius = (1.2f + rnd(i, 14) * 2.6f) * (w / 360f);
            dot.setColor(Theme.alpha(Theme.mix(0xFFFFFFFF, accent2, 0.5f), (int) (0x28 * (1f - Math.abs(p - 0.5f)))));
            c.drawCircle(x, y, radius, dot);
        }
    }

    private void drawBloom(Canvas c, float w, float h, float phase, float baseX, float baseY,
                           float size, float speed, float offset, int color, int alpha) {
        float cx = (baseX + 0.09f * (float) Math.sin(phase * speed + offset)) * w;
        float cy = (baseY + 0.07f * (float) Math.cos(phase * speed * 0.8f + offset)) * h;
        float radius = size * Math.max(w, h) * 0.55f;
        bloom.setShader(new RadialGradient(cx, cy, radius,
                new int[]{Theme.alpha(color, alpha), Theme.alpha(color, alpha / 3), 0x00000000},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, radius, bloom);
    }

    private static float rnd(int i, int salt) {
        int h = (i * 374761393 + salt * 668265263) ^ 0x5bf03635;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535f;
    }

    @Override public boolean setVisible(boolean visible, boolean restart) {
        boolean changed = super.setVisible(visible, restart);
        if (visible) {
            if (!running) {
                running = true;
                if (startMs == 0) startMs = SystemClock.uptimeMillis();
                invalidateSelf();
            }
        } else {
            running = false;
            unscheduleSelf(this);
        }
        return changed;
    }

    /** The activity pauses the animation when it is not in front. */
    public void setPaused(boolean value) {
        paused = value;
        if (paused) {
            unscheduleSelf(this);
        } else if (running) {
            invalidateSelf();
        }
    }

    @Override public void run() { invalidateSelf(); }

    @Override public void setAlpha(int alpha) { }
    @Override public void setColorFilter(ColorFilter cf) { }
    @Override public int getOpacity() { return PixelFormat.OPAQUE; }
}

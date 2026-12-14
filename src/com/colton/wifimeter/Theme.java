package com.colton.wifimeter;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Themes: one entry per theme, each with a dark and a light version of the same colours
 * (the user asked for a single sun/moon switch, not duplicate entries, 2026-11-22).
 * Dark gradients run from a dark top to a lighter bottom.
 */
public final class Theme {
    private Theme() {}

    public static final class Spec {
        public final String id;
        public final String ar;
        public final String en;
        public final int top, mid, bottom, accent, accent2, text, textDim, track;

        Spec(String id, String ar, String en, int top, int mid, int bottom,
             int accent, int accent2, int text, int textDim, int track) {
            this.id = id; this.ar = ar; this.en = en;
            this.top = top; this.mid = mid; this.bottom = bottom;
            this.accent = accent; this.accent2 = accent2;
            this.text = text; this.textDim = textDim; this.track = track;
        }

        public String name() { return S.ar ? ar : en; }
    }

    public static final Spec[] SPECS = {
        new Spec("sea", "بحر", "Sea",
                0xFF06202E, 0xFF123E52, 0xFF0E5468, 0xFF29B6D1, 0xFF7CF2E3, 0xFFEAF6FA, 0xFF9CCBDA, 0xFF123E52),
        new Spec("midnight", "ليل", "Night",
                0xFF0B0D1A, 0xFF22284A, 0xFF3A2A6E, 0xFF8B7CF6, 0xFF6EE7F0, 0xFFEEEEFC, 0xFFA7ABD6, 0xFF22284A),
        new Spec("sunset", "غروب", "Sunset",
                0xFF211310, 0xFF4A2C22, 0xFF6E3524, 0xFFFF8A5C, 0xFFFFC46B, 0xFFFBEEE6, 0xFFD9B4A2, 0xFF4A2C22),
        new Spec("emerald", "زمرد", "Emerald",
                0xFF071710, 0xFF16402C, 0xFF1E5C46, 0xFF3ECF8E, 0xFF9BEFC0, 0xFFE9F8F0, 0xFF9CD3B8, 0xFF16402C),
        new Spec("rose", "وردة", "Rose",
                0xFF1C0E18, 0xFF462335, 0xFF5E2A50, 0xFFF06EA9, 0xFFC9A2FF, 0xFFFBEBF3, 0xFFD8A6C0, 0xFF462335),
        new Spec("neon", "نيون", "Neon",
                0xFF170C36, 0xFF4A1670, 0xFF6A1A7A, 0xFFE23A9C, 0xFF35E0E6, 0xFFFFF4FB, 0xFFC9A9E0, 0xFF3C2070),
        new Spec("sky", "سماء", "Sky",
                0xFF061626, 0xFF0E3350, 0xFF14507A, 0xFF38BDF8, 0xFFA5E8FF, 0xFFEBF6FD, 0xFF9CC6E0, 0xFF123C5C),
        new Spec("cocoa", "كاكاو", "Cocoa",
                0xFF1A120C, 0xFF3A2718, 0xFF57371F, 0xFFE0A458, 0xFFFFD9A0, 0xFFF9F0E4, 0xFFD4B696, 0xFF3D2A1B),
        new Spec("gold", "ذهبي", "Gold",
                0xFF171204, 0xFF33270A, 0xFF4D3A10, 0xFFF2C14E, 0xFFFFE9A8, 0xFFFBF5E2, 0xFFD9C89A, 0xFF3A2E10),
        new Spec("west", "غروب الغرب", "Western Sunset",
                0xFF1A0505, 0xFF4A0E0E, 0xFF8E2A12, 0xFFE8402A, 0xFFFFB347, 0xFFFDEDE4, 0xFFE0A79A, 0xFF4A0E0E)
    };

    private static Spec current = SPECS[0];
    private static boolean dark = true;

    public static void set(String id, boolean darkMode) {
        Spec found = SPECS[0];
        for (Spec s : SPECS) if (s.id.equals(id)) { found = s; break; }
        current = found;
        dark = darkMode;
    }

    public static Spec spec() { return current; }
    public static boolean isDark() { return dark; }

    public static int mix(int a, int b, float t) {
        if (t < 0) t = 0;
        if (t > 1) t = 1;
        int ar = Color.red(a), ag = Color.green(a), ab = Color.blue(a);
        int br = Color.red(b), bg = Color.green(b), bb = Color.blue(b);
        return Color.rgb((int) (ar + (br - ar) * t), (int) (ag + (bg - ag) * t), (int) (ab + (bb - ab) * t));
    }

    public static int alpha(int color, int a) {
        return (color & 0x00FFFFFF) | ((a & 0xFF) << 24);
    }

    public static int top() { return dark ? current.top : mix(current.mid, 0xFFFFFFFF, 0.93f); }
    public static int mid() { return dark ? current.mid : mix(current.mid, 0xFFFFFFFF, 0.86f); }
    public static int bottom() { return dark ? current.bottom : mix(current.accent, 0xFFFFFFFF, 0.80f); }

    public static int card() { return dark ? alpha(0xFFFFFFFF, 0x14) : alpha(0xFFFFFFFF, 0xE0); }
    public static int cardStrong() { return dark ? alpha(0xFFFFFFFF, 0x22) : alpha(0xFFFFFFFF, 0xF2); }
    public static int text() { return dark ? current.text : mix(current.top, 0xFF000000, 0.10f); }
    public static int textDim() { return dark ? current.textDim : mix(current.top, 0xFF000000, 0.45f); }
    public static int accent() { return dark ? current.accent : mix(current.accent, 0xFF000000, 0.10f); }
    public static int accent2() { return dark ? current.accent2 : mix(current.accent2, 0xFF000000, 0.22f); }
    public static int track() { return dark ? current.track : mix(current.mid, 0xFFFFFFFF, 0.55f); }
    public static int stroke() { return alpha(accent(), dark ? 0x55 : 0x40); }
    public static int onAccent() { return dark ? 0xFF06202E : 0xFFFFFFFF; }

    /** Vertical gradient from the dark top to the lighter bottom, with a soft highlight per theme. */
    public static Drawable background() {
        return new Background();
    }

    static final class Background extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shine = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Shader gradient;
        private Shader glow;
        private Rect bounds = new Rect();

        Background() {
            paint.setDither(true);
            shine.setDither(true);
        }

        @Override public void draw(Canvas canvas) {
            if (gradient == null) return;
            paint.setShader(gradient);
            canvas.drawRect(bounds, paint);
            shine.setShader(glow);
            if (glow != null) canvas.drawRect(bounds, shine);
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }

        @Override protected void onBoundsChange(Rect b) {
            bounds = new Rect(b);
            int h = Math.max(1, b.height());
            gradient = new LinearGradient(0, b.top, 0, b.bottom,
                    new int[]{top(), mid(), bottom()},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
            glow = new RadialGradient(b.left + b.width() * 0.18f, b.top + h * 0.06f,
                    Math.max(b.width(), h) * 0.75f,
                    new int[]{alpha(0xFFFFFFFF, dark ? 0x1A : 0x22), 0x00FFFFFF},
                    new float[]{0f, 1f}, Shader.TileMode.CLAMP);
        }
    }
}

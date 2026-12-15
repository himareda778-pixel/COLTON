package com.colton.wifimeter;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Small view helpers. Everything is built in code so there is one place that owns each style. */
public final class Ui {
    private Ui() {}

    private static Typeface quantico;
    private static Typeface quanticoBold;

    public static void loadFonts(Context ctx) {
        if (quantico != null) return;
        try {
            quantico = Typeface.createFromAsset(ctx.getAssets(), "Quantico-Regular.ttf");
            quanticoBold = Typeface.createFromAsset(ctx.getAssets(), "Quantico-Bold.ttf");
        } catch (Throwable t) {
            quantico = Typeface.DEFAULT;
            quanticoBold = Typeface.DEFAULT_BOLD;
            AppLog.note("font load failed: " + t);
        }
    }

    public static Typeface wordFace() { return quanticoBold == null ? Typeface.DEFAULT_BOLD : quanticoBold; }
    public static Typeface numFace() { return quanticoBold == null ? Typeface.DEFAULT_BOLD : quanticoBold; }

    public static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static ScrollView scroll(Context c) {
        ScrollView s = new ScrollView(c);
        s.setFillViewport(true);
        s.setClipToPadding(false);
        return s;
    }

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    public static TextView num(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(numFace());
        return t;
    }

    /** Frosted-glass surface used by every card. */
    public static GlassDrawable glass(Context c, float radiusDp) {
        return new GlassDrawable(dp(c, radiusDp), false);
    }

    public static GlassDrawable glassStrong(Context c, float radiusDp) {
        return new GlassDrawable(dp(c, radiusDp), true);
    }

    public static FrameLayout card(Context c) {
        FrameLayout f = new FrameLayout(c);
        f.setBackground(glass(c, 20));
        int p = dp(c, 14);
        f.setPadding(p, p, p, p);
        return f;
    }

    public static GradientDrawable rounded(Context c, int fill, int strokeColor, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(c, radiusDp));
        g.setColor(fill);
        if (strokeColor != 0) g.setStroke(Math.max(1, dp(c, 1)), strokeColor);
        return g;
    }

    /** A bordered, animated button (the user asked for bordered buttons and motion on every control). */
    public static TextView button(Context c, String label, boolean filled) {
        TextView t = new TextView(c);
        t.setText(label);
        t.setTextSize(15);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        int padH = dp(c, 18), padV = dp(c, 12);
        t.setPadding(padH, padV, padH, padV);
        GradientDrawable bg;
        if (filled) {
            bg = rounded(c, Theme.accent(), 0, 16);
        } else {
            bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{Theme.alpha(0xFFFFFFFF, Theme.isDark() ? 0x1E : 0xC8),
                              Theme.alpha(0xFFFFFFFF, Theme.isDark() ? 0x08 : 0x9C)});
            bg.setCornerRadius(dp(c, 16));
            bg.setStroke(Math.max(1, dp(c, 1)), Theme.alpha(Theme.accent(), 0xAA));
        }
        RippleDrawable ripple = new RippleDrawable(
                ColorStateList.valueOf(Theme.alpha(Theme.accent2(), 0x55)), bg, null);
        t.setBackground(ripple);
        t.setTextColor(filled ? Theme.onAccent() : Theme.text());
        t.setClickable(true);
        t.setFocusable(true);
        t.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, android.view.MotionEvent e) {
                if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
                    v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(90).start();
                } else if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP
                        || e.getActionMasked() == android.view.MotionEvent.ACTION_CANCEL) {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120)
                            .setInterpolator(new DecelerateInterpolator()).start();
                }
                return false;
            }
        });
        return t;
    }

    public static View spacer(Context c, int dp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, dp)));
        return v;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams lpMatch() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static void margins(View v, int l, int t, int r, int b) {
        ViewGroup.LayoutParams p = v.getLayoutParams();
        if (p instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) p).setMargins(l, t, r, b);
            v.setLayoutParams(p);
        }
    }

    /** Label on one side, value on the other, used by every detail list. */
    public static LinearLayout kv(Context c, String key, String value, boolean strong) {
        LinearLayout r = row(c);
        TextView k = text(c, key, 14, Theme.textDim(), false);
        TextView v = strong ? num(c, value, 17, Theme.text()) : text(c, value, 15, Theme.text(), true);
        LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        r.addView(k, kp);
        r.addView(v);
        int pad = dp(c, 6);
        r.setPadding(0, pad, 0, pad);
        return r;
    }

    public static TextView chip(Context c, String label, boolean selected, View.OnClickListener click) {
        TextView t = text(c, label, 13, selected ? Theme.onAccent() : Theme.text(), true);
        t.setPadding(dp(c, 12), dp(c, 7), dp(c, 12), dp(c, 7));
        t.setBackground(rounded(c, selected ? Theme.accent() : Theme.alpha(Theme.text(), 0x10),
                selected ? 0 : Theme.stroke(), 12));
        t.setClickable(true);
        t.setOnClickListener(click);
        return t;
    }
}

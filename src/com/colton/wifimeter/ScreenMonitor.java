package com.colton.wifimeter;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Live monitor: the current Wi-Fi rate, read from system stats once a second while this screen is open. */
public final class ScreenMonitor {
    private final Activity act;
    private final Prefs prefs;
    private final ScrollView scroll;
    private final LinearLayout col;
    private final TextView rate;
    private final TextView unit;
    private final TextView note;
    private final Graph graph;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final float[] samples = new float[60];
    private int cursor;
    private long lastTotal = -1;
    private boolean active;
    private boolean inFlight;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!active) return;
            sample();
            handler.postDelayed(this, 1000);
        }
    };

    public ScreenMonitor(Activity act, Prefs prefs) {
        this.act = act;
        this.prefs = prefs;
        scroll = Ui.scroll(act);
        col = Ui.col(act);
        int pad = Ui.dp(act, 16);
        col.setPadding(pad, pad, pad, Ui.dp(act, 24));

        LinearLayout card = Ui.col(act);
        card.setBackground(Ui.rounded(act, Theme.card(), Theme.stroke(), 20));
        int p = Ui.dp(act, 16);
        card.setPadding(p, p, p, p);
        card.addView(Ui.text(act, S.t("monitor_rate"), 13, Theme.textDim(), false));
        LinearLayout row = Ui.row(act);
        row.setGravity(android.view.Gravity.BOTTOM);
        rate = Ui.num(act, "—", 40, Theme.text());
        unit = Ui.text(act, "MB/s", 14, Theme.textDim(), false);
        row.addView(rate);
        LinearLayout.LayoutParams up = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        up.leftMargin = Ui.dp(act, 8);
        up.bottomMargin = Ui.dp(act, 6);
        row.addView(unit, up);
        card.addView(row);
        graph = new Graph(act);
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 130));
        gp.topMargin = Ui.dp(act, 10);
        card.addView(graph, gp);
        col.addView(card);

        col.addView(Ui.spacer(act, 12));
        note = Ui.text(act, S.t("monitor_note"), 12, Theme.textDim(), false);
        col.addView(note);

        scroll.addView(col, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    public View view() { return scroll; }

    public void onShow() {
        active = true;
        lastTotal = -1;
        if (!UsageEngine.hasUsageAccess(act)) {
            rate.setText("—");
            unit.setText(S.t("unavailable"));
            note.setText(S.t("perm_body"));
            return;
        }
        handler.post(tick);
    }

    public void onHide() {
        active = false;
        handler.removeCallbacks(tick);
    }

    private void sample() {
        if (inFlight) return;
        if (!UsageEngine.hasUsageAccess(act)) {
            rate.setText("—");
            unit.setText(S.t("unavailable"));
            return;
        }
        final long now = System.currentTimeMillis();
        inFlight = true;
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                long bytes = -1;
                try {
                    bytes = UsageEngine.deviceWifi(act, now - 1000, now);
                } catch (Throwable e) {
                    AppLog.error(act, "monitor deviceWifi", String.valueOf(e));
                }
                final long value = bytes;
                act.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        inFlight = false;
                        if (!active) return;
                        if (value < 0) {
                            rate.setText("—");
                            unit.setText(S.t("unavailable"));
                            return;
                        }
                        double mbps = value * 8.0 / 1_000_000.0;
                        rate.setText(Fmt.mbpsText(mbps));
                        unit.setText("Mbps");
                        samples[cursor % samples.length] = (float) mbps;
                        cursor++;
                        graph.setData(ordered());
                    }
                });
            }
        }, "colton-monitor");
        t.setDaemon(true);
        t.start();
    }

    private float[] ordered() {
        int n = Math.min(cursor, samples.length);
        float[] out = new float[n];
        for (int i = 0; i < n; i++) {
            out[i] = samples[(cursor - n + i + samples.length) % samples.length];
        }
        return out;
    }
}

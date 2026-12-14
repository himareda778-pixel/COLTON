package com.colton.wifimeter;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Speed screen: gauge, one honest test, what each number means, and the saved history. */
public final class ScreenSpeed {
    private final Activity act;
    private final Prefs prefs;
    private final ScrollView scroll;
    private final LinearLayout col;
    private final Gauge gauge;
    private final TextView phase;
    private final TextView startButton;
    private final Map<String, TextView> values = new LinkedHashMap<>();
    private final LinearLayout historyBox;
    private final TextView bestLine;
    private final SpeedEngine engine = new SpeedEngine();
    private boolean running;

    public ScreenSpeed(final Activity act, final Prefs prefs) {
        this.act = act;
        this.prefs = prefs;
        scroll = Ui.scroll(act);
        col = Ui.col(act);
        int pad = Ui.dp(act, 16);
        col.setPadding(pad, pad, pad, Ui.dp(act, 24));

        gauge = new Gauge(act);
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 230));
        col.addView(gauge, gp);

        phase = Ui.text(act, "", 13, Theme.textDim(), false);
        phase.setGravity(android.view.Gravity.CENTER);
        col.addView(phase);
        col.addView(Ui.spacer(act, 10));

        startButton = Ui.button(act, S.t("start_test"), true);
        startButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (running) {
                    engine.cancel();
                    setRunning(false);
                    phase.setText("");
                    return;
                }
                runTest();
            }
        });
        col.addView(startButton, Ui.lpMatch());
        col.addView(Ui.spacer(act, 14));

        col.addView(resultsCard());
        col.addView(Ui.spacer(act, 12));
        col.addView(explainCard());
        col.addView(Ui.spacer(act, 12));

        LinearLayout historyCard = Ui.col(act);
        historyCard.setBackground(Ui.rounded(act, Theme.card(), Theme.stroke(), 20));
        int p = Ui.dp(act, 16);
        historyCard.setPadding(p, p, p, p);
        historyCard.addView(Ui.text(act, S.t("history_title"), 15, Theme.text(), true));
        bestLine = Ui.text(act, "", 12, Theme.textDim(), false);
        historyCard.addView(bestLine);
        historyCard.addView(Ui.spacer(act, 8));
        historyBox = Ui.col(act);
        historyCard.addView(historyBox);

        LinearLayout buttons = Ui.row(act);
        TextView export = Ui.button(act, S.t("export_csv"), false);
        export.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String csv = Csv.history(prefs.history().all(), S.ar);
                ((MainActivity) act).requestSave("colton-speed-tests.csv", csv);
            }
        });
        TextView share = Ui.button(act, S.t("share_report"), false);
        share.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { shareReport(); }
        });
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        half.rightMargin = Ui.dp(act, 6);
        LinearLayout.LayoutParams half2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        half2.leftMargin = Ui.dp(act, 6);
        buttons.addView(export, half);
        buttons.addView(share, half2);
        historyCard.addView(Ui.spacer(act, 8));
        historyCard.addView(buttons);
        col.addView(historyCard);

        scroll.addView(col, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        fillHistory();
    }

    public View view() { return scroll; }

    public void onShow() { fillHistory(); }

    private View resultsCard() {
        LinearLayout card = Ui.col(act);
        card.setBackground(Ui.rounded(act, Theme.card(), Theme.stroke(), 20));
        int p = Ui.dp(act, 16);
        card.setPadding(p, p, p, p);
        addRow(card, "latency", S.t("latency"), "—");
        addRow(card, "jitter", S.t("jitter"), "—");
        addRow(card, "download", S.t("download"), "—");
        addRow(card, "upload", S.t("upload"), "—");
        addRow(card, "data", S.t("data_used"), "—");
        addRow(card, "server", S.t("server"), "—");
        return card;
    }

    private void addRow(LinearLayout card, String key, String label, String value) {
        LinearLayout row = Ui.row(act);
        TextView k = Ui.text(act, label, 13, Theme.textDim(), false);
        TextView v = Ui.num(act, value, 15, Theme.text());
        row.addView(k, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(v);
        row.setPadding(0, Ui.dp(act, 5), 0, Ui.dp(act, 5));
        card.addView(row);
        values.put(key, v);
    }

    private View explainCard() {
        LinearLayout card = Ui.col(act);
        card.setBackground(Ui.rounded(act, Theme.card(), Theme.stroke(), 20));
        int p = Ui.dp(act, 16);
        card.setPadding(p, p, p, p);
        card.addView(Ui.text(act, S.t("what_measures"), 15, Theme.text(), true));
        card.addView(Ui.spacer(act, 8));
        card.addView(Ui.text(act, S.t("explain_latency"), 12, Theme.textDim(), false));
        card.addView(Ui.spacer(act, 6));
        card.addView(Ui.text(act, S.t("explain_down"), 12, Theme.textDim(), false));
        card.addView(Ui.spacer(act, 6));
        card.addView(Ui.text(act, S.t("explain_up"), 12, Theme.textDim(), false));
        card.addView(Ui.spacer(act, 6));
        card.addView(Ui.text(act, S.t("explain_data"), 12, Theme.textDim(), false));
        return card;
    }

    private void runTest() {
        gauge.reset();
        setRunning(true);
        phase.setText(S.t("testing"));
        engine.start(new SpeedEngine.Listener() {
            @Override public void onPhase(final String phaseKey) {
                act.runOnUiThread(new Runnable() {
                    @Override public void run() { phase.setText(phaseKey.isEmpty() ? "" : phaseKey); }
                });
            }
            @Override public void onLive(final double mbps) {
                act.runOnUiThread(new Runnable() {
                    @Override public void run() { if (mbps > 0) gauge.setValue(mbps); }
                });
            }
            @Override public void onDone(final SpeedEngine.Result r) {
                act.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        setRunning(false);
                        phase.setText("");
                        gauge.setValue(r.downMbps);
                        set("latency", r.latencyMs < 0 ? "—" : Fmt.ms(r.latencyMs));
                        set("jitter", r.jitterMs < 0 ? "—" : Fmt.ms(r.jitterMs));
                        set("download", Fmt.mbpsText(r.downMbps) + " Mbps");
                        set("upload", Fmt.mbpsText(r.upMbps) + " Mbps");
                        set("data", Fmt.bytes(r.bytesDown + r.bytesUp));
                        set("server", r.server);
                        History h = prefs.history();
                        h.add(new History.Entry(System.currentTimeMillis(), r.latencyMs, r.jitterMs,
                                r.downMbps, r.upMbps, r.bytesDown + r.bytesUp, r.server));
                        prefs.setHistory(h);
                        fillHistory();
                    }
                });
            }
            @Override public void onError(final String message) {
                act.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        setRunning(false);
                        phase.setText("");
                        AppLog.error(act, "speed test", message);
                        set("server", S.t("failed"));
                    }
                });
            }
        });
    }

    private void set(String key, String value) {
        TextView t = values.get(key);
        if (t != null) t.setText(value);
    }

    private void setRunning(boolean r) {
        running = r;
        startButton.setText(r ? S.t("stop_test") : S.t("start_test"));
        startButton.setAlpha(1f);
    }

    private void fillHistory() {
        History h = prefs.history();
        historyBox.removeAllViews();
        bestLine.setText(h.size() == 0 ? "" : S.t("best_down", Fmt.mbpsText(h.bestDown()) + " Mbps"));
        if (h.size() == 0) {
            historyBox.addView(Ui.text(act, S.t("no_history"), 13, Theme.textDim(), false));
            return;
        }
        List<History.Entry> all = h.all();
        int from = Math.max(0, all.size() - 6);
        for (int i = all.size() - 1; i >= from; i--) {
            History.Entry e = all.get(i);
            LinearLayout row = Ui.row(act);
            TextView when = Ui.num(act, Fmt.timeAndDate(e.at), 12, Theme.textDim());
            TextView what = Ui.num(act, Fmt.mbpsText(e.downMbps) + " ↓ / " + Fmt.mbpsText(e.upMbps) + " ↑  ·  " + e.latencyMs + " ms",
                    12, Theme.text());
            row.addView(when);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = Ui.dp(act, 10);
            row.addView(what, lp);
            row.setPadding(0, Ui.dp(act, 4), 0, Ui.dp(act, 4));
            historyBox.addView(row);
        }
    }

    private void shareReport() {
        History h = prefs.history();
        History.Entry e = h.latest();
        StringBuilder sb = new StringBuilder();
        sb.append("COLTON ").append(AppInfo.VERSION_NAME).append('\n');
        if (e == null) {
            sb.append(S.t("no_history"));
        } else {
            sb.append(Fmt.timeAndDate(e.at)).append('\n');
            sb.append(S.t("latency")).append(": ").append(e.latencyMs).append(" ms\n");
            sb.append(S.t("jitter")).append(": ").append(e.jitterMs).append(" ms\n");
            sb.append(S.t("download")).append(": ").append(Fmt.mbpsText(e.downMbps)).append(" Mbps\n");
            sb.append(S.t("upload")).append(": ").append(Fmt.mbpsText(e.upMbps)).append(" Mbps\n");
            sb.append(S.t("data_used")).append(": ").append(Fmt.bytes(e.bytesUsed)).append('\n');
            sb.append(S.t("server")).append(": ").append(e.server).append('\n');
        }
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_TEXT, sb.toString());
            act.startActivity(Intent.createChooser(i, S.t("share_report")));
        } catch (Throwable t) {
            AppLog.error(act, "share report", String.valueOf(t));
        }
    }
}

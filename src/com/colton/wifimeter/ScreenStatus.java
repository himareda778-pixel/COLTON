package com.colton.wifimeter;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Status screen: permissions, last error, last failed call, and the in-app self test. */
public final class ScreenStatus {
    private final Activity act;
    private final Prefs prefs;
    private final ScrollView scroll;
    private final LinearLayout col;
    private final Map<String, TextView> values = new LinkedHashMap<>();
    private final LinearLayout testBox;

    public ScreenStatus(Activity act, Prefs prefs) {
        this.act = act;
        this.prefs = prefs;
        scroll = Ui.scroll(act);
        col = Ui.col(act);
        int pad = Ui.dp(act, 16);
        col.setPadding(pad, pad, pad, Ui.dp(act, 24));

        col.addView(aboutCard());
        col.addView(Ui.spacer(act, 12));

        LinearLayout about = card();
        addRow(about, "version", S.t("version"), AppInfo.VERSION_NAME + " (" + AppInfo.VERSION_CODE + ")");
        addRow(about, "android", S.t("android_version"), "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        addRow(about, "device", S.t("device"), Build.MANUFACTURER + " " + Build.MODEL);
        col.addView(about);
        col.addView(Ui.spacer(act, 12));

        LinearLayout perm = card();
        addRow(perm, "access", S.t("usage_access"), S.t("denied"));
        TextView open = Ui.button(act, S.t("perm_button"), false);
        open.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { UsageEngine.openUsageAccess(act); }
        });
        perm.addView(Ui.spacer(act, 8));
        perm.addView(open, Ui.lpMatch());
        col.addView(perm);
        col.addView(Ui.spacer(act, 12));

        LinearLayout health = card();
        addRow(health, "stats", S.t("stats_read"), S.t("not_run"));
        addRow(health, "last_error", S.t("last_error"), S.t("none"));
        addRow(health, "last_call", S.t("last_failed_call"), S.t("none"));
        col.addView(health);
        col.addView(Ui.spacer(act, 12));

        LinearLayout test = card();
        test.addView(Ui.text(act, S.t("self_test"), 15, Theme.text(), true));
        testBox = Ui.col(act);
        test.addView(testBox);
        testBox.addView(Ui.text(act, S.t("not_run"), 12, Theme.textDim(), false));
        TextView run = Ui.button(act, S.t("run_self_test"), true);
        run.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { runSelfTest(); }
        });
        test.addView(Ui.spacer(act, 8));
        test.addView(run, Ui.lpMatch());
        col.addView(test);
        col.addView(Ui.spacer(act, 12));

        LinearLayout sources = card();
        sources.addView(Ui.text(act, S.t("data_sources"), 15, Theme.text(), true));
        sources.addView(Ui.spacer(act, 6));
        sources.addView(Ui.text(act, S.t("data_sources_body"), 12, Theme.textDim(), false));
        sources.addView(Ui.spacer(act, 6));
        sources.addView(Ui.text(act, S.t("units_note"), 12, Theme.textDim(), false));
        sources.addView(Ui.spacer(act, 6));
        sources.addView(Ui.text(act, S.t("about_body"), 12, Theme.textDim(), false));
        col.addView(sources);

        scroll.addView(col, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /** About: the maker's name, the version, and the release and source links. */
    private View aboutCard() {
        LinearLayout card = card();
        card.addView(Ui.text(act, S.t("about_title"), 15, Theme.text(), true));
        card.addView(Ui.spacer(act, 4));
        card.addView(Ui.num(act, "COLTON " + AppInfo.VERSION_NAME, 20, Theme.text()));
        card.addView(Ui.text(act, S.t("made_by"), 13, Theme.accent2(), true));
        card.addView(Ui.spacer(act, 8));
        card.addView(Ui.text(act, S.t("links_note"), 11, Theme.textDim(), false));
        card.addView(Ui.spacer(act, 4));
        card.addView(linkRow(S.t("releases_link"), "https://github.com/himareda778-pixel/COLTON/releases"));
        card.addView(linkRow(S.t("source_link"), "https://github.com/himareda778-pixel/COLTON"));
        return card;
    }

    private View linkRow(String label, final String url) {
        LinearLayout row = Ui.row(act);
        TextView name = Ui.text(act, label, 13, Theme.accent(), true);
        TextView where = Ui.text(act, url, 10, Theme.textDim(), false);
        where.setSingleLine(true);
        LinearLayout col = Ui.col(act);
        col.addView(name);
        col.addView(where);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.setPadding(0, Ui.dp(act, 6), 0, Ui.dp(act, 6));
        row.setClickable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    act.startActivity(i);
                } catch (Throwable t) {
                    AppLog.error(act, "open link " + url, String.valueOf(t));
                }
            }
        });
        return row;
    }

    private LinearLayout card() {
        LinearLayout card = Ui.col(act);
        card.setBackground(Ui.rounded(act, Theme.card(), Theme.stroke(), 20));
        int p = Ui.dp(act, 16);
        card.setPadding(p, p, p, p);
        return card;
    }

    private void addRow(LinearLayout card, String key, String label, String value) {
        LinearLayout row = Ui.row(act);
        TextView k = Ui.text(act, label, 13, Theme.textDim(), false);
        TextView v = Ui.text(act, value, 13, Theme.text(), true);
        v.setSingleLine(false);
        row.addView(k, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(v);
        row.setPadding(0, Ui.dp(act, 5), 0, Ui.dp(act, 5));
        card.addView(row);
        values.put(key, v);
    }

    public View view() { return scroll; }

    public void onShow() { refresh(); }

    private void refresh() {
        boolean access = UsageEngine.hasUsageAccess(act);
        TextView a = values.get("access");
        if (a != null) {
            a.setText(access ? S.t("granted") : S.t("denied"));
            a.setTextColor(access ? Theme.accent2() : Theme.accent());
        }
        TextView err = values.get("last_error");
        if (err != null) {
            String e = AppLog.lastError(act);
            err.setText(e == null || e.isEmpty() ? S.t("none") : e);
        }
        TextView call = values.get("last_call");
        if (call != null) {
            String e = AppLog.lastFailedCall(act);
            call.setText(e == null || e.isEmpty() ? S.t("none") : e);
        }
        TextView stats = values.get("stats");
        if (stats != null) {
            if (!access) {
                stats.setText(S.t("unavailable"));
            } else {
                long dayStart = UsageModel.dayStart(System.currentTimeMillis());
                UsageEngine.Snapshot s = UsageEngine.cached(dayStart);
                stats.setText(s == null ? S.t("not_run") : (s.available ? S.t("ok") : S.t("failed")));
            }
        }
    }

    private void runSelfTest() {
        testBox.removeAllViews();
        testBox.addView(Ui.text(act, S.t("reading"), 12, Theme.textDim(), false));
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                final List<SelfTest.Row> rows = SelfTest.run(act);
                act.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        testBox.removeAllViews();
                        for (SelfTest.Row r : rows) {
                            LinearLayout row = Ui.row(act);
                            TextView label = Ui.text(act, r.label, 13, Theme.text(), false);
                            TextView state = Ui.text(act, (r.ok ? "✓ " : "✗ ") + r.detail, 12,
                                    r.ok ? Theme.accent2() : Theme.accent(), true);
                            row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                            row.addView(state);
                            row.setPadding(0, Ui.dp(act, 4), 0, Ui.dp(act, 4));
                            testBox.addView(row);
                        }
                        refresh();
                    }
                });
            }
        }, "colton-selftest");
        t.setDaemon(true);
        t.start();
    }
}

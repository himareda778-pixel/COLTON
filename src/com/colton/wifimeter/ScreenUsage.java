package com.colton.wifimeter;

import android.app.Activity;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** Consumption screen: the priority screen. Day total, time slots, and per-app usage. */
public final class ScreenUsage {
    private final Activity act;
    private final Prefs prefs;
    private final ScrollView scroll;
    private final LinearLayout col;
    private long dayStart;
    private int shownApps = 6;
    private boolean busy;

    public ScreenUsage(Activity act, Prefs prefs) {
        this.act = act;
        this.prefs = prefs;
        this.dayStart = UsageModel.dayStart(System.currentTimeMillis());
        scroll = Ui.scroll(act);
        col = Ui.col(act);
        int pad = Ui.dp(act, 16);
        col.setPadding(pad, pad, pad, Ui.dp(act, 24));
        scroll.addView(col, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    public View view() { return scroll; }

    public void onShow() { renderFromCache(); refresh(); }

    private void renderFromCache() {
        UsageEngine.Snapshot s = UsageEngine.cached(dayStart);
        if (s != null) render(s);
        else render(null);
    }

    private void refresh() {
        if (busy) return;
        busy = true;
        final long day = dayStart;
        final long end = day == UsageModel.dayStart(System.currentTimeMillis())
                ? System.currentTimeMillis()
                : UsageModel.shiftDay(day, 1);
        final int slotMinutes = prefs.slotMinutes();
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                final UsageEngine.Snapshot snap = UsageEngine.load(act, day, end, slotMinutes);
                act.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        busy = false;
                        if (day == dayStart) render(snap);
                    }
                });
            }
        }, "colton-usage");
        t.setDaemon(true);
        t.start();
    }

    private void render(UsageEngine.Snapshot s) {
        int scrollY = scroll.getScrollY();
        col.removeAllViews();
        col.addView(dayHeader());
        col.addView(Ui.spacer(act, 12));
        col.addView(totalCard(s));
        if (s == null) {
            col.addView(Ui.spacer(act, 12));
            LinearLayout wait = Ui.col(act);
            wait.setBackground(Ui.rounded(act, Theme.card(), Theme.stroke(), 20));
            int wp = Ui.dp(act, 16);
            wait.setPadding(wp, wp, wp, wp);
            wait.addView(Ui.text(act, S.t("reading"), 13, Theme.textDim(), false));
            col.addView(wait);
        } else if (!s.available) {
            col.addView(Ui.spacer(act, 12));
            col.addView(permissionCard(s));
        } else {
            col.addView(Ui.spacer(act, 12));
            col.addView(slotsCard(s));
            col.addView(Ui.spacer(act, 12));
            col.addView(appsCard(s));
        }
        scroll.post(new Runnable() {
            @Override public void run() { scroll.scrollTo(0, scrollY); }
        });
    }

    private View dayHeader() {
        LinearLayout row = Ui.row(act);
        TextView prev = Ui.button(act, S.ar ? "›" : "‹", false);
        prev.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                dayStart = UsageModel.shiftDay(dayStart, -1);
                shownApps = 6;
                renderFromCache();
                refresh();
            }
        });
        TextView next = Ui.button(act, S.ar ? "‹" : "›", false);
        next.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                long today = UsageModel.dayStart(System.currentTimeMillis());
                if (dayStart >= today) return;
                dayStart = UsageModel.shiftDay(dayStart, 1);
                shownApps = 6;
                renderFromCache();
                refresh();
            }
        });
        TextView label = Ui.text(act, dayLabel(), 15, Theme.text(), true);
        label.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(prev);
        row.addView(label, lp);
        row.addView(next);
        return row;
    }

    private String dayLabel() {
        long today = UsageModel.dayStart(System.currentTimeMillis());
        if (dayStart == today) return S.t("today");
        if (dayStart == UsageModel.shiftDay(today, -1)) return S.t("yesterday");
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(dayStart);
        return String.format(java.util.Locale.US, "%02d/%02d", c.get(java.util.Calendar.DAY_OF_MONTH), c.get(java.util.Calendar.MONTH) + 1);
    }

    private View totalCard(UsageEngine.Snapshot s) {
        LinearLayout card = Ui.col(act);
        card.setBackground(Ui.rounded(act, Theme.card(), Theme.stroke(), 20));
        int p = Ui.dp(act, 16);
        card.setPadding(p, p, p, p);
        card.addView(Ui.text(act, S.t("total_wifi"), 13, Theme.textDim(), false));

        LinearLayout numberRow = Ui.row(act);
        numberRow.setGravity(Gravity.BOTTOM);
        String[] parts = s == null || !s.available ? new String[]{"—", ""} : Fmt.split(s.deviceBytes);
        TextView num = Ui.num(act, parts[0], 44, Theme.text());
        TextView unit = Ui.text(act, parts[1], 14, Theme.textDim(), false);
        numberRow.addView(num);
        LinearLayout.LayoutParams up = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        up.leftMargin = Ui.dp(act, 8);
        up.bottomMargin = Ui.dp(act, 8);
        numberRow.addView(unit, up);
        card.addView(numberRow);

        card.addView(Ui.text(act, S.t("source_line"), 11, Theme.textDim(), false));
        if (s != null && s.available) {
            card.addView(Ui.text(act, S.t("updated_at") + " " + Fmt.clock(s.at - UsageModel.dayStart(s.at)), 11, Theme.textDim(), false));
        }
        return card;
    }

    private View permissionCard(UsageEngine.Snapshot s) {
        LinearLayout card = Ui.col(act);
        card.setBackground(Ui.rounded(act, Theme.cardStrong(), Theme.alpha(Theme.accent(), 0xAA), 20));
        int p = Ui.dp(act, 16);
        card.setPadding(p, p, p, p);
        card.addView(Ui.text(act, S.t("perm_title"), 15, Theme.text(), true));
        card.addView(Ui.spacer(act, 6));
        card.addView(Ui.text(act, S.t("perm_body"), 13, Theme.textDim(), false));
        if (s != null && s.problem != null && !s.problem.isEmpty() && !s.problem.equals(S.t("perm_title"))) {
            card.addView(Ui.spacer(act, 6));
            card.addView(Ui.text(act, s.problem, 11, Theme.textDim(), false));
        }
        card.addView(Ui.spacer(act, 10));
        TextView open = Ui.button(act, S.t("perm_button"), true);
        open.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { UsageEngine.openUsageAccess(act); }
        });
        card.addView(open, Ui.lpMatch());
        return card;
    }

    private View slotsCard(UsageEngine.Snapshot s) {
        LinearLayout card = Ui.col(act);
        card.setBackground(Ui.rounded(act, Theme.card(), Theme.stroke(), 20));
        int p = Ui.dp(act, 16);
        card.setPadding(p, p, p, p);
        card.addView(Ui.text(act, S.t("slots_title"), 15, Theme.text(), true));
        card.addView(Ui.spacer(act, 8));

        card.addView(Ui.text(act, S.t("slot_length"), 12, Theme.textDim(), false));
        card.addView(Ui.spacer(act, 6));
        LinearLayout chips = Ui.row(act);
        for (final int minutes : UsageModel.SLOT_CHOICES_MIN) {
            TextView chip = Ui.chip(act, (minutes / 60) + " " + (minutes == 60 ? S.t("hour_one") : S.t("hours")),
                    minutes == prefs.slotMinutes(), new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            prefs.setSlotMinutes(minutes);
                            UsageEngine.clearCache();
                            renderFromCache();
                            refresh();
                        }
                    });
            chip.setGravity(android.view.Gravity.CENTER);
            chip.setTextSize(12);
            chip.setPadding(Ui.dp(act, 4), Ui.dp(act, 7), Ui.dp(act, 4), Ui.dp(act, 7));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.leftMargin = Ui.dp(act, 3);
            lp.rightMargin = Ui.dp(act, 3);
            chips.addView(chip, lp);
        }
        card.addView(chips);
        card.addView(Ui.spacer(act, 10));

        SlotBars bars = new SlotBars(act);
        card.addView(bars, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        long[] values = s.slotBytes == null ? new long[0] : s.slotBytes;
        int heaviest = UsageModel.heaviest(values);
        bars.setData(s.slots, values, heaviest);
        if (heaviest >= 0 && heaviest < s.slots.size()) {
            long[] slot = s.slots.get(heaviest);
            card.addView(Ui.text(act, S.t("top_slot") + ": " + UsageModel.slotLabel(slot[0], slot[1]) + " · " + Fmt.bytes(values[heaviest]),
                    12, Theme.accent2(), true));
        }
        long slotSum = UsageModel.sum(values);
        if (s.deviceBytes > 0 && Math.abs(slotSum - s.deviceBytes) > Math.max(64 * 1024, s.deviceBytes / 100)) {
            card.addView(Ui.text(act, S.t("slot_mismatch", Fmt.bytes(Math.abs(slotSum - s.deviceBytes))), 11, Theme.textDim(), false));
        }
        return card;
    }

    private View appsCard(UsageEngine.Snapshot s) {
        LinearLayout card = Ui.col(act);
        card.setBackground(Ui.rounded(act, Theme.card(), Theme.stroke(), 20));
        int p = Ui.dp(act, 16);
        card.setPadding(p, p, p, p);
        card.addView(Ui.text(act, S.t("apps_title"), 15, Theme.text(), true));
        card.addView(Ui.spacer(act, 4));
        card.addView(Ui.text(act, S.t("apps_note"), 11, Theme.textDim(), false));
        card.addView(Ui.spacer(act, 10));

        List<UsageModel.AppRow> rows = s.apps;
        if (rows.isEmpty()) {
            card.addView(Ui.text(act, S.t("no_data"), 13, Theme.textDim(), false));
            return card;
        }
        long total = s.deviceBytes > 0 ? s.deviceBytes : UsageModel.sum(new long[]{rows.get(0).bytes});
        int limit = Math.min(rows.size(), shownApps);
        for (int i = 0; i < limit; i++) {
            card.addView(appRow(rows.get(i), total));
        }
        if (rows.size() > limit) {
            TextView more = Ui.button(act, S.t("show_more") + " (" + (rows.size() - limit) + ")", false);
            more.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    shownApps += 10;
                    renderFromCache();
                }
            });
            card.addView(Ui.spacer(act, 8));
            card.addView(more, Ui.lpMatch());
        }
        return card;
    }

    private View appRow(UsageModel.AppRow row, long total) {
        LinearLayout box = Ui.col(act);
        box.setPadding(0, Ui.dp(act, 6), 0, Ui.dp(act, 6));
        LinearLayout top = Ui.row(act);
        TextView name = Ui.text(act, row.label, 14, Theme.text(), false);
        name.setSingleLine(true);
        TextView value = Ui.num(act, Fmt.bytes(row.bytes), 13, Theme.textDim());
        top.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(value);
        box.addView(top);

        float frac = UsageModel.share(row.bytes, total);
        if (frac < 0.01f) frac = 0.01f;
        LinearLayout track = Ui.row(act);
        View fill = new View(act);
        fill.setBackground(Ui.rounded(act, Theme.accent(), 0, 4));
        View rest = new View(act);
        rest.setBackground(Ui.rounded(act, Theme.track(), 0, 4));
        track.addView(fill, new LinearLayout.LayoutParams(0, Ui.dp(act, 5), frac));
        track.addView(rest, new LinearLayout.LayoutParams(0, Ui.dp(act, 5), 1f - frac));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 5));
        tp.topMargin = Ui.dp(act, 5);
        box.addView(track, tp);
        return box;
    }
}

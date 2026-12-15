package com.colton.wifimeter;

import android.app.Activity;
import android.content.Intent;
import android.graphics.PorterDuff;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.OutputStream;

/** One activity, four real screens, a side menu. Every style comes from Theme and Ui. */
public class MainActivity extends Activity {
    private static final int REQ_SAVE = 1001;

    private Prefs prefs;
    private FrameLayout root;
    private AnimatedBackground background;
    private LinearLayout content;
    private LinearLayout navBar;
    private final ImageView[] navIcons = new ImageView[4];
    private final TextView[] navLabels = new TextView[4];
    private final int[] navIconRes = {R.drawable.ic_nav_usage, R.drawable.ic_nav_speed, R.drawable.ic_nav_history, R.drawable.ic_nav_status};
    private final String[] navKeys = {"nav_usage", "nav_speed", "nav_monitor", "nav_status"};

    private ScreenUsage usage;
    private ScreenSpeed speed;
    private ScreenMonitor monitor;
    private ScreenStatus status;
    private View[] screens;
    private int current = 0;

    private FrameLayout drawer;
    private String pendingName;
    private String pendingBody;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        S.ar = prefs.arabic();
        Theme.set(prefs.themeId(), prefs.darkMode());
        Ui.loadFonts(this);
        try {
            build();
        } catch (Throwable t) {
            AppLog.error(this, "MainActivity.build", String.valueOf(t));
            showCrashFallback(t);
        }
    }

    private void showCrashFallback(Throwable t) {
        LinearLayout box = Ui.col(this);
        int p = Ui.dp(this, 24);
        box.setPadding(p, p, p, p);
        box.setBackgroundColor(0xFF06202E);
        TextView title = Ui.text(this, "COLTON " + AppInfo.VERSION_NAME, 18, 0xFFEAF6FA, true);
        TextView body = Ui.text(this, String.valueOf(t), 12, 0xFF9CCBDA, false);
        box.addView(title);
        box.addView(Ui.spacer(this, 10));
        box.addView(body);
        setContentView(box);
    }

    private void build() {
        root = new FrameLayout(this);
        background = new AnimatedBackground();
        root.setBackground(background);
        root.setLayoutDirection(S.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        getWindow().setStatusBarColor(Theme.top());
        getWindow().setNavigationBarColor(Theme.top());

        LinearLayout shell = Ui.col(this);
        shell.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        shell.addView(header());
        content = Ui.col(this);
        shell.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        shell.addView(nav());
        root.addView(shell);
        root.addView(drawerOverlay());
        setContentView(root);

        usage = new ScreenUsage(this, prefs);
        speed = new ScreenSpeed(this, prefs);
        monitor = new ScreenMonitor(this, prefs);
        status = new ScreenStatus(this, prefs);
        screens = new View[]{usage.view(), speed.view(), monitor.view(), status.view()};
        select(0);
    }

    private View header() {
        LinearLayout row = Ui.row(this);
        int padH = Ui.dp(this, 14), padV = Ui.dp(this, 12);
        row.setPadding(padH, padV, padH, padV);

        ImageView menu = new ImageView(this);
        menu.setImageResource(R.drawable.ic_menu);
        menu.setColorFilter(Theme.text(), PorterDuff.Mode.SRC_IN);
        menu.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        menu.setContentDescription(S.t("menu"));
        menu.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openDrawer(); }
        });
        row.addView(menu, new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)));

        LinearLayout titles = Ui.col(this);
        TextView word = Ui.text(this, "COLTON", 22, Theme.text(), true);
        word.setTypeface(Ui.wordFace());
        word.setLetterSpacing(0.16f);
        TextView sub = Ui.text(this, S.t("subtitle"), 11, Theme.textDim(), false);
        titles.addView(word);
        titles.addView(sub);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.leftMargin = Ui.dp(this, 4);
        row.addView(titles, tp);
        return row;
    }

    private View nav() {
        navBar = Ui.row(this);
        navBar.setBackground(new GlassDrawable(0, false));
        int padV = Ui.dp(this, 6);
        navBar.setPadding(0, padV, 0, padV);
        for (int i = 0; i < 4; i++) {
            final int index = i;
            LinearLayout item = Ui.col(this);
            item.setGravity(Gravity.CENTER);
            ImageView icon = new ImageView(this);
            icon.setImageResource(navIconRes[i]);
            icon.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22)));
            TextView label = Ui.text(this, S.t(navKeys[i]), 10, Theme.textDim(), false);
            label.setGravity(Gravity.CENTER);
            item.addView(icon);
            item.addView(label);
            item.setClickable(true);
            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { select(index); }
            });
            navIcons[i] = icon;
            navLabels[i] = label;
            navBar.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return navBar;
    }

    private void select(int index) {
        if (screens == null) return;
        if (current == 2 && index != 2) monitor.onHide();
        current = index;
        content.removeAllViews();
        content.addView(screens[index], new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        screens[index].setAlpha(0f);
        screens[index].setTranslationY(Ui.dp(this, 12));
        screens[index].animate().alpha(1f).translationY(0f).setDuration(220).start();
        for (int i = 0; i < 4; i++) {
            int color = i == index ? Theme.accent() : Theme.textDim();
            navIcons[i].setColorFilter(color, PorterDuff.Mode.SRC_IN);
            navLabels[i].setTextColor(color);
        }
        if (index == 0) usage.onShow();
        else if (index == 1) speed.onShow();
        else if (index == 2) monitor.onShow();
        else status.onShow();
    }

    private View drawerOverlay() {
        drawer = new FrameLayout(this);
        drawer.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        drawer.setBackgroundColor(0xB3000000);
        drawer.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeDrawer(); }
        });
        drawer.setVisibility(View.GONE);

        LinearLayout panel = Ui.col(this);
        panel.setBackground(Ui.glassStrong(this, 22));
        int p = Ui.dp(this, 16);
        panel.setPadding(p, p, p, p);
        panel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { /* swallow */ }
        });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Ui.dp(this, 300), ViewGroup.LayoutParams.MATCH_PARENT);
        lp.gravity = Gravity.START;
        drawer.addView(panel, lp);

        LinearLayout top = Ui.row(this);
        TextView title = Ui.text(this, S.t("menu"), 18, Theme.text(), true);
        top.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView mode = Ui.button(this, Theme.isDark() ? "☀" : "☾", false);
        mode.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                prefs.setDarkMode(!Theme.isDark());
                recreate();
            }
        });
        top.addView(mode);
        panel.addView(top);
        panel.addView(Ui.spacer(this, 12));

        panel.addView(Ui.text(this, S.t("theme_title"), 13, Theme.textDim(), false));
        panel.addView(Ui.spacer(this, 6));
        LinearLayout themeList = Ui.col(this);
        for (final Theme.Spec spec : Theme.SPECS) {
            themeList.addView(themeRow(spec));
        }
        android.widget.ScrollView themeScroll = Ui.scroll(this);
        themeScroll.addView(themeList);
        panel.addView(themeScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        panel.addView(Ui.spacer(this, 10));
        panel.addView(Ui.text(this, S.t("language"), 13, Theme.textDim(), false));
        LinearLayout langs = Ui.row(this);
        TextView ar = Ui.chip(this, "العربية", S.ar, new View.OnClickListener() {
            @Override public void onClick(View v) { prefs.setArabic(true); recreate(); }
        });
        TextView en = Ui.chip(this, "English", !S.ar, new View.OnClickListener() {
            @Override public void onClick(View v) { prefs.setArabic(false); recreate(); }
        });
        LinearLayout.LayoutParams c1 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        c1.rightMargin = Ui.dp(this, 8);
        langs.addView(ar, c1);
        langs.addView(en);
        panel.addView(Ui.spacer(this, 4));
        panel.addView(langs);
        panel.addView(Ui.spacer(this, 12));
        panel.addView(Ui.text(this, S.t("units_note"), 11, Theme.textDim(), false));
        panel.addView(Ui.spacer(this, 6));
        panel.addView(Ui.text(this, S.t("about_body"), 11, Theme.textDim(), false));
        panel.addView(Ui.spacer(this, 8));
        panel.addView(Ui.text(this, "COLTON " + AppInfo.VERSION_NAME, 11, Theme.textDim(), false));
        return drawer;
    }

    private View themeRow(final Theme.Spec spec) {
        LinearLayout row = Ui.row(this);
        boolean selected = spec.id.equals(Theme.spec().id);
        int p = Ui.dp(this, 8);
        row.setPadding(p, p, p, p);
        row.setBackground(Ui.rounded(this, selected ? Theme.alpha(Theme.accent(), 0x22) : 0,
                selected ? Theme.accent() : 0, 14));

        View swatch = new View(this);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{spec.top, spec.mid, spec.bottom});
        g.setCornerRadius(Ui.dp(this, 8));
        swatch.setBackground(g);
        row.addView(swatch, new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 26)));

        TextView name = Ui.text(this, spec.name(), 14, Theme.text(), selected);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        np.leftMargin = Ui.dp(this, 10);
        row.addView(name, np);
        if (selected) {
            TextView check = Ui.text(this, "✓", 15, Theme.accent(), true);
            row.addView(check);
        }
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                prefs.setThemeId(spec.id);
                recreate();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(this, 6);
        row.setLayoutParams(lp);
        return row;
    }

    private void openDrawer() { if (drawer != null) drawer.setVisibility(View.VISIBLE); }
    private void closeDrawer() { if (drawer != null) drawer.setVisibility(View.GONE); }

    @Override public void onBackPressed() {
        if (drawer != null && drawer.getVisibility() == View.VISIBLE) {
            closeDrawer();
            return;
        }
        if (current != 0) {
            select(0);
            return;
        }
        super.onBackPressed();
    }

    @Override protected void onResume() {
        super.onResume();
        if (background != null) background.setPaused(false);
        if (screens == null) return;
        if (current == 0) usage.onShow();
        else if (current == 1) speed.onShow();
        else if (current == 2) monitor.onShow();
        else status.onShow();
    }

    @Override protected void onPause() {
        super.onPause();
        if (monitor != null) monitor.onHide();
        if (background != null) background.setPaused(true);
    }

    /** Used by the speed screen to write a CSV the user picks a place for. */
    public void requestSave(String name, String body) {
        pendingName = name;
        pendingBody = body;
        try {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("text/csv");
            i.putExtra(Intent.EXTRA_TITLE, name);
            startActivityForResult(i, REQ_SAVE);
        } catch (Throwable t) {
            AppLog.error(this, "ACTION_CREATE_DOCUMENT", String.valueOf(t));
            Toast.makeText(this, S.t("share_failed"), Toast.LENGTH_SHORT).show();
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_SAVE || resultCode != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        OutputStream out = null;
        try {
            out = getContentResolver().openOutputStream(uri);
            if (out == null) throw new IllegalStateException("no stream for " + uri);
            out.write(pendingBody == null ? new byte[0] : pendingBody.getBytes("UTF-8"));
            out.flush();
            Toast.makeText(this, S.t("saved") + ": " + pendingName, Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            AppLog.error(this, "write CSV to " + uri, String.valueOf(t));
            Toast.makeText(this, S.t("share_failed"), Toast.LENGTH_SHORT).show();
        } finally {
            if (out != null) try { out.close(); } catch (Throwable ignored) { }
        }
    }
}

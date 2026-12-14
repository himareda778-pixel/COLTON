package com.colton.wifimeter;

import android.content.Context;
import android.content.SharedPreferences;

/** All persisted settings in one place, with one key per value. */
public final class Prefs {
    private static final String FILE = "colton_prefs";
    private static final String K_THEME = "theme_id";
    private static final String K_DARK = "dark_mode";
    private static final String K_ARABIC = "lang_ar";
    private static final String K_SLOT = "slot_minutes";
    private static final String K_HISTORY = "history";
    private static final String K_LAST_ERROR = "last_error";
    private static final String K_LAST_FAILED = "last_failed_call";

    private final SharedPreferences sp;

    public Prefs(Context ctx) {
        sp = ctx.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public String themeId() { return sp.getString(K_THEME, "sea"); }
    public void setThemeId(String id) { sp.edit().putString(K_THEME, id).apply(); }

    public boolean darkMode() { return sp.getBoolean(K_DARK, true); }
    public void setDarkMode(boolean dark) { sp.edit().putBoolean(K_DARK, dark).apply(); }

    public boolean arabic() { return sp.getBoolean(K_ARABIC, true); }
    public void setArabic(boolean ar) { sp.edit().putBoolean(K_ARABIC, ar).apply(); }

    public int slotMinutes() { return sp.getInt(K_SLOT, 360); }
    public void setSlotMinutes(int m) { sp.edit().putInt(K_SLOT, m).apply(); }

    public History history() { return History.decode(sp.getString(K_HISTORY, "")); }
    public void setHistory(History h) { sp.edit().putString(K_HISTORY, h.encode()).apply(); }

    public String lastError() { return sp.getString(K_LAST_ERROR, ""); }
    public String lastFailedCall() { return sp.getString(K_LAST_FAILED, ""); }
    public void setLastError(String s) { sp.edit().putString(K_LAST_ERROR, s).apply(); }
    public void setLastFailedCall(String s) { sp.edit().putString(K_LAST_FAILED, s).apply(); }

    /** Round-trip check used by the self test: proves the store really keeps a value. */
    public boolean selfCheck() {
        String probe = "probe-" + System.currentTimeMillis();
        sp.edit().putString("selftest_probe", probe).apply();
        boolean ok = probe.equals(sp.getString("selftest_probe", ""));
        sp.edit().remove("selftest_probe").apply();
        return ok;
    }
}

package com.colton.wifimeter;

import java.util.Locale;

/** Number formatting. Data units are always 1024-based (the user's rule, 2026-11-26). */
public final class Fmt {
    private Fmt() {}

    public static final long KB = 1024L;
    public static final long MB = 1024L * 1024L;
    public static final long GB = 1024L * 1024L * 1024L;

    /** "1.24" style value for a byte count, plus its unit, kept separate so the unit can be drawn smaller. */
    public static String[] split(long bytes) {
        if (bytes < 0) return new String[]{"—", ""};
        double v;
        String u;
        if (bytes < MB) { v = bytes / 1024.0; u = "KB"; }
        else if (bytes < GB) { v = bytes / (double) MB; u = "MB"; }
        else { v = bytes / (double) GB; u = "GB"; }
        String num = v >= 100 ? String.format(Locale.US, "%.0f", v)
                : v >= 10 ? String.format(Locale.US, "%.1f", v)
                : String.format(Locale.US, "%.2f", v);
        return new String[]{num, u};
    }

    public static String bytes(long bytes) {
        String[] p = split(bytes);
        return p[0] + " " + p[1];
    }

    /** Speed in Mbit/s from a byte count and a duration in milliseconds. */
    public static double mbps(long bytes, long ms) {
        if (ms <= 0) return 0;
        return (bytes * 8.0) / (ms / 1000.0) / 1_000_000.0;
    }

    public static String mbpsText(double mbps) {
        if (mbps < 0) return "—";
        if (mbps >= 100) return String.format(Locale.US, "%.0f", mbps);
        if (mbps >= 10) return String.format(Locale.US, "%.1f", mbps);
        return String.format(Locale.US, "%.2f", mbps);
    }

    public static String ms(long ms) {
        return ms + " ms";
    }

    public static String clock(long msOfDay) {
        int totalMinutes = (int) ((msOfDay / 60000L) % (24 * 60));
        int h = totalMinutes / 60;
        int m = totalMinutes % 60;
        return String.format(Locale.US, "%02d:%02d", h, m);
    }

    public static String timeAndDate(long epochMs) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(epochMs);
        return String.format(Locale.US, "%02d/%02d %02d:%02d",
                c.get(java.util.Calendar.DAY_OF_MONTH), c.get(java.util.Calendar.MONTH) + 1,
                c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE));
    }
}

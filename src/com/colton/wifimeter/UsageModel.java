package com.colton.wifimeter;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Pure logic for the consumption screen: day boundaries, time slots and aggregation.
 * No Android imports on purpose, so it can be tested on a plain JVM.
 */
public final class UsageModel {
    private UsageModel() {}

    public static final int[] SLOT_CHOICES_MIN = {360, 240, 180, 120, 60};

    /** Start of the local day that contains {@code epochMs}. */
    public static long dayStart(long epochMs) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(epochMs);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    public static long shiftDay(long dayStartMs, int days) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(dayStartMs);
        c.add(Calendar.DAY_OF_MONTH, days);
        return c.getTimeInMillis();
    }

    /** Half-open slots [start, end) covering [dayStart, endExclusive). */
    public static List<long[]> slots(long dayStartMs, long endExclusive, int slotMinutes) {
        List<long[]> out = new ArrayList<>();
        long step = slotMinutes * 60000L;
        long s = dayStartMs;
        while (s < endExclusive) {
            long e = Math.min(s + step, endExclusive);
            out.add(new long[]{s, e});
            s = e;
        }
        return out;
    }

    public static String slotLabel(long startMs, long endMs) {
        return Fmt.clock(startMs - dayStart(startMs)) + "–" + Fmt.clock(endMs - dayStart(endMs));
    }

    public static long sum(long[] values) {
        long t = 0;
        for (long v : values) t += Math.max(0, v);
        return t;
    }

    /** Index of the heaviest slot, or -1 when every slot is zero. */
    public static int heaviest(long[] values) {
        int idx = -1;
        long best = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i] > best) { best = values[i]; idx = i; }
        }
        return idx;
    }

    /** One app row of the consumption list. */
    public static final class AppRow implements Comparable<AppRow> {
        public final String label;
        public final long bytes;
        public final int uid;
        public AppRow(String label, long bytes, int uid) {
            this.label = label; this.bytes = bytes; this.uid = uid;
        }
        @Override public int compareTo(AppRow o) {
            int c = Long.compare(o.bytes, bytes);
            if (c != 0) return c;
            return label.compareToIgnoreCase(o.label);
        }
    }

    public static List<AppRow> top(List<AppRow> rows, int limit) {
        List<AppRow> sorted = new ArrayList<>(rows);
        java.util.Collections.sort(sorted);
        return sorted.size() <= limit ? sorted : new ArrayList<>(sorted.subList(0, limit));
    }

    /** Share of the day total for a row, 0..1, safe when the total is zero. */
    public static float share(long part, long total) {
        if (total <= 0) return 0f;
        float f = (float) ((double) part / (double) total);
        return f < 0f ? 0f : (f > 1f ? 1f : f);
    }

    public static String percent(long part, long total) {
        if (total <= 0) return "—";
        return String.format(Locale.US, "%.0f%%", 100.0 * part / total);
    }
}

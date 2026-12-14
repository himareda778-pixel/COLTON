package com.colton.wifimeter;

import java.util.ArrayList;
import java.util.List;

/** Pure math for the speed test: median, jitter, and steady-state throughput. */
public final class SpeedMath {
    private SpeedMath() {}

    /** Samples taken while a transfer runs: elapsed ms and bytes transferred so far. */
    public static final class Sample {
        public final long ms;
        public final long bytes;
        public Sample(long ms, long bytes) { this.ms = ms; this.bytes = bytes; }
    }

    public static long median(long[] values) {
        if (values == null || values.length == 0) return -1;
        long[] copy = values.clone();
        java.util.Arrays.sort(copy);
        int n = copy.length;
        return (n % 2 == 1) ? copy[n / 2] : Math.round((copy[n / 2 - 1] + copy[n / 2]) / 2.0);
    }

    /** Mean absolute difference between consecutive latency samples. */
    public static long jitter(long[] values) {
        if (values == null || values.length < 2) return -1;
        long sum = 0;
        for (int i = 1; i < values.length; i++) sum += Math.abs(values[i] - values[i - 1]);
        return sum / (values.length - 1);
    }

    /**
     * Throughput over the window that starts at the first sample at or after {@code warmupMs}.
     * Dropping the warm-up keeps TCP slow start out of the number, which is what the label claims.
     */
    public static double steadyMbps(List<Sample> samples, long warmupMs) {
        if (samples == null || samples.size() < 2) return 0;
        int startIdx = -1;
        for (int i = 0; i < samples.size(); i++) {
            if (samples.get(i).ms >= warmupMs) { startIdx = i; break; }
        }
        if (startIdx < 0 || startIdx >= samples.size() - 1) startIdx = 0;
        Sample a = samples.get(startIdx);
        Sample b = samples.get(samples.size() - 1);
        long dt = b.ms - a.ms;
        long db = b.bytes - a.bytes;
        if (dt <= 0 || db <= 0) return 0;
        return Fmt.mbps(db, dt);
    }

    public static List<Sample> copy(List<Sample> in) {
        return new ArrayList<>(in);
    }
}

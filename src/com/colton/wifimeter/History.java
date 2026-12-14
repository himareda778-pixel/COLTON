package com.colton.wifimeter;

import java.util.ArrayList;
import java.util.List;

/** Speed-test history, stored as plain lines so it needs no JSON library and can be tested on a JVM. */
public final class History {
    public static final class Entry {
        public final long at;
        public final long latencyMs;
        public final long jitterMs;
        public final double downMbps;
        public final double upMbps;
        public final long bytesUsed;
        public final String server;
        public Entry(long at, long latencyMs, long jitterMs, double downMbps, double upMbps, long bytesUsed, String server) {
            this.at = at; this.latencyMs = latencyMs; this.jitterMs = jitterMs;
            this.downMbps = downMbps; this.upMbps = upMbps; this.bytesUsed = bytesUsed;
            this.server = server == null ? "" : server.replace("|", "/");
        }
        public String encode() {
            return at + "|" + latencyMs + "|" + jitterMs + "|" + downMbps + "|" + upMbps + "|" + bytesUsed + "|" + server;
        }
    }

    private final List<Entry> entries = new ArrayList<>();
    private static final int MAX = 50;

    public List<Entry> all() { return new ArrayList<>(entries); }
    public int size() { return entries.size(); }
    public Entry latest() { return entries.isEmpty() ? null : entries.get(entries.size() - 1); }
    public double bestDown() {
        double best = 0;
        for (Entry e : entries) best = Math.max(best, e.downMbps);
        return best;
    }
    public void add(Entry e) {
        entries.add(e);
        while (entries.size() > MAX) entries.remove(0);
    }

    public String encode() {
        StringBuilder sb = new StringBuilder();
        for (Entry e : entries) sb.append(e.encode()).append('\n');
        return sb.toString();
    }

    public static History decode(String blob) {
        History h = new History();
        if (blob == null) return h;
        for (String line : blob.split("\n")) {
            line = line.trim();
            if (line.isEmpty()) continue;
            String[] p = line.split("\\|", -1);
            if (p.length < 7) continue;
            try {
                h.add(new Entry(Long.parseLong(p[0]), Long.parseLong(p[1]), Long.parseLong(p[2]),
                        Double.parseDouble(p[3]), Double.parseDouble(p[4]), Long.parseLong(p[5]), p[6]));
            } catch (NumberFormatException ignored) {
                // a corrupt line is dropped instead of breaking the whole history
            }
        }
        return h;
    }
}

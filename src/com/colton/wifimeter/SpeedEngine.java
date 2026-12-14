package com.colton.wifimeter;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

import javax.net.ssl.HttpsURLConnection;

/**
 * Measures what it says it measures:
 *  - latency is the time to open a TCP connection (not ICMP, not a full request),
 *  - download and upload are sustained rates with the first 1.5 s dropped (no slow start),
 *  - the data figure is the payload bytes that actually crossed this connection.
 */
public final class SpeedEngine {
    public static final String HOST = "speed.cloudflare.com";
    private static final long WARMUP_MS = 1500;
    private static final long DOWN_BUDGET_MS = 9000;
    private static final long UP_BUDGET_MS = 7000;

    public interface Listener {
        void onPhase(String phase);
        void onLive(double mbps);
        void onDone(Result result);
        void onError(String message);
    }

    public static final class Result {
        public long latencyMs = -1;
        public long jitterMs = -1;
        public double downMbps;
        public double upMbps;
        public long bytesDown;
        public long bytesUp;
        public String server = "";
    }

    private volatile boolean cancelled;
    private volatile HttpsURLConnection active;

    public void cancel() {
        cancelled = true;
        HttpsURLConnection c = active;
        if (c != null) {
            try { c.disconnect(); } catch (Throwable ignored) { }
        }
    }

    public boolean isCancelled() { return cancelled; }

    public void start(final Listener listener) {
        cancelled = false;
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                try {
                    runTest(listener);
                } catch (Throwable t) {
                    if (!cancelled) listener.onError(String.valueOf(t));
                }
            }
        }, "colton-speed");
        t.setDaemon(true);
        t.start();
    }

    private void runTest(Listener l) throws Exception {
        Result r = new Result();
        r.server = serverInfo();

        l.onPhase(S.t("latency"));
        long[] samples = new long[6];
        for (int i = 0; i < samples.length; i++) {
            if (cancelled) return;
            samples[i] = tcpConnectMs();
            l.onLive(0);
        }
        long[] usable = new long[samples.length - 1];
        System.arraycopy(samples, 1, usable, 0, usable.length);
        r.latencyMs = SpeedMath.median(usable);
        r.jitterMs = SpeedMath.jitter(usable);

        if (cancelled) return;
        l.onPhase(S.t("download"));
        List<SpeedMath.Sample> down = new ArrayList<>();
        r.bytesDown = transfer(true, down, l);
        r.downMbps = SpeedMath.steadyMbps(down, WARMUP_MS);

        if (cancelled) return;
        l.onPhase(S.t("upload"));
        List<SpeedMath.Sample> up = new ArrayList<>();
        r.bytesUp = transfer(false, up, l);
        r.upMbps = SpeedMath.steadyMbps(up, WARMUP_MS);

        l.onPhase("");
        l.onLive(0);
        if (cancelled) return;
        l.onDone(r);
    }

    private long tcpConnectMs() {
        Socket s = new Socket();
        long t0 = System.nanoTime();
        try {
            s.connect(new InetSocketAddress(HOST, 443), 4000);
        } catch (Exception e) {
            AppLog.error(null, "Socket.connect(" + HOST + ":443)", String.valueOf(e));
            return -1;
        } finally {
            try { s.close(); } catch (Exception ignored) { }
        }
        return Math.max(0, (System.nanoTime() - t0) / 1_000_000L);
    }

    private String serverInfo() {
        HttpsURLConnection c = null;
        try {
            URL u = new URL("https://" + HOST + "/meta");
            c = (HttpsURLConnection) u.openConnection();
            c.setConnectTimeout(6000);
            c.setReadTimeout(6000);
            c.setRequestProperty("Accept", "application/json");
            if (c.getResponseCode() != 200) return HOST;
            InputStream in = c.getInputStream();
            StringBuilder sb = new StringBuilder();
            byte[] buf = new byte[2048];
            int n;
            while ((n = in.read(buf)) > 0 && sb.length() < 8192) sb.append(new String(buf, 0, n, "UTF-8"));
            in.close();
            String body = sb.toString();
            String colo = extract(body, "colo");
            String city = extract(body, "city");
            String where = city.isEmpty() ? colo : city + (colo.isEmpty() ? "" : " (" + colo + ")");
            return where.isEmpty() ? HOST : "Cloudflare " + where;
        } catch (Throwable t) {
            AppLog.note("server meta failed: " + t);
            return HOST;
        } finally {
            if (c != null) try { c.disconnect(); } catch (Throwable ignored) { }
        }
    }

    private static String extract(String json, String key) {
        int i = json.indexOf("\"" + key + "\"");
        if (i < 0) return "";
        int c = json.indexOf(':', i);
        if (c < 0) return "";
        int q1 = json.indexOf('"', c + 1);
        if (q1 < 0) return "";
        int q2 = json.indexOf('"', q1 + 1);
        if (q2 < 0) return "";
        return json.substring(q1 + 1, q2);
    }

    /**
     * Runs one direction of the transfer, sampling progress every ~150 ms.
     * @return payload bytes moved
     */
    private long transfer(boolean download, List<SpeedMath.Sample> samples, Listener l) throws Exception {
        HttpsURLConnection c;
        if (download) {
            URL u = new URL("https://" + HOST + "/__down?bytes=250000000");
            c = (HttpsURLConnection) u.openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(10000);
        } else {
            URL u = new URL("https://" + HOST + "/__up");
            c = (HttpsURLConnection) u.openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(10000);
            c.setDoOutput(true);
            c.setRequestMethod("POST");
            c.setFixedLengthStreamingMode(64L * 1024L * 1024L);
            c.setRequestProperty("Content-Type", "application/octet-stream");
        }
        c.setUseCaches(false);
        active = c;
        long t0 = System.currentTimeMillis();
        long moved = 0;
        long lastSample = 0;
        try {
            if (download) {
                InputStream in = c.getInputStream();
                byte[] buf = new byte[64 * 1024];
                int n;
                while (!cancelled) {
                    n = in.read(buf);
                    if (n < 0) break;
                    moved += n;
                    long t = System.currentTimeMillis() - t0;
                    if (t - lastSample >= 150) {
                        samples.add(new SpeedMath.Sample(t, moved));
                        lastSample = t;
                        if (t > WARMUP_MS) l.onLive(Fmt.mbps(moved, t));
                    }
                    if (t > DOWN_BUDGET_MS) break;
                }
                try { in.close(); } catch (Throwable ignored) { }
            } else {
                OutputStream out = c.getOutputStream();
                byte[] buf = new byte[64 * 1024];
                while (!cancelled) {
                    out.write(buf);
                    moved += buf.length;
                    long t = System.currentTimeMillis() - t0;
                    if (t - lastSample >= 150) {
                        samples.add(new SpeedMath.Sample(t, moved));
                        lastSample = t;
                        if (t > WARMUP_MS) l.onLive(Fmt.mbps(moved, t));
                    }
                    if (t > UP_BUDGET_MS) break;
                }
                try { out.flush(); out.close(); } catch (Throwable ignored) { }
                try { c.getResponseCode(); } catch (Throwable ignored) { }
            }
            samples.add(new SpeedMath.Sample(System.currentTimeMillis() - t0, moved));
        } finally {
            active = null;
            try { c.disconnect(); } catch (Throwable ignored) { }
        }
        return moved;
    }
}

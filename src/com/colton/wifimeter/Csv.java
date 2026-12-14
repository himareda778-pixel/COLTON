package com.colton.wifimeter;

import java.util.List;

/** CSV for the speed-test history. Pure text, no Android imports. */
public final class Csv {
    private Csv() {}

    public static String history(List<History.Entry> entries, boolean arabic) {
        StringBuilder sb = new StringBuilder();
        if (arabic) {
            sb.append("التاريخ,زمن الاتصال (ms),الاهتزاز (ms),التنزيل (Mbps),الرفع (Mbps),البيانات المستهلكة (bytes),الخادم\n");
        } else {
            sb.append("time,tcp_connect_ms,jitter_ms,download_mbps,upload_mbps,data_used_bytes,server\n");
        }
        for (History.Entry e : entries) {
            sb.append(Fmt.timeAndDate(e.at)).append(',')
              .append(e.latencyMs).append(',')
              .append(e.jitterMs).append(',')
              .append(String.format(java.util.Locale.US, "%.2f", e.downMbps)).append(',')
              .append(String.format(java.util.Locale.US, "%.2f", e.upMbps)).append(',')
              .append(e.bytesUsed).append(',')
              .append(quote(e.server)).append('\n');
        }
        return sb.toString();
    }

    public static String quote(String s) {
        if (s == null) return "";
        if (s.indexOf(',') < 0 && s.indexOf('"') < 0 && s.indexOf('\n') < 0) return s;
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }
}

package com.colton.wifimeter;

import android.content.Context;
import android.os.Build;

import java.util.ArrayList;
import java.util.List;

/** The in-app proof that each capability really works on this device, not just in theory. */
public final class SelfTest {

    public static final class Row {
        public final String label;
        public final boolean ok;
        public final String detail;
        public Row(String label, boolean ok, String detail) {
            this.label = label; this.ok = ok; this.detail = detail;
        }
    }

    private SelfTest() {}

    public static List<Row> run(Context c) {
        List<Row> rows = new ArrayList<>();
        boolean access = UsageEngine.hasUsageAccess(c);
        rows.add(new Row(S.t("selftest_usage_access"), access, access ? S.t("granted") : S.t("denied")));

        long dayStart = UsageModel.dayStart(System.currentTimeMillis());
        long now = System.currentTimeMillis();
        if (access) {
            try {
                long total = UsageEngine.deviceWifi(c, dayStart, now);
                rows.add(new Row(S.t("selftest_device_read"), true, Fmt.bytes(total)));
            } catch (Throwable t) {
                AppLog.error(c, "selfTest deviceWifi", String.valueOf(t));
                rows.add(new Row(S.t("selftest_device_read"), false, String.valueOf(t)));
            }
            try {
                List<UsageModel.AppRow> apps = UsageEngine.apps(c, dayStart, now);
                String detail = apps.isEmpty() ? S.t("no_data") : apps.get(0).label + " · " + Fmt.bytes(apps.get(0).bytes);
                rows.add(new Row(S.t("selftest_app_read"), true, detail));
            } catch (Throwable t) {
                AppLog.error(c, "selfTest apps", String.valueOf(t));
                rows.add(new Row(S.t("selftest_app_read"), false, String.valueOf(t)));
            }
            try {
                int slotMinutes = new Prefs(c).slotMinutes();
                List<long[]> slots = UsageModel.slots(dayStart, now, slotMinutes);
                long[] values = new long[slots.size()];
                for (int i = 0; i < slots.size(); i++) values[i] = UsageEngine.deviceWifi(c, slots.get(i)[0], slots.get(i)[1]);
                long slotSum = UsageModel.sum(values);
                long total = UsageEngine.deviceWifi(c, dayStart, now);
                long diff = Math.abs(total - slotSum);
                // the stats keep moving while we read, so a small difference is expected and reported, not hidden
                boolean ok = total == 0 ? slotSum == 0 : diff <= Math.max(64 * 1024, total / 100);
                rows.add(new Row(S.t("selftest_slots"), ok, Fmt.bytes(diff)));
            } catch (Throwable t) {
                AppLog.error(c, "selfTest slots", String.valueOf(t));
                rows.add(new Row(S.t("selftest_slots"), false, String.valueOf(t)));
            }
        }

        long t0 = System.currentTimeMillis();
        boolean reachable = false;
        String detail = "";
        try {
            java.net.Socket s = new java.net.Socket();
            s.connect(new java.net.InetSocketAddress(SpeedEngine.HOST, 443), 4000);
            s.close();
            reachable = true;
            detail = (System.currentTimeMillis() - t0) + " ms";
        } catch (Throwable t) {
            detail = String.valueOf(t);
            AppLog.error(c, "selfTest server", detail);
        }
        rows.add(new Row(S.t("selftest_server"), reachable, detail));

        boolean stored = new Prefs(c).selfCheck();
        rows.add(new Row(S.t("selftest_store"), stored, stored ? "Android " + Build.VERSION.RELEASE : S.t("failed")));
        return rows;
    }
}

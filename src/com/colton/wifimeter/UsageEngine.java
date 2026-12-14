package com.colton.wifimeter;

import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.app.usage.NetworkStats;
import android.app.usage.NetworkStatsManager;
import android.os.Build;
import android.os.Process;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads Wi-Fi usage from Android's own network statistics. The same source the system's
 * Settings screen uses, which is why the numbers are comparable with it.
 * Nothing here reports zero when the read failed: it throws or returns "unavailable" upstream.
 */
public final class UsageEngine {

    /** Everything the consumption screen shows for one day. */
    public static final class Snapshot {
        public final long dayStart;
        public final long deviceBytes;
        public final long[] slotBytes;
        public final List<long[]> slots;
        public final List<UsageModel.AppRow> apps;
        public final long at;
        public final boolean available;
        public final String problem;

        Snapshot(long dayStart, long deviceBytes, long[] slotBytes, List<long[]> slots,
                 List<UsageModel.AppRow> apps, long at, boolean available, String problem) {
            this.dayStart = dayStart;
            this.deviceBytes = deviceBytes;
            this.slotBytes = slotBytes;
            this.slots = slots;
            this.apps = apps;
            this.at = at;
            this.available = available;
            this.problem = problem;
        }
    }

    private static final Map<Long, Snapshot> cache = new LinkedHashMap<Long, Snapshot>() {
        @Override protected boolean removeEldestEntry(Map.Entry<Long, Snapshot> e) {
            return size() > 6;
        }
    };

    private UsageEngine() {}

    public static void clearCache() { synchronized (cache) { cache.clear(); } }

    public static Snapshot cached(long dayStart) {
        synchronized (cache) { return cache.get(dayStart); }
    }

    public static boolean hasUsageAccess(Context c) {
        AppOpsManager ops = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
        if (ops == null) return false;
        int mode;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName());
            } else {
                mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName());
            }
        } catch (Throwable t) {
            AppLog.error(c, "AppOpsManager.checkOpNoThrow(GET_USAGE_STATS)", String.valueOf(t));
            return false;
        }
        if (mode == AppOpsManager.MODE_DEFAULT) {
            return c.checkCallingOrSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    public static void openUsageAccess(Context c) {
        try {
            Intent i = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Throwable t) {
            AppLog.error(c, "startActivity(ACTION_USAGE_ACCESS_SETTINGS)", String.valueOf(t));
        }
    }

    private static NetworkStatsManager nsm(Context c) {
        return (NetworkStatsManager) c.getSystemService(Context.NETWORK_STATS_SERVICE);
    }

    /** Total Wi-Fi bytes for the whole device in [from, to). */
    public static long deviceWifi(Context c, long from, long to) throws Exception {
        if (to <= from) return 0;
        NetworkStatsManager m = nsm(c);
        if (m == null) throw new IllegalStateException("NetworkStatsManager unavailable");
        NetworkStats.Bucket b = m.querySummaryForDevice(ConnectivityManager.TYPE_WIFI, null, from, to);
        if (b == null) return 0;
        return b.getRxBytes() + b.getTxBytes();
    }

    /** Wi-Fi bytes for one uid in [from, to). */
    public static long uidWifi(Context c, long from, long to, int uid) throws Exception {
        if (to <= from) return 0;
        NetworkStatsManager m = nsm(c);
        if (m == null) throw new IllegalStateException("NetworkStatsManager unavailable");
        NetworkStats stats = m.queryDetailsForUid(ConnectivityManager.TYPE_WIFI, null, from, to, uid);
        if (stats == null) return 0;
        long total = 0;
        try {
            NetworkStats.Bucket b = new NetworkStats.Bucket();
            while (stats.hasNextBucket()) {
                stats.getNextBucket(b);
                total += b.getRxBytes() + b.getTxBytes();
            }
        } finally {
            stats.close();
        }
        return total;
    }

    /** Reads one day and caches it. {@code endExclusive} is now, or the end of the day if it is past. */
    public static Snapshot load(Context c, long dayStart, long endExclusive, int slotMinutes) {
        long now = System.currentTimeMillis();
        long end = Math.min(endExclusive, now);
        List<long[]> slots = UsageModel.slots(dayStart, Math.max(end, dayStart + 1), slotMinutes);
        if (!hasUsageAccess(c)) {
            Snapshot s = new Snapshot(dayStart, -1, new long[0], slots, new ArrayList<UsageModel.AppRow>(),
                    now, false, S.t("perm_title"));
            synchronized (cache) { cache.put(dayStart, s); }
            return s;
        }
        try {
            long total = deviceWifi(c, dayStart, end);
            long[] values = new long[slots.size()];
            for (int i = 0; i < slots.size(); i++) {
                values[i] = deviceWifi(c, slots.get(i)[0], slots.get(i)[1]);
            }
            List<UsageModel.AppRow> apps = apps(c, dayStart, end);
            Snapshot s = new Snapshot(dayStart, total, values, slots, apps, now, true, "");
            synchronized (cache) { cache.put(dayStart, s); }
            return s;
        } catch (SecurityException se) {
            AppLog.error(c, "NetworkStatsManager.query (usage access revoked?)", String.valueOf(se));
            Snapshot s = new Snapshot(dayStart, -1, new long[0], slots, new ArrayList<UsageModel.AppRow>(),
                    now, false, S.t("perm_title"));
            synchronized (cache) { cache.put(dayStart, s); }
            return s;
        } catch (Throwable t) {
            AppLog.error(c, "NetworkStatsManager.query", String.valueOf(t));
            Snapshot s = new Snapshot(dayStart, -1, new long[0], slots, new ArrayList<UsageModel.AppRow>(),
                    now, false, String.valueOf(t));
            synchronized (cache) { cache.put(dayStart, s); }
            return s;
        }
    }

    /** Per-app Wi-Fi usage for the window, grouped by uid (shared uids are merged). */
    public static List<UsageModel.AppRow> apps(Context c, long from, long to) {
        PackageManager pm = c.getPackageManager();
        Map<Integer, String> labelByUid = new LinkedHashMap<>();
        List<ApplicationInfo> installed;
        try {
            installed = pm.getInstalledApplications(0);
        } catch (Throwable t) {
            AppLog.error(c, "PackageManager.getInstalledApplications", String.valueOf(t));
            installed = new ArrayList<>();
        }
        for (ApplicationInfo ai : installed) {
            if (ai.uid < 10000) continue; // system uids are shared by the framework, not per app
            if (labelByUid.containsKey(ai.uid)) continue;
            String label;
            try {
                label = String.valueOf(ai.loadLabel(pm));
            } catch (Throwable t) {
                label = ai.packageName;
            }
            labelByUid.put(ai.uid, label);
        }
        List<UsageModel.AppRow> rows = new ArrayList<>();
        for (Map.Entry<Integer, String> e : labelByUid.entrySet()) {
            try {
                long b = uidWifi(c, from, to, e.getKey());
                if (b > 0) rows.add(new UsageModel.AppRow(e.getValue(), b, e.getKey()));
            } catch (Throwable t) {
                AppLog.error(c, "queryDetailsForUid(uid=" + e.getKey() + ")", String.valueOf(t));
            }
        }
        java.util.Collections.sort(rows);
        return rows;
    }
}

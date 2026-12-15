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

    /** Draws the real background twice, one second apart, and counts pixels that moved. */
    private static Row backgroundMotion() {
        try {
            AnimatedBackground bg = new AnimatedBackground();
            bg.setBounds(0, 0, 240, 480);
            bg.setVisible(true, true);
            android.graphics.Bitmap first = android.graphics.Bitmap.createBitmap(240, 480, android.graphics.Bitmap.Config.ARGB_8888);
            bg.draw(new android.graphics.Canvas(first));
            Thread.sleep(1100);
            android.graphics.Bitmap second = android.graphics.Bitmap.createBitmap(240, 480, android.graphics.Bitmap.Config.ARGB_8888);
            bg.draw(new android.graphics.Canvas(second));
            bg.setVisible(false, false);
            int changed = 0;
            for (int y = 0; y < 480; y += 8) {
                for (int x = 0; x < 240; x += 8) {
                    if (first.getPixel(x, y) != second.getPixel(x, y)) changed++;
                }
            }
            first.recycle();
            second.recycle();
            return new Row(S.t("selftest_motion"), changed > 0,
                    changed > 0 ? changed + " " + S.t("px_changed") : S.t("static"));
        } catch (Throwable t) {
            return new Row(S.t("selftest_motion"), false, String.valueOf(t));
        }
    }

    /** A glass card over a dark base must lighten it and stay translucent. */
    private static Row glassSurface() {
        try {
            android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(200, 200, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas canvas = new android.graphics.Canvas(bmp);
            android.graphics.Paint base = new android.graphics.Paint();
            base.setColor(0xFF102030);
            canvas.drawRect(0, 0, 200, 200, base);
            int before = bmp.getPixel(100, 100);
            GlassDrawable glass = new GlassDrawable(20, false);
            glass.setBounds(0, 0, 200, 200);
            glass.draw(canvas);
            int after = bmp.getPixel(100, 100);
            bmp.recycle();
            int lumBefore = android.graphics.Color.red(before) + android.graphics.Color.green(before) + android.graphics.Color.blue(before);
            int lumAfter = android.graphics.Color.red(after) + android.graphics.Color.green(after) + android.graphics.Color.blue(after);
            boolean lighter = lumAfter > lumBefore;
            boolean translucent = lumAfter < 760;
            return new Row(S.t("selftest_glass"), lighter && translucent,
                    lighter && translucent ? S.t("translucent") : (lighter ? "opaque" : S.t("failed")));
        } catch (Throwable t) {
            return new Row(S.t("selftest_glass"), false, String.valueOf(t));
        }
    }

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

        rows.add(backgroundMotion());
        rows.add(glassSurface());
        return rows;
    }
}

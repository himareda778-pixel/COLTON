package com.colton.wifimeter;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

/**
 * The last errors and failed calls, kept in memory and mirrored into prefs so the status screen
 * can show them after a restart. Nothing personal is written here.
 */
public final class AppLog {
    private AppLog() {}

    private static final int MAX = 40;
    private static final List<String> events = new ArrayList<>();
    private static String lastError = "";
    private static String lastFailedCall = "";

    public static synchronized void note(String what) {
        events.add(Fmt.timeAndDate(System.currentTimeMillis()) + "  " + what);
        while (events.size() > MAX) events.remove(0);
    }

    public static synchronized void error(Context ctx, String call, String message) {
        String line = call + ": " + message;
        lastFailedCall = call;
        lastError = line;
        note("FAIL " + line);
        if (ctx != null) {
            Prefs p = new Prefs(ctx);
            p.setLastError(line);
            p.setLastFailedCall(call);
        }
    }

    public static synchronized String lastError(Context ctx) {
        if (!lastError.isEmpty()) return lastError;
        return ctx == null ? "" : new Prefs(ctx).lastError();
    }

    public static synchronized String lastFailedCall(Context ctx) {
        if (!lastFailedCall.isEmpty()) return lastFailedCall;
        return ctx == null ? "" : new Prefs(ctx).lastFailedCall();
    }

    public static synchronized List<String> events() { return new ArrayList<>(events); }
}

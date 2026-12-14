import com.colton.wifimeter.Csv;
import com.colton.wifimeter.Fmt;
import com.colton.wifimeter.History;
import com.colton.wifimeter.SpeedMath;
import com.colton.wifimeter.UsageModel;

import java.util.ArrayList;
import java.util.List;

/** Plain-JVM checks for the pure logic. No framework, no device. */
public final class TestMain {
    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, boolean ok, String detail) {
        if (ok) { passed++; }
        else { failed++; System.out.println("FAIL " + name + "  " + detail); }
    }

    private static void eq(String name, Object expected, Object actual) {
        check(name, String.valueOf(expected).equals(String.valueOf(actual)),
                "expected=" + expected + " actual=" + actual);
    }

    public static void main(String[] args) {
        eq("1024 bytes", "1.00 KB", Fmt.bytes(1024));
        eq("1 MB", "1.00 MB", Fmt.bytes(1024L * 1024L));
        eq("1.5 GB", "1.50 GB", Fmt.bytes((long) (1.5 * 1024 * 1024 * 1024)));
        eq("10 GB", "10.0 GB", Fmt.bytes(10L * 1024 * 1024 * 1024));
        eq("no 1000 base", "954 MB", Fmt.bytes(1000L * 1000L * 1000L));
        eq("negative", "—", Fmt.split(-1)[0]);

        eq("mbps", "8.00", Fmt.mbpsText(Fmt.mbps(1_000_000, 1000)));
        eq("median odd", 20L, SpeedMath.median(new long[]{10, 30, 20}));
        eq("median even", 25L, SpeedMath.median(new long[]{10, 40, 20, 30}));
        eq("jitter", 10L, SpeedMath.jitter(new long[]{10, 20, 10, 20}));
        eq("jitter single", -1L, SpeedMath.jitter(new long[]{10}));

        List<SpeedMath.Sample> samples = new ArrayList<>();
        samples.add(new SpeedMath.Sample(0, 0));
        samples.add(new SpeedMath.Sample(500, 1_000_000));
        samples.add(new SpeedMath.Sample(1500, 3_000_000));
        samples.add(new SpeedMath.Sample(2500, 13_000_000));
        double steady = SpeedMath.steadyMbps(samples, 1500);
        check("steady excludes warmup", Math.abs(steady - 80.0) < 0.5, "got " + steady);
        double naive = Fmt.mbps(13_000_000, 2500);
        check("naive differs", Math.abs(naive - 80.0) > 1.0, "naive=" + naive);
        eq("steady empty", 0.0, SpeedMath.steadyMbps(new ArrayList<SpeedMath.Sample>(), 1500));

        long day = UsageModel.dayStart(System.currentTimeMillis());
        List<long[]> six = UsageModel.slots(day, day + 24 * 3600_000L, 360);
        eq("6h slots per day", 4, six.size());
        long span = 0;
        for (long[] s : six) span += s[1] - s[0];
        eq("slots tile the day", 24 * 3600_000L, span);
        eq("slots contiguous", true, six.get(1)[0] == six.get(0)[1]);
        List<long[]> hours = UsageModel.slots(day, day + 3 * 3600_000L, 60);
        eq("partial day", 3, hours.size());
        eq("sum", 30L, UsageModel.sum(new long[]{10, 20}));
        eq("heaviest", 1, UsageModel.heaviest(new long[]{5, 9, 2}));
        eq("heaviest none", -1, UsageModel.heaviest(new long[]{0, 0}));
        eq("share", "25%", UsageModel.percent(25, 100));
        eq("share zero total", "—", UsageModel.percent(5, 0));

        History h = new History();
        h.add(new History.Entry(1000L, 12, 3, 55.5, 12.25, 123456, "Cloudflare Cairo (CAI)"));
        History back = History.decode(h.encode());
        eq("history roundtrip", 1, back.size());
        eq("history fields", 55.5, back.latest().downMbps);
        eq("history server", "Cloudflare Cairo (CAI)", back.latest().server);
        History corrupt = History.decode("garbage\n1000|1|2|3|4|5|srv\n");
        eq("corrupt line dropped", 1, corrupt.size());
        eq("best", 55.5, h.bestDown());
        History cap = new History();
        for (int i = 0; i < 80; i++) cap.add(new History.Entry(i, 1, 1, i, 1, 1, "s"));
        eq("history cap", 50, cap.size());

        String csv = Csv.history(h.all(), false);
        eq("csv header", true, csv.startsWith("time,tcp_connect_ms,jitter_ms,download_mbps,upload_mbps,data_used_bytes,server"));
        eq("csv lines", 2, csv.trim().split("\n").length);
        eq("csv escape", "\"a,b\"", Csv.quote("a,b"));
        eq("csv plain", "ab", Csv.quote("ab"));

        java.util.Calendar cal = java.util.Calendar.getInstance(); cal.setTimeInMillis(day);
        eq("dayStart hour", 0, cal.get(java.util.Calendar.HOUR_OF_DAY));
        eq("dayStart minute", 0, cal.get(java.util.Calendar.MINUTE));
        eq("shift back", -24 * 3600_000L, UsageModel.shiftDay(day, -1) - day);

        System.out.println("passed=" + passed + " failed=" + failed);
        if (failed > 0) System.exit(1);
    }
}

package com.colton.wifimeter;

import java.util.HashMap;

/** Two-language UI text. Arabic is Modern Standard Arabic, as the user asked (2026-11-22). */
public final class S {
    private S() {}

    public static boolean ar = true;

    private static final HashMap<String, String[]> M = new HashMap<>();

    private static void p(String k, String a, String e) { M.put(k, new String[]{a, e}); }

    public static String t(String k) {
        String[] v = M.get(k);
        if (v == null) return k;
        return ar ? v[0] : v[1];
    }

    public static String t(String k, String arg) {
        return t(k).replace("$1", arg);
    }

    static {
        p("app_name", "COLTON", "COLTON");
        p("subtitle", "مقياس الواي فاي", "WIFI METER");
        p("nav_usage", "الاستهلاك", "Usage");
        p("nav_speed", "السرعة", "Speed");
        p("nav_monitor", "المراقبة", "Live");
        p("nav_status", "الحالة", "Status");
        p("menu", "القائمة", "Menu");
        p("close", "إغلاق", "Close");

        p("today", "اليوم", "Today");
        p("yesterday", "أمس", "Yesterday");
        p("prev_day", "اليوم السابق", "Previous day");
        p("next_day", "اليوم التالي", "Next day");
        p("total_wifi", "إجمالي استهلاك الواي فاي", "Wi-Fi data used");
        p("source_line", "المصدر: إحصاءات الشبكة في أندرويد، واي فاي هذا الجهاز فقط.", "Source: Android network stats, this phone's Wi-Fi only.");
        p("perm_title", "صلاحية الوصول إلى استخدام التطبيقات مطلوبة", "Usage access permission is required");
        p("perm_body", "بدونها لا يستطيع التطبيق قراءة استهلاك التطبيقات الأخرى، وستظهر الأرقام «غير متاح» وليس صفرًا.", "Without it the app cannot read other apps' usage. Numbers show as unavailable, never as zero.");
        p("perm_button", "فتح إعدادات الصلاحية", "Open permission settings");
        p("unavailable", "غير متاح", "Unavailable");
        p("slots_title", "توزيع اليوم", "Today's distribution");
        p("slot_length", "طول الفترة", "Slot length");
        p("hours", "ساعات", "hours");
        p("hour_one", "ساعة", "hour");
        p("top_slot", "الأكثر استهلاكًا", "Heaviest");
        p("apps_title", "استهلاك التطبيقات", "Apps");
        p("apps_note", "القيم واي فاي فقط، بوحدة 1024. التطبيقات التي تشترك في معرّف واحد تُجمع معًا، ومعرّفات النظام لا تظهر هنا لكنها محسوبة في الإجمالي.", "Wi-Fi only, 1024-based units. Apps sharing one uid are merged; system uids are not listed here but are counted in the total.");
        p("show_more", "عرض المزيد", "Show more");
        p("refresh", "تحديث", "Refresh");
        p("updated_at", "آخر تحديث", "Updated");
        p("reading", "جارٍ القراءة…", "Reading…");
        p("no_data", "لا توجد بيانات لهذا اليوم بعد.", "No data for this day yet.");
        p("slot_mismatch", "فرق بين مجموع الفترات والإجمالي: $1 (تحديث الإحصاءات أثناء القراءة).", "Slots differ from the total by $1 (stats changed while reading).");

        p("start_test", "ابدأ الاختبار", "Start test");
        p("stop_test", "إيقاف", "Stop");
        p("testing", "جارٍ القياس…", "Measuring…");
        p("latency", "زمن الاتصال (TCP)", "TCP connect");
        p("jitter", "الاهتزاز", "Jitter");
        p("download", "التنزيل", "Download");
        p("upload", "الرفع", "Upload");
        p("data_used", "البيانات المستهلكة", "Data used");
        p("server", "الخادم", "Server");
        p("what_measures", "ما الذي يقيسه كل رقم", "What each number measures");
        p("explain_latency", "زمن الاتصال: الزمن اللازم لفتح اتصال TCP بالخادم، متوسط ست محاولات بعد استبعاد الأولى. ليس ICMP ping.", "TCP connect: time to open a TCP connection to the server, median of six attempts after dropping the first. Not ICMP ping.");
        p("explain_down", "التنزيل: متوسط السرعة بعد استبعاد أول ١٫٥ ثانية من القراءة، حتى لا تدخل بداية الاتصال البطيئة في الرقم.", "Download: sustained speed after the first 1.5 s are dropped, so TCP slow start is not counted.");
        p("explain_up", "الرفع: الطريقة نفسها مع إرسال بيانات إلى الخادم.", "Upload: the same method, sending data to the server.");
        p("explain_data", "البيانات المستهلكة: البايتات التي مرّت في هذا الاختبار فعليًا، محسوبة من الاتصال نفسه.", "Data used: the bytes that actually crossed the wire in this test, counted from the connection itself.");
        p("history_title", "سجل الاختبارات", "Test history");
        p("export_csv", "تصدير CSV", "Export CSV");
        p("share_report", "مشاركة التقرير", "Share report");
        p("no_history", "لا توجد اختبارات محفوظة بعد.", "No saved tests yet.");
        p("best_down", "أفضل تنزيل مسجل: $1", "Best download so far: $1");

        p("monitor_rate", "السرعة الآن", "Rate now");
        p("monitor_note", "من إحصاءات النظام، تُقرأ كل ثانية. قد تتأخر القراءة ثوانٍ. المراقبة تعمل أثناء فتح هذه الشاشة فقط.", "Read from system stats once a second. Readings can lag by a few seconds. Monitoring runs only while this screen is open.");

        p("version", "الإصدار", "Version");
        p("android_version", "أندرويد", "Android");
        p("device", "الجهاز", "Device");
        p("usage_access", "صلاحية الوصول للاستخدام", "Usage access");
        p("granted", "ممنوح", "Granted");
        p("denied", "غير ممنوح", "Not granted");
        p("stats_read", "قراءة إحصاءات الشبكة", "Network stats read");
        p("ok", "يعمل", "OK");
        p("failed", "فشل", "Failed");
        p("last_error", "آخر خطأ", "Last error");
        p("last_failed_call", "آخر نداء فشل", "Last failed call");
        p("none", "لا يوجد", "None");
        p("self_test", "الاختبار الذاتي", "Self test");
        p("run_self_test", "تشغيل الاختبار الذاتي", "Run self test");
        p("data_sources", "مصادر البيانات", "Data sources");
        p("data_sources_body", "الاستهلاك: NetworkStatsManager من أندرويد، واي فاي هذا الجهاز، وليس الراوتر. السرعة: اتصال مباشر بخادم Cloudflare.", "Usage: Android's NetworkStatsManager, this phone's Wi-Fi, not the router. Speed: a direct connection to a Cloudflare server.");
        p("not_run", "لم يُشغَّل بعد", "Not run yet");
        p("selftest_usage_access", "الوصول إلى إحصاءات الاستخدام", "Usage stats access");
        p("selftest_device_read", "قراءة إجمالي الجهاز", "Device total read");
        p("selftest_app_read", "قراءة استهلاك تطبيق", "Per-app read");
        p("selftest_slots", "حساب الفترات يساوي الإجمالي", "Slots add up to the total");
        p("selftest_server", "الوصول إلى خادم القياس", "Measurement server reachable");
        p("selftest_store", "كتابة الإعدادات وقراءتها", "Settings write and read");
        p("selftest_motion", "حركة الخلفية", "Background motion");
        p("selftest_glass", "الطابع الزجاجي", "Glass surfaces");
        p("px_changed", "نقطة تغيّرت", "pixels changed");
        p("static", "ساكنة", "static");
        p("translucent", "شفافة", "translucent");

        p("theme_title", "المظهر", "Theme");
        p("theme_light", "نهاري", "Light");
        p("theme_dark", "ليلي", "Dark");
        p("language", "اللغة", "Language");
        p("about", "حول", "About");
        p("about_body", "COLTON يقيس واي فاي هذا الجهاز: استهلاك التطبيقات وسرعة الاتصال. بلا إعلانات، بلا تتبّع، بلا أذونات زائدة.", "COLTON measures this phone's Wi-Fi: per-app usage and connection speed. No ads, no tracking, no extra permissions.");
        p("units_note", "الوحدات: ١ ك.ب = ١٠٢٤ بايت، دائمًا.", "Units: 1 KB = 1024 bytes, always.");
        p("source_tag", "المصدر", "Source");
        p("cancel", "إلغاء", "Cancel");
        p("saved", "تم الحفظ", "Saved");
        p("share_failed", "تعذّرت المشاركة", "Sharing failed");
        p("about_title", "حول التطبيق", "About");
        p("made_by", "إعداد وتطوير: إبراهيم رضا", "Made by Ibrahim Reda");
        p("releases_link", "صفحة الإصدارات", "Releases");
        p("source_link", "الشيفرة المصدرية", "Source code");
        p("links_note", "اضغط على الرابط لفتحه في المتصفح.", "Tap a link to open it in the browser.");
    }
}

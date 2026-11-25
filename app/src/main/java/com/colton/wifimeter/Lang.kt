package com.colton.wifimeter

import android.content.Context
import android.view.View

/** لغة الواجهة المحفوظة: عربية (الافتراضية) أو إنجليزية. T تُحمَّل منها عند فتح النشاط. */
object Lang {
    private const val KEY = "lang_en"
    fun isEn(ctx: Context) = ctx.getSharedPreferences("colton", Context.MODE_PRIVATE).getBoolean(KEY, false)
    fun setEn(ctx: Context, en: Boolean) { ctx.getSharedPreferences("colton", Context.MODE_PRIVATE).edit().putBoolean(KEY, en).apply() }
    fun dir() = if (T.en) View.LAYOUT_DIRECTION_LTR else View.LAYOUT_DIRECTION_RTL
    fun textDir() = if (T.en) View.TEXT_DIRECTION_LTR else View.TEXT_DIRECTION_RTL
}

/** كل نصوص الواجهة بالعربية الفصحى والإنجليزية. T.en يتغير فقط مع إعادة إنشاء النشاط. */
object T {
    var en = false
    fun load(ctx: Context) { en = Lang.isEn(ctx) }
    private fun p(ar: String, en: String) = if (T.en) en else ar
    fun t(ar: String, en: String) = if (T.en) en else ar

    // شريط التنقل والعناوين
    val home get() = p("الرئيسية", "Home")
    val usage get() = p("الاستهلاك", "Usage")
    val speed get() = p("السرعة", "Speed")
    val settings get() = p("الإعدادات", "Settings")
    val dayDetails get() = p("تفاصيل اليوم", "Day details")
    val hourDetails get() = p("تفاصيل الساعة", "Hour details")
    val speedTest get() = p("اختبار السرعة", "Speed test")
    val readings get() = p("قراءات اليوم من النظام", "Today's system readings")

    // الشريط العلوي والقائمة
    val back get() = p("رجوع", "Back")
    val themesMenu get() = p("قائمة السمات", "Themes menu")
    val themes get() = p("السمات", "Themes")
    val toLight get() = p("التبديل إلى الوضع الفاتح", "Switch to light mode")
    val toDark get() = p("التبديل إلى الوضع الداكن", "Switch to dark mode")
    val toEnglish get() = p("التبديل إلى الإنجليزية", "Switch to English")
    val toArabic get() = p("التبديل إلى العربية", "Switch to Arabic")
    val reading get() = p("جاري القراءة…", "Reading…")
    val notStarted get() = p("لم يبدأ بعد", "Not started yet")

    // بطاقة الصلاحية
    val accessTitle get() = p("يلزم منح صلاحية «الوصول إلى بيانات الاستخدام»", "Usage data access is required")
    val accessBody get() = p("لا يسمح نظام أندرويد لأي تطبيق بقراءة استهلاك الواي فاي دونها. افتح الإعدادات، وابحث عن COLTON، وفعّل الصلاحية، ثم عد إلى التطبيق.", "Android does not let any app read Wi-Fi usage without it. Open Settings, find COLTON, grant the permission, then come back.")
    val accessBtn get() = p("فتح الإعدادات", "Open Settings")

    // الرئيسية
    val homeToday get() = p("استهلاك الواي فاي اليوم", "Today's Wi-Fi usage")
    val homeNoRecord get() = p("لا يوجد سجل لليوم في النظام", "No system record for today")
    fun ofGoal(g: String) = p("من هدفك $g", "of your $g goal")
    val weekTotal get() = p("إجمالي الأسبوع (من السبت)", "Week total (from Saturday)")
    fun lastHour(r: String) = p("آخر ساعة مسجلة $r", "Last recorded hour $r")
    val todayByHour get() = p("اليوم بحسب الساعة", "Today by hour")
    val thisWeek get() = p("هذا الأسبوع", "This week")
    val dayDetailsByHour get() = p("تفاصيل اليوم بحسب الساعة", "Today's details by hour")

    // الاستهلاك
    val month get() = p("الشهر", "Month")
    val week get() = p("الأسبوع", "Week")
    val weekdaysShort get() = if (en) listOf("Sat", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri") else listOf("سبت", "أحد", "اثنين", "ثلاثاء", "أربعاء", "خميس", "جمعة")
    fun daysSum(x: String) = p("مجموع الأيام $x", "Sum of days $x")
    val noMonthData get() = p("لا توجد بيانات مسجلة لهذا الشهر", "No recorded data for this month")
    fun monthWhole(x: String, y: String) = p("الشهر كاملًا $x · الفرق $y (تقريب النظام)", "Whole month $x · difference $y (system approximation)")
    val noWeekData get() = p("لا توجد بيانات مسجلة لهذا الأسبوع", "No recorded data for this week")
    fun weekDaysSum(x: String) = p("مجموع أيام الأسبوع $x", "Sum of week days $x")
    fun weekWhole(x: String, y: String) = p("الأسبوع كاملًا: $x · الفرق $y", "Whole week: $x · difference $y")

    // اليوم
    val toggleView get() = p("تبديل العرض: أعمدة / خط", "Toggle view: bars / line")
    val prevDay get() = p("اليوم السابق", "Previous day")
    val nextDay get() = p("اليوم التالي", "Next day")
    fun dayTotal(x: String) = p("إجمالي اليوم $x", "Day total $x")
    val noDayData get() = p("لا توجد بيانات مسجلة لهذا اليوم", "No recorded data for this day")
    val noteUnavailable get() = p("«—» تعني أن النظام لم يسجل الفترة (وليست صفرًا). ", "\"—\" means the system did not record the period (not zero). ")
    val noteCoarse get() = p("تقسيم الساعات تقريبي لأن النظام يجمّع السجل في فترات أطول من ساعة.", "Hour split is approximate because the system aggregates records in periods longer than an hour.")
    val noteSumOk get() = p("مجموع الساعات يساوي إجمالي اليوم", "The sum of hours equals the day total")
    val inProgress get() = p(" (جارية)", " (in progress)")
    val partialMark get() = p(" (جزئي)", " (partial)")

    // الساعة
    val stateRecorded get() = p("مسجلة من النظام", "Recorded by the system")
    val stateCurrent get() = p("الساعة جارية، والرقم حتى اللحظة", "Hour in progress, figure up to now")
    val stateFuture get() = p("لم تبدأ هذه الساعة بعد", "This hour has not started yet")
    val stateUnavailable get() = p("لم يسجل النظام هذه الساعة (غير متاح، وليس صفرًا)", "The system did not record this hour (unavailable, not zero)")
    val stateNoAccess get() = p("يلزم منح صلاحية الوصول إلى بيانات الاستخدام", "Usage access permission is required")
    fun pctOfDay(x: Int) = p("$x% من استهلاك اليوم", "$x% of today's usage")
    val hourPosTitle get() = p("موضع هذه الساعة في اليوم", "This hour within the day")
    val hourExplainer get() = p("هذا الرقم هو الفرق بين قراءتين من سجل النظام عند حدّي الساعة. إذا جمّع النظام الفترة في سجل أطول من ساعة، يُوزَّع الرقم بالتناسب ويُعلَّم بالرمز ≈. لا يتوفر تفصيل بالدقيقة.", "This figure is the difference between two system-record readings at the hour bounds. If the system aggregates the period in a bucket longer than an hour, the figure is split proportionally and marked ≈. Per-minute detail is not available.")
    val prevHour get() = p("الساعة السابقة", "Previous hour")
    val nextHour get() = p("الساعة التالية", "Next hour")

    // السرعة
    val ready get() = p("جاهز", "Ready")
    val statusWifi get() = p("الجهاز متصل بالواي فاي. الاستهلاك المقدَّر للاختبار حتى نحو 260 ميجابايت على الخطوط السريعة (تقدير وليس حدًّا مضمونًا).", "The device is on Wi-Fi. Estimated test usage is up to about 260 MB on fast links (an estimate, not a guaranteed cap).")
    val statusMobile get() = p("الجهاز غير متصل بالواي فاي، وسيستهلك الاختبار من باقة الجوال (حتى نحو 260 ميجابايت تقديريًا).", "The device is not on Wi-Fi; the test will use mobile data (up to about 260 MB, estimated).")
    val rowPing get() = p("أقل زمن استجابة HTTP", "Lowest HTTP response time")
    val rowDown get() = p("التنزيل", "Download")
    val rowUp get() = p("الرفع", "Upload")
    val noTestYet get() = p("لم يُجرَ أي اختبار بعد", "No test run yet")
    val lastTestPrefix get() = p("آخر اختبار أُجري: ", "Last test run: ")
    val testing get() = p("جاري الاختبار…", "Testing…")
    val retest get() = p("أعد الاختبار", "Run again")
    val retry get() = p("أعد المحاولة", "Try again")
    val testDone get() = p("انتهى الاختبار", "Test finished")
    val testFailed get() = p("فشل الاختبار. تحقق من الاتصال بالإنترنت", "Test failed. Check your internet connection")
    val failed get() = p("فشل", "Failed")
    val httpResp get() = p("استجابة HTTP", "HTTP response")
    val downPhase get() = p("تنزيل (ميغابت/ث)", "Download (Mbps)")
    val upPhase get() = p("رفع (ميغابت/ث)", "Upload (Mbps)")
    fun msVal(ms: Long) = p("$ms مللي ثانية", "$ms ms")
    fun mbpsVal(v: Float) = p("%.1f ميغابت/ث".format(v), "%.1f Mbps".format(v))
    fun lastTestStamp(stamp: String, down: Float, up: Float) = p("$stamp · تنزيل %.1f / رفع %.1f ميغابت/ث".format(down, up), "$stamp · down %.1f / up %.1f Mbps".format(down, up))
    val startTest get() = p("ابدأ الاختبار", "Start test")
    val mobileDialog get() = p("الجهاز غير متصل بالواي فاي. سيستهلك الاختبار من باقة الجوال حتى نحو 260 ميجابايت تقديريًا. هل تريد المتابعة؟", "The device is not on Wi-Fi. The test will use up to about 260 MB of mobile data (estimated). Continue?")
    val continueBtn get() = p("متابعة", "Continue")
    val cancelBtn get() = p("إلغاء", "Cancel")

    // الإعدادات
    val appearance get() = p("المظهر", "Appearance")
    val dark get() = p("داكن", "Dark")
    val light get() = p("فاتح", "Light")
    val motion get() = p("الحركة", "Motion")
    val motionSw get() = p("تحريك الحلقة والفقاعات", "Animate ring and bubbles")
    val goalTitle get() = p("هدف الاستهلاك اليومي", "Daily usage goal")
    fun goalLabel(gb: Long) = p("$gb غيغابايت", "$gb GB")
    val language get() = p("اللغة", "Language")
    val accuracy get() = p("الدقة والصلاحيات", "Accuracy and permissions")
    val usagePerm get() = p("صلاحية بيانات الاستخدام", "Usage data permission")
    val granted get() = p("مفعّلة", "Granted")
    val notGranted get() = p("غير مفعّلة", "Not granted")
    val openPermSettings get() = p("فتح إعدادات الصلاحية", "Open permission settings")

    // شاشة التحقق
    val grantFirst get() = p("فعّل صلاحية بيانات الاستخدام أولًا.", "Grant the usage data permission first.")
    val rSingle get() = p("استعلام واحد منذ بداية اليوم", "Single query since start of day")
    val rSumHours get() = p("مجموع ساعات اليوم", "Sum of today's hours")
    val rFirst get() = p("أول تسجيل لدى النظام", "First system record")
    val rBucket get() = p("أطول فترة تجميع في سجل النظام", "Longest aggregation bucket in system records")
    val minute get() = p("دقيقة", "min")
    val rAndroid get() = p("إصدار أندرويد", "Android version")
    val rTz get() = p("المنطقة الزمنية", "Time zone")
    val last7Header get() = p("آخر 7 أيام: استعلام واحد لليوم الكامل مقابل مجموع الساعات (بالبايت)", "Last 7 days: one whole-day query vs sum of hours (bytes)")
    val copyBtn get() = p("نسخ القراءات كنص", "Copy readings as text")
    val copied get() = p("تم النسخ", "Copied")
    val verifyCoarse get() = p("يجمّع النظام السجل في فترات أطول من ساعة، لذا فتقسيم الساعات تقريبي (موزّع بالتناسب). ", "The system aggregates records in periods longer than an hour, so the hour split is approximate (proportionally distributed). ")
    val verifyNote get() = p("يُفترض أن يتساوى الرقمان الأولان. وإذا لاحظت اختلافًا بين رقم اليوم هنا وشاشة استخدام البيانات في إعدادات جهازك، فأبلغنا بالفرق والفترة، لأن أندرويد قد يحتسب بحدود فترات أو أنواع شبكات مختلفة.", "The first two figures should be equal. If you notice a difference between today's figure here and your device's data-usage screen, report the difference and the period, because Android may count with different period bounds or network types.")
}

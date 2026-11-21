package com.colton.wifimeter

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.lifecycle.lifecycleScope
import java.util.Calendar

abstract class Screen(val title: String) {
    abstract fun view(a: MainActivity): View
}

private fun wrap(a: MainActivity, body: LinearLayout.() -> Unit): View = ScrollView(a).apply {
    isFillViewport = false
    addView(LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_RTL
        setPadding(a.dp(16), a.dp(8), a.dp(16), a.dp(20)); body()
        // نصوص مباشرة على الخلفية المتدرجة: نضع لها خلفية شبه معتمة حتى تبقى مقروءة في أسفل التدرج
        val pp = Theme.current(a)
        (0 until childCount).map { getChildAt(it) }.filterIsInstance<TextView>().filter { it !is Button }.forEach { tv ->
            tv.background = Theme.cardBg(pp, a.dp(14).toFloat(), false).also { it.setColor(Theme.withAlpha(pp.card, 0xE0)) }
            tv.setPadding(a.dp(14), a.dp(8), a.dp(14), a.dp(8))
            tv.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(0, a.dp(4), 0, a.dp(8)) }
        }
    })
}

private fun accessCard(a: MainActivity, p: Theme.P): View = a.column(p).apply {
    addView(a.text("يلزم منح صلاحية «الوصول إلى بيانات الاستخدام»", 17f, p.text, true))
    addView(a.text("لا يسمح نظام أندرويد لأي تطبيق بقراءة استهلاك الواي فاي دونها. افتح الإعدادات، وابحث عن COLTON، وفعّل الصلاحية، ثم عد إلى التطبيق.", 14f, Theme.dimText(p)).apply { setPadding(0, a.dp(6), 0, a.dp(10)) })
    addView(a.pill(p, "فتح الإعدادات") { a.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) })
}

class HomeScreen : Screen("COLTON") {
    override fun view(a: MainActivity): View {
        val p = Theme.current(a)
        return wrap(a) {
            if (!NetStats.hasAccess(a)) { addView(accessCard(a, p)); return@wrap }
            val ring = RingView(a, p, Theme.animations(a)).apply { big = ""; small = "" }
            val big = a.text("…", 40f, p.text, true); val sub = a.text("استهلاك الواي فاي اليوم", 14f, Theme.dimText(p))
            val note = a.text("", 13f, Theme.dimText(p))
            addView(a.column(p).apply {
                val r = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = View.LAYOUT_DIRECTION_RTL; gravity = Gravity.CENTER_VERTICAL }
                val tx = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; addView(sub); addView(big); addView(note) }
                r.addView(tx, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                r.addView(ring, LinearLayout.LayoutParams(a.dp(76), a.dp(76)))
                addView(r)
            })
            val cards = a.column(p, pad = 0, card = false); addView(cards)
            val now = System.currentTimeMillis(); val today = NetStats.dayStart(now)
            bg {
                val d = NetStats.day(a, today)
                val wk = NetStats.weekStart(now)
                val week = (0 until 7).map { NetStats.day(a, NetStats.addDays(wk, it)) }
                ui {
                    val t = d.total
                    big.text = if (t == null) "—" else Fmt.size(a, t)
                    ring.fraction = if (t == null) 0f else t.toFloat() / Theme.goal(a)
                    note.text = if (t == null) "لا يوجد سجل لليوم في النظام" else "من هدفك ${Fmt.size(a, Theme.goal(a))}"
                    val wt = week.mapNotNull { it.total }.let { if (it.isEmpty()) null else it.sum() }
                    cards.addView(a.row(p, "إجمالي الأسبوع (من السبت)", Fmt.sizeOrDash(a, wt)))
                    val last = d.hours.lastOrNull { it.bytes != null }
                    if (last != null) cards.addView(a.row(p, "آخر ساعة مسجلة ${Fmt.hourRange(last.start, last.end)}", Fmt.size(a, last.bytes!!)))
                    val hb = BarsView(a, p); hb.values = d.hours.map { it.bytes }
                    hb.labels = d.hours.mapIndexed { i, h -> if (i % 4 == 0) Fmt.hour(h.start).replace(" ", "") else "" }
                    hb.onPick = { i -> a.push(HourScreen(d, i)) }
                    cards.addView(a.column(p).apply {
                        addView(a.text("اليوم بحسب الساعة", 15f, Theme.dimText(p))); addView(hb, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, a.dp(150)))
                    })
                    val wb = BarsView(a, p); val wdays = (0 until 7).map { NetStats.addDays(wk, it) }
                    wb.labels = wdays.map { Fmt.weekday(it) }; wb.values = week.map { it.total }
                    wb.onPick = { i -> a.openUsageDay(wdays[i]) }
                    cards.addView(a.column(p).apply {
                        addView(a.text("هذا الأسبوع", 14f, Theme.dimText(p))); addView(wb, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, a.dp(130)))
                    })
                    cards.addView(a.pill(p, "تفاصيل اليوم بحسب الساعة") { a.openUsageDay(today) })
                    cards.addView(a.pill(p, "اختبار السرعة", filled = false) { a.selectTab(2) })
                }
            }
        }
    }
}

class UsageScreen : Screen("الاستهلاك") {
    private var mode = 0
    private var anchor = System.currentTimeMillis()
    override fun view(a: MainActivity): View {
        val p = Theme.current(a)
        val host = FrameLayout(a)
        fun render() {
            host.removeAllViews()
            host.addView(wrap(a) {
                if (!NetStats.hasAccess(a)) { addView(accessCard(a, p)); return@wrap }
                val seg = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = View.LAYOUT_DIRECTION_RTL }
                listOf("الشهر", "الأسبوع").forEachIndexed { i, s ->
                    seg.addView(a.pill(p, s, filled = mode == i) { mode = i; render() }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(a.dp(3), 0, a.dp(3), 0) })
                }
                addView(seg)
                if (mode == 0) month(a, p, this) { render() } else week(a, p, this) { render() }
            })
        }
        render(); return host
    }

    private fun nav(a: MainActivity, p: Theme.P, l: LinearLayout, title: String, prev: () -> Unit, next: () -> Unit) {
        l.addView(LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; layoutDirection = View.LAYOUT_DIRECTION_RTL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, a.dp(6), 0, a.dp(6))
            addView(a.pill(p, "›", filled = false) { prev() }, LinearLayout.LayoutParams(a.dp(56), ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(a.text(title, 18f, p.text, true, Gravity.CENTER), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(a.pill(p, "‹", filled = false) { next() }, LinearLayout.LayoutParams(a.dp(56), ViewGroup.LayoutParams.WRAP_CONTENT))
        })
    }

    private fun month(a: MainActivity, p: Theme.P, l: LinearLayout, redraw: () -> Unit) {
        val ms = NetStats.monthStart(anchor)
        nav(a, p, l, Fmt.monthYear(ms), { anchor = NetStats.addMonths(ms, -1); redraw() }, { anchor = NetStats.addMonths(ms, 1); redraw() })
        val total = a.text("جاري القراءة…", 17f, p.text, true, gravity = Gravity.CENTER)
        val diff = a.text("", 12f, Theme.dimText(p), gravity = Gravity.CENTER)
        l.addView(a.column(p).apply { addView(total); addView(diff) })
        val grid = GridLayout(a).apply { columnCount = 7; layoutDirection = View.LAYOUT_DIRECTION_RTL; setPadding(0, a.dp(8), 0, 0) }
        l.addView(grid)
        val names = listOf("سبت", "أحد", "اثنين", "ثلاثاء", "أربعاء", "خميس", "جمعة")
        val cellW = (a.resources.displayMetrics.widthPixels - a.dp(32)) / 7
        names.forEach { grid.addView(a.text(it, 14f, Theme.dimText(p), gravity = Gravity.CENTER), GridLayout.LayoutParams().apply { width = cellW }) }
        val cal = Calendar.getInstance().apply { timeInMillis = ms }
        val lead = (cal.get(Calendar.DAY_OF_WEEK) - Calendar.SATURDAY + 7) % 7
        repeat(lead) { grid.addView(View(a), GridLayout.LayoutParams().apply { width = cellW; height = 1 }) }
        val days = ArrayList<Long>(); var d = ms; val end = NetStats.addMonths(ms, 1)
        while (d < end) { days.add(d); d = NetStats.addDays(d, 1) }
        val cells = HashMap<Long, TextView>()
        days.forEach { day ->
            val tv = a.text("${Fmt.dayNum(day)}\n…", 14f, p.text, true, gravity = Gravity.CENTER).apply {
                setPadding(a.dp(2), a.dp(4), a.dp(2), a.dp(4)); background = Theme.cardBg(p, a.dp(12).toFloat(), false); setLineSpacing(0f, 0.95f); includeFontPadding = false; maxLines = 2; setAutoSizeTextTypeUniformWithConfiguration(9, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
                isClickable = true; setOnClickListener { a.openUsageDay(day) }; pressable()
            }
            cells[day] = tv
            grid.addView(tv, GridLayout.LayoutParams().apply { width = cellW - a.dp(4); height = a.dp(64); setMargins(a.dp(2), a.dp(2), a.dp(2), a.dp(2)) })
        }
        val now = System.currentTimeMillis()
        bg {
            val res = days.map { it to if (it > now) null else NetStats.day(a, it) }
            val max = res.mapNotNull { it.second?.total }.maxOrNull()?.coerceAtLeast(1L) ?: 1L
            ui {
                var sum = 0L; var any = false
                res.forEach { (day, dd) ->
                    val tv = cells[day]!!; val t = dd?.total
                    if (t != null) { sum += t; any = true }
                    tv.text = "${Fmt.dayNum(day)}\n" + (if (day > now) "" else if (t == null) "—" else Fmt.sizeShort(a, t).replace(' ', '\u00A0'))
                    if (t != null) { val fillC = Theme.withAlpha(p.accent, 40 + (170 * t / max).toInt()); tv.background = Theme.cardBg(p, a.dp(10).toFloat(), false).also { it.setColor(fillC); it.cornerRadius = a.dp(12).toFloat() }; tv.setTextColor(Theme.onFill(p, Theme.over(fillC, p.card))) }
                }
                total.text = if (any) "مجموع الأيام ${Fmt.size(a, sum)}" else "لا توجد بيانات مسجلة لهذا الشهر"
                bg {
                    val first = NetStats.firstRecorded(a)
                    val whole = if (first == null) null else NetStats.rawTotal(a, maxOf(ms, first), minOf(end, now))
                    ui { if (whole != null && any) diff.text = "الشهر كاملًا ${Fmt.size(a, whole)} · الفرق ${Fmt.size(a, kotlin.math.abs(whole - sum))} (تقريب النظام)" }
                }
            }
        }
    }

    private fun week(a: MainActivity, p: Theme.P, l: LinearLayout, redraw: () -> Unit) {
        val ws = NetStats.weekStart(anchor)
        nav(a, p, l, "${Fmt.shortDay(ws)} - ${Fmt.shortDay(NetStats.addDays(ws, 6))}", { anchor = NetStats.addDays(ws, -7); redraw() }, { anchor = NetStats.addDays(ws, 7); redraw() })
        val total = a.text("جاري القراءة…", 15f, Theme.dimText(p), gravity = Gravity.CENTER); l.addView(total)
        val bars = BarsView(a, p); l.addView(bars, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, a.dp(180)).apply { setMargins(0, a.dp(8), 0, a.dp(8)) })
        val list = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }; l.addView(list)
        val days = (0 until 7).map { NetStats.addDays(ws, it) }
        bars.labels = days.map { Fmt.weekday(it) }
        bars.onPick = { a.openUsageDay(days[it]) }
        val now = System.currentTimeMillis()
        bg {
            val res = days.map { if (it > now) null else NetStats.day(a, it) }
            ui {
                bars.values = res.map { it?.total }
                val t = res.mapNotNull { it?.total }
                total.text = if (t.isEmpty()) "لا توجد بيانات مسجلة لهذا الأسبوع" else "مجموع أيام الأسبوع ${Fmt.size(a, t.sum())}"
                bg {
                    val first = NetStats.firstRecorded(a)
                    val whole = if (first == null) null else NetStats.rawTotal(a, maxOf(ws, first), minOf(NetStats.addDays(ws, 7), now))
                    ui { if (whole != null && t.isNotEmpty()) total.text = total.text.toString() + "\nالأسبوع كاملًا: ${Fmt.size(a, whole)} · الفرق ${Fmt.size(a, kotlin.math.abs(whole - t.sum()))}" }
                }
                days.forEachIndexed { i, day -> list.addView(a.row(p, Fmt.fullDay(day), if (day > now) "لم يبدأ بعد" else Fmt.sizeOrDash(a, res[i]?.total)) { a.openUsageDay(day) }) }
            }
        }
    }
}

class DayScreen(private val start: Long) : Screen("تفاصيل اليوم") {
    override fun view(a: MainActivity): View {
        val p = Theme.current(a)
        return wrap(a) {
            if (!NetStats.hasAccess(a)) { addView(accessCard(a, p)); return@wrap }
            addView(a.text(Fmt.fullDay(start), 20f, p.text, true, Gravity.CENTER))
            val total = a.text("جاري القراءة…", 16f, Theme.accentText(p), true, Gravity.CENTER); addView(total)
            val note = a.text("", 14f, Theme.dimText(p), gravity = Gravity.CENTER); addView(note)
            val bars = BarsView(a, p); addView(bars, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, a.dp(170)).apply { setMargins(0, a.dp(8), 0, a.dp(8)) })
            addView(a.pill(p, "تبديل العرض: أعمدة / خط", filled = false) { bars.line = !bars.line })
            val list = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }; addView(list)
            val nav = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = View.LAYOUT_DIRECTION_RTL }
            nav.addView(a.pill(p, "اليوم السابق", filled = false) { a.openUsageDay(NetStats.addDays(start, -1), replace = true) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(a.dp(3), 0, a.dp(3), 0) })
            if (NetStats.addDays(start, 1) <= System.currentTimeMillis())
                nav.addView(a.pill(p, "اليوم التالي", filled = false) { a.openUsageDay(NetStats.addDays(start, 1), replace = true) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(a.dp(3), 0, a.dp(3), 0) })
            addView(nav)
            bg {
                val d = NetStats.day(a, start)
                ui {
                    total.text = d.total?.let { "إجمالي اليوم ${Fmt.size(a, it)}" } ?: "لا توجد بيانات مسجلة لهذا اليوم"
                    note.text = (if (d.hasUnavailable) "«—» تعني أن النظام لم يسجل الفترة (وليست صفرًا). " else "") + (if (d.coarse) "تقسيم الساعات تقريبي لأن النظام يجمّع السجل في فترات أطول من ساعة." else "مجموع الساعات يساوي إجمالي اليوم")
                    bars.values = d.hours.map { it.bytes }
                    bars.labels = d.hours.mapIndexed { i, h -> if (i % 3 == 0) Fmt.hour(h.start).replace(" ", "") else "" }
                    bars.onPick = { i -> a.push(HourScreen(d, i)) }
                    d.hours.forEachIndexed { i, h ->
                        val right = when (h.state) {
                            NetStats.State.FUTURE -> "لم يبدأ بعد"
                            NetStats.State.CURRENT -> Fmt.sizeOrDash(a, h.bytes) + " (جارية)"
                            else -> (if (d.coarse && h.bytes != null) "≈ " else "") + Fmt.sizeOrDash(a, h.bytes) + (if (h.partial) " (جزئي)" else "")
                        }
                        val mx = (d.hours.mapNotNull { it.bytes }.maxOrNull() ?: 1L).coerceAtLeast(1L)
                        list.addView(a.hourRow(p, Fmt.hourRange(h.start, h.end), right, (h.bytes ?: 0L).toFloat() / mx) { a.push(HourScreen(d, i)) })
                    }
                }
            }
        }
    }
}

class HourScreen(private val day: NetStats.Day, private val idx: Int) : Screen("تفاصيل الساعة") {
    override fun view(a: MainActivity): View {
        val p = Theme.current(a); val h = day.hours[idx]
        return wrap(a) {
            addView(a.column(p).apply {
                addView(a.text(Fmt.fullDay(day.start), 14f, Theme.dimText(p), gravity = Gravity.CENTER))
                addView(a.text(Fmt.hourRange(h.start, h.end), 22f, p.text, true, Gravity.CENTER))
                addView(a.text(Fmt.sizeOrDash(a, h.bytes), 34f, Theme.accentText(p), true, Gravity.CENTER).apply { setPadding(0, a.dp(12), 0, a.dp(4)) })
                addView(a.text(when (h.state) {
                    NetStats.State.RECORDED -> "مسجلة من النظام"
                    NetStats.State.CURRENT -> "الساعة جارية، والرقم حتى اللحظة"
                    NetStats.State.FUTURE -> "لم تبدأ هذه الساعة بعد"
                    NetStats.State.UNAVAILABLE -> "لم يسجل النظام هذه الساعة (غير متاح، وليس صفرًا)"
                    NetStats.State.NO_ACCESS -> "يلزم منح صلاحية الوصول إلى بيانات الاستخدام"
                }, 15f, Theme.dimText(p), gravity = Gravity.CENTER))
                h.bytes?.let { b -> day.total?.takeIf { it > 0 }?.let { t -> addView(a.text("${b * 100 / t}٪ من استهلاك اليوم".replace("٪", "%"), 14f, p.text, gravity = Gravity.CENTER).apply { setPadding(0, a.dp(8), 0, 0) }) } }
            })
            val hb = BarsView(a, p).apply { values = day.hours.map { it.bytes }; labels = day.hours.mapIndexed { i, x -> if (i % 4 == 0) Fmt.hour(x.start).replace(" ", "") else "" }; selected = idx }
            addView(a.column(p).apply {
                addView(a.text("موضع هذه الساعة في اليوم", 15f, Theme.dimText(p))); addView(hb, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, a.dp(150)))
            })
            addView(a.text("هذا الرقم هو الفرق بين قراءتين من سجل النظام عند حدّي الساعة. إذا جمّع النظام الفترة في سجل أطول من ساعة، يُوزَّع الرقم بالتناسب ويُعلَّم بالرمز ≈. لا يتوفر تفصيل بالدقيقة.", 14f, Theme.dimText(p), gravity = Gravity.CENTER).apply { setPadding(0, 0, 0, a.dp(10)) })
            val nav = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = View.LAYOUT_DIRECTION_RTL }
            if (idx > 0) nav.addView(a.pill(p, "الساعة السابقة", filled = false) { a.pop(); a.push(HourScreen(day, idx - 1)) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(a.dp(3), 0, a.dp(3), 0) })
            if (idx < day.hours.size - 1) nav.addView(a.pill(p, "الساعة التالية", filled = false) { a.pop(); a.push(HourScreen(day, idx + 1)) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(a.dp(3), 0, a.dp(3), 0) })
            addView(nav)
        }
    }
}

class SpeedScreen : Screen("اختبار السرعة") {
    override fun view(a: MainActivity): View {
        val p = Theme.current(a)
        return wrap(a) {
            val onWifi = run {
                val cm = a.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            }
            val prefs = a.getSharedPreferences("colton", Context.MODE_PRIVATE)
            val ring = RingView(a, p, Theme.animations(a)).apply { big = "—"; small = "جاهز" }
            addView(ring, LinearLayout.LayoutParams(a.dp(220), a.dp(220)).apply { gravity = Gravity.CENTER_HORIZONTAL; setMargins(0, a.dp(8), 0, a.dp(8)) })
            val status = a.text(if (onWifi) "الجهاز متصل بالواي فاي. الاستهلاك المقدَّر للاختبار نحو 200 ميجابايت على الخطوط السريعة (تقدير وليس حدًّا مضمونًا)." else "الجهاز غير متصل بالواي فاي، وسيستهلك الاختبار من باقة الجوال (نحو 200 ميجابايت تقديريًا).", 15f, Theme.dimText(p), gravity = Gravity.CENTER)
            addView(status.apply { setPadding(0, 0, 0, a.dp(10)) })
            val ping = a.row(p, "أقل زمن استجابة HTTP", "—"); val down = a.row(p, "التنزيل", "—"); val up = a.row(p, "الرفع", "—")
            addView(ping); addView(down); addView(up)
            val last = a.text(prefs.getString("last_speed", null)?.let { "آخر اختبار أُجري: $it" } ?: "لم يُجرَ أي اختبار بعد", 14f, Theme.dimText(p), gravity = Gravity.CENTER)
            fun valueOf(r: LinearLayout) = r.getChildAt(1) as TextView
            var running = false
            lateinit var btn: Button
            fun phase(label: String, mbps: Float) { ring.small = label; ring.big = "%.1f".format(mbps); ring.fraction = (mbps / 200f).coerceIn(0f, 1f) }
            var confirming = false
            fun go() {
                if (running) return
                running = true; btn.alpha = 0.7f; btn.text = "جاري الاختبار…"; valueOf(ping).text = "…"; valueOf(down).text = "—"; valueOf(up).text = "—"; ring.big = "…"; ring.small = "استجابة HTTP"; ring.fraction = 0f
                SpeedTest.run(a.lifecycleScope, object : SpeedTest.Listener {
                    override fun onPing(ms: Long) { valueOf(ping).text = "$ms مللي ثانية"; ring.small = "تنزيل (ميغابت/ث)" }
                    override fun onDownloadProgress(mbps: Float) { valueOf(down).text = "%.1f ميغابت/ث".format(mbps); phase("تنزيل (ميغابت/ث)", mbps) }
                    override fun onUploadProgress(mbps: Float) { valueOf(up).text = "%.1f ميغابت/ث".format(mbps); phase("رفع (ميغابت/ث)", mbps) }
                    override fun onDone(result: SpeedTest.Result) {
                        running = false; btn.alpha = 1f; btn.text = "أعد الاختبار"; status.text = "انتهى الاختبار"
                        valueOf(ping).text = "${result.pingMs} مللي ثانية"; valueOf(down).text = "%.1f ميغابت/ث".format(result.downloadMbps); valueOf(up).text = "%.1f ميغابت/ث".format(result.uploadMbps)
                        ring.big = "%.1f".format(result.downloadMbps); ring.small = "تنزيل (ميغابت/ث)"; ring.fraction = (result.downloadMbps / 200f).coerceIn(0f, 1f)
                        val c = Calendar.getInstance(); val stamp = "${Fmt.shortDay(c.timeInMillis)} ${Fmt.hour(c.timeInMillis)}"
                        prefs.edit().putString("last_speed", "$stamp · تنزيل %.1f / رفع %.1f ميغابت/ث".format(result.downloadMbps, result.uploadMbps)).apply()
                        last.text = "آخر اختبار أُجري: " + prefs.getString("last_speed", "")
                    }
                    override fun onError(message: String) { running = false; btn.alpha = 1f; btn.text = "أعد المحاولة"; status.text = "فشل الاختبار. تحقق من الاتصال بالإنترنت"; ring.big = "—"; ring.small = "فشل"; listOf(ping, down, up).forEach { r -> if (valueOf(r).text == "…") valueOf(r).text = "—" } }
                })
            }
            btn = a.pill(p, "ابدأ الاختبار") {
                if (running) return@pill
                if (onWifi) go() else run { if (confirming) return@pill; confirming = true; AlertDialog.Builder(a).setMessage("الجهاز غير متصل بالواي فاي. سيستهلك الاختبار من باقة الجوال نحو 200 ميجابايت تقديريًا. هل تريد المتابعة؟").setPositiveButton("متابعة") { _, _ -> go() }.setNegativeButton("إلغاء", null).setOnDismissListener { confirming = false }.show() }
            }
            addView(btn); addView(last)
        }
    }
}

class SettingsScreen : Screen("الإعدادات") {
    override fun view(a: MainActivity): View {
        val p = Theme.current(a)
        return wrap(a) {
            addView(a.text("المظهر", 17f, p.text, true).apply { setPadding(0, 0, 0, a.dp(6)) })
            val dm = Theme.isDarkMode(a)
            addView(LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = View.LAYOUT_DIRECTION_RTL
                listOf("داكن" to true, "فاتح" to false).forEach { (lbl, d) ->
                    addView(a.pill(p, lbl, filled = dm == d) { Theme.setDarkMode(a, d); a.recreate() }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(a.dp(3), 0, a.dp(3), 0) })
                } })
            addView(themeGrid(a, p, 3, a.resources.displayMetrics.widthPixels - a.dp(32)))
            addView(a.text("الحركة", 17f, p.text, true).apply { setPadding(0, a.dp(14), 0, a.dp(6)) })
            addView(LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL; layoutDirection = View.LAYOUT_DIRECTION_RTL; gravity = Gravity.CENTER_VERTICAL
                setPadding(a.dp(14), a.dp(10), a.dp(14), a.dp(10)); background = Theme.cardBg(p, a.dp(14).toFloat())
                val sw = com.google.android.material.materialswitch.MaterialSwitch(a).apply {
                    isChecked = Theme.animations(a); contentDescription = "تحريك الحلقة والفقاعات"
                    thumbTintList = android.content.res.ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(Theme.onAccent(p), Theme.dimText(p)))
                    trackTintList = android.content.res.ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(p.accent2, Theme.withAlpha(p.text, 40)))
                }
                addView(a.text("تحريك الحلقة والفقاعات", 16f, p.text), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(sw)
                isClickable = true; setOnClickListener { sw.isChecked = !sw.isChecked }
                sw.setOnCheckedChangeListener { _, on -> Theme.setAnimations(a, on); a.recreate() }
            })
            addView(a.text("هدف الاستهلاك اليومي", 17f, p.text, true).apply { setPadding(0, a.dp(14), 0, a.dp(6)) })
            val goals = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = View.LAYOUT_DIRECTION_RTL }
            listOf(1L to "1 غيغابايت", 2L to "2 غيغابايت", 5L to "5 غيغابايت", 10L to "10 غيغابايت").forEach { (gb, label) ->
                goals.addView(a.pill(p, label, filled = Theme.goal(a) == gb * 1_000_000_000L) { Theme.setGoal(a, gb * 1_000_000_000L); a.recreate() },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(a.dp(2), 0, a.dp(2), 0) })
            }
            addView(goals)
            addView(a.text("الدقة والصلاحيات", 17f, p.text, true).apply { setPadding(0, a.dp(14), 0, a.dp(6)) })
            addView(a.row(p, "صلاحية بيانات الاستخدام", if (NetStats.hasAccess(a)) "مفعّلة" else "غير مفعّلة"))
            addView(a.pill(p, "فتح إعدادات الصلاحية", filled = false) { a.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) })
            addView(a.pill(p, "قراءات اليوم من النظام", filled = false) { a.push(VerifyScreen()) })
            addView(a.text("COLTON 1.3.1", 13f, Theme.dimText(p), gravity = Gravity.CENTER).apply { setPadding(0, a.dp(14), 0, 0) })
        }
    }
}

/** شاشة تحقق: بتعرض أرقام اليوم من قراءتين مختلفتين لنفس بيانات النظام عشان تقارنها بشاشة إعدادات أندرويد. */
/** بيعرض قراءات مختلفة لنفس سجل النظام جنب بعض. مفيش ضمان إنها تطابق شاشة أي جهاز؛ المقارنة بتتعمل بالعين على الموبايل. */
class VerifyScreen : Screen("قراءات اليوم من النظام") {
    override fun view(a: MainActivity): View {
        val p = Theme.current(a)
        return wrap(a) {
            val box = a.column(p); addView(box)
            if (!NetStats.hasAccess(a)) { box.addView(a.text("فعّل صلاحية بيانات الاستخدام أولًا.", 15f, p.text)); return@wrap }
            box.addView(a.text("جاري القراءة…", 15f, Theme.dimText(p)))
            val now = System.currentTimeMillis(); val s = NetStats.dayStart(now)
            bg {
                NetStats.clearCache()
                val first = NetStats.firstRecorded(a, now)
                val direct = if (first == null) null else NetStats.rawTotal(a, maxOf(s, first), now)
                val d = NetStats.day(a, s, now)
                val sumH = d.hours.mapNotNull { it.bytes }.let { if (it.isEmpty()) null else it.sum() }
                ui {
                    box.removeAllViews()
                    fun r(k: String, v: String) = box.addView(a.row(p, k, v))
                    r("استعلام واحد منذ بداية اليوم", direct?.let { "${Fmt.size(a, it)} · $it بايت" } ?: "—")
                    r("مجموع ساعات اليوم", sumH?.let { "${Fmt.size(a, it)} · $it بايت" } ?: "—")
                    r("أول تسجيل لدى النظام", first?.let { "${Fmt.fullDay(it)} ${Fmt.hour(it)}" } ?: "—")
                    r("أطول فترة تجميع في سجل النظام", d.bucketMs?.let { "${it / 60000} دقيقة" } ?: "—")
                    r("إصدار أندرويد", "${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
                    r("المنطقة الزمنية", java.util.TimeZone.getDefault().id)
                    box.addView(a.text("آخر 7 أيام: استعلام واحد لليوم الكامل مقابل مجموع الساعات (بالبايت)", 14f, Theme.dimText(p)).apply { setPadding(0, a.dp(8), 0, a.dp(4)) })
                    for (k in 1..7) {
                        val ds = NetStats.addDays(s, -k); val de = NetStats.addDays(ds, 1)
                        val one = NetStats.rawTotal(a, ds, de)
                        val dd = NetStats.day(a, ds, now)
                        val hs = dd.hours.mapNotNull { it.bytes }.let { if (it.isEmpty()) null else it.sum() }
                        r(Fmt.fullDay(ds), "${one ?: "—"} | ${hs ?: "—"}")
                    }
                    val export = Readings.text(d, direct, first, now, java.util.TimeZone.getDefault(), (a.packageManager.getPackageInfo(a.packageName, 0).versionName ?: "?"))
                    box.addView(a.pill(p, "نسخ القراءات كنص") {
                        (a.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("COLTON readings", export))
                        android.widget.Toast.makeText(a, "تم النسخ", android.widget.Toast.LENGTH_SHORT).show()
                    })
                    box.addView(a.text(
                        (if (d.coarse) "يجمّع النظام السجل في فترات أطول من ساعة، لذا فتقسيم الساعات تقريبي (موزّع بالتناسب). " else "") +
                        "يُفترض أن يتساوى الرقمان الأولان. وإذا لاحظت اختلافًا بين رقم اليوم هنا وشاشة استخدام البيانات في إعدادات جهازك، فأبلغنا بالفرق والفترة، لأن أندرويد قد يحتسب بحدود فترات أو أنواع شبكات مختلفة.",
                        15f, Theme.dimText(p)).apply { setPadding(0, a.dp(8), 0, 0) })
                }
            }
        }
    }
}

/** شبكة اختيار السمات (سمة واحدة لكل عائلة لونية، بحسب الوضع الحالي). */
fun themeGrid(a: MainActivity, p: Theme.P, cols: Int, totalW: Int): GridLayout {
    val g = GridLayout(a).apply { columnCount = cols; layoutDirection = View.LAYOUT_DIRECTION_RTL }
    val w = totalW / cols
    val dm = Theme.isDarkMode(a)
    Theme.families.map { Theme.variant(it, dm) }.forEach { t ->
        g.addView(a.text(t.name, 14f, t.text, true, Gravity.CENTER).apply {
            text = android.text.SpannableString("\u00A0" + t.name + "\u00A0").apply { setSpan(android.text.style.BackgroundColorSpan(t.card), 0, length, 0) }
            background = Theme.swatch(t).also { it.cornerRadius = a.dp(14).toFloat(); it.setStroke(if (t.family == p.family) a.dp(3) else a.dp(1), if (t.family == p.family) t.accent2 else t.accent) }
            setOnClickListener { Theme.setFamily(a, t.family); a.recreate() }; pressable()
        }, GridLayout.LayoutParams().apply { width = w - a.dp(8); height = a.dp(64); setMargins(a.dp(4), a.dp(4), a.dp(4), a.dp(4)) })
    }
    return g
}

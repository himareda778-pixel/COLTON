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

abstract class Screen {
    /** العنوان بلغة الواجهة الحالية؛ يُقرأ عند العرض حتى يلحق تبديل اللغة الشاشات المحفوظة. */
    abstract val title: String
    abstract fun view(a: MainActivity): View
}

internal fun wrap(a: MainActivity, body: LinearLayout.() -> Unit): View = ScrollView(a).apply {
    isFillViewport = false
    addView(LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL; layoutDirection = Lang.dir()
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
    addView(a.text(T.accessTitle, 17f, p.text, true))
    addView(a.text(T.accessBody, 14f, Theme.dimText(p)).apply { setPadding(0, a.dp(6), 0, a.dp(10)) })
    addView(a.pill(p, T.accessBtn) { a.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) })
}

class HomeScreen : Screen() {
    override val title get() = "COLTON"
    override fun view(a: MainActivity): View {
        val p = Theme.current(a)
        return wrap(a) {
            if (!NetStats.hasAccess(a)) { addView(accessCard(a, p)); return@wrap }
            val ring = RingView(a, p, Theme.animations(a)).apply { big = ""; small = "" }
            // الرقم كبير وبارز، وكلمة الوحدة (مثل «جيجابايت») بخط أصغر هادئ تحته
            val bigNum = a.text("…", 40f, p.text, true)
            val bigUnit = a.text("", 15f, Theme.dimText(p)).apply { setPadding(a.dp(2), 0, a.dp(2), 0) }
            val sub = a.text(T.homeToday, 14f, Theme.dimText(p))
            val note = a.text("", 13f, Theme.dimText(p))
            addView(a.column(p).apply {
                val r = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = Lang.dir(); gravity = Gravity.CENTER_VERTICAL }
                val tx = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL
                    addView(sub)
                    addView(LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = Lang.dir(); gravity = Gravity.BOTTOM
                        addView(bigNum); addView(bigUnit) })
                    addView(note) }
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
                    if (t == null) { bigNum.text = "—"; bigUnit.text = "" } else { val (n, u) = Fmt.sizeParts(a, t); bigNum.text = n; bigUnit.text = u }
                    ring.fraction = if (t == null) 0f else t.toFloat() / Theme.goal(a)
                    note.text = if (t == null) T.homeNoRecord else T.ofGoal(Fmt.size(a, Theme.goal(a)))
                    val wt = week.mapNotNull { it.total }.let { if (it.isEmpty()) null else it.sum() }
                    cards.addView(a.row(p, T.weekTotal, Fmt.sizeOrDash(a, wt)))
                    val last = d.hours.lastOrNull { it.bytes != null }
                    if (last != null) cards.addView(a.row(p, T.lastHour(Fmt.hourRange(last.start, last.end)), Fmt.size(a, last.bytes!!)))
                    val hb = BarsView(a, p); hb.values = d.hours.map { it.bytes }
                    hb.labels = d.hours.mapIndexed { i, h -> if (i % 4 == 0) Fmt.hour(h.start).replace(" ", "") else "" }
                    hb.onPick = { i -> a.push(HourScreen(d, i)) }
                    cards.addView(a.column(p).apply {
                        addView(a.text(T.todayByHour, 15f, Theme.dimText(p))); addView(hb, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, a.dp(150)))
                    })
                    val wb = BarsView(a, p); val wdays = (0 until 7).map { NetStats.addDays(wk, it) }
                    wb.labels = wdays.map { Fmt.weekday(it) }; wb.values = week.map { it.total }
                    wb.onPick = { i -> a.openUsageDay(wdays[i]) }
                    cards.addView(a.column(p).apply {
                        addView(a.text(T.thisWeek, 14f, Theme.dimText(p))); addView(wb, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, a.dp(130)))
                    })
                    cards.addView(a.pill(p, T.dayDetailsByHour) { a.openUsageDay(today) })
                    cards.addView(a.pill(p, T.speedTest, filled = false) { a.selectTab(2) })
                }
            }
        }
    }
}

class UsageScreen : Screen() {
    override val title get() = T.usage
    private var mode = 0
    private var anchor = System.currentTimeMillis()
    override fun view(a: MainActivity): View {
        val p = Theme.current(a)
        val host = FrameLayout(a)
        fun render() {
            host.removeAllViews()
            host.addView(wrap(a) {
                if (!NetStats.hasAccess(a)) { addView(accessCard(a, p)); return@wrap }
                val seg = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = Lang.dir() }
                listOf(T.month, T.week).forEachIndexed { i, s ->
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
            orientation = LinearLayout.HORIZONTAL; layoutDirection = Lang.dir(); gravity = Gravity.CENTER_VERTICAL
            setPadding(0, a.dp(6), 0, a.dp(6))
            addView(a.pill(p, "›", filled = false) { prev() }, LinearLayout.LayoutParams(a.dp(56), ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(a.text(title, 18f, p.text, true, Gravity.CENTER), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(a.pill(p, "‹", filled = false) { next() }, LinearLayout.LayoutParams(a.dp(56), ViewGroup.LayoutParams.WRAP_CONTENT))
        })
    }

    private fun month(a: MainActivity, p: Theme.P, l: LinearLayout, redraw: () -> Unit) {
        val ms = NetStats.monthStart(anchor)
        nav(a, p, l, Fmt.monthYear(ms), { anchor = NetStats.addMonths(ms, -1); redraw() }, { anchor = NetStats.addMonths(ms, 1); redraw() })
        val total = a.text(T.reading, 17f, p.text, true, gravity = Gravity.CENTER)
        val diff = a.text("", 12f, Theme.dimText(p), gravity = Gravity.CENTER)
        l.addView(a.column(p).apply { addView(total); addView(diff) })
        val grid = GridLayout(a).apply { columnCount = 7; layoutDirection = Lang.dir(); setPadding(0, a.dp(8), 0, 0) }
        l.addView(grid)
        val names = T.weekdaysShort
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
                    tv.text = "${Fmt.dayNum(day)}\n" + (if (day > now) "" else if (t == null) "—" else Fmt.sizeShort(a, t).replace(' ', ' '))
                    if (t != null) { val fillC = Theme.withAlpha(p.accent, 40 + (170 * t / max).toInt()); tv.background = Theme.cardBg(p, a.dp(10).toFloat(), false).also { it.setColor(fillC); it.cornerRadius = a.dp(12).toFloat() }; tv.setTextColor(Theme.onFill(p, Theme.over(fillC, p.card))) }
                }
                total.text = if (any) T.daysSum(Fmt.size(a, sum)) else T.noMonthData
                bg {
                    val first = NetStats.firstRecorded(a)
                    val whole = if (first == null) null else NetStats.rawTotal(a, maxOf(ms, first), minOf(end, now))
                    ui { if (whole != null && any) diff.text = T.monthWhole(Fmt.size(a, whole), Fmt.size(a, kotlin.math.abs(whole - sum))) }
                }
            }
        }
    }

    private fun week(a: MainActivity, p: Theme.P, l: LinearLayout, redraw: () -> Unit) {
        val ws = NetStats.weekStart(anchor)
        nav(a, p, l, "${Fmt.shortDay(ws)} - ${Fmt.shortDay(NetStats.addDays(ws, 6))}", { anchor = NetStats.addDays(ws, -7); redraw() }, { anchor = NetStats.addDays(ws, 7); redraw() })
        val total = a.text(T.reading, 15f, Theme.dimText(p), gravity = Gravity.CENTER); l.addView(total)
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
                total.text = if (t.isEmpty()) T.noWeekData else T.weekDaysSum(Fmt.size(a, t.sum()))
                bg {
                    val first = NetStats.firstRecorded(a)
                    val whole = if (first == null) null else NetStats.rawTotal(a, maxOf(ws, first), minOf(NetStats.addDays(ws, 7), now))
                    ui { if (whole != null && t.isNotEmpty()) total.text = total.text.toString() + "\n" + T.weekWhole(Fmt.size(a, whole), Fmt.size(a, kotlin.math.abs(whole - t.sum()))) }
                }
                days.forEachIndexed { i, day -> list.addView(a.row(p, Fmt.fullDay(day), if (day > now) T.notStarted else Fmt.sizeOrDash(a, res[i]?.total)) { a.openUsageDay(day) }) }
            }
        }
    }
}

class DayScreen(private val start: Long) : Screen() {
    override val title get() = T.dayDetails
    override fun view(a: MainActivity): View {
        val p = Theme.current(a)
        return wrap(a) {
            if (!NetStats.hasAccess(a)) { addView(accessCard(a, p)); return@wrap }
            addView(a.text(Fmt.fullDay(start), 20f, p.text, true, Gravity.CENTER))
            val total = a.text(T.reading, 16f, Theme.accentText(p), true, Gravity.CENTER); addView(total)
            val note = a.text("", 14f, Theme.dimText(p), gravity = Gravity.CENTER); addView(note)
            val bars = BarsView(a, p); addView(bars, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, a.dp(170)).apply { setMargins(0, a.dp(8), 0, a.dp(8)) })
            addView(a.pill(p, T.toggleView, filled = false) { bars.line = !bars.line })
            val list = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }; addView(list)
            val nav = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = Lang.dir() }
            nav.addView(a.pill(p, T.prevDay, filled = false) { a.openUsageDay(NetStats.addDays(start, -1), replace = true) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(a.dp(3), 0, a.dp(3), 0) })
            if (NetStats.addDays(start, 1) <= System.currentTimeMillis())
                nav.addView(a.pill(p, T.nextDay, filled = false) { a.openUsageDay(NetStats.addDays(start, 1), replace = true) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(a.dp(3), 0, a.dp(3), 0) })
            addView(nav)
            bg {
                val d = NetStats.day(a, start)
                ui {
                    total.text = d.total?.let { T.dayTotal(Fmt.size(a, it)) } ?: T.noDayData
                    note.text = (if (d.hasUnavailable) T.noteUnavailable else "") + (if (d.coarse) T.noteCoarse else T.noteSumOk)
                    bars.values = d.hours.map { it.bytes }
                    bars.labels = d.hours.mapIndexed { i, h -> if (i % 3 == 0) Fmt.hour(h.start).replace(" ", "") else "" }
                    bars.onPick = { i -> a.push(HourScreen(d, i)) }
                    d.hours.forEachIndexed { i, h ->
                        val right = when (h.state) {
                            NetStats.State.FUTURE -> T.notStarted
                            NetStats.State.CURRENT -> Fmt.sizeOrDash(a, h.bytes) + T.inProgress
                            else -> (if (d.coarse && h.bytes != null) "≈ " else "") + Fmt.sizeOrDash(a, h.bytes) + (if (h.partial) T.partialMark else "")
                        }
                        val mx = (d.hours.mapNotNull { it.bytes }.maxOrNull() ?: 1L).coerceAtLeast(1L)
                        list.addView(a.hourRow(p, Fmt.hourRange(h.start, h.end), right, (h.bytes ?: 0L).toFloat() / mx) { a.push(HourScreen(d, i)) })
                    }
                }
            }
        }
    }
}

class HourScreen(private val day: NetStats.Day, private val idx: Int) : Screen() {
    override val title get() = T.hourDetails
    override fun view(a: MainActivity): View {
        val p = Theme.current(a); val h = day.hours[idx]
        return wrap(a) {
            addView(a.column(p).apply {
                addView(a.text(Fmt.fullDay(day.start), 14f, Theme.dimText(p), gravity = Gravity.CENTER))
                addView(a.text(Fmt.hourRange(h.start, h.end), 22f, p.text, true, Gravity.CENTER))
                addView(a.text(Fmt.sizeOrDash(a, h.bytes), 34f, Theme.accentText(p), true, Gravity.CENTER).apply { setPadding(0, a.dp(12), 0, a.dp(4)) })
                addView(a.text(when (h.state) {
                    NetStats.State.RECORDED -> T.stateRecorded
                    NetStats.State.CURRENT -> T.stateCurrent
                    NetStats.State.FUTURE -> T.stateFuture
                    NetStats.State.UNAVAILABLE -> T.stateUnavailable
                    NetStats.State.NO_ACCESS -> T.stateNoAccess
                }, 15f, Theme.dimText(p), gravity = Gravity.CENTER))
                h.bytes?.let { b -> day.total?.takeIf { it > 0 }?.let { t -> addView(a.text(T.pctOfDay((b * 100 / t).toInt()), 14f, p.text, gravity = Gravity.CENTER).apply { setPadding(0, a.dp(8), 0, 0) }) } }
            })
            val hb = BarsView(a, p).apply { values = day.hours.map { it.bytes }; labels = day.hours.mapIndexed { i, x -> if (i % 4 == 0) Fmt.hour(x.start).replace(" ", "") else "" }; selected = idx }
            addView(a.column(p).apply {
                addView(a.text(T.hourPosTitle, 15f, Theme.dimText(p))); addView(hb, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, a.dp(150)))
            })
            addView(a.text(T.hourExplainer, 14f, Theme.dimText(p), gravity = Gravity.CENTER).apply { setPadding(0, 0, 0, a.dp(10)) })
            val nav = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = Lang.dir() }
            if (idx > 0) nav.addView(a.pill(p, T.prevHour, filled = false) { a.pop(); a.push(HourScreen(day, idx - 1)) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(a.dp(3), 0, a.dp(3), 0) })
            if (idx < day.hours.size - 1) nav.addView(a.pill(p, T.nextHour, filled = false) { a.pop(); a.push(HourScreen(day, idx + 1)) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(a.dp(3), 0, a.dp(3), 0) })
            addView(nav)
        }
    }
}

class SpeedScreen : Screen() {
    override val title get() = T.speedTest
    override fun view(a: MainActivity): View {
        val p = Theme.current(a)
        return wrap(a) {
            val onWifi = run {
                val cm = a.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            }
            val prefs = a.getSharedPreferences("colton", Context.MODE_PRIVATE)
            val ring = RingView(a, p, Theme.animations(a)).apply { big = "—"; small = T.ready }
            addView(ring, LinearLayout.LayoutParams(a.dp(220), a.dp(220)).apply { gravity = Gravity.CENTER_HORIZONTAL; setMargins(0, a.dp(8), 0, a.dp(8)) })
            val status = a.text(if (onWifi) T.statusWifi else T.statusMobile, 15f, Theme.dimText(p), gravity = Gravity.CENTER)
            addView(status.apply { setPadding(0, 0, 0, a.dp(10)) })
            val ping = a.row(p, T.rowPing, "—"); val down = a.row(p, T.rowDown, "—"); val up = a.row(p, T.rowUp, "—")
            addView(ping); addView(down); addView(up)
            val last = a.text(prefs.getString("last_speed", null)?.let { T.lastTestPrefix + it } ?: T.noTestYet, 14f, Theme.dimText(p), gravity = Gravity.CENTER)
            fun valueOf(r: LinearLayout) = r.getChildAt(1) as TextView
            var running = false
            lateinit var btn: Button
            fun phase(label: String, mbps: Float) { ring.small = label; ring.big = "%.1f".format(mbps); ring.fraction = (mbps / 200f).coerceIn(0f, 1f) }
            var confirming = false
            fun go() {
                if (running) return
                running = true; btn.alpha = 0.7f; btn.text = T.testing; valueOf(ping).text = "…"; valueOf(down).text = "—"; valueOf(up).text = "—"; ring.big = "…"; ring.small = T.httpResp; ring.fraction = 0f
                SpeedTest.run(a.lifecycleScope, object : SpeedTest.Listener {
                    override fun onPing(ms: Long) { valueOf(ping).text = T.msVal(ms); ring.small = T.downPhase }
                    override fun onDownloadProgress(mbps: Float) { valueOf(down).text = T.mbpsVal(mbps); phase(T.downPhase, mbps) }
                    override fun onUploadProgress(mbps: Float) { valueOf(up).text = T.mbpsVal(mbps); phase(T.upPhase, mbps) }
                    override fun onDone(result: SpeedTest.Result) {
                        running = false; btn.alpha = 1f; btn.text = T.retest; status.text = T.testDone
                        valueOf(ping).text = T.msVal(result.pingMs) + " ±" + result.jitterMs; valueOf(down).text = T.mbpsVal(result.downloadMbps); valueOf(up).text = T.mbpsVal(result.uploadMbps)
                        ring.big = "%.1f".format(result.downloadMbps); ring.small = T.downPhase; ring.fraction = (result.downloadMbps / 200f).coerceIn(0f, 1f)
                        val c = Calendar.getInstance(); val stamp = "${Fmt.shortDay(c.timeInMillis)} ${Fmt.hour(c.timeInMillis)}"
                        SpeedHistory.add(a, SpeedHistory.Entry(System.currentTimeMillis(), result.pingMs, result.jitterMs, result.downloadMbps, result.uploadMbps, onWifi))
                        prefs.edit().putString("last_speed", T.lastTestStamp(stamp, result.downloadMbps, result.uploadMbps)).apply()
                        last.text = T.lastTestPrefix + prefs.getString("last_speed", "")
                    }
                    override fun onError(message: String) { running = false; btn.alpha = 1f; btn.text = T.retry; status.text = T.testFailed; ring.big = "—"; ring.small = T.failed; listOf(ping, down, up).forEach { r -> if (valueOf(r).text == "…") valueOf(r).text = "—" } }
                })
            }
            btn = a.pill(p, T.startTest) {
                if (running) return@pill
                if (onWifi) go() else run { if (confirming) return@pill; confirming = true; AlertDialog.Builder(a).setMessage(T.mobileDialog).setPositiveButton(T.continueBtn) { _, _ -> go() }.setNegativeButton(T.cancelBtn, null).setOnDismissListener { confirming = false }.show() }
            }
            addView(btn); addView(last)
            addView(a.pill(p, T.t("المراقبة الحية والسجل", "Live monitor and history"), filled = false) { a.push(LiveScreen()) })
        }
    }
}

class SettingsScreen : Screen() {
    override val title get() = T.settings
    override fun view(a: MainActivity): View {
        val p = Theme.current(a)
        return wrap(a) {
            addView(a.text(T.appearance, 17f, p.text, true).apply { setPadding(0, 0, 0, a.dp(6)) })
            val dm = Theme.isDarkMode(a)
            addView(LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = Lang.dir()
                listOf(T.dark to true, T.light to false).forEach { (lbl, d) ->
                    addView(a.pill(p, lbl, filled = dm == d) { Theme.setDarkMode(a, d); a.recreate() }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(a.dp(3), 0, a.dp(3), 0) })
                } })
            addView(themeGrid(a, p, 3, a.resources.displayMetrics.widthPixels - a.dp(32)))
            addView(a.text(T.language, 17f, p.text, true).apply { setPadding(0, a.dp(14), 0, a.dp(6)) })
            addView(LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = Lang.dir()
                listOf("العربية" to false, "English" to true).forEach { (lbl, en) ->
                    addView(a.pill(p, lbl, filled = T.en == en) { if (T.en != en) { Lang.setEn(a, en); a.recreate() } }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(a.dp(3), 0, a.dp(3), 0) })
                } })
            addView(a.text(if (T.en) "Units" else "الوحدات", 17f, p.text, true).apply { setPadding(0, a.dp(14), 0, a.dp(6)) })
            addView(LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = Lang.dir()
                listOf((if (T.en) "1024 (like Settings)" else "١٠٢٤ (زي الإعدادات)") to false, (if (T.en) "1000 (decimal)" else "١٠٠٠ (عشري)") to true).forEach { (lbl, si) ->
                    addView(a.pill(p, lbl, filled = (Units.base(a) == Units.SI) == si) { Units.setSi(a, si); a.recreate() }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(a.dp(4), 0, a.dp(4), 0) })
                } })
            addView(a.text(T.motion, 17f, p.text, true).apply { setPadding(0, a.dp(14), 0, a.dp(6)) })
            addView(LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL; layoutDirection = Lang.dir(); gravity = Gravity.CENTER_VERTICAL
                setPadding(a.dp(14), a.dp(10), a.dp(14), a.dp(10)); background = Theme.cardBg(p, a.dp(14).toFloat())
                val sw = com.google.android.material.materialswitch.MaterialSwitch(a).apply {
                    isChecked = Theme.animations(a); contentDescription = T.motionSw
                    thumbTintList = android.content.res.ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(Theme.onAccent(p), Theme.dimText(p)))
                    trackTintList = android.content.res.ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(p.accent2, Theme.withAlpha(p.text, 40)))
                }
                addView(a.text(T.motionSw, 16f, p.text), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(sw)
                isClickable = true; setOnClickListener { sw.isChecked = !sw.isChecked }
                sw.setOnCheckedChangeListener { _, on -> Theme.setAnimations(a, on); a.recreate() }
            })
            addView(a.text(T.goalTitle, 17f, p.text, true).apply { setPadding(0, a.dp(14), 0, a.dp(6)) })
            val goals = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = Lang.dir() }
            listOf(1L, 2L, 5L, 10L).forEach { gb ->
                goals.addView(a.pill(p, T.goalLabel(gb), filled = Theme.goal(a) == gb * 1_000_000_000L) { Theme.setGoal(a, gb * 1_000_000_000L); a.recreate() },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(a.dp(2), 0, a.dp(2), 0) })
            }
            addView(goals)
            addView(a.text(T.accuracy, 17f, p.text, true).apply { setPadding(0, a.dp(14), 0, a.dp(6)) })
            addView(a.row(p, T.usagePerm, if (NetStats.hasAccess(a)) T.granted else T.notGranted))
            addView(a.pill(p, T.openPermSettings, filled = false) { a.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) })
            addView(a.pill(p, T.readings, filled = false) { a.push(VerifyScreen()) })
            val ver = runCatching { a.packageManager.getPackageInfo(a.packageName, 0).versionName }.getOrNull() ?: ""
            addView(a.text("COLTON $ver", 13f, Theme.dimText(p), gravity = Gravity.CENTER).apply { setPadding(0, a.dp(14), 0, 0) })
        }
    }
}

/** شاشة تحقق: بتعرض أرقام اليوم من قراءتين مختلفتين لنفس بيانات النظام عشان تقارنها بشاشة إعدادات أندرويد. */
/** بيعرض قراءات مختلفة لنفس سجل النظام جنب بعض. مفيش ضمان إنها تطابق شاشة أي جهاز؛ المقارنة بتتعمل بالعين على الموبايل. */
class VerifyScreen : Screen() {
    override val title get() = T.readings
    override fun view(a: MainActivity): View {
        val p = Theme.current(a)
        return wrap(a) {
            val box = a.column(p); addView(box)
            if (!NetStats.hasAccess(a)) { box.addView(a.text(T.grantFirst, 15f, p.text)); return@wrap }
            box.addView(a.text(T.reading, 15f, Theme.dimText(p)))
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
                    r(T.rSingle, direct?.let { "${Fmt.size(a, it)} · $it ${if (T.en) "bytes" else "بايت"}" } ?: "—")
                    r(T.rSumHours, sumH?.let { "${Fmt.size(a, it)} · $it ${if (T.en) "bytes" else "بايت"}" } ?: "—")
                    r(T.rFirst, first?.let { "${Fmt.fullDay(it)} ${Fmt.hour(it)}" } ?: "—")
                    r(T.rBucket, d.bucketMs?.let { "${it / 60000} ${T.minute}" } ?: "—")
                    r(T.rAndroid, "${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
                    r(T.rTz, java.util.TimeZone.getDefault().id)
                    box.addView(a.text(T.last7Header, 14f, Theme.dimText(p)).apply { setPadding(0, a.dp(8), 0, a.dp(4)) })
                    for (k in 1..7) {
                        val ds = NetStats.addDays(s, -k); val de = NetStats.addDays(ds, 1)
                        val one = NetStats.rawTotal(a, ds, de)
                        val dd = NetStats.day(a, ds, now)
                        val hs = dd.hours.mapNotNull { it.bytes }.let { if (it.isEmpty()) null else it.sum() }
                        r(Fmt.fullDay(ds), "${one ?: "—"} | ${hs ?: "—"}")
                    }
                    val export = Readings.text(d, direct, first, now, java.util.TimeZone.getDefault(), (a.packageManager.getPackageInfo(a.packageName, 0).versionName ?: "?"))
                    box.addView(a.pill(p, T.copyBtn) {
                        (a.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("COLTON readings", export))
                        android.widget.Toast.makeText(a, T.copied, android.widget.Toast.LENGTH_SHORT).show()
                    })
                    box.addView(a.text((if (d.coarse) T.verifyCoarse else "") + T.verifyNote, 15f, Theme.dimText(p)).apply { setPadding(0, a.dp(8), 0, 0) })
                }
            }
        }
    }
}

/** شبكة اختيار السمات (سمة واحدة لكل عائلة لونية، بحسب الوضع الحالي). */
fun themeGrid(a: MainActivity, p: Theme.P, cols: Int, totalW: Int): GridLayout {
    val g = GridLayout(a).apply { columnCount = cols; layoutDirection = Lang.dir() }
    val w = totalW / cols
    val dm = Theme.isDarkMode(a)
    Theme.families.map { Theme.variant(it, dm) }.forEach { t ->
        g.addView(a.text(Theme.label(t), 14f, t.text, true, Gravity.CENTER).apply {
            text = android.text.SpannableString(" " + Theme.label(t) + " ").apply { setSpan(android.text.style.BackgroundColorSpan(t.card), 0, length, 0) }
            background = Theme.swatch(t).also { it.cornerRadius = a.dp(14).toFloat(); it.setStroke(if (t.family == p.family) a.dp(3) else a.dp(1), if (t.family == p.family) t.accent2 else t.accent) }
            setOnClickListener { Theme.setFamily(a, t.family); a.recreate() }; pressable()
        }, GridLayout.LayoutParams().apply { width = w - a.dp(8); height = a.dp(64); setMargins(a.dp(4), a.dp(4), a.dp(4), a.dp(4)) })
    }
    return g
}

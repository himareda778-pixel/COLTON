package com.colton.wifimeter

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.AppCompatButton
import androidx.lifecycle.lifecycleScope
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Consumption has four real destinations. The tab strip never scrolls away.
 * Calendar selection opens a day. Chart and week share that exact snapshot. */
class ConsumptionController(
    private val activity: MainActivity,
    private val host: FrameLayout,
    saved: Bundle? = null
) {
    enum class Page(val label: String) { CALENDAR("التقويم"), DAY("الفترات"), GRAPH("الرسم"), WEEK("الأسبوع") }
    internal var page = Page.values().getOrElse(saved?.getInt("usage_page") ?: 0) { Page.CALENDAR }
        private set
    internal var selectedDay = saved?.getLong("usage_day")?.takeIf { it > 0 }
        ?: UsageHistory.dayStartOf(System.currentTimeMillis())
        private set
    private var month = UsageStore.monthStart(selectedDay)
    internal var snapshot: UsageStore.Snapshot? = null
        private set
    internal var loading = false
        private set
    private var error: String? = null
    private var job: Job? = null
    private var generation = 0
    private var visible = false
    private var resumed = false
    private var permissionLast = hasPermission()
    private var ring: DayRingView? = null
    private var scrollPosition = 0
    private var scroller: ScrollView? = null
    private val p get() = ThemeManager.current(activity)
    private fun dp(v: Int) = (v * activity.resources.displayMetrics.density + 0.5f).toInt()
    private fun col() = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    private fun row() = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
    }
    private fun lp(w: Int = -1, h: Int = -2) = LinearLayout.LayoutParams(w, h)
    private fun text(value: String, size: Float = 14f, color: Int = p.text, bold: Boolean = false) = TextView(activity).apply {
        text = value; textSize = size; setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        textDirection = View.TEXT_DIRECTION_LOCALE
    }
    private fun button(label: String, tagName: String, selected: Boolean = false, action: () -> Unit) = AppCompatButton(activity).apply {
        text = label; tag = tagName; textSize = 12f; isAllCaps = false
        minWidth = 0; minimumWidth = 0; minHeight = dp(44); minimumHeight = dp(44)
        setPadding(dp(7), dp(4), dp(7), dp(4))
        background = if (selected) GradientDrawable(GradientDrawable.Orientation.TL_BR,
            ThemeManager.accentGradient(p)).apply { cornerRadius = dp(13).toFloat() }
        else GradientDrawable().apply {
            cornerRadius = dp(13).toFloat(); setColor(Color.TRANSPARENT); setStroke(dp(1), p.tick)
        }
        setTextColor(if (selected) Color.WHITE else p.text)
        contentDescription = label
        setOnClickListener { action() }
        setOnTouchListener { v, e ->
            if (e.action == MotionEvent.ACTION_DOWN) v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(80).start()
            if (e.action == MotionEvent.ACTION_UP || e.action == MotionEvent.ACTION_CANCEL)
                v.animate().scaleX(1f).scaleY(1f).setDuration(110).start()
            false
        }
    }
    private fun card(): LinearLayout = col().apply {
        setPadding(dp(14), dp(14), dp(14), dp(14))
        background = GradientStrokeDrawable(p.card, ThemeManager.cardStrokeGradient(p), dp(1).toFloat(), dp(18).toFloat())
        layoutParams = lp().apply { bottomMargin = dp(12) }
    }
    private fun gap(parent: LinearLayout, height: Int = 10) = parent.addView(View(activity), lp(-1, dp(height)))
    private fun mb(bytes: Long) = if (bytes in 1L..104857L) "<0.1" else String.format(Locale.US, "%.1f", bytes / 1048576.0)
    private fun amount(bytes: Long) = "${mb(bytes)} ميجا"
    private fun shortRange(s: UsageHistory.Slot) = if (s.crossesDay)
        UsageHistory.datedRange(s.start, s.end) else UsageHistory.bucketRangeLabel(s.start, s.end)

    fun save(out: Bundle) { out.putInt("usage_page", page.ordinal); out.putLong("usage_day", selectedDay) }
    fun setVisible(value: Boolean) {
        visible = value; ring?.flowEnabled = visible && resumed
        if (value && snapshot == null && !loading) refresh()
    }
    fun resume() {
        resumed = true
        val permission = hasPermission()
        if (permission != permissionLast) {
            permissionLast = permission; snapshot = null; error = null
            if (permission) refresh() else { job?.cancel(); generation++; loading = false; render() }
        } else if (visible && !loading && (snapshot == null || System.currentTimeMillis() - (snapshot?.queriedAt ?: 0) > 60_000L)) refresh()
        ring?.flowEnabled = visible
    }
    fun pause() { resumed = false; ring?.flowEnabled = false }
    fun back(): Boolean {
        if (page == Page.CALENDAR) return false
        open(Page.CALENDAR); return true
    }
    internal fun open(next: Page) {
        if (page == next) return
        page = next; scrollPosition = 0; render()
    }
    internal fun select(day: Long) {
        if (day > UsageHistory.dayStartOf(System.currentTimeMillis())) return
        selectedDay = day; page = Page.DAY; scrollPosition = 0
        val targetMonth = UsageStore.monthStart(day)
        if (targetMonth != month) { month = targetMonth; refresh() } else render()
    }
    private fun hasPermission(): Boolean {
        val ops = activity.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        val mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), activity.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }
    internal fun refresh() {
        if (!hasPermission()) { job?.cancel(); generation++; snapshot = null; loading = false; render(); return }
        job?.cancel()
        val token = ++generation
        val targetMonth = month
        // keep what is on screen while the same month reloads; blank only when the month really changes
        loading = true; error = null; snapshot = snapshot?.takeIf { it.month == targetMonth }; render()
        job = activity.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { UsageStore.load(activity.applicationContext, targetMonth) } }
            if (generation != token || month != targetMonth) return@launch
            loading = false
            result.onSuccess { snapshot = it }.onFailure {
                error = if (it is SecurityException) "صلاحية الاستخدام مش متاحة. افتح إعدادات الوصول وفعّل COLTON."
                    else "تعذّر قراءة سجل أندرويد. جرّب التحديث، مفيش بيانات اتعتبرت صفر."
            }
            render()
        }
    }
    /** Test seam injects raw rows through the same immutable model used in production. */
    internal fun acceptSnapshot(value: UsageStore.Snapshot, day: Long = selectedDay) {
        generation++; job?.cancel(); loading = false; error = null
        month = value.month; selectedDay = day; snapshot = value; render()
    }
    internal fun showFailureForTest(message: String) { snapshot = null; loading = false; error = message; render() }

    fun render() {
        ring?.flowEnabled = false; ring = null; host.removeAllViews()
        val root = col().apply { setPadding(dp(14), 0, dp(14), 0); layoutDirection = View.LAYOUT_DIRECTION_RTL }
        host.addView(root, FrameLayout.LayoutParams(-1, -1))
        val heading = row()
        heading.addView(text("استهلاك Wi-Fi", 18f, bold = true), lp(0, -2).apply { weight = 1f })
        heading.addView(button("ⓘ", "usage_info") { explain() }, lp(dp(44), dp(44)))
        heading.addView(button(if (loading) "…" else "تحديث", "usage_refresh") { refresh() }.apply { isEnabled = !loading }, lp(dp(64), dp(44)).apply { marginStart = dp(6) })
        root.addView(heading)
        gap(root, 8)
        val tabs = row()
        Page.values().forEach { tab ->
            tabs.addView(button(tab.label, "tab_${tab.name}", tab == page) { open(tab) },
                lp(0, dp(46)).apply { weight = 1f; marginStart = dp(3); marginEnd = dp(3) })
        }
        root.addView(tabs)
        gap(root)
        scroller = ScrollView(activity).apply { isFillViewport = true; isVerticalScrollBarEnabled = false }
        root.addView(scroller, lp(-1, 0).apply { weight = 1f })
        val body = col().apply { setPadding(0, 0, 0, dp(12)) }
        scroller!!.addView(body)
        if (!hasPermission() && snapshot == null) {
            val c = card()
            c.addView(text("فعّل سجل الاستهلاك", 19f, bold = true))
            gap(c)
            c.addView(text("علشان التقويم يعرض استهلاك الواي فاي، فعّل الوصول لبيانات الاستخدام لـ COLTON من إعدادات أندرويد.", 14f, p.textDim))
            gap(c)
            c.addView(button("فتح إعدادات الوصول", "grant_usage") {
                runCatching { activity.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                    .onFailure { error = "إعدادات الوصول مش متاحة على الجهاز ده."; render() }
            })
            body.addView(c)
            return
        }
        if (page == Page.CALENDAR) monthHeader(body) else dayHeader(body)
        if (loading) { body.addView(card().apply { addView(text("بنقرأ سجل أندرويد…", 16f, p.textDim)) }); return }
        error?.let { message ->
            body.addView(card().apply { addView(text(message, 15f, p.textDim)); gap(this)
                addView(button("حاول تاني", "retry_usage") { refresh() }) }); return
        }
        val data = snapshot
        if (data == null) { body.addView(text("مفيش سجل محمّل. اضغط تحديث.", 14f, p.textDim)); return }
        when (page) {
            Page.CALENDAR -> calendar(body, data)
            Page.DAY -> intervals(body, data.day(selectedDay))
            Page.GRAPH -> graph(body, data.day(selectedDay))
            Page.WEEK -> week(body, data)
        }
        body.addView(text("آخر قراءة: ${UsageHistory.fullStamp(data.queriedAt)} · الأرقام من سجل أندرويد", 10f, p.textDim).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0)
        })
        scroller!!.setOnScrollChangeListener { _, _, y, _, _ -> scrollPosition = y }
        scroller!!.post { scroller?.scrollTo(0, scrollPosition.coerceAtLeast(0)) }
    }
    private fun monthHeader(body: LinearLayout) {
        val r = row()
        r.addView(button("‹", "previous_month") { changeMonth(-1) }, lp(dp(44), dp(44)))
        r.addView(text(UsageHistory.monthYearLabel(month), 18f, p.accent2, true).apply { gravity = Gravity.CENTER }, lp(0, -2).apply { weight = 1f })
        r.addView(button("›", "next_month") { changeMonth(1) }.apply {
            isEnabled = month < UsageStore.monthStart(System.currentTimeMillis()); alpha = if (isEnabled) 1f else .35f
        }, lp(dp(44), dp(44)))
        body.addView(r); gap(body)
    }
    internal fun changeMonth(delta: Int) {
        val next = UsageStore.addMonths(month, delta)
        if (next > UsageStore.monthStart(System.currentTimeMillis())) return
        month = next; selectedDay = if (next == UsageStore.monthStart(System.currentTimeMillis()))
            UsageHistory.dayStartOf(System.currentTimeMillis()) else next
        scrollPosition = 0; refresh()
    }
    private fun dayHeader(body: LinearLayout) {
        val r = row()
        r.addView(button("‹", "previous_day") { moveDay(if (page == Page.WEEK) -7 else -1) }, lp(dp(44), dp(44)))
        r.addView(button("${UsageHistory.dayLabel(selectedDay)} · ${UsageHistory.monthYearLabel(selectedDay)}", "choose_date") {
            open(Page.CALENDAR)
        }, lp(0, dp(48)).apply { weight = 1f; marginStart = dp(6); marginEnd = dp(6) })
        r.addView(button("›", "next_day") { moveDay(if (page == Page.WEEK) 7 else 1) }.apply {
            isEnabled = selectedDay < UsageHistory.dayStartOf(System.currentTimeMillis()); alpha = if (isEnabled) 1f else .35f
        }, lp(dp(44), dp(44)))
        body.addView(r); gap(body)
    }
    private fun moveDay(delta: Int) {
        val keep = page
        select(minOf(UsageStore.addDays(selectedDay, delta), UsageHistory.dayStartOf(System.currentTimeMillis()))); page = keep; render()
    }
    private fun calendar(body: LinearLayout, snapshot: UsageStore.Snapshot) {
        val totals = snapshot.totals()
        val c = card()
        c.addView(text("كل يوم وإجماليه بالميجا", 15f, bold = true))
        c.addView(text("اختار يوم عشان تفتح فتراته", 12f, p.textDim))
        gap(c)
        val days = UsageStore.monthDays(month)
        val firstDow = Calendar.SATURDAY
        val first = Calendar.getInstance().apply { timeInMillis = month }
        val lead = (first.get(Calendar.DAY_OF_WEEK) - firstDow + 7) % 7
        val names = arrayOf("سبت", "أحد", "اتن", "تلا", "أربع", "خمي", "جمع")
        val header = row()
        names.forEach { header.addView(text(it, 10f, p.textDim).apply { gravity = Gravity.CENTER }, lp(0, dp(25)).apply { weight = 1f }) }
        c.addView(header)
        val count = ((lead + days.size + 6) / 7) * 7
        val today = UsageHistory.dayStartOf(System.currentTimeMillis())
        var r = row()
        for (i in 0 until count) {
            if (i % 7 == 0) { r = row(); c.addView(r) }
            val index = i - lead
            if (index !in days.indices) { r.addView(View(activity), lp(0, dp(56)).apply { weight = 1f; setMargins(dp(1), dp(2), dp(1), dp(2)) }); continue }
            val day = days[index]
            val total = totals[day]
            val selected = selectedDay == day
            val cell = col().apply {
                tag = "calendar_$day"; gravity = Gravity.CENTER
                val future = day > today
                isEnabled = !future; alpha = if (future) .27f else 1f
                background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(if (selected) p.accentDark else Color.TRANSPARENT)
                    if (day == today) setStroke(dp(1), p.accent2)
                }
                setOnClickListener { select(day) }
                val value = if (future) "" else if (total?.hasData == true) mb(total.bytes) else "—"
                contentDescription = "${UsageHistory.dayLabel(day)}: " + if (total?.hasData == true) amount(total.bytes) else "بلا تسجيل"
                addView(text(UsageHistory.dayOfMonthLabel(day), 14f, if (selected) Color.WHITE else p.text, true).apply { gravity = Gravity.CENTER; maxLines = 1 })
                addView(text(value, 10f, if (selected) Color.WHITE else p.textDim).apply { tag = "cell_total_$day"; maxLines = 1; gravity = Gravity.CENTER
                    androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(this, 8, 10, 1, android.util.TypedValue.COMPLEX_UNIT_SP) })
            }
            r.addView(cell, lp(0, dp(56)).apply { weight = 1f; setMargins(dp(1), dp(2), dp(1), dp(2)) })
        }
        gap(c, 8)
        c.addView(text("— بلا تسجيل، مش صفر · اليوم الجاري غير نهائي", 11f, p.textDim))
        body.addView(c)
        val recorded = totals.values.filter { it.hasData }
        val summary = card()
        summary.addView(text("مجموع الأيام المسجّلة", 12f, p.textDim))
        summary.addView(text(if (recorded.isEmpty()) "—" else amount(recorded.sumOf { it.bytes }), 23f, p.accent2, true).apply { tag = "month_total" })
        summary.addView(text("${recorded.size} يوم فيه تسجيل · الفترات العابرة لليوم في تفاصيله", 11f, p.textDim))
        body.addView(summary)
    }
    private fun summary(body: LinearLayout, data: UsageHistory.DayData) {
        val c = card()
        val line = row()
        line.addView(text("إجمالي الفترات المسجّلة", 12f, p.textDim), lp(0, -2).apply { weight = 1f })
        line.addView(text(if (data.hasData) amount(data.total) else "—", 22f, p.accent2, true).apply { tag = "day_total" })
        c.addView(line)
        val labels = mutableListOf<String>()
        if (data.slots.any { !it.recorded }) labels.add("فيه فترات بلا تسجيل")
        if (data.hasOngoing || selectedDay == UsageHistory.dayStartOf(System.currentTimeMillis())) labels.add("غير نهائي")
        if (data.hasOverlap) labels.add("فترات متداخلة")
        if (labels.isNotEmpty()) c.addView(text(labels.joinToString(" · "), 11f, p.textDim))
        body.addView(c)
    }
    private fun intervals(body: LinearLayout, data: UsageHistory.DayData) {
        summary(body, data)
        val normal = data.slots.filter { !it.crossesDay }
        if (normal.isEmpty()) body.addView(card().apply { addView(text("مفيش فترات مسجلة لليوم ده.", 15f, p.textDim)) })
        normal.forEach { slot ->
            val c = card()
            val r = row()
            r.addView(text(shortRange(slot), 14f, bold = true), lp(0, -2).apply { weight = 1f })
            r.addView(text(if (slot.recorded) amount(slot.bytes) else "—", 17f, if (slot.recorded) p.accent2 else p.textDim, true))
            c.addView(r)
            val status = when {
                !slot.recorded -> "بلا تسجيل، مش صفر"
                slot.ongoing -> "غير نهائية"
                slot.overlapsOthers -> "فترة متداخلة"
                else -> ""
            }
            if (status.isNotEmpty()) c.addView(text(status, 11f, p.textDim))
            c.tag = "interval_${slot.start}_${slot.end}"; body.addView(c)
        }
        crossings(body, data)
    }
    private fun crossings(body: LinearLayout, data: UsageHistory.DayData) {
        val crossing = data.slots.filter { it.recorded && it.crossesDay }
        if (crossing.isEmpty()) return
        val c = card()
        c.addView(text("فترات عابرة لليوم", 15f, bold = true))
        c.addView(text("بكامل مداها وقيمتها، خارج إجمالي اليوم", 11f, p.textDim))
        crossing.forEach { s -> gap(c); c.addView(text(shortRange(s), 13f)); c.addView(text(amount(s.bytes), 17f, p.accent2, true)) }
        body.addView(c)
    }
    private fun graph(body: LinearLayout, data: UsageHistory.DayData) {
        summary(body, data)
        val slots = data.slots.filter { it.inDay }
        if (slots.isEmpty()) {
            body.addView(card().apply { addView(text("مفيش بيانات مرسومة لليوم ده. الفراغ مش استهلاك صفر.", 15f, p.textDim)) })
            crossings(body, data); return
        }
        val c = card()
        c.addView(text("توزيع استهلاك اليوم", 15f, bold = true))
        val frame = FrameLayout(activity)
        val ringView = DayRingView(activity).apply {
            slices = slots.mapIndexed { i, s -> DayRingView.Slice(i, s.bytes, blend(p.accent, p.accent2, i.toFloat() / maxOf(1, slots.size - 1))) }
            trackColor = p.track; flowEnabled = visible && resumed
            onSliceClick = { open(Page.DAY) }; contentDescription = "توزيع إجمالي الاستهلاك على الفترات. اضغط للفترات."
        }
        frame.addView(ringView, FrameLayout.LayoutParams(-1, dp(170)))
        frame.addView(text("${slots.size}\nفترات مسجلة", 15f, p.text, true).apply { gravity = Gravity.CENTER; isClickable = false }, FrameLayout.LayoutParams(-1, dp(170)))
        c.addView(frame); ring = ringView
        c.addView(text("الأقواس حسب الميجا · الفقاعات للزينة", 11f, p.textDim).apply { gravity = Gravity.CENTER })
        val chart = card()
        chart.addView(text("ميجا لكل فترة", 16f, bold = true))
        chart.addView(text("طول العمود = الاستهلاك، مش مدة الفترة", 11f, p.textDim))
        gap(chart)
        val max = slots.maxOf { it.bytes }.coerceAtLeast(1L)
        slots.forEach { slot ->
            chart.addView(text(shortRange(slot) + if (slot.ongoing) " · غير نهائية" else "", 12f))
            val r = row()
            r.addView(AmountBar(activity).apply { set(slot.bytes, max, p.track, p.accent, p.accent2) }, lp(0, dp(25)).apply { weight = 1f })
            r.addView(text(amount(slot.bytes), 12f, p.accent2, true).apply { gravity = Gravity.END }, lp(dp(95), dp(25)))
            chart.addView(r); gap(chart, 8)
        }
        body.addView(chart); body.addView(c); crossings(body, data)
    }
    private fun week(body: LinearLayout, snapshot: UsageStore.Snapshot) {
        val dayNum = Calendar.getInstance().apply { timeInMillis = selectedDay }.get(Calendar.DAY_OF_MONTH)
        val start = UsageStore.addDays(selectedDay, -((dayNum - 1) % 7))
        val days = (0..6).map { UsageStore.addDays(start, it) }
            .filter { UsageStore.monthStart(it) == month && it <= UsageHistory.dayStartOf(snapshot.queriedAt) }
        val data = days.map { snapshot.day(it) }
        val c = card()
        c.addView(text("أسبوع ${UsageHistory.weekLabel(start, UsageStore.addDays(days.lastOrNull() ?: start, 1))}", 17f, bold = true))
        c.addView(text("مجموع أيام الأسبوع المسجّلة", 12f, p.textDim))
        c.addView(text(if (data.none { it.hasData }) "—" else amount(data.sumOf { it.total }), 25f, p.accent2, true))
        c.addView(text("الفترات العابرة لليوم خارج المجموع، وتظهر في تفاصيل اليوم", 11f, p.textDim))
        body.addView(c)
        val max = data.maxOfOrNull { it.total }?.coerceAtLeast(1) ?: 1
        data.forEach { d ->
            val item = card()
            val r = row()
            r.addView(text(UsageHistory.dayLabel(d.dayStart), 15f, bold = true), lp(0, -2).apply { weight = 1f })
            r.addView(text(if (d.hasData) amount(d.total) else "—", 16f, p.accent2, true))
            item.addView(r)
            item.addView(AmountBar(activity).apply { set(d.total, max, p.track, p.accent, p.accent2) }, lp(-1, dp(22)))
            item.addView(text(if (d.hasData) "اضغط للفترات" else "بلا تسجيل، مش صفر", 11f, p.textDim))
            item.setOnClickListener { select(d.dayStart) }; item.isFocusable = true
            body.addView(item)
        }
    }
    private fun blend(a: Int, b: Int, f: Float) = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt())
    private fun explain() {
        AlertDialog.Builder(activity).setTitle("عن بيانات الاستهلاك")
            .setMessage("المصدر: سجل Wi-Fi المتاح لملف المستخدم الحالي في أندرويد، تحميل ورفع مع بعض. الميجا هنا = 1,048,576 بايت.\n\nكل رقم يخص بداية ونهاية الفترة اللي النظام رجّعها، مش وقت فتح تطبيق، ومش توزيع تقديري على دقائق.\n\nالفترات غير المسجلة بتظهر بشرطة، مش صفر. اليوم الجاري وأحدث أرقام النظام ممكن تتأخر أو تتغير. الصفر بيتعرض بس لو النظام رجّع فترة قيمتها صفر.\n\nالفترة اللي بتعدي منتصف الليل بتظهر كاملة بتاريخيها، خارج إجمالي الأيام والشهر والأسبوع، عشان ما نقسمش بايتاتها بالتخمين. الفترات المتداخلة بتفضل بمداها الأصلي.\n\nالتقويم والفترات والرسم والأسبوع كلهم من نفس القراءة. زر تحديث بيبدّل القراءة كلها مع بعض. التطبيق مش بيعرض بيانات راوتر البيت أو باقي الأجهزة.")
            .setPositiveButton("تمام", null).show()
    }
}

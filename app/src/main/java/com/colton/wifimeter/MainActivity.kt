package com.colton.wifimeter

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.drawerlayout.widget.DrawerLayout
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private enum class Mode { DAY, WEEK }

    private lateinit var drawerLayout: DrawerLayout
    private lateinit var gauge: GaugeView
    private lateinit var tvPing: TextView
    private lateinit var tvDownload: TextView
    private lateinit var tvUpload: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvBest: TextView
    private lateinit var btnStart: MaterialButton
    private lateinit var btnRefresh: MaterialButton
    private lateinit var btnGrantUsage: MaterialButton
    private lateinit var btnModeDay: androidx.appcompat.widget.AppCompatButton
    private lateinit var btnModeWeek: androidx.appcompat.widget.AppCompatButton
    private lateinit var btnMenu: ImageButton
    private lateinit var bottomNav: BottomNavigationView
    private lateinit var speedSection: View
    private lateinit var usageSection: View
    private lateinit var permissionCard: View
    private lateinit var usageDataContainer: View
    private lateinit var tvMonthYear: TextView
    private lateinit var tvSelectorLabel: TextView
    private lateinit var selectorScroll: HorizontalScrollView
    private lateinit var selectorChips: LinearLayout
    private lateinit var selectorCalendar: LinearLayout
    private lateinit var tvCardTitle: TextView
    private lateinit var tvSelectedRange: TextView
    private lateinit var tvTotalLabel: TextView
    private lateinit var tvUsageBig: TextView
    private lateinit var ringContainer: View
    private lateinit var dayRing: DayRingView
    private lateinit var tvRingTotal: TextView
    private lateinit var tvRingSub: TextView
    private lateinit var hourChart: HourChartView
    private lateinit var tvPeak: TextView
    private lateinit var hourBlock: View
    private lateinit var btnTabIntervals: androidx.appcompat.widget.AppCompatButton
    private lateinit var btnTabTimeline: androidx.appcompat.widget.AppCompatButton
    private lateinit var intervalsContainer: LinearLayout
    private lateinit var tvTimelineHint: TextView
    private lateinit var dayTimeline: DayTimelineView
    private lateinit var dayBlock: View
    private lateinit var dayRowsContainer: LinearLayout
    private lateinit var tvDaysHint: TextView
    private lateinit var tvUsageStatus: TextView
    private lateinit var drawerPanel: View
    private lateinit var themeChipsContainer: LinearLayout

    private enum class DayTab { INTERVALS, TIMELINE }

    private var testRunning = false
    private var mode = Mode.DAY
    private var dayTab = DayTab.INTERVALS
    private var selectedDayStart: Long = 0L
    private var selectedWeekStart: Long = 0L
    private var selectedWeekEnd: Long = 0L
    private var cachedDay: UsageHistory.DayData? = null
    private var cachedWeek: UsageHistory.WeekData? = null
    private var monthTotals: Map<Long, UsageHistory.DayTotalRow>? = null
    private var monthTotalsLoading = false

    /** ألوان نيون ثابتة لتمييز التطبيقات في الخط الزمني (نقاط وأعمدة)، جزء من التصميم المعتمد. */
    private val appTimelineColors = listOf(
        Color.parseColor("#FF3CAC"), Color.parseColor("#35E0E6"),
        Color.parseColor("#8B5CF6"), Color.parseColor("#FFB86B"),
        Color.parseColor("#7CFC9B")
    )

    private fun appTimelineColor(index: Int): Int =
        appTimelineColors[index % appTimelineColors.size]

    private val prefs by lazy { getSharedPreferences("colton_prefs", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        drawerLayout = findViewById(R.id.drawerLayout)
        gauge = findViewById(R.id.gauge)
        tvPing = findViewById(R.id.tvPing)
        tvDownload = findViewById(R.id.tvDownload)
        tvUpload = findViewById(R.id.tvUpload)
        tvStatus = findViewById(R.id.tvStatus)
        tvBest = findViewById(R.id.tvBest)
        btnStart = findViewById(R.id.btnStart)
        btnRefresh = findViewById(R.id.btnRefresh)
        btnGrantUsage = findViewById(R.id.btnGrantUsage)
        btnModeDay = findViewById(R.id.btnModeDay)
        btnModeWeek = findViewById(R.id.btnModeWeek)
        btnMenu = findViewById(R.id.btnMenu)
        bottomNav = findViewById(R.id.bottomNav)
        speedSection = findViewById(R.id.speedSection)
        usageSection = findViewById(R.id.usageSection)
        permissionCard = findViewById(R.id.permissionCard)
        usageDataContainer = findViewById(R.id.usageDataContainer)
        tvMonthYear = findViewById(R.id.tvMonthYear)
        tvSelectorLabel = findViewById(R.id.tvSelectorLabel)
        selectorScroll = findViewById(R.id.selectorScroll)
        selectorChips = findViewById(R.id.selectorChips)
        selectorCalendar = findViewById(R.id.selectorCalendar)
        tvCardTitle = findViewById(R.id.tvCardTitle)
        tvSelectedRange = findViewById(R.id.tvSelectedRange)
        tvTotalLabel = findViewById(R.id.tvTotalLabel)
        tvUsageBig = findViewById(R.id.tvUsageBig)
        ringContainer = findViewById(R.id.ringContainer)
        dayRing = findViewById(R.id.dayRing)
        tvRingTotal = findViewById(R.id.tvRingTotal)
        tvRingSub = findViewById(R.id.tvRingSub)
        hourChart = findViewById(R.id.hourChart)
        tvPeak = findViewById(R.id.tvPeak)
        hourBlock = findViewById(R.id.hourBlock)
        btnTabIntervals = findViewById(R.id.btnTabIntervals)
        btnTabTimeline = findViewById(R.id.btnTabTimeline)
        intervalsContainer = findViewById(R.id.intervalsContainer)
        tvTimelineHint = findViewById(R.id.tvTimelineHint)
        dayTimeline = findViewById(R.id.dayTimeline)
        dayBlock = findViewById(R.id.dayBlock)
        dayRowsContainer = findViewById(R.id.dayRowsContainer)
        tvDaysHint = findViewById(R.id.tvDaysHint)
        tvUsageStatus = findViewById(R.id.tvUsageStatus)
        drawerPanel = findViewById(R.id.drawerPanel)
        themeChipsContainer = findViewById(R.id.themeChipsContainer)

        // الاختيار الافتراضي: النهاردة / الأسبوع الحالي
        selectedDayStart = UsageHistory.dayStartOf(System.currentTimeMillis())
        val weeks = UsageHistory.weeksOfMonthUpToToday()
        weeks.lastOrNull()?.let { selectedWeekStart = it.first; selectedWeekEnd = it.second }

        // زر القائمة على اليمين في الواجهة العربية، والقائمة بتفتح من نفس الناحية
        btnMenu.setOnClickListener { drawerLayout.openDrawer(Gravity.RIGHT) }

        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_speed -> { showSection(speedSection); true }
                R.id.nav_usage -> { showSection(usageSection); loadUsage(); true }
                else -> false
            }
        }

        btnModeDay.setOnClickListener { setMode(Mode.DAY) }
        btnModeWeek.setOnClickListener { setMode(Mode.WEEK) }
        btnRefresh.setOnClickListener {
            cachedDay = null; cachedWeek = null; monthTotals = null
            ensureMonthTotals()
            loadUsage()
        }
        btnStart.setOnClickListener { startSpeedTest() }
        btnGrantUsage.setOnClickListener {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }

        btnTabIntervals.setOnClickListener { setDayTab(DayTab.INTERVALS) }
        btnTabTimeline.setOnClickListener { setDayTab(DayTab.TIMELINE) }

        // الدوس على الحلقة يفتح قائمة الفترات
        dayRing.onSliceClick = {
            setDayTab(DayTab.INTERVALS)
            (usageSection as? android.widget.ScrollView)?.post {
                val r = android.graphics.Rect()
                intervalsContainer.getDrawingRect(r)
                (usageSection as android.widget.ScrollView).offsetDescendantRectToMyCoords(intervalsContainer, r)
                (usageSection as android.widget.ScrollView).smoothScrollTo(0, (r.top - dp(90)).coerceAtLeast(0))
            }
        }

        addButtonAnimations(findViewById(R.id.rootLayout))

        showBestLabel(newRecord = false)
        applyTheme()
    }

    override fun onPause() {
        dayRing.flowEnabled = false
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        dayRing.flowEnabled = true
        if (usageSection.visibility == View.VISIBLE) loadUsage()
    }

    /** تطبيق الثيم الحالي على كل حاجة، وإعادة بناء القوائم الملونة. */
    private fun applyTheme() {
        val root: View = findViewById(R.id.rootLayout)
        root.animate().cancel()
        root.animate().alpha(0.6f).setDuration(90).withEndAction {
            ThemeManager.apply(this, root, gauge, bottomNav, drawerPanel, btnMenu, hourChart)
            ThemeManager.buildChips(this, themeChipsContainer) { applyTheme() }
            styleGradientCards()
            styleModeButtons()
            buildSelectorChips()
            rerenderCached()
            root.animate().alpha(1f).setDuration(140).start()
        }.start()
    }

    /** تبديل بين قسمي السرعة والاستهلاك بحركة انتقال خفيفة. */
    private fun showSection(showView: View) {
        val sections = listOf(speedSection, usageSection)
        if (showView.visibility == View.VISIBLE) return
        for (section in sections) {
            if (section === showView || section.visibility != View.VISIBLE) continue
            section.animate().cancel()
            section.animate().alpha(0f).setDuration(120).withEndAction {
                section.visibility = View.GONE
                section.alpha = 1f
                showView.alpha = 0f
                showView.visibility = View.VISIBLE
                showView.animate().alpha(1f).setDuration(180).start()
            }.start()
            return
        }
        showView.alpha = 0f
        showView.visibility = View.VISIBLE
        showView.animate().alpha(1f).setDuration(180).start()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addButtonAnimations(view: View) {
        if (view is Button) {
            view.setOnTouchListener { v, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN ->
                        v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(120).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                }
                false
            }
        } else if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                addButtonAnimations(view.getChildAt(i))
            }
        }
    }

    private fun isOnWifi(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    // ---------- اختبار السرعة + الرقم القياسي ----------

    private fun bestDownload(): Float = prefs.getFloat("best_download_mbps", 0f)

    private fun showBestLabel(newRecord: Boolean, mbps: Float = bestDownload()) {
        tvBest.text = when {
            newRecord -> "🏆 ${getString(R.string.new_record)} ${formatMbps(mbps)}"
            mbps > 0f -> "${getString(R.string.best_label)} ${formatMbps(mbps)}"
            else -> ""
        }
    }

    private fun startSpeedTest() {
        if (testRunning) return
        if (!isOnWifi()) {
            tvStatus.text = "القياس بيشتغل على الواي فاي بس، عشان ما يستهلكش من باقة الموبايل. وصّل بالواي فاي وجرب تاني."
            return
        }
        testRunning = true
        btnStart.isEnabled = false
        tvStatus.text = getString(R.string.testing)
        tvPing.text = "--"
        tvDownload.text = "--"
        tvUpload.text = "--"
        gauge.setSpeed(0f, animate = false)

        SpeedTest.run(lifecycleScope, object : SpeedTest.Listener {
            override fun onPing(ms: Long) {
                tvPing.text = "$ms ms"
                tvStatus.text = "بنقيس سرعة التحميل…"
            }

            override fun onDownloadProgress(mbps: Float) {
                gauge.setSpeed(mbps)
                tvDownload.text = formatMbps(mbps)
            }

            override fun onUploadProgress(mbps: Float) {
                gauge.setSpeed(mbps)
                tvStatus.text = "بنقيس سرعة الرفع…"
                tvUpload.text = formatMbps(mbps)
            }

            override fun onDone(result: SpeedTest.Result) {
                gauge.setSpeed(result.downloadMbps)
                tvDownload.text = formatMbps(result.downloadMbps)
                tvUpload.text = formatMbps(result.uploadMbps)
                val best = bestDownload()
                if (result.downloadMbps > best && result.downloadMbps > 0f) {
                    prefs.edit().putFloat("best_download_mbps", result.downloadMbps).apply()
                    showBestLabel(newRecord = true, mbps = result.downloadMbps)
                    tvStatus.text = "القياس خلص - وكسّرت أسرع رقم سجلته قبل كده! كل اختبار بيستهلك حوالي ٣٥ ميجا من الباقة."
                } else {
                    showBestLabel(newRecord = false)
                    tvStatus.text = "القياس خلص. كل اختبار بيستهلك حوالي ٣٥ ميجا من الباقة."
                }
                testRunning = false
                btnStart.isEnabled = true
            }

            override fun onError(message: String) {
                tvStatus.text = "معرفناش نقيس: $message. اتأكد إنك متصل بالواي فاي وجرب تاني."
                testRunning = false
                btnStart.isEnabled = true
            }
        })
    }

    // ---------- قسم الاستهلاك ----------

    private fun hasUsageAccess(): Boolean {
        val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun setMode(m: Mode) {
        if (mode == m && (cachedDay != null || cachedWeek != null)) return
        mode = m
        styleModeButtons()
        buildSelectorChips()
        cachedDay = null
        cachedWeek = null
        loadUsage()
    }

    /** تبديل تبويب تفاصيل اليوم: قائمة الفترات أو الرسم الزمني. */
    private fun setDayTab(tab: DayTab) {
        dayTab = tab
        styleTabButtons()
        intervalsContainer.visibility = if (tab == DayTab.INTERVALS) View.VISIBLE else View.GONE
        dayTimeline.visibility = if (tab == DayTab.TIMELINE) View.VISIBLE else View.GONE
        tvTimelineHint.visibility = if (tab == DayTab.TIMELINE) View.VISIBLE else View.GONE
    }

    /** زر التبويب المختار مملوء بتدرج الثيم، والتاني بإطار بس - نفس أسلوب أزرار النمط. */
    private fun styleTabButtons() {
        val p = ThemeManager.current(this)
        fun style(b: androidx.appcompat.widget.AppCompatButton, on: Boolean) {
            if (on) {
                b.background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    ThemeManager.accentGradient(p)
                ).apply { cornerRadius = dp(14).toFloat() }
                b.setTextColor(Color.WHITE)
            } else {
                b.background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.TRANSPARENT)
                    setStroke(dp(1), p.accentDark)
                }
                b.setTextColor(p.accent)
            }
        }
        style(btnTabIntervals, dayTab == DayTab.INTERVALS)
        style(btnTabTimeline, dayTab == DayTab.TIMELINE)
    }

    /** الزرار المختار مملوء بتدرج ألوان الثيم، والتاني بإطار بس. */
    private fun styleModeButtons() {
        val p = ThemeManager.current(this)
        fun style(b: androidx.appcompat.widget.AppCompatButton, on: Boolean) {
            if (on) {
                b.background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    ThemeManager.accentGradient(p)
                ).apply { cornerRadius = dp(14).toFloat() }
                b.setTextColor(Color.WHITE)
            } else {
                b.background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.TRANSPARENT)
                    setStroke(dp(1), p.accentDark)
                }
                b.setTextColor(p.accent)
            }
        }
        style(btnModeDay, mode == Mode.DAY)
        style(btnModeWeek, mode == Mode.WEEK)
    }

    /** إطارات البطاقات الأساسية بتدرج ألوان الثيم (تدرجات في كل الثيمات). */
    private fun styleGradientCards() {
        val p = ThemeManager.current(this)
        val stroke = ThemeManager.cardStrokeGradient(p)
        findViewById<View>(R.id.selectorInner).background =
            GradientStrokeDrawable(p.card, stroke, dp(1).toFloat() + 0.5f, dp(20).toFloat())
        findViewById<View>(R.id.unifiedInner).background =
            GradientStrokeDrawable(p.card, stroke, dp(1).toFloat() + 0.5f, dp(20).toFloat())
        findViewById<View>(R.id.permissionInner).background =
            GradientStrokeDrawable(p.card, stroke, dp(1).toFloat() + 0.5f, dp(20).toFloat())
        dayRing.trackColor = p.track
    }

    /** عنوان بتدرج لوني على النص نفسه (زي التصميم المعتمد). */
    private fun applyGradientText(tv: TextView, colors: IntArray) {
        tv.post {
            if (tv.width <= 0) return@post
            tv.paint.shader = android.graphics.LinearGradient(
                0f, 0f, tv.width.toFloat(), 0f, colors, null, android.graphics.Shader.TileMode.CLAMP
            )
            tv.invalidate()
        }
    }

    private fun makeChip(text: String, selected: Boolean, onClick: () -> Unit): TextView {
        val p = ThemeManager.current(this)
        val bg = if (selected) {
            GradientDrawable(GradientDrawable.Orientation.TL_BR, ThemeManager.accentGradient(p)).apply {
                cornerRadius = dp(14).toFloat()
            }
        } else {
            GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.TRANSPARENT)
                setStroke(dp(1), p.accentDark)
            }
        }
        return TextView(this).apply {
            this.text = text
            textSize = 12.5f
            setTextColor(if (selected) Color.WHITE else p.accent)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = bg
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
        }
    }

    /** كالندر الشهر الحالي: شبكة بأيام الأسبوع، اليوم المختار متدرج، واليوم الحالي بإطار. */
    private fun buildCalendarGrid() {
        val p = ThemeManager.current(this)
        selectorCalendar.removeAllViews()
        val days = UsageHistory.daysOfMonthUpToToday()
        if (days.isEmpty()) return
        val today = UsageHistory.dayStartOf(System.currentTimeMillis())

        // ترتيب الأعمدة حسب أول يوم في الأسبوع محليا (السبت في مصر)
        val firstDow = Calendar.getInstance().firstDayOfWeek
        val shortNames = arrayOf("أحد", "اتن", "تلا", "ربع", "خمي", "جمع", "سبت")
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in 0 until 7) {
            val dow = ((firstDow - 1 + i) % 7) // 0=الأحد
            header.addView(TextView(this).apply {
                text = shortNames[dow]
                textSize = 11f
                gravity = Gravity.CENTER
                setTextColor(p.textDim)
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
        }
        selectorCalendar.addView(header)

        val firstCal = Calendar.getInstance().apply { timeInMillis = days.first() }
        // إزاحة أول يوم من بداية الأسبوع
        val leadEmpty = ((firstCal.get(Calendar.DAY_OF_WEEK) - firstDow) + 7) % 7

        var row: LinearLayout? = null
        fun cell(lp: LinearLayout.LayoutParams): LinearLayout.LayoutParams = lp
        val totalCells = leadEmpty + days.size
        for (i in 0 until totalCells) {
            if (i % 7 == 0) {
                row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(4) }
                }
                selectorCalendar.addView(row)
            }
            if (i < leadEmpty) {
                row!!.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, dp(46), 1f)
                })
                continue
            }
            val dayStart = days[i - leadEmpty]
            val selected = dayStart == selectedDayStart
            val isToday = dayStart == today
            val cellView = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = when {
                    selected -> GradientDrawable(
                        GradientDrawable.Orientation.TL_BR,
                        ThemeManager.accentGradient(p)
                    ).apply { cornerRadius = dp(20).toFloat() }
                    isToday -> GradientDrawable().apply {
                        cornerRadius = dp(20).toFloat()
                        setColor(Color.TRANSPARENT)
                        setStroke(dp(1), p.accent)
                    }
                    else -> null
                }
                layoutParams = LinearLayout.LayoutParams(0, dp(46), 1f).apply {
                    marginStart = dp(2); marginEnd = dp(2)
                }
                setOnClickListener {
                    if (selectedDayStart != dayStart) {
                        selectedDayStart = dayStart
                        cachedDay = null
                        buildSelectorChips()
                        loadUsage()
                    }
                }
            }
            cellView.addView(TextView(this).apply {
                text = UsageHistory.dayOfMonthLabel(dayStart)
                textSize = 13f
                gravity = Gravity.CENTER
                setTypeface(typeface, if (selected || isToday) android.graphics.Typeface.BOLD
                else android.graphics.Typeface.NORMAL)
                setTextColor(if (selected) Color.WHITE else p.text)
            })
            // إجمالي اليوم المكتمل في الخلية: رقم من سجل النظام، واليوم اللي مفيش تسجيل بيبقى فاضي (مش صفر مؤكد)
            val totals = monthTotals
            if (totals != null) {
                val t = totals[dayStart]
                cellView.addView(TextView(this).apply {
                    text = if (t != null && t.hasData) cellBytesLabel(t.bytes) else ""
                    textSize = 8f
                    gravity = Gravity.CENTER
                    setTextColor(if (selected) Color.WHITE else p.textDim)
                })
            }
            row!!.addView(cellView)
        }
        // أكمل الصف الأخير بخلايا فاضية بنفس العرض عشان الأعمدة تفضل متساوية
        val lastRowCells = totalCells % 7
        if (lastRowCells != 0 && row != null) {
            for (i in lastRowCells until 7) {
                row!!.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, dp(46), 1f)
                })
            }
        }
    }

    /** صيغة مختصرة لخلية الكالندر: بالميجابايت دايمًا (مفيش تحويل جيجا). */
    private fun cellBytesLabel(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%d MB", Math.round(mb))
    }

    /** إجماليات أيام الشهر للخلايا: بتتجاب في الخلفية مرة واحدة وبتعيد بناء الشبكة لما توصل. */
    private fun ensureMonthTotals() {
        if (monthTotals != null || monthTotalsLoading || !hasUsageAccess()) return
        monthTotalsLoading = true
        lifecycleScope.launch {
            val rows = withContext(Dispatchers.IO) {
                try { UsageHistory.loadMonthTotals(applicationContext) }
                catch (e: Exception) { null }
            }
            monthTotalsLoading = false
            if (rows != null) {
                monthTotals = rows.associateBy { it.dayStart }
                if (mode == Mode.DAY && selectorCalendar.visibility == View.VISIBLE) buildCalendarGrid()
            }
        }
    }

    /** فهرس أيام الشهر (نمط يوم) أو أسابيع الشهر (نمط أسبوع). */
    private fun buildSelectorChips() {
        selectorChips.removeAllViews()
        if (mode == Mode.DAY) {
            tvSelectorLabel.text = getString(R.string.usage_pick_day)
            selectorScroll.visibility = View.GONE
            selectorCalendar.visibility = View.VISIBLE
            buildCalendarGrid()
            ensureMonthTotals()
        } else {
            selectorScroll.visibility = View.VISIBLE
            selectorCalendar.visibility = View.GONE
            tvSelectorLabel.text = getString(R.string.usage_pick_week)
            for ((start, end) in UsageHistory.weeksOfMonthUpToToday()) {
                val label = UsageHistory.weekLabel(start, end)
                selectorChips.addView(makeChip(label, start == selectedWeekStart) {
                    if (selectedWeekStart != start) {
                        selectedWeekStart = start
                        selectedWeekEnd = end
                        cachedWeek = null
                        buildSelectorChips()
                        loadUsage()
                    }
                })
            }
            selectorScroll.post { selectorScroll.fullScroll(View.FOCUS_RIGHT) }
        }
    }

    /** تحميل بيانات الفترة المختارة من النظام في الخلفية. */
    private fun loadUsage() {
        if (!hasUsageAccess()) {
            permissionCard.visibility = View.VISIBLE
            usageDataContainer.visibility = View.GONE
            return
        }
        permissionCard.visibility = View.GONE
        usageDataContainer.visibility = View.VISIBLE
        styleModeButtons()
        if (selectorChips.childCount == 0) buildSelectorChips()

        val m = mode
        if (m == Mode.DAY && cachedDay != null) { renderDay(cachedDay!!); return }
        if (m == Mode.WEEK && cachedWeek != null) { renderWeek(cachedWeek!!); return }

        intervalsContainer.removeAllViews()
        dayRowsContainer.removeAllViews()
        tvUsageStatus.text = getString(R.string.usage_loading)

        val dStart = selectedDayStart
        val wStart = selectedWeekStart
        val wEnd = selectedWeekEnd
        lifecycleScope.launch {
            if (m == Mode.DAY) {
                val data = withContext(Dispatchers.IO) {
                    try { UsageHistory.loadDay(applicationContext, dStart) }
                    catch (e: Exception) { null }
                }
                if (data == null) {
                    tvUsageStatus.text = getString(R.string.usage_empty)
                    return@launch
                }
                cachedDay = data
                renderDay(data)
            } else {
                val data = withContext(Dispatchers.IO) {
                    try { UsageHistory.loadWeek(applicationContext, wStart, wEnd) }
                    catch (e: Exception) { null }
                }
                if (data == null) {
                    tvUsageStatus.text = getString(R.string.usage_empty)
                    return@launch
                }
                cachedWeek = data
                renderWeek(data)
            }
        }
    }

    private fun rerenderCached() {
        cachedDay?.let { renderDay(it) }
        cachedWeek?.let { renderWeek(it) }
    }

    private fun isTodayData(data: UsageHistory.DayData) =
        data.dayStart == UsageHistory.dayStartOf(System.currentTimeMillis())

    /** نص فقاعة/عنوان خانة: ساعة كاملة بتتكتب «من 9 لـ 10 ص»، وأي مدى تاني بيتكتب بدقائقه الفعلية. */
    private fun slotLabel(s: UsageHistory.Slot): String {
        if (s.crossesDay) {
            return UsageHistory.datedRange(s.start, s.end) + " · تعبر الحد"
        }
        val cal = Calendar.getInstance().apply { timeInMillis = s.start }
        val aligned = cal.get(Calendar.MINUTE) == 0 && s.end - s.start == 3_600_000L
        return if (aligned) UsageHistory.hourRangeLabel(cal.get(Calendar.HOUR_OF_DAY))
        else "من ${UsageHistory.minuteLabel(s.start)} لـ ${UsageHistory.minuteLabel(s.end)}"
    }

    private fun slotColors(data: UsageHistory.DayData): Map<Int, Int> {
        val palette = ThemeManager.current(this)
        val recorded = data.slots.indices.filter { data.slots[it].inDay }
        val map = HashMap<Int, Int>()
        recorded.forEachIndexed { i, k -> map[k] = arcColor(i, recorded.size, palette) }
        return map
    }

    private fun renderDay(data: UsageHistory.DayData) {
        hourBlock.visibility = View.VISIBLE
        dayBlock.visibility = View.GONE

        tvCardTitle.text = getString(R.string.usage_day_card_title)
        tvSelectedRange.text = UsageHistory.dayLabel(data.dayStart)
        tvMonthYear.text = UsageHistory.monthYearLabel(data.dayStart)

        ringContainer.visibility = View.VISIBLE
        hourChart.visibility = View.GONE
        tvTotalLabel.visibility = View.GONE
        tvUsageBig.visibility = View.GONE

        val colors = slotColors(data)
        val recordedIdx = data.slots.indices.filter { data.slots[it].inDay }
        dayRing.slices = recordedIdx.map { k ->
            DayRingView.Slice(k, data.slots[k].bytes, colors[k] ?: ThemeManager.current(this).accent)
        }
        dayRing.selectedHour = -1

        // صفر من غير تسجيل ≠ صفر مؤكد.
        tvRingTotal.text = if (data.hasData) formatBytes(data.total) else "—"
        tvRingSub.text = if (recordedIdx.isEmpty()) "مفيش فترات مسجلة"
        else "إجمالي الفترات المسجلة · ${recordedIdx.size} فترات" +
            (if (data.hasOverlap) " · فترات متداخلة" else "")

        val peak = data.slots.filter { it.inDay }.maxByOrNull { it.bytes }
        tvPeak.text = when {
            !data.hasData -> getString(R.string.usage_no_data)
            peak != null && peak.bytes > 0L -> "أعلى استهلاك ${slotLabel(peak)} (${formatBytes(peak.bytes)})"
            else -> "مفيش استهلاك واي فاي اتسجل اليوم ده (صفر مؤكد من سجل النظام)."
        }

        // تبويبات التفاصيل: قائمة الفترات + الرسم الزمني (بدون أسماء تطبيقات)
        styleTabButtons()
        setDayTab(dayTab)
        renderIntervals(data)
        renderTimeline(data)

        val p = ThemeManager.current(this)
        applyGradientText(tvMonthYear, ThemeManager.accentGradient(p))
        applyGradientText(tvRingTotal, ThemeManager.accentGradient(p))
        tvUsageStatus.text = if (data.hasData) "" else getString(R.string.usage_empty)
    }

    /** قائمة فترات اليوم: كل فترة بمداها الفعلي وإجماليها بالميجابايت وحالتها، من غير أسماء تطبيقات. */
    private fun renderIntervals(data: UsageHistory.DayData) {
        val p = ThemeManager.current(this)
        intervalsContainer.removeAllViews()

        val inDay = data.slots.filter { it.inDay }
        val crossing = data.slots.filter { it.recorded && it.crossesDay }

        // سطر التغطية: المدى المسجل + الساعات اللي مفيش تسجيل (مش صفر مؤكد)
        val rs = data.rangeStart
        val re = data.rangeEnd
        val coverage = StringBuilder()
        if (rs != null && re != null) {
            coverage.append("التغطية المسجلة ").append(UsageHistory.explicitRange(rs, re, data.dayStart))
        }
        if (data.gapHours > 0) {
            if (coverage.isNotEmpty()) coverage.append(" · ")
            coverage.append("فيه ${data.gapHours} ساعة بلا تسجيل (مش صفر مؤكد)")
        }
        if (coverage.isNotEmpty()) {
            intervalsContainer.addView(TextView(this).apply {
                text = coverage.toString()
                textSize = 11.5f
                setTextColor(p.textDim)
                setPadding(0, 0, 0, dp(8))
            })
        }

        for (slot in inDay) {
            intervalsContainer.addView(makeIntervalRow(slot, data, crossing = false, p))
        }

        if (crossing.isNotEmpty()) {
            intervalsContainer.addView(TextView(this).apply {
                text = getString(R.string.usage_crossing_header)
                textSize = 13f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(p.text)
                setPadding(0, dp(10), 0, dp(2))
            })
            intervalsContainer.addView(TextView(this).apply {
                text = "فترات بتعدي منتصف الليل: معروضة بمداها الكامل بتاريخيها ومش محسوبة في إجمالي أي يوم (مفيش تقسيم نسبي)."
                textSize = 11f
                setTextColor(p.textDim)
                setPadding(0, 0, 0, dp(6))
            })
            for (slot in crossing) {
                intervalsContainer.addView(makeIntervalRow(slot, data, crossing = true, p))
            }
        }

        intervalsContainer.addView(TextView(this).apply {
            text = getString(R.string.usage_intervals_hint)
            textSize = 10.5f
            setTextColor(p.textDim)
            setPadding(0, dp(8), 0, 0)
        })
    }

    /** صف فترة واحدة: المدى الفعلي + شريحة الحالة + الإجمالي. */
    private fun makeIntervalRow(
        slot: UsageHistory.Slot,
        data: UsageHistory.DayData,
        crossing: Boolean,
        p: ThemeManager.Palette
    ): View {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(7), 0, dp(7))
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(TextView(this).apply {
            text = if (crossing) UsageHistory.datedRange(slot.start, slot.end)
            else UsageHistory.explicitRange(slot.start, slot.end, data.dayStart)
            textSize = 13f
            setTextColor(p.text)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(TextView(this).apply {
            text = when {
                crossing -> getString(R.string.chip_crossing)
                slot.ongoing -> getString(R.string.chip_ongoing)
                else -> getString(R.string.chip_complete)
            }
            textSize = 10f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(if (slot.ongoing && !crossing) p.accent2 else p.textDim)
            setPadding(dp(8), dp(2), dp(8), dp(2))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(Color.TRANSPARENT)
                setStroke(dp(1), if (slot.ongoing && !crossing) p.accent2 else p.tick)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(6) }
        })
        row.addView(TextView(this).apply {
            text = formatBytes(slot.bytes)
            textSize = 13f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(p.accent)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(8) }
        })
        wrap.addView(row)
        if (slot.ongoing && !crossing) {
            wrap.addView(TextView(this).apply {
                text = "الفترة دي جارية: المدى المعروض هو مداها الكامل زي ما النظام سجله، والأرقام لحد آخر تحديث للنظام وممكن تزيد وتتأخر عن اللحظة الحالية."
                textSize = 10.5f
                setTextColor(p.accent2)
                setPadding(0, dp(2), 0, 0)
            })
        }
        if (slot.overlapsOthers) {
            wrap.addView(TextView(this).apply {
                text = "النظام سجّل فترات حدودها مختلفة وبتتداخل مع دي. كل فترة بمداها الحقيقي، ومفيش رقم اتحذف أو اتحوّل."
                textSize = 10.5f
                setTextColor(p.textDim)
                setPadding(0, dp(2), 0, 0)
            })
        }
        return wrap
    }

    /** الرسم الزمني: بلوكات الفترات الفعلية على محور ٢٤ ساعة. */
    private fun renderTimeline(data: UsageHistory.DayData) {
        val p = ThemeManager.current(this)
        dayTimeline.setColors(p.track, p.accent, p.accent2, p.textDim)
        dayTimeline.blocks = data.slots.filter { it.recorded }.map { s ->
            val status = when {
                s.crossesDay -> DayTimelineView.Status.CROSSING
                s.ongoing -> DayTimelineView.Status.ONGOING
                else -> DayTimelineView.Status.COMPLETE
            }
            DayTimelineView.Block(
                ((s.start - data.dayStart) / 60_000L).toInt(),
                ((s.end - data.dayStart) / 60_000L).toInt(),
                status,
                formatBytes(s.bytes)
            )
        }
    }

    /** لون قوس الفترة: جيتا 6 يحتفظ بقوس النيون المعتمد، وباقي الثيمات تدرج بين لوني الثيم. */
    private fun arcColor(index: Int, count: Int, p: ThemeManager.Palette): Int {
        if (p.id == "gta6") return appTimelineColor(index)
        if (count <= 1) return p.accent
        val t = index.toFloat() / (count - 1).toFloat()
        val r = (Color.red(p.accent) + (Color.red(p.accent2) - Color.red(p.accent)) * t).toInt()
        val g = (Color.green(p.accent) + (Color.green(p.accent2) - Color.green(p.accent)) * t).toInt()
        val b = (Color.blue(p.accent) + (Color.blue(p.accent2) - Color.blue(p.accent)) * t).toInt()
        return Color.rgb(r, g, b)
    }



    private fun renderWeek(data: UsageHistory.WeekData) {
        hourBlock.visibility = View.GONE
        dayBlock.visibility = View.VISIBLE

        tvCardTitle.text = getString(R.string.usage_week_card_title)
        ringContainer.visibility = View.GONE
        hourChart.visibility = View.VISIBLE
        tvTotalLabel.visibility = View.VISIBLE
        tvUsageBig.visibility = View.VISIBLE

        // رسم الأسبوع: عمود لكل يوم بعلامة رقمه، في نفس البطاقة الموحدة
        val dayBars = LongArray(data.days.size) { i -> data.days[i].bytes }
        val dayMarkLabels = data.days.map { row ->
            val cal = java.util.Calendar.getInstance().apply { timeInMillis = row.dayStart }
            cal.get(java.util.Calendar.DAY_OF_MONTH).toString()
        }
        hourChart.setBars(dayBars, dayMarkLabels)

        tvSelectedRange.text = "أسبوع ${UsageHistory.weekLabel(data.weekStart, selectedWeekEnd)}"
        tvMonthYear.text = UsageHistory.monthYearLabel(data.weekStart, selectedWeekEnd)
        tvUsageBig.text = if (data.days.any { it.hasData }) formatBytes(data.total) else "—"
        val pw = ThemeManager.current(this)
        applyGradientText(tvMonthYear, ThemeManager.accentGradient(pw))
        applyGradientText(tvUsageBig, ThemeManager.accentGradient(pw))
        val peakDay = data.days.filter { it.hasData }.maxByOrNull { it.bytes }
        tvPeak.text = when {
            data.days.none { it.hasData } -> getString(R.string.usage_no_data)
            peakDay != null && peakDay.bytes > 0 -> "أكتر يوم: ${peakDay.label} (${formatBytes(peakDay.bytes)})"
            else -> "مفيش استهلاك واي فاي اتسجل في الأسبوع ده (صفر مؤكد من سجل النظام)."
        }

        tvDaysHint.text = getString(R.string.usage_days_hint) +
            (if (data.crossDayBytes > 0L) " فيها ${formatBytes(data.crossDayBytes)} من فترات بتعدي منتصف الليل (مش تابعة ليوم بعينه)." else "") +
            " الفترة الجارية (لو في) محسوبة لحد آخر تحديث للنظام."

        dayRowsContainer.removeAllViews()
        val p = ThemeManager.current(this)
        for (day in data.days) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, dp(8))
            }
            row.addView(TextView(this).apply {
                text = day.label
                textSize = 13f
                setTextColor(p.text)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(TextView(this).apply {
                text = if (day.hasData) formatBytes(day.bytes) else "—"
                textSize = 13f
                setTextColor(p.accent)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            })
            // دوس على اليوم عشان تشوفه بالفترات
            row.setOnClickListener {
                selectedDayStart = day.dayStart
                mode = Mode.DAY
                styleModeButtons()
                buildSelectorChips()
                cachedDay = null
                loadUsage()
            }
            dayRowsContainer.addView(row)
        }
        tvUsageStatus.text = if (data.days.any { it.hasData }) "" else getString(R.string.usage_empty)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun formatMbps(mbps: Float): String =
        String.format(Locale.US, "%.1f Mbps", mbps)

    /** العرض بالميجابايت دائما في شاشات الاستهلاك (طلب صريح)، من غير تحويل لجيجا. */
    private fun formatBytes(bytes: Long): String {
        val kb = 1024.0
        val mb = kb * 1024
        return when {
            bytes >= mb -> String.format(Locale.US, "%.1f ميجا", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.1f كيلو", bytes / kb)
            else -> "$bytes بايت"
        }
    }
}

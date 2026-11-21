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
    private lateinit var hourPills: FlowLayout
    private lateinit var hourDetailPanel: LinearLayout
    private lateinit var dayBlock: View
    private lateinit var dayRowsContainer: LinearLayout
    private lateinit var appRowsContainer: LinearLayout
    private lateinit var tvUsageStatus: TextView
    private lateinit var drawerPanel: View
    private lateinit var themeChipsContainer: LinearLayout

    private var testRunning = false
    private var mode = Mode.DAY
    private var selectedDayStart: Long = 0L
    private var selectedWeekStart: Long = 0L
    private var selectedWeekEnd: Long = 0L
    private var cachedDay: UsageHistory.DayData? = null
    private var cachedWeek: UsageHistory.WeekData? = null
    private var selectedHour: Int = -1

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
        hourPills = findViewById(R.id.hourPills)
        hourDetailPanel = findViewById(R.id.hourDetailPanel)
        dayBlock = findViewById(R.id.dayBlock)
        dayRowsContainer = findViewById(R.id.dayRowsContainer)
        appRowsContainer = findViewById(R.id.appRowsContainer)
        tvUsageStatus = findViewById(R.id.tvUsageStatus)
        drawerPanel = findViewById(R.id.drawerPanel)
        themeChipsContainer = findViewById(R.id.themeChipsContainer)

        // الاختيار الافتراضي: النهاردة / الأسبوع الحالي
        selectedDayStart = UsageHistory.dayStartOf(System.currentTimeMillis())
        val weeks = UsageHistory.weeksOfMonthUpToToday()
        weeks.lastOrNull()?.let { selectedWeekStart = it.first; selectedWeekEnd = it.second }

        btnMenu.setOnClickListener { drawerLayout.openDrawer(Gravity.LEFT) }

        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_speed -> { showSection(speedSection); true }
                R.id.nav_usage -> { showSection(usageSection); loadUsage(); true }
                else -> false
            }
        }

        btnModeDay.setOnClickListener { setMode(Mode.DAY) }
        btnModeWeek.setOnClickListener { setMode(Mode.WEEK) }
        btnRefresh.setOnClickListener { cachedDay = null; cachedWeek = null; loadUsage() }
        btnStart.setOnClickListener { startSpeedTest() }
        btnGrantUsage.setOnClickListener {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }

        dayRing.onSliceClick = { hour ->
            cachedDay?.let { selectHour(hour, it) }
        }

        addButtonAnimations(findViewById(R.id.rootLayout))

        showBestLabel(newRecord = false)
        applyTheme()
    }

    override fun onResume() {
        super.onResume()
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
        selectedHour = -1
        styleModeButtons()
        buildSelectorChips()
        cachedDay = null
        cachedWeek = null
        loadUsage()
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
                    layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f)
                })
                continue
            }
            val dayStart = days[i - leadEmpty]
            val selected = dayStart == selectedDayStart
            val isToday = dayStart == today
            row!!.addView(TextView(this).apply {
                text = UsageHistory.dayOfMonthLabel(dayStart)
                textSize = 14f
                gravity = Gravity.CENTER
                setTypeface(typeface, if (selected || isToday) android.graphics.Typeface.BOLD
                else android.graphics.Typeface.NORMAL)
                setTextColor(if (selected) Color.WHITE else p.text)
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
                layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                    marginStart = dp(2); marginEnd = dp(2)
                }
                setOnClickListener {
                    if (selectedDayStart != dayStart) {
                        selectedDayStart = dayStart
                        selectedHour = -1
                        cachedDay = null
                        buildSelectorChips()
                        loadUsage()
                    }
                }
            })
        }
        // أكمل الصف الأخير بخلايا فاضية بنفس العرض عشان الأعمدة تفضل متساوية
        val lastRowCells = totalCells % 7
        if (lastRowCells != 0 && row != null) {
            for (i in lastRowCells until 7) {
                row!!.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f)
                })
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

        hourPills.removeAllViews()
        hourDetailPanel.removeAllViews()
        dayRowsContainer.removeAllViews()
        appRowsContainer.removeAllViews()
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

    private fun renderDay(data: UsageHistory.DayData) {
        hourBlock.visibility = View.VISIBLE
        dayBlock.visibility = View.GONE

        tvCardTitle.text = getString(R.string.usage_day_card_title)
        tvSelectedRange.text = UsageHistory.dayLabel(data.dayStart)
        tvMonthYear.text = UsageHistory.monthYearLabel(data.dayStart)

        // نمط اليوم: الحلقة هي البطل؛ الرسم الشريطي والإجمالي الكبير لنمط الأسبوع
        ringContainer.visibility = View.VISIBLE
        hourChart.visibility = View.GONE
        tvTotalLabel.visibility = View.GONE
        tvUsageBig.visibility = View.GONE

        val isToday = data.dayStart == UsageHistory.dayStartOf(System.currentTimeMillis())
        val hourLimit = if (isToday) Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        else UsageHistory.HOURS_IN_DAY - 1

        // الفترات المسجلة: قوس في الحلقة لكل واحدة بنصيبها من استهلاك اليوم (بايتات مش مدة)
        val recorded = (0..hourLimit).filter { data.hourHasBucket[it] }
        val palette = ThemeManager.current(this)
        val colorByHour = HashMap<Int, Int>()
        recorded.forEachIndexed { i, h -> colorByHour[h] = arcColor(i, recorded.size, palette) }
        dayRing.slices = recorded.map { h ->
            DayRingView.Slice(h, data.hourTotals[h], colorByHour[h] ?: ThemeManager.current(this).accent)
        }
        if (selectedHour > hourLimit) selectedHour = -1
        dayRing.selectedHour = selectedHour

        // مهم: صفر من غير تسجيل ≠ صفر مؤكد. لو النظام مش محتفظ ببيانات اليوم نقولها بوضوح.
        tvRingTotal.text = if (data.hasData) formatBytes(data.total) else "—"
        tvRingSub.text = if (recorded.isEmpty()) "مفيش فترات مسجلة"
        else "إجمالي اليوم · ${recorded.size} فترات مسجلة"

        var peakHour = -1
        var peakVal = 0L
        for (h in 0 until UsageHistory.HOURS_IN_DAY) {
            if (data.hourTotals[h] > peakVal) { peakVal = data.hourTotals[h]; peakHour = h }
        }
        tvPeak.text = when {
            !data.hasData -> getString(R.string.usage_no_data)
            peakHour >= 0 -> "أعلى استهلاك ${UsageHistory.hourRangeLabel(peakHour)} (${formatBytes(peakVal)})"
            else -> "مفيش استهلاك واي فاي اتسجل اليوم ده (صفر مؤكد من سجل النظام)."
        }

        refreshHourPills(data, hourLimit, colorByHour)
        refreshHourDetail(data, colorByHour)
        renderDayApps(data)

        val p = ThemeManager.current(this)
        applyGradientText(tvMonthYear, ThemeManager.accentGradient(p))
        applyGradientText(tvRingTotal, ThemeManager.accentGradient(p))
        tvUsageStatus.text = ""
    }

    /** اختيار فترة من الحلقة أو من الفقاعات: قوسها يسمن وتفاصيلها تظهر تحت، وتتمرر الشاشة لها. */
    private fun selectHour(hour: Int, data: UsageHistory.DayData) {
        selectedHour = hour
        dayRing.selectedHour = hour
        val isToday = data.dayStart == UsageHistory.dayStartOf(System.currentTimeMillis())
        val hourLimit = if (isToday) Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        else UsageHistory.HOURS_IN_DAY - 1
        val recorded = (0..hourLimit).filter { data.hourHasBucket[it] }
        val palette = ThemeManager.current(this)
        val colorByHour = HashMap<Int, Int>()
        recorded.forEachIndexed { i, h -> colorByHour[h] = arcColor(i, recorded.size, palette) }
        refreshHourPills(data, hourLimit, colorByHour)
        refreshHourDetail(data, colorByHour)
        // الاختيار بيظهر التفاصيل تحت الفقاعات: مرر لها عشان تبقى ظاهرة على الشاشة
        (usageSection as? android.widget.ScrollView)?.post {
            val r = android.graphics.Rect()
            hourDetailPanel.getDrawingRect(r)
            (usageSection as android.widget.ScrollView).offsetDescendantRectToMyCoords(hourDetailPanel, r)
            (usageSection as android.widget.ScrollView).smoothScrollTo(0, (r.top - dp(90)).coerceAtLeast(0))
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

    /** فقاعات الفترات متتابعة من غير تخطي: كل ساعة لحد دلوقتي، واللي ملهاش تسجيل باهتة. */
    private fun refreshHourPills(
        data: UsageHistory.DayData,
        hourLimit: Int,
        colorByHour: Map<Int, Int>
    ) {
        val p = ThemeManager.current(this)
        hourPills.removeAllViews()
        hourPills.horizontalGap = dp(8)
        hourPills.verticalGap = dp(8)
        for (h in 0..hourLimit) {
            val recorded = data.hourHasBucket[h]
            val selected = h == selectedHour
            val color = colorByHour[h]
            val pill = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(7), dp(12), dp(7))
                background = when {
                    selected -> GradientDrawable(
                        GradientDrawable.Orientation.TL_BR,
                        intArrayOf(color ?: p.accent, p.accent2)
                    ).apply { cornerRadius = dp(14).toFloat() }
                    recorded -> GradientDrawable().apply {
                        cornerRadius = dp(14).toFloat()
                        setColor(p.dark)
                        setStroke(dp(1), p.track)
                    }
                    else -> GradientDrawable().apply {
                        cornerRadius = dp(14).toFloat()
                        setColor(Color.TRANSPARENT)
                        setStroke(dp(1), p.tick)
                    }
                }
                setOnClickListener { selectHour(h, data) }
            }
            if (color != null && !selected) {
                pill.addView(View(this).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(color)
                    }
                    layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply {
                        marginEnd = dp(5)
                    }
                })
            }
            val ongoing = data.dayStart == UsageHistory.dayStartOf(System.currentTimeMillis()) &&
                h == Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            pill.addView(TextView(this).apply {
                text = if (ongoing) UsageHistory.hourRangeLabel(h) + " · جارية" else UsageHistory.hourRangeLabel(h)
                textSize = 12f
                setTextColor(
                    if (selected) Color.WHITE
                    else if (recorded) p.text
                    else p.textDim
                )
            })
            hourPills.addView(pill)
        }
    }

    /** تفاصيل الفترة المختارة: مداها الفعلي بالدقائق وتطبيقاتها، أو بيان صادق بغياب التسجيل. */
    private fun refreshHourDetail(data: UsageHistory.DayData, colorByHour: Map<Int, Int>) {
        val p = ThemeManager.current(this)
        hourDetailPanel.removeAllViews()
        val hour = selectedHour
        if (hour < 0) return

        val recorded = data.hourHasBucket[hour]
        val appsThisHour = data.appHours
            .filter { it.second[hour] > 0L }
            .sortedByDescending { it.second[hour] }
        val colorByPkg = HashMap<String, Int>()
        data.appHours.forEachIndexed { i, (app, _) ->
            colorByPkg[app.packageName] = appTimelineColor(i)
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientStrokeDrawable(
                p.dark, ThemeManager.cardStrokeGradient(p), dp(1).toFloat() + 0.5f, dp(16).toFloat()
            )
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }

        // رأس البطاقة: الفترة واستهلاكها الكلي
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = UsageHistory.hourRangeLabel(hour)
            textSize = 16f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(p.text)
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val totalTv = TextView(this).apply {
            text = if (recorded) formatBytes(data.hourTotals[hour]) else "—"
            textSize = 15f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(colorByHour[hour] ?: p.accent)
        }
        header.addView(totalTv)
        card.addView(header)

        val isOngoingHour = data.dayStart == UsageHistory.dayStartOf(System.currentTimeMillis()) &&
            hour == Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (isOngoingHour) {
            card.addView(TextView(this).apply {
                text = "الفترة دي لسه جارية - أرقامها لحد اللحظة دي وممكن تزيد."
                textSize = 11.5f
                setTextColor(p.accent2)
                setPadding(0, dp(2), 0, dp(2))
            })
        }

        if (!recorded) {
            // صدق: مفيش تسجيل ≠ صفر
            card.addView(TextView(this).apply {
                text = getString(R.string.usage_no_record_hour)
                textSize = 12.5f
                setTextColor(p.textDim)
                setPadding(0, dp(8), 0, dp(2))
            })
            hourDetailPanel.addView(card)
            return
        }
        if (data.hourTotals[hour] <= 0L) {
            card.addView(TextView(this).apply {
                text = getString(R.string.usage_zero_confirmed)
                textSize = 12.5f
                setTextColor(p.textDim)
                setPadding(0, dp(8), 0, dp(2))
            })
        }

        // فترات التسجيل الفعلية للساعة دي بالدقائق، زي ما النظام سجلها بالظبط
        val hourBuckets = data.buckets.filter {
            Calendar.getInstance().apply { timeInMillis = it.start }
                .get(Calendar.HOUR_OF_DAY) == hour &&
                UsageHistory.dayStartOf(it.start) == data.dayStart
        }
        for (b in hourBuckets) {
            card.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(4), 0, dp(4))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                addView(TextView(this.context).apply {
                    text = "🕐 " + UsageHistory.bucketRangeLabel(b.start, b.end)
                    textSize = 12.5f
                    setTextColor(p.textDim)
                    layoutParams = LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                addView(TextView(this.context).apply {
                    text = formatBytes(b.bytes)
                    textSize = 12.5f
                    setTextColor(p.textDim)
                })
            })
        }
        if (hourBuckets.isNotEmpty() && (appsThisHour.isNotEmpty() || data.systemBytes(hour) > 0L)) {
            card.addView(View(this).apply {
                setBackgroundColor(p.track)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 1
                ).apply { topMargin = dp(6); bottomMargin = dp(6) }
            })
        }
        val sys = data.systemBytes(hour)
        val maxBytes = maxOf(
            appsThisHour.maxOfOrNull { it.second[hour] } ?: 0L, sys, 1L
        )
        for ((app, hours) in appsThisHour) {
            card.addView(makeTimelineAppRow(
                app.label, app.icon, hours[hour],
                colorByPkg[app.packageName] ?: p.accent, maxBytes, p
            ))
        }
        if (sys > 0L) {
            card.addView(makeTimelineAppRow(
                getString(R.string.usage_system_row), null, sys, p.tick, maxBytes, p
            ))
        }
        hourDetailPanel.addView(card)
    }

    /** صف تطبيق داخل الفترة المختارة: أيقونة أو حرف ملون + اسم + عمود متدرج بنسبة حقيقية + الاستهلاك. */
    private fun makeTimelineAppRow(
        label: String,
        icon: android.graphics.drawable.Drawable?,
        bytes: Long,
        color: Int,
        maxBytes: Long,
        p: ThemeManager.Palette
    ): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(7), 0, dp(7))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        if (icon != null) {
            row.addView(ImageView(this).apply {
                setImageDrawable(icon)
                layoutParams = LinearLayout.LayoutParams(dp(22), dp(22))
            })
        } else {
            row.addView(TextView(this).apply {
                text = label.firstOrNull()?.toString() ?: "؟"
                textSize = 11.5f
                gravity = Gravity.CENTER
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    cornerRadius = dp(7).toFloat()
                    setColor(color)
                }
                layoutParams = LinearLayout.LayoutParams(dp(22), dp(22))
            })
        }
        // عمودا الاسم والقيمة بعرض ثابت عشان كل الأعمدة تشترك في نفس المساحة وتتقارن صح
        row.addView(TextView(this).apply {
            text = label
            textSize = 13f
            setTextColor(p.text)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(dp(80), LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { marginStart = dp(6) }
        })
        row.addView(MiniBarView(this).apply {
            ratio = bytes.toFloat() / maxBytes.toFloat()
            fillColor = color
            gradientToColor = p.accent2
            trackColor = p.track
            layoutParams = LinearLayout.LayoutParams(
                0, dp(8), 1f
            ).apply { marginStart = dp(6) }
        })
        row.addView(TextView(this).apply {
            text = formatBytes(bytes)
            textSize = 12f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(p.accent)
            layoutParams = LinearLayout.LayoutParams(dp(60), LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { marginStart = dp(6) }
        })
        return row
    }

    /** جدول تطبيقات اليوم المختار. */
    private fun renderDayApps(data: UsageHistory.DayData) {
        appRowsContainer.removeAllViews()
        val sorted = data.appHours.sortedByDescending { it.second.sum() }
        if (sorted.isEmpty()) {
            tvUsageStatus.text = getString(R.string.usage_empty)
            return
        }
        sorted.forEachIndexed { index, (app, hours) ->
            appRowsContainer.addView(
                makeAppRow(
                    index + 1, app.label, app.icon,
                    hours.sum(), data.lastUsedByPkg[app.packageName] ?: 0L
                )
            )
        }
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
            // دوس على اليوم عشان تشوفه بالساعة
            row.setOnClickListener {
                selectedDayStart = day.dayStart
                mode = Mode.DAY
                selectedHour = -1
                styleModeButtons()
                buildSelectorChips()
                cachedDay = null
                loadUsage()
            }
            dayRowsContainer.addView(row)
        }

        appRowsContainer.removeAllViews()
        if (data.apps.isEmpty()) {
            tvUsageStatus.text = getString(R.string.usage_empty)
        } else {
            tvUsageStatus.text = ""
            data.apps.forEachIndexed { index, row ->
                appRowsContainer.addView(
                    makeAppRow(index + 1, row.app.label, row.app.icon, row.bytes, row.lastUsedMillis)
                )
            }
        }
    }

    private fun makeAppRow(rank: Int, label: String, icon: android.graphics.drawable.Drawable?, bytes: Long, lastUsedMillis: Long): View {
        val palette = ThemeManager.current(this)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(6))
        }
        row.addView(TextView(this).apply {
            text = rank.toString()
            textSize = 12f
            setTextColor(palette.textDim)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(26), LinearLayout.LayoutParams.WRAP_CONTENT)
        })
        row.addView(ImageView(this).apply {
            if (icon != null) setImageDrawable(icon)
            layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply {
                marginEnd = dp(6)
            }
        })
        row.addView(TextView(this).apply {
            text = label
            textSize = 13f
            setTextColor(palette.text)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(TextView(this).apply {
            text = formatBytes(bytes)
            textSize = 12f
            setTextColor(palette.accent)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(82), LinearLayout.LayoutParams.WRAP_CONTENT)
        })
        row.addView(TextView(this).apply {
            text = formatLastUsed(lastUsedMillis)
            textSize = 11f
            setTextColor(palette.textDim)
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(dp(86), LinearLayout.LayoutParams.WRAP_CONTENT)
        })
        return row
    }

    /** آخر استخدام: ساعة لو نفس اليوم، تاريخ مختصر لو قبل كده. */
    private fun formatLastUsed(millis: Long): String {
        if (millis <= 0L) return "—"
        val now = Calendar.getInstance()
        val then = Calendar.getInstance().apply { timeInMillis = millis }
        val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
        return if (sameDay) {
            UsageHistory.hourLabel(then.get(Calendar.HOUR_OF_DAY))
        } else {
            String.format(
                Locale.US, "%d/%d",
                then.get(Calendar.DAY_OF_MONTH), then.get(Calendar.MONTH) + 1
            )
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun formatMbps(mbps: Float): String =
        String.format(Locale.US, "%.1f Mbps", mbps)

    private fun formatBytes(bytes: Long): String {
        val kb = 1024.0
        val mb = kb * 1024
        val gb = mb * 1024
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f جيجا", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f ميجا", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.1f كيلو", bytes / kb)
            else -> "$bytes بايت"
        }
    }
}

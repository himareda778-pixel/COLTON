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
    private lateinit var btnModeDay: MaterialButton
    private lateinit var btnModeWeek: MaterialButton
    private lateinit var btnMenu: ImageButton
    private lateinit var bottomNav: BottomNavigationView
    private lateinit var speedSection: View
    private lateinit var usageSection: View
    private lateinit var permissionCard: View
    private lateinit var usageDataContainer: View
    private lateinit var tvMonthYear: TextView
    private lateinit var tvIntervalCount: TextView
    private lateinit var tvSelectorLabel: TextView
    private lateinit var selectorScroll: HorizontalScrollView
    private lateinit var selectorChips: LinearLayout
    private lateinit var tvSelectedRange: TextView
    private lateinit var tvUsageBig: TextView
    private lateinit var hourChart: HourChartView
    private lateinit var tvPeak: TextView
    private lateinit var hourBlock: View
    private lateinit var hourRowsContainer: LinearLayout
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
    private val expandedHours = mutableSetOf<Int>()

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
        tvIntervalCount = findViewById(R.id.tvIntervalCount)
        tvSelectorLabel = findViewById(R.id.tvSelectorLabel)
        selectorScroll = findViewById(R.id.selectorScroll)
        selectorChips = findViewById(R.id.selectorChips)
        tvSelectedRange = findViewById(R.id.tvSelectedRange)
        tvUsageBig = findViewById(R.id.tvUsageBig)
        hourChart = findViewById(R.id.hourChart)
        tvPeak = findViewById(R.id.tvPeak)
        hourBlock = findViewById(R.id.hourBlock)
        hourRowsContainer = findViewById(R.id.hourRowsContainer)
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
        expandedHours.clear()
        styleModeButtons()
        buildSelectorChips()
        cachedDay = null
        cachedWeek = null
        loadUsage()
    }

    /** الزرار المختار مملوء بلون الثيم، والتاني بإطار بس. */
    private fun styleModeButtons() {
        val p = ThemeManager.current(this)
        fun style(b: MaterialButton, on: Boolean) {
            if (on) {
                b.backgroundTintList = ColorStateList.valueOf(p.accentDark)
                b.setTextColor(Color.WHITE)
                b.strokeColor = ColorStateList.valueOf(p.accentDark)
            } else {
                b.backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
                b.setTextColor(p.accent)
                b.strokeColor = ColorStateList.valueOf(p.accentDark)
            }
        }
        style(btnModeDay, mode == Mode.DAY)
        style(btnModeWeek, mode == Mode.WEEK)
    }

    private fun makeChip(text: String, selected: Boolean, onClick: () -> Unit): TextView {
        val p = ThemeManager.current(this)
        val bg = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            if (selected) {
                setColor(p.accentDark)
            } else {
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

    /** فهرس أيام الشهر (نمط يوم) أو أسابيع الشهر (نمط أسبوع). */
    private fun buildSelectorChips() {
        selectorChips.removeAllViews()
        if (mode == Mode.DAY) {
            tvSelectorLabel.text = getString(R.string.usage_pick_day)
            for (d in UsageHistory.daysOfMonthUpToToday()) {
                selectorChips.addView(makeChip(UsageHistory.dayLabel(d), d == selectedDayStart) {
                    if (selectedDayStart != d) {
                        selectedDayStart = d
                        expandedHours.clear()
                        cachedDay = null
                        buildSelectorChips()
                        loadUsage()
                    }
                })
            }
            selectorScroll.post { selectorScroll.fullScroll(View.FOCUS_RIGHT) }
        } else {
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

        hourRowsContainer.removeAllViews()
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

        tvSelectedRange.text = UsageHistory.dayLabel(data.dayStart)
        tvMonthYear.text = UsageHistory.monthYearLabel(data.dayStart)
        // مهم: صفر من غير تسجيل ≠ صفر مؤكد. لو النظام مش محتفظ ببيانات اليوم نقولها بوضوح.
        tvUsageBig.text = if (data.hasData) formatBytes(data.total) else "—"
        hourChart.setHours(data.hourTotals)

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

        // الخط الزمني يبدأ مطوي: المستخدم يفتح الفترة اللي يحتاجها بس
        refreshTimelineRows(data)
        renderDayApps(data)
        tvUsageStatus.text = ""
    }

    /** الخط الزمني: سطر مضغوط لكل فترة فيها تسجيل، والدوس عليها بيفتح مداها الفعلي وتطبيقاتها. */
    private fun refreshTimelineRows(data: UsageHistory.DayData) {
        hourRowsContainer.removeAllViews()
        val isToday = data.dayStart == UsageHistory.dayStartOf(System.currentTimeMillis())
        val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val hours = ArrayList<Int>()
        for (h in 0 until UsageHistory.HOURS_IN_DAY) {
            if (isToday && h > currentHour) break
            if (data.hourHasBucket[h]) hours.add(h)
        }
        tvIntervalCount.text = if (hours.isEmpty()) "" else "${hours.size} فترات تسجيل"
        if (hours.isEmpty()) {
            val p = ThemeManager.current(this)
            hourRowsContainer.addView(TextView(this).apply {
                text = "—"
                textSize = 12f
                setTextColor(p.textDim)
                setPadding(0, dp(8), 0, dp(8))
            })
            return
        }
        hours.forEachIndexed { i, h ->
            hourRowsContainer.addView(makeTimelineRow(data, h, i == 0, i == hours.size - 1))
        }
    }

    private fun makeTimelineRow(
        data: UsageHistory.DayData,
        hour: Int,
        isFirst: Boolean,
        isLast: Boolean
    ): View {
        val p = ThemeManager.current(this)
        val expanded = hour in expandedHours
        // لون كل تطبيق ثابت طول اليوم حسب ترتيبه في إجمالي اليوم
        val colorByPkg = HashMap<String, Int>()
        data.appHours.forEachIndexed { i, (app, _) ->
            colorByPkg[app.packageName] = appTimelineColor(i)
        }
        val appsThisHour = data.appHours
            .filter { it.second[hour] > 0L }
            .sortedByDescending { it.second[hour] }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        // شريط الخط: نقطة بلون أكبر تطبيق في الفترة (أو لون الثيم لو مفيش)
        row.addView(TimelineStripView(this).apply {
            connectTop = !isFirst
            connectBottom = !isLast
            dotColor = appsThisHour.firstOrNull()?.let { colorByPkg[it.first.packageName] } ?: p.accent
            lineColorA = p.tick
            lineColorB = p.accent
            layoutParams = LinearLayout.LayoutParams(dp(26), LinearLayout.LayoutParams.MATCH_PARENT)
        })

        // كل فترة بطاقة مريحة مستديرة زي التصميم المعتمد، مش سطر عاري
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(p.dark)
                setStroke(dp(1), p.track)
            }
            setPadding(dp(12), dp(3), dp(12), dp(3))
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            ).apply { bottomMargin = dp(7) }
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(11), 0, dp(11))
        }
        header.addView(TextView(this).apply {
            text = UsageHistory.hourRangeLabel(hour)
            textSize = 15f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(p.text)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        // نقاط ملونة صغيرة تلمّح للتطبيقات جوا الفترة (3 كحد أقصى عشان السطر ميزحمش)
        for ((app, _) in appsThisHour.take(3)) {
            header.addView(View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(colorByPkg[app.packageName] ?: p.accent)
                }
                layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply {
                    marginStart = dp(4)
                }
            })
        }
        header.addView(TextView(this).apply {
            text = formatBytes(data.hourTotals[hour])
            textSize = 13.5f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(p.accent)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(10) }
        })
        header.addView(TextView(this).apply {
            text = if (expanded) "▾" else "▸"
            textSize = 14f
            setTextColor(p.textDim)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(20), LinearLayout.LayoutParams.WRAP_CONTENT)
        })
        header.setOnClickListener {
            if (hour in expandedHours) expandedHours.remove(hour) else expandedHours.add(hour)
            refreshTimelineRows(data)
        }
        content.addView(header)

        if (expanded) {
            content.addView(makeTimelineDetail(data, hour, appsThisHour, colorByPkg, p))
        }
        row.addView(content)
        return row
    }

    /** جسم الفترة المفتوحة: مدى التسجيل الفعلي بالدقائق والتطبيقات بأعمدة ملونة. */
    private fun makeTimelineDetail(
        data: UsageHistory.DayData,
        hour: Int,
        appsThisHour: List<Pair<UsageHistory.AppInfo, LongArray>>,
        colorByPkg: Map<String, Int>,
        p: ThemeManager.Palette
    ): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(p.card)
                setStroke(dp(1), p.track)
            }
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(2); bottomMargin = dp(11) }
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
        if (hourBuckets.isNotEmpty() && appsThisHour.isNotEmpty()) {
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
        if (appsThisHour.isEmpty() && sys <= 0L) {
            card.addView(TextView(this).apply {
                text = "—"
                textSize = 12f
                setTextColor(p.textDim)
            })
        }
        return card
    }

    /** صف تطبيق داخل الفترة المفتوحة: أيقونة أو حرف ملون + اسم + عمود بنسبة حقيقية + الاستهلاك. */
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
                expandedHours.clear()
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

package com.colton.wifimeter

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomnavigation.BottomNavigationView
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private lateinit var gauge: GaugeView
    private lateinit var tvPing: TextView
    private lateinit var tvDownload: TextView
    private lateinit var tvUpload: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvUsageTotal: TextView
    private lateinit var tvUsageSession: TextView
    private lateinit var btnStart: Button
    private lateinit var btnRefresh: Button
    private lateinit var btnGrantUsage: Button
    private lateinit var bottomNav: BottomNavigationView
    private lateinit var speedSection: View
    private lateinit var usageSection: View
    private lateinit var historySection: View
    private lateinit var dayTotalsCard: View
    private lateinit var dayRowsContainer: LinearLayout
    private lateinit var appRowsContainer: LinearLayout
    private lateinit var tvHistoryStatus: TextView
    private lateinit var themeChipsContainer: LinearLayout

    // خط البداية لحساب استهلاك الجلسة الحالية
    private var sessionWifiRx = -1L
    private var sessionWifiTx = -1L
    private var sessionAllRx = 0L
    private var sessionAllTx = 0L

    private var testRunning = false
    private var historyLoaded = false
    private var currentPeriod = UsageHistory.Period.TODAY

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        gauge = findViewById(R.id.gauge)
        tvPing = findViewById(R.id.tvPing)
        tvDownload = findViewById(R.id.tvDownload)
        tvUpload = findViewById(R.id.tvUpload)
        tvStatus = findViewById(R.id.tvStatus)
        tvUsageTotal = findViewById(R.id.tvUsageTotal)
        tvUsageSession = findViewById(R.id.tvUsageSession)
        btnStart = findViewById(R.id.btnStart)
        btnRefresh = findViewById(R.id.btnRefresh)
        btnGrantUsage = findViewById(R.id.btnGrantUsage)
        bottomNav = findViewById(R.id.bottomNav)
        speedSection = findViewById(R.id.speedSection)
        usageSection = findViewById(R.id.usageSection)
        historySection = findViewById(R.id.historySection)
        dayTotalsCard = findViewById(R.id.dayTotalsCard)
        dayRowsContainer = findViewById(R.id.dayRowsContainer)
        appRowsContainer = findViewById(R.id.appRowsContainer)
        tvHistoryStatus = findViewById(R.id.tvHistoryStatus)
        themeChipsContainer = findViewById(R.id.themeChipsContainer)

        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_speed -> { showSection(speedSection); true }
                R.id.nav_usage -> { showSection(usageSection); refreshUsage(); true }
                R.id.nav_history -> { showSection(historySection); loadHistory(); true }
                else -> false
            }
        }

        findViewById<com.google.android.material.button.MaterialButtonToggleGroup>(R.id.periodToggle)
            .addOnButtonCheckedListener { _, checkedId, isChecked ->
                if (!isChecked) return@addOnButtonCheckedListener
                currentPeriod = when (checkedId) {
                    R.id.btnPeriodWeek -> UsageHistory.Period.WEEK
                    R.id.btnPeriodMonth -> UsageHistory.Period.MONTH
                    else -> UsageHistory.Period.TODAY
                }
                loadHistory()
            }

        sessionAllRx = TrafficStats.getTotalRxBytes()
        sessionAllTx = TrafficStats.getTotalTxBytes()

        addButtonAnimations(findViewById(R.id.rootLayout))

        btnStart.setOnClickListener { startSpeedTest() }
        btnRefresh.setOnClickListener { refreshUsage() }
        btnGrantUsage.setOnClickListener {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }

        // تطبيق الثيم المحفوظ وبناء صف الاختيار
        ThemeManager.apply(this, findViewById(R.id.rootLayout), gauge, bottomNav)
        ThemeManager.buildChips(this, themeChipsContainer) { applyTheme() }
    }

    override fun onResume() {
        super.onResume()
        refreshUsage()
    }

    private fun applyTheme() {
        val root: View = findViewById(R.id.rootLayout)
        root.animate().cancel()
        root.animate().alpha(0.6f).setDuration(90).withEndAction {
            ThemeManager.apply(this, root, gauge, bottomNav)
            ThemeManager.buildChips(this, themeChipsContainer) { applyTheme() }
            root.animate().alpha(1f).setDuration(140).start()
        }.start()
    }

    /** تبديل بين الأقسام التلاتة بحركة انتقال خفيفة. */
    private fun showSection(showView: View) {
        val sections = listOf(speedSection, usageSection, historySection)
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
        // مفيش قسم ظاهر حاليًا (أول مرة)
        showView.alpha = 0f
        showView.visibility = View.VISIBLE
        showView.animate().alpha(1f).setDuration(180).start()
    }

    /** أنيميشن ضغطة صغيرة لكل الأزرار في الشاشة. */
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

    /** التطبيق مخصص للواي فاي: منقيسش على باقة الموبايل بالغلط. */
    private fun isOnWifi(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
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
                tvStatus.text = "القياس خلص. كل اختبار بيستهلك حوالي ٣٥ ميجا من الباقة."
                testRunning = false
                btnStart.isEnabled = true
                refreshUsage()
            }

            override fun onError(message: String) {
                tvStatus.text = "معرفناش نقيس: $message. اتأكد إنك متصل بالواي فاي وجرب تاني."
                testRunning = false
                btnStart.isEnabled = true
            }
        })
    }

    /** هل النظام مده صلاحية «الوصول لبيانات الاستخدام»؟ */
    private fun hasUsageAccess(): Boolean {
        val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** استهلاك الواي فاي فقط (منفصل عن باقة الموبايل) في الفترة المطلوبة. */
    private fun queryWifiUsage(startMillis: Long, endMillis: Long): LongArray? {
        return try {
            val nsm = getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
            val bucket = nsm.querySummaryForDevice(
                ConnectivityManager.TYPE_WIFI,
                null,
                startMillis,
                endMillis
            )
            longArrayOf(bucket.rxBytes, bucket.txBytes)
        } catch (e: Exception) {
            null
        }
    }

    private fun bootTimeMillis(): Long =
        System.currentTimeMillis() - SystemClock.elapsedRealtime()

    /**
     * لو الصلاحية متفعّلة: بنعرض استهلاك الواي فاي بس.
     * لو لأ: بنعرض استهلاك كل الشبكات مع توضيح صريح إنه واي فاي + باقة.
     */
    private fun refreshUsage() {
        val now = System.currentTimeMillis()
        if (hasUsageAccess()) {
            btnGrantUsage.visibility = View.GONE
            val wifi = queryWifiUsage(bootTimeMillis(), now)
            if (wifi != null) {
                if (sessionWifiRx < 0) {
                    sessionWifiRx = wifi[0]
                    sessionWifiTx = wifi[1]
                }
                tvUsageTotal.text = "الواي فاي من آخر تشغيل للموبايل: نزّلت ${formatBytes(wifi[0])} وعلّيت ${formatBytes(wifi[1])}"
                val sessionBytes = (wifi[0] - sessionWifiRx).coerceAtLeast(0) +
                    (wifi[1] - sessionWifiTx).coerceAtLeast(0)
                tvUsageSession.text = "الواي فاي من ساعة ما فتحت التطبيق: ${formatBytes(sessionBytes)}"
            } else {
                tvUsageTotal.text = "معرفناش نقرا استهلاك الواي فاي دلوقتي."
                tvUsageSession.text = ""
            }
        } else {
            btnGrantUsage.visibility = View.VISIBLE
            val totalRx = TrafficStats.getTotalRxBytes()
            val totalTx = TrafficStats.getTotalTxBytes()
            tvUsageTotal.text = "كل الشبكات (واي فاي + باقة) من آخر تشغيل: ${formatBytes(totalRx)} تحميل و ${formatBytes(totalTx)} رفع"
            val sessionBytes = (totalRx - sessionAllRx).coerceAtLeast(0) +
                (totalTx - sessionAllTx).coerceAtLeast(0)
            tvUsageSession.text = "كل الشبكات من ساعة ما فتحت التطبيق: ${formatBytes(sessionBytes)}\nفعّل صلاحية الاستخدام عشان نشوف الواي فاي لوحده."
        }
    }

    /** تحميل سجل الاستهلاك في الخلفية وعرضه في الجداول. */
    private fun loadHistory() {
        if (!hasUsageAccess()) {
            dayTotalsCard.visibility = View.GONE
            appRowsContainer.removeAllViews()
            tvHistoryStatus.text = getString(R.string.history_need_permission)
            return
        }
        dayTotalsCard.visibility = if (currentPeriod == UsageHistory.Period.WEEK) View.VISIBLE else View.GONE
        appRowsContainer.removeAllViews()
        dayRowsContainer.removeAllViews()
        tvHistoryStatus.text = getString(R.string.history_loading)
        val period = currentPeriod
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                try { UsageHistory.load(applicationContext, period) }
                catch (e: Exception) { null }
            }
            if (result == null) {
                tvHistoryStatus.text = getString(R.string.history_empty)
                return@launch
            }
            renderHistory(result)
        }
    }

    private fun renderHistory(result: UsageHistory.Result) {
        appRowsContainer.removeAllViews()
        dayRowsContainer.removeAllViews()

        for (day in result.days) {
            dayRowsContainer.addView(makeDayRow(day))
        }

        if (result.apps.isEmpty()) {
            tvHistoryStatus.text = getString(R.string.history_empty)
        } else {
            tvHistoryStatus.text = ""
            result.apps.forEachIndexed { index, app ->
                appRowsContainer.addView(makeAppRow(index + 1, app))
            }
        }
        historyLoaded = true
        // نلون الصفوف الجديدة بألوان الثيم الحالي
        ThemeManager.apply(this, findViewById(R.id.rootLayout), gauge, bottomNav)
    }

    private fun makeDayRow(day: UsageHistory.DayRow): View {
        val palette = ThemeManager.current(this)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(7), 0, dp(7))
        }
        row.addView(TextView(this).apply {
            text = day.label
            textSize = 13f
            setTextColor(palette.text)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(TextView(this).apply {
            text = formatBytes(day.wifiBytes)
            textSize = 13f
            setTextColor(palette.accent)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        })
        return row
    }

    private fun makeAppRow(rank: Int, app: UsageHistory.AppRow): View {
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
            if (app.icon != null) setImageDrawable(app.icon)
            layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply {
                marginEnd = dp(6)
            }
        })
        row.addView(TextView(this).apply {
            text = app.label
            textSize = 13f
            setTextColor(palette.text)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(TextView(this).apply {
            text = formatBytes(app.wifiBytes)
            textSize = 12f
            setTextColor(palette.accent)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(82), LinearLayout.LayoutParams.WRAP_CONTENT)
        })
        row.addView(TextView(this).apply {
            text = formatLastUsed(app.lastUsedMillis)
            textSize = 11f
            setTextColor(palette.textDim)
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(dp(86), LinearLayout.LayoutParams.WRAP_CONTENT)
        })
        return row
    }

    /** آخر استخدام: ساعة لو النهاردة، تاريخ مختصر لو قبل كده. */
    private fun formatLastUsed(millis: Long): String {
        if (millis <= 0L) return "—"
        val now = Calendar.getInstance()
        val then = Calendar.getInstance().apply { timeInMillis = millis }
        val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
        return if (sameDay) {
            val h = then.get(Calendar.HOUR_OF_DAY)
            val m = then.get(Calendar.MINUTE)
            val h12 = if (h % 12 == 0) 12 else h % 12
            val marker = if (h < 12) "ص" else "م"
            String.format(Locale.US, "%d:%02d %s", h12, m, marker)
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

package com.colton.wifimeter

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.drawerlayout.widget.DrawerLayout
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private lateinit var drawerLayout: DrawerLayout
    private lateinit var gauge: GaugeView
    private lateinit var tvPing: TextView
    private lateinit var tvDownload: TextView
    private lateinit var tvUpload: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvBest: TextView
    private lateinit var btnStart: MaterialButton
    private lateinit var bottomNav: BottomNavigationView
    private lateinit var btnMenu: ImageButton
    internal lateinit var consumption: ConsumptionController
    private var testRunning = false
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
        bottomNav = findViewById(R.id.bottomNav)
        btnMenu = findViewById(R.id.btnMenu)
        consumption = ConsumptionController(this, findViewById(R.id.usageSection), savedInstanceState)
        btnMenu.setOnClickListener { drawerLayout.openDrawer(Gravity.RIGHT) }
        bottomNav.setOnItemSelectedListener {
            val usage = it.itemId == R.id.nav_usage
            findViewById<View>(R.id.speedSection).visibility = if (usage) View.GONE else View.VISIBLE
            findViewById<View>(R.id.usageSection).visibility = if (usage) View.VISIBLE else View.GONE
            consumption.setVisible(usage)
            true
        }
        btnStart.setOnClickListener { startSpeedTest() }
        applyTheme()
        showBestLabel(false)
        bottomNav.selectedItemId = savedInstanceState?.getInt("section", R.id.nav_usage) ?: R.id.nav_usage
        animateButtons(findViewById(R.id.rootLayout))
    }

    private fun applyTheme() {
        ThemeManager.apply(this, findViewById(R.id.rootLayout), gauge, bottomNav,
            findViewById(R.id.drawerPanel), btnMenu, null)
        ThemeManager.buildChips(this, findViewById<LinearLayout>(R.id.themeChipsContainer)) { applyTheme() }
        consumption.render()
    }

    override fun onResume() { super.onResume(); consumption.resume() }
    override fun onPause() { consumption.pause(); super.onPause() }
    override fun onSaveInstanceState(outState: Bundle) {
        consumption.save(outState)
        outState.putInt("section", bottomNav.selectedItemId)
        super.onSaveInstanceState(outState)
    }
    @Deprecated("Back dispatcher compatibility")
    override fun onBackPressed() {
        if (drawerLayout.isDrawerOpen(Gravity.RIGHT)) drawerLayout.closeDrawer(Gravity.RIGHT)
        else if (bottomNav.selectedItemId == R.id.nav_usage && consumption.back()) Unit
        else super.onBackPressed()
    }
    private fun animateButtons(view: View) {
        if (view is Button || view is ImageButton) view.setOnTouchListener { v, e ->
            when(e.action) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
            }
            false
        }
        if (view is ViewGroup) for (i in 0 until view.childCount) animateButtons(view.getChildAt(i))
    }
    private fun formatMbps(value: Float) = String.format(Locale.US, "%.1f Mbps", value)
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
        gauge.resetScale()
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


}

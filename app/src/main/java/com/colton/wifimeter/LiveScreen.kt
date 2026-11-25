package com.colton.wifimeter

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Calendar

/** Two-line graph of the last samples (download and upload), scaled to the largest value on screen. */
class SparkView(ctx: Context, private val p: Theme.P) : View(ctx) {
    var data: List<Pair<Double, Double>> = emptyList(); set(v) { field = v; invalidate() }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = ctx.dp(2).toFloat() }
    override fun onDraw(c: Canvas) {
        if (data.size < 2) return
        val max = data.maxOf { maxOf(it.first, it.second) }.coerceAtLeast(1.0)
        fun draw(sel: (Pair<Double, Double>) -> Double, color: Int) {
            val path = Path(); val n = data.size
            data.forEachIndexed { i, d ->
                val x = width * i / (n - 1f); val y = height - (sel(d) / max).toFloat() * (height - 4f) - 2f
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            line.color = color; c.drawPath(path, line)
        }
        draw({ it.first }, p.accent); draw({ it.second }, p.accent2)
    }
}

class LiveScreen : Screen() {
    override val title get() = T.t("المراقبة الحية", "Live monitor")
    private val handler = Handler(Looper.getMainLooper())
    override fun view(a: MainActivity): View {
        val p = Theme.current(a)
        val prefs = a.getSharedPreferences("colton", Context.MODE_PRIVATE)
        var unit = RateUnit.values()[prefs.getInt("live_unit", RateUnit.MBITS.ordinal).coerceIn(0, 3)]
        var every = prefs.getInt("live_every", 1).let { if (it in listOf(1, 2, 5)) it else 1 }
        var iface = Iface.values()[prefs.getInt("live_iface", Iface.WIFI.ordinal).coerceIn(0, 2)]
        val meter = LiveMeter(); val hist = RateHistory()
        return wrap(a) {
            val net = a.text("", 14f, Theme.dimText(p), gravity = Gravity.CENTER)
            val down = a.text("—", 34f, p.text, true, Gravity.CENTER); val up = a.text("—", 34f, p.text, true, Gravity.CENTER)
            val downL = a.text(T.t("تنزيل", "Download"), 13f, Theme.dimText(p), gravity = Gravity.CENTER)
            val upL = a.text(T.t("رفع", "Upload"), 13f, Theme.dimText(p), gravity = Gravity.CENTER)
            addView(net.apply { setPadding(0, 0, 0, a.dp(8)) })
            addView(LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = Lang.dir()
                addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; addView(downL); addView(down) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; addView(upL); addView(up) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)) })
            val spark = SparkView(a, p)
            addView(spark, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, a.dp(110)).apply { setMargins(0, a.dp(8), 0, a.dp(8)) })
            val sess = a.row(p, T.t("منذ فتح الشاشة (تنزيل / رفع)", "Since opening (down / up)"), "—")
            addView(sess)
            val actual = a.text(T.t("السرعة هنا هي حركة البيانات الفعلية على الجهاز كله، مش سرعة اختبار ولا السرعة النظرية للاتصال.", "This is the device's actual traffic rate, not a speed test and not the link's theoretical speed."), 12f, Theme.dimText(p))
            addView(actual.apply { setPadding(0, a.dp(4), 0, a.dp(8)) })

            fun tick() {
                val st = LiveSource.active(a)
                net.text = when (st) { "wifi" -> "Wi-Fi"; "mobile" -> T.t("بيانات الجوال", "Mobile data"); "other" -> T.t("اتصال آخر", "Other connection"); else -> T.t("لا يوجد اتصال", "No connection") }
                val r = meter.update(LiveSource.read(a, iface))
                if (r == null) { down.text = "—"; up.text = "—" } else {
                    down.text = Rates.format(r.downBps, unit, Units.base(a)); up.text = Rates.format(r.upBps, unit, Units.base(a)); hist.add(r.downBps, r.upBps)
                }
                spark.data = hist.items
                sess.getChildAt(1).let { (it as TextView).text = Units.format(meter.sessionRx, Units.base(a), T.en) + " / " + Units.format(meter.sessionTx, Units.base(a), T.en) }
            }
            val loop = object : Runnable { override fun run() { tick(); handler.postDelayed(this, every * 1000L) } }
            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) { handler.removeCallbacks(loop); handler.post(loop) }
                override fun onViewDetachedFromWindow(v: View) { handler.removeCallbacks(loop) }
            })

            fun chips(label: String, items: List<Pair<String, Boolean>>, pick: (Int) -> Unit) {
                addView(a.text(label, 15f, p.text, true).apply { setPadding(0, a.dp(8), 0, a.dp(4)) })
                addView(LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = Lang.dir()
                    items.forEachIndexed { i, (l, on) -> addView(a.pill(p, l, filled = on) { pick(i) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(a.dp(2), 0, a.dp(2), 0) }) } })
            }
            chips(T.t("وحدة العرض", "Unit"), RateUnit.values().map { it.label to (it == unit) }) { prefs.edit().putInt("live_unit", it).apply(); a.recreate() }
            chips(T.t("التحديث كل", "Refresh every"), listOf(1, 2, 5).map { "$it s" to (it == every) }) { prefs.edit().putInt("live_every", listOf(1, 2, 5)[it]).apply(); a.recreate() }
            chips(T.t("الشبكة المراقَبة", "Monitored network"), listOf("Wi-Fi" to (iface == Iface.WIFI), T.t("جوال", "Mobile") to (iface == Iface.MOBILE), T.t("الكل", "All") to (iface == Iface.ALL))) { prefs.edit().putInt("live_iface", it).apply(); a.recreate() }

            // دورة الاستهلاك والتصفير
            addView(a.text(T.t("استهلاك الدورة", "Billing cycle"), 17f, p.text, true).apply { setPadding(0, a.dp(16), 0, a.dp(4)) })
            val src = NetStats.SystemSource(a); val now = System.currentTimeMillis()
            fun usageText(u: UsageEngine.Usage) = when (u) {
                is UsageEngine.Usage.Bytes -> Units.format(u.bytes, Units.base(a), T.en) + if (u.partial) T.t(" (من أول تسجيل للنظام)", " (since the system's first record)") else ""
                is UsageEngine.Usage.NoAccess -> T.t("يحتاج صلاحية الوصول للاستخدام", "Needs usage access")
                is UsageEngine.Usage.NoData -> T.t("غير متاح", "Unavailable")
            }
            val cs = Cycle.start(now, Cycle.startDay(a))
            addView(a.row(p, T.t("منذ بداية الدورة (يوم ${Cycle.startDay(a)})", "Since cycle start (day ${Cycle.startDay(a)})"), usageText(UsageEngine.between(src, cs, now, now))))
            val ra = Cycle.resetAt(a)
            addView(a.row(p, T.t("منذ التصفير", "Since reset"), if (ra == 0L) T.t("لم يُصفَّر", "Never reset") else usageText(UsageEngine.between(src, ra, now, now))))
            addView(a.text(T.t("يوم بداية الدورة", "Cycle start day"), 15f, p.text, true).apply { setPadding(0, a.dp(8), 0, a.dp(4)) })
            addView(LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = Lang.dir()
                listOf(1, 5, 10, 15, 20, 25).forEach { d -> addView(a.pill(p, "$d", filled = Cycle.startDay(a) == d) { Cycle.setStartDay(a, d); a.recreate() }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(a.dp(2), 0, a.dp(2), 0) }) } })
            addView(a.pill(p, T.t("تصفير العداد الآن", "Reset counter now"), filled = false) { Cycle.setResetAt(a, System.currentTimeMillis()); a.recreate() })

            // السجل والتصدير
            addView(a.text(T.t("سجل اختبارات السرعة", "Speed test history"), 17f, p.text, true).apply { setPadding(0, a.dp(16), 0, a.dp(4)) })
            val h = SpeedHistory.list(a).reversed()
            if (h.isEmpty()) addView(a.text(T.t("لا توجد اختبارات محفوظة بعد.", "No saved tests yet."), 14f, Theme.dimText(p)))
            h.take(10).forEach { e ->
                addView(a.row(p, "${Fmt.shortDay(e.t)} ${Fmt.hour(e.t)}", "↓${"%.1f".format(e.downMbps)} ↑${"%.1f".format(e.upMbps)} Mbps · ${e.pingMs} ms ±${e.jitterMs}"))
            }
            addView(a.pill(p, T.t("تصدير الإحصائيات (CSV)", "Export stats (CSV)"), filled = false) {
                val days = (0 until 35).map { i -> val s = NetStats.addDays(NetStats.dayStart(now), -i); s to (UsageEngine.day(src, s, now) as? UsageEngine.Usage.Bytes)?.bytes }.reversed()
                val body = Export.csv(SpeedHistory.list(a), days)
                a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "COLTON stats").putExtra(Intent.EXTRA_TEXT, body), T.t("تصدير", "Export")))
            })
        }
    }
}

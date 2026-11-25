package com.colton.wifimeter

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Live rate = (bytes now - bytes before) / seconds between the two readings. No reading, no number. */
class LiveMeter {
    data class Sample(val tNanos: Long, val rx: Long, val tx: Long)
    data class Rate(val downBps: Double, val upBps: Double)

    private var last: Sample? = null
    var sessionRx = 0L; private set
    var sessionTx = 0L; private set

    /** Null sample = no connection or counters unsupported: drop the baseline and show nothing. A counter that went backwards (interface switch, reboot) re-baselines and also shows nothing for that tick. */
    fun update(s: Sample?): Rate? {
        if (s == null) { last = null; return null }
        val p = last; last = s
        if (p == null) return null
        val dt = (s.tNanos - p.tNanos) / 1e9
        if (dt <= 0.0) return null
        if (s.rx < p.rx || s.tx < p.tx) return null
        val dr = s.rx - p.rx; val dtx = s.tx - p.tx
        sessionRx += dr; sessionTx += dtx
        return Rate(dr / dt, dtx / dt)
    }
    fun reset() { last = null; sessionRx = 0; sessionTx = 0 }
}

enum class Iface { WIFI, MOBILE, ALL }

object LiveSource {
    /** The network type that is active right now: "wifi", "mobile", or null when there is no connection. */
    fun active(ctx: Context): String? {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return null
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile"
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> "other"
            else -> null
        }
    }

    /** Device-wide counters from the system (all apps). Wi-Fi = total minus mobile. Null if the device has no such counters or nothing is connected. */
    fun read(ctx: Context, iface: Iface, nowNanos: Long = System.nanoTime()): LiveMeter.Sample? {
        if (active(ctx) == null) return null
        val rx = TrafficStats.getTotalRxBytes(); val tx = TrafficStats.getTotalTxBytes()
        if (rx == TrafficStats.UNSUPPORTED.toLong() || tx == TrafficStats.UNSUPPORTED.toLong()) return null
        val mrx = TrafficStats.getMobileRxBytes(); val mtx = TrafficStats.getMobileTxBytes()
        val m = mrx != TrafficStats.UNSUPPORTED.toLong() && mtx != TrafficStats.UNSUPPORTED.toLong()
        return when (iface) {
            Iface.ALL -> LiveMeter.Sample(nowNanos, rx, tx)
            Iface.MOBILE -> if (m) LiveMeter.Sample(nowNanos, mrx, mtx) else null
            Iface.WIFI -> if (m) LiveMeter.Sample(nowNanos, rx - mrx, tx - mtx) else LiveMeter.Sample(nowNanos, rx, tx)
        }
    }
}

enum class RateUnit(val label: String) { KBPS("KB/s"), MBPS("MB/s"), KBITS("Kb/s"), MBITS("Mbps") }

object Rates {
    /** Byte units follow the user's 1024/1000 choice; bit units are always 1000 (network convention). */
    fun format(bytesPerSec: Double, unit: RateUnit, byteBase: Double): String {
        val b = bytesPerSec.coerceAtLeast(0.0)
        val v = when (unit) {
            RateUnit.KBPS -> b / byteBase
            RateUnit.MBPS -> b / (byteBase * byteBase)
            RateUnit.KBITS -> b * 8 / 1000.0
            RateUnit.MBITS -> b * 8 / 1_000_000.0
        }
        val s = if (v >= 100) "%.0f".format(Locale.US, v) else if (v >= 10) "%.1f".format(Locale.US, v) else "%.2f".format(Locale.US, v)
        return "$s ${unit.label}"
    }
}

/** Fixed-size window of recent samples for the graph. */
class RateHistory(private val cap: Int = 60) {
    private val d = ArrayDeque<Pair<Double, Double>>()
    fun add(down: Double, up: Double) { d.addLast(down to up); while (d.size > cap) d.removeFirst() }
    fun clear() = d.clear()
    val items: List<Pair<Double, Double>> get() = d.toList()
}

object Jitter {
    /** Mean absolute difference between consecutive ping samples (RFC 3550 style, without smoothing). */
    fun of(samples: List<Long>): Long = if (samples.size < 2) 0L else Math.round(samples.zipWithNext { a, b -> Math.abs(b - a).toDouble() }.average())
}

/** Billing cycle and manual reset. Totals come from the system counters through [UsageEngine], so they match Android's own. */
object Cycle {
    fun start(now: Long, startDay: Int): Long {
        val c = Calendar.getInstance().apply { timeInMillis = now }
        val day = startDay.coerceIn(1, 31)
        fun at(base: Calendar): Long {
            val x = base.clone() as Calendar
            x.set(Calendar.DAY_OF_MONTH, 1)
            x.set(Calendar.DAY_OF_MONTH, minOf(day, x.getActualMaximum(Calendar.DAY_OF_MONTH)))
            x.set(Calendar.HOUR_OF_DAY, 0); x.set(Calendar.MINUTE, 0); x.set(Calendar.SECOND, 0); x.set(Calendar.MILLISECOND, 0)
            return x.timeInMillis
        }
        val thisMonth = at(c)
        if (thisMonth <= now) return thisMonth
        val prev = c.clone() as Calendar; prev.set(Calendar.DAY_OF_MONTH, 1); prev.add(Calendar.MONTH, -1)
        return at(prev)
    }
    private fun p(c: Context) = c.getSharedPreferences("colton", Context.MODE_PRIVATE)
    fun startDay(c: Context) = p(c).getInt("cycle_day", 1)
    fun setStartDay(c: Context, d: Int) { p(c).edit().putInt("cycle_day", d.coerceIn(1, 31)).apply() }
    fun resetAt(c: Context) = p(c).getLong("reset_at", 0L)
    fun setResetAt(c: Context, t: Long) { p(c).edit().putLong("reset_at", t).apply() }
}

/** Persisted speed-test results (survive restarts). Newest last, capped. */
object SpeedHistory {
    data class Entry(val t: Long, val pingMs: Long, val jitterMs: Long, val downMbps: Float, val upMbps: Float, val wifi: Boolean)
    private const val KEY = "speed_history"; const val CAP = 100
    fun list(c: Context): List<Entry> = try {
        val a = JSONArray(c.getSharedPreferences("colton", Context.MODE_PRIVATE).getString(KEY, "[]"))
        (0 until a.length()).map { val o = a.getJSONObject(it); Entry(o.getLong("t"), o.getLong("p"), o.optLong("j"), o.getDouble("d").toFloat(), o.getDouble("u").toFloat(), o.optBoolean("w", true)) }
    } catch (e: Exception) { emptyList() }
    fun add(c: Context, e: Entry) {
        val all = (list(c) + e).takeLast(CAP)
        val a = JSONArray(); all.forEach { a.put(JSONObject().put("t", it.t).put("p", it.pingMs).put("j", it.jitterMs).put("d", it.downMbps.toDouble()).put("u", it.upMbps.toDouble()).put("w", it.wifi)) }
        c.getSharedPreferences("colton", Context.MODE_PRIVATE).edit().putString(KEY, a.toString()).apply()
    }
    fun clear(c: Context) { c.getSharedPreferences("colton", Context.MODE_PRIVATE).edit().remove(KEY).apply() }
}

object Export {
    /** days: (day start, bytes or null when the system has no record). Null is written empty, never 0. */
    fun csv(history: List<SpeedHistory.Entry>, days: List<Pair<Long, Long?>>, tz: TimeZone = TimeZone.getDefault()): String {
        val f = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = tz }
        val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
        val sb = StringBuilder()
        sb.append("daily_usage\ndate,bytes\n")
        days.forEach { (t, b) -> sb.append(d.format(Date(t))).append(',').append(b?.toString() ?: "").append('\n') }
        sb.append("\nspeed_tests\ntime,network,ping_ms,jitter_ms,download_mbps,upload_mbps\n")
        history.forEach { sb.append(f.format(Date(it.t))).append(',').append(if (it.wifi) "wifi" else "mobile").append(',').append(it.pingMs).append(',').append(it.jitterMs).append(',')
            .append("%.2f".format(Locale.US, it.downMbps)).append(',').append("%.2f".format(Locale.US, it.upMbps)).append('\n') }
        return sb.toString()
    }
}

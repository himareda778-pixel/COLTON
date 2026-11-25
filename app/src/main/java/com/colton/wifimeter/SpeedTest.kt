package com.colton.wifimeter

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * اختبار سرعة حقيقي بيستخدم سيرفرات Cloudflare المفتوحة لقياس السرعة.
 * بقياس بعدة اتصالات متوازية، مع تجاهل فترة الإحماء، وبحساب الرفع بعد رد السيرفر. الرقم مرتبط بسيرفر Cloudflare الأقرب، فقد يختلف عن أدوات تقيس من سيرفر مزوّد الخدمة.
 */
object SpeedTest {

    data class Result(
        val pingMs: Long,
        val downloadMbps: Float,
        val uploadMbps: Float,
        val downloadRuns: List<Float> = listOf(downloadMbps),
        val uploadRuns: List<Float> = listOf(uploadMbps),
        val jitterMs: Long = 0L
    )

    /** متوسط الجولات الناجحة (صفر أو سالب = جولة فاشلة وتتجاهل). */
    fun average(runs: List<Float>): Float { val ok = runs.filter { it > 0f }; return if (ok.isEmpty()) 0f else ok.sum() / ok.size }

    interface Listener {
        fun onPing(ms: Long)
        fun onDownloadProgress(mbps: Float)
        fun onUploadProgress(mbps: Float)
        fun onDone(result: Result)
        fun onError(message: String)
    }

    private const val BASE = "https://speed.cloudflare.com"
    private const val STREAMS = 4                    // اتصالات متوازية، زي أدوات القياس المعروفة
    const val RUNS = 3                           // ثلاث جولات ويتحسب المتوسط
    private const val WARMUP_MS = 1_000L             // نتجاهل أول ثانية ونصف (فتح الاتصال وبداية TCP) من الحساب
    private const val MEASURE_MS = 4_000L            // مدة القياس بعد الإحماء
    private const val DOWN_CHUNK = 25_000_000        // كل اتصال بينزل قطعة 25 ميجا ويكرر لو خلصت
    private const val UP_CHUNK = 1_000_000           // كل طلب رفع 1 ميجا، والبايتات بتتحسب بعد رد السيرفر
    private const val DOWN_CAP = 60_000_000L        // سقف الاستهلاك حتى لو الخط سريع جداً
    private const val UP_CAP = 20_000_000L

    /** test-only: replaces the network run so UI states can be rendered deterministically */
    var override: ((Listener) -> Unit)? = null

    fun run(scope: CoroutineScope, listener: Listener) {
        override?.let { it(listener); return }
        scope.launch(Dispatchers.IO) {
            try {
                val pings = measurePings(); val ping = pings.minOrNull() ?: 0L; val jitter = Jitter.of(pings)
                withContext(Dispatchers.Main) { listener.onPing(ping) }

                val downs = ArrayList<Float>()
                repeat(RUNS) { downs.add(try { measureDownload { mbps -> scope.launch(Dispatchers.Main) { listener.onDownloadProgress(mbps) } } } catch (e: java.io.IOException) { if (it == RUNS - 1 && average(downs) == 0f) throw e; 0f }) }
                val ups = ArrayList<Float>()
                repeat(RUNS) { ups.add(try { measureUpload { mbps -> scope.launch(Dispatchers.Main) { listener.onUploadProgress(mbps) } } } catch (e: java.io.IOException) { if (it == RUNS - 1 && average(ups) == 0f) throw e; 0f }) }

                withContext(Dispatchers.Main) {
                    listener.onDone(Result(ping, average(downs), average(ups), downs, ups, jitter))
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    listener.onError(e.message ?: "تعذّر الاتصال")
                }
            }
        }
    }

    private fun openConnection(url: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 15000
        conn.setRequestProperty("User-Agent", "COLTON/1.3")
        conn.setRequestProperty("Cache-Control", "no-store")
        return conn
    }

    /** زمن الاستجابة: اتصال دافئ (نفس الاتصال بعد ما اتفتح)، فمفيش مصافحة TLS في الرقم. الأقل من 5 محاولات. */
    private fun measurePings(): List<Long> {
        openConnection("$BASE/__down?bytes=0").also { c -> c.inputStream.use { it.readBytes() }; c.disconnect() }  // فتح الاتصال فقط
        val all = ArrayList<Long>()
        repeat(5) {
            val start = System.nanoTime()
            val conn = openConnection("$BASE/__down?bytes=0")
            conn.inputStream.use { it.readBytes() }
            val elapsed = (System.nanoTime() - start) / 1_000_000
            all.add(elapsed)
        }
        return all
    }

    /** يحسب الميجابت/ث من البايتات بعد فترة الإحماء فقط وعلى الوقت الفعلي بعدها. */
    private class Meter(private val warmupMs: Long, private val onProgress: (Float) -> Unit) {
        val t0 = System.nanoTime()
        @Volatile var markT = 0L; @Volatile var markBytes = 0L; @Volatile var lastT = 0L
        private val total = java.util.concurrent.atomic.AtomicLong()
        private var lastReport = 0L
        fun elapsedMs() = (System.nanoTime() - t0) / 1_000_000
        fun add(n: Long) {
            val sum = total.addAndGet(n)
            val e = elapsedMs(); lastT = e
            if (markT == 0L && e >= warmupMs) { markT = e; markBytes = sum }
            if (e - lastReport >= 150) { lastReport = e; onProgress(mbps(sum, e)) }
        }
        fun bytes() = total.get()
        /** الرقم النهائي بيتحسب لحد آخر بايتات وصلت فعلاً (مش لحد المدة الاسمية)، فلو السقف خلّص بدري المدة الفعلية هي اللي تتحسب. */
        fun finalMbps(): Float = mbps(total.get(), if (lastT > 0) lastT else elapsedMs())
        fun mbps(sum: Long = total.get(), e: Long = elapsedMs()): Float {
            if (markT == 0L) return if (e <= 0) 0f else ((sum * 8.0) / (e / 1000.0) / 1e6).toFloat()
            val dt = (e - markT) / 1000.0
            return if (dt <= 0.0) 0f else (((sum - markBytes) * 8.0) / dt / 1e6).toFloat()
        }
    }

    private fun measureDownload(onProgress: (Float) -> Unit): Float {
        val meter = Meter(WARMUP_MS, onProgress)
        val deadline = WARMUP_MS + MEASURE_MS
        val threads = (1..STREAMS).map {
            Thread {
                try {
                    val buf = ByteArray(128 * 1024)
                    while (meter.elapsedMs() < deadline && meter.bytes() < DOWN_CAP) {
                        val conn = openConnection("$BASE/__down?bytes=$DOWN_CHUNK")
                        conn.inputStream.use { input ->
                            while (true) {
                                val n = input.read(buf); if (n < 0) break
                                meter.add(n.toLong())
                                if (meter.elapsedMs() >= deadline || meter.bytes() >= DOWN_CAP) break
                            }
                        }
                        conn.disconnect()
                    }
                } catch (_: Exception) { }
            }.also { it.start() }
        }
        threads.forEach { it.join() }
        if (meter.bytes() == 0L) throw java.io.IOException("لم يصل أي بيانات")
        return meter.finalMbps()
    }

    /** الرفع: كل طلب بجسم ثابت الحجم، والبايتات بتتحسب بعد ما السيرفر يرد، مش لما تتكتب في ذاكرة الجهاز. */
    private fun measureUpload(onProgress: (Float) -> Unit): Float {
        val meter = Meter(WARMUP_MS, onProgress)
        val deadline = WARMUP_MS + MEASURE_MS
        val body = ByteArray(UP_CHUNK)
        val threads = (1..STREAMS).map {
            Thread {
                try {
                    while (meter.elapsedMs() < deadline && meter.bytes() < UP_CAP) {
                        val conn = openConnection("$BASE/__up")
                        conn.requestMethod = "POST"; conn.doOutput = true
                        conn.setFixedLengthStreamingMode(UP_CHUNK)
                        conn.setRequestProperty("Content-Type", "application/octet-stream")
                        conn.outputStream.use { it.write(body) }
                        conn.inputStream.use { it.readBytes() }      // رد السيرفر = وصل الجسم كله
                        meter.add(UP_CHUNK.toLong())
                        conn.disconnect()
                    }
                } catch (_: Exception) { }
            }.also { it.start() }
        }
        threads.forEach { it.join() }
        if (meter.bytes() == 0L) throw java.io.IOException("فشل الرفع")
        return meter.finalMbps()
    }
}

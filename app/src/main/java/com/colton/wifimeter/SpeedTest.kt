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
 * بينزل ملف حقيقي وبيعلي ملف حقيقي، مش أرقام وهمية.
 */
object SpeedTest {

    data class Result(
        val pingMs: Long,
        val downloadMbps: Float,
        val uploadMbps: Float
    )

    interface Listener {
        fun onPing(ms: Long)
        fun onDownloadProgress(mbps: Float)
        fun onUploadProgress(mbps: Float)
        fun onDone(result: Result)
        fun onError(message: String)
    }

    private const val BASE = "https://speed.cloudflare.com"
    private const val DOWNLOAD_BYTES = 25_000_000   // 25 ميجا تقريبا
    private const val UPLOAD_BYTES = 8_000_000      // 8 ميجا تقريبا
    private const val MAX_DOWNLOAD_MS = 15_000L
    private const val MAX_UPLOAD_MS = 15_000L

    /** test-only: replaces the network run so UI states can be rendered deterministically */
    var override: ((Listener) -> Unit)? = null

    fun run(scope: CoroutineScope, listener: Listener) {
        override?.let { it(listener); return }
        scope.launch(Dispatchers.IO) {
            try {
                val ping = measurePing()
                withContext(Dispatchers.Main) { listener.onPing(ping) }

                val download = measureDownload { mbps ->
                    scope.launch(Dispatchers.Main) { listener.onDownloadProgress(mbps) }
                }

                val upload = measureUpload { mbps ->
                    scope.launch(Dispatchers.Main) { listener.onUploadProgress(mbps) }
                }

                withContext(Dispatchers.Main) {
                    listener.onDone(Result(ping, download, upload))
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
        conn.setRequestProperty("User-Agent", "COLTON/1.2")
        conn.setRequestProperty("Cache-Control", "no-store")
        return conn
    }

    private fun measurePing(): Long {
        var best = Long.MAX_VALUE
        repeat(3) {
            val start = System.nanoTime()
            val conn = openConnection("$BASE/__down?bytes=1000")
            conn.inputStream.use { it.readBytes() }
            val elapsed = (System.nanoTime() - start) / 1_000_000
            if (elapsed < best) best = elapsed
            conn.disconnect()
        }
        return best
    }

    private fun measureDownload(onProgress: (Float) -> Unit): Float {
        val conn = openConnection("$BASE/__down?bytes=$DOWNLOAD_BYTES")
        var total = 0L
        val start = System.nanoTime()
        var lastReport = 0L
        conn.inputStream.use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                val now = System.nanoTime()
                val elapsedMs = (now - start) / 1_000_000
                if (elapsedMs - lastReport >= 150) {
                    lastReport = elapsedMs
                    onProgress(bytesToMbps(total, start))
                }
                if (elapsedMs >= MAX_DOWNLOAD_MS) break
            }
        }
        conn.disconnect()
        return bytesToMbps(total, start)
    }

    private fun measureUpload(onProgress: (Float) -> Unit): Float {
        val conn = openConnection("$BASE/__up")
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.setChunkedStreamingMode(64 * 1024)  // لا طول ثابت: الإيقاف المبكر عند بطء الاتصال لا يسبب استثناء
        conn.setRequestProperty("Content-Type", "application/octet-stream")

        var total = 0L
        val start = System.nanoTime()
        var lastReport = 0L
        val chunk = ByteArray(64 * 1024)
        val out: OutputStream = conn.outputStream
        out.use {
            while (total < UPLOAD_BYTES) {
                val toWrite = minOf(chunk.size.toLong(), UPLOAD_BYTES - total).toInt()
                it.write(chunk, 0, toWrite)
                total += toWrite
                val now = System.nanoTime()
                val elapsedMs = (now - start) / 1_000_000
                if (elapsedMs - lastReport >= 150) {
                    lastReport = elapsedMs
                    onProgress(bytesToMbps(total, start))
                }
                if (elapsedMs >= MAX_UPLOAD_MS) break
            }
        }
        val result = bytesToMbps(total, start)
        try { conn.inputStream.readBytes() } catch (_: Exception) { }
        conn.disconnect()
        return result
    }

    private fun bytesToMbps(bytes: Long, startNanos: Long): Float {
        val elapsedSec = (System.nanoTime() - startNanos) / 1_000_000_000.0
        if (elapsedSec <= 0.0) return 0f
        return ((bytes * 8.0) / elapsedSec / 1_000_000.0).toFloat()
    }
}

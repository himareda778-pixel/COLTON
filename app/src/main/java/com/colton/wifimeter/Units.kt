package com.colton.wifimeter

import android.content.Context

/**
 * The ONLY place bytes become text. Both languages and every screen go through [format].
 * Base 1024 ("IEC", what AOSP Settings data-usage formats with) or 1000 ("SI", what Formatter.formatFileSize does since Android O).
 * Which one a given phone's Settings uses is chosen by the user in Settings > Units, default 1024.
 */
object Units {
    const val IEC = 1024.0
    const val SI = 1000.0
    fun base(ctx: Context): Double = if (ctx.getSharedPreferences("colton", Context.MODE_PRIVATE).getBoolean("si", false)) SI else IEC
    fun setSi(ctx: Context, si: Boolean) { ctx.getSharedPreferences("colton", Context.MODE_PRIVATE).edit().putBoolean("si", si).apply() }

    private val EN = arrayOf("B", "KB", "MB", "GB", "TB")
    private val AR = arrayOf("بايت", "كيلوبايت", "ميغابايت", "غيغابايت", "تيرابايت")

    /** number and unit. Rounding like Android: <10 -> 2 decimals, <100 -> 1 decimal, else none; whole numbers print without decimals. */
    fun parts(bytes: Long, base: Double, en: Boolean): Pair<String, String> {
        var v = bytes.coerceAtLeast(0L).toDouble(); var u = 0
        while (v >= base && u < EN.lastIndex) { v /= base; u++ }
        val num = when {
            u == 0 || v >= 100 || v == Math.rint(v) -> "%.0f".format(java.util.Locale.US, v)
            v >= 10 -> "%.1f".format(java.util.Locale.US, v)
            else -> "%.2f".format(java.util.Locale.US, v)
        }
        return num to (if (en) EN[u] else AR[u])
    }
    fun format(bytes: Long, base: Double, en: Boolean): String { val (n, u) = parts(bytes, base, en); return "$n $u" }
    /** usage in MB the way the pasted snippet defines it (MiB = bytes / (1024*1024)) when base is IEC. */
    fun megabytes(bytes: Long, base: Double): Double = bytes / (base * base)
}

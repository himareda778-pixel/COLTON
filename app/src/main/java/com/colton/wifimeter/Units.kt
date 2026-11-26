package com.colton.wifimeter

import android.content.Context

/**
 * The ONLY place bytes become text. Both languages and every screen go through [format].
 * Base is always 1024 ("IEC", what AOSP Settings data-usage formats with): the user asked (2026-11-26)
 * to remove the 1000 option completely and to measure with 1024 for real, so there is no setting anymore.
 */
object Units {
    const val IEC = 1024.0
    const val SI = 1000.0  // kept only for tests documenting the difference; never used for display
    fun base(ctx: Context): Double = IEC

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

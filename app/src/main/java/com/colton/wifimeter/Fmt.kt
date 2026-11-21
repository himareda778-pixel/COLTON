package com.colton.wifimeter

import android.content.Context
import android.text.format.Formatter
import java.util.Calendar

object Fmt {
    private val DAYS = arrayOf("الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")
    private val MONTHS = arrayOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
    private fun cal(t: Long) = Calendar.getInstance().apply { timeInMillis = t }

    /** نفس صيغة وحدات النظام (Formatter بتاع أندرويد)، عشان الرقم يطابق شاشة الإعدادات. */
    private fun ltr(s: String) = "\u2066" + s + "\u2069"
    fun size(ctx: Context, bytes: Long): String = ltr(Formatter.formatFileSize(ctx, bytes))
    fun sizeShort(ctx: Context, bytes: Long): String = ltr(Formatter.formatShortFileSize(ctx, bytes))
    fun sizeOrDash(ctx: Context, bytes: Long?): String = if (bytes == null) "—" else size(ctx, bytes)

    fun weekday(t: Long) = DAYS[cal(t).get(Calendar.DAY_OF_WEEK) - 1]
    fun dayNum(t: Long) = cal(t).get(Calendar.DAY_OF_MONTH).toString()
    fun monthName(t: Long) = MONTHS[cal(t).get(Calendar.MONTH)]
    fun monthYear(t: Long) = "${monthName(t)} ${cal(t).get(Calendar.YEAR)}"
    fun fullDay(t: Long) = "${weekday(t)} ${dayNum(t)} ${monthName(t)}"
    fun shortDay(t: Long) = "${dayNum(t)}/${cal(t).get(Calendar.MONTH) + 1}"

    /** «1 ص» / «12 م» */
    fun hour(t: Long): String {
        val h = cal(t).get(Calendar.HOUR_OF_DAY)
        val h12 = if (h % 12 == 0) 12 else h % 12
        return "$h12 ${if (h < 12) "ص" else "م"}"
    }
    /** ساعة متصلة بالتالية: «من 1 ص إلى 2 ص». نهاية اليوم بتتكتب «12 ص». */
    fun hourRange(start: Long, end: Long) = "من ${hour(start)} إلى ${hour(end)}"
}

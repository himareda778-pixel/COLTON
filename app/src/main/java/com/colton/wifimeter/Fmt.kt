package com.colton.wifimeter

import android.content.Context
import java.util.Calendar

object Fmt {
    private val DAYS_AR = arrayOf("الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")
    private val DAYS_EN = arrayOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    private val MONTHS_AR = arrayOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
    private val MONTHS_EN = arrayOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    private fun cal(t: Long) = Calendar.getInstance().apply { timeInMillis = t }

    private fun ltr(s: String) = "\u2066" + s + "\u2069"
    /** كل تحويل بايت → نص يمر على Units.format: لغتين وكل الشاشات بنفس القاعدة. */
    fun size(ctx: Context, bytes: Long): String = Units.format(bytes, Units.base(ctx), T.en).let { if (T.en) it else ltr(it) }
    fun sizeShort(ctx: Context, bytes: Long): String = size(ctx, bytes)
    fun sizeOrDash(ctx: Context, bytes: Long?): String = if (bytes == null) "—" else size(ctx, bytes)

    /** الرقم والوحدة منفصلين للعرض الكبير في الرئيسية: الرقم بارز والوحدة بهدوء. */
    fun sizeParts(ctx: Context, bytes: Long): Pair<String, String> { val (n, u) = Units.parts(bytes, Units.base(ctx), T.en); return (if (T.en) n else ltr(n)) to u }

    fun weekday(t: Long) = (if (T.en) DAYS_EN else DAYS_AR)[cal(t).get(Calendar.DAY_OF_WEEK) - 1]
    fun dayNum(t: Long) = cal(t).get(Calendar.DAY_OF_MONTH).toString()
    fun monthName(t: Long) = (if (T.en) MONTHS_EN else MONTHS_AR)[cal(t).get(Calendar.MONTH)]
    fun monthYear(t: Long) = "${monthName(t)} ${cal(t).get(Calendar.YEAR)}"
    fun fullDay(t: Long) = "${weekday(t)} ${dayNum(t)} ${monthName(t)}"
    fun shortDay(t: Long) = "${dayNum(t)}/${cal(t).get(Calendar.MONTH) + 1}"

    /** «1 ص» / «12 م» أو «1 AM» / «12 PM» */
    fun hour(t: Long): String {
        val h = cal(t).get(Calendar.HOUR_OF_DAY)
        val h12 = if (h % 12 == 0) 12 else h % 12
        return if (T.en) "$h12 ${if (h < 12) "AM" else "PM"}" else "$h12 ${if (h < 12) "ص" else "م"}"
    }
    /** ساعة متصلة بالتالية: «من 1 ص إلى 2 ص» / «from 1 AM to 2 AM». نهاية اليوم بتتكتب «12 ص». */
    fun hourRange(start: Long, end: Long) = if (T.en) "from ${hour(start)} to ${hour(end)}" else "من ${hour(start)} إلى ${hour(end)}"
}

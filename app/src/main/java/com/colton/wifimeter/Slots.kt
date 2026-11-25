package com.colton.wifimeter

import android.content.Context
import java.util.Calendar

/**
 * Time-of-day slots. A slot is a run of whole hours, so its bytes are the exact sum of the hours the
 * system recorded (one cumulative counter, see NetStats.compute): sum of slots == day total, no double count.
 * Hours are assigned by their local hour-of-day, so 23/25-hour DST days and midnight crossings stay correct.
 */
object Slots {
    enum class State { RECORDED, CURRENT, FUTURE, UNAVAILABLE, NO_ACCESS }
    data class Slot(val start: Long, val end: Long, val bytes: Long?, val state: State, val partial: Boolean)
    data class Result(val day: Long, val slots: List<Slot>, val total: Long?, val top: Int, val estimated: Boolean)

    val PRESETS = listOf(6, 4, 3, 2, 1)

    /** Start hours of each slot, sorted, always containing 0. */
    fun normalize(starts: Collection<Int>): List<Int> = (starts.filter { it in 0..23 } + 0).distinct().sorted()
    fun preset(h: Int): List<Int> = (0 until 24 step h).toList()
    fun presetOf(b: List<Int>): Int? = PRESETS.firstOrNull { preset(it) == b }

    private const val KEY = "slot_starts"
    fun load(ctx: Context): List<Int> {
        val s = ctx.getSharedPreferences("colton", Context.MODE_PRIVATE).getString(KEY, null) ?: return preset(6)
        val l = normalize(s.split(',').mapNotNull { it.trim().toIntOrNull() })
        return if (l.size < 1) preset(6) else l
    }
    fun save(ctx: Context, starts: List<Int>) { ctx.getSharedPreferences("colton", Context.MODE_PRIVATE).edit().putString(KEY, normalize(starts).joinToString(",")).apply() }

    private fun hourOfDay(t: Long) = Calendar.getInstance().apply { timeInMillis = t }.get(Calendar.HOUR_OF_DAY)

    fun group(day: NetStats.Day, starts: List<Int>): Result {
        val b = normalize(starts)
        fun idx(h: Int) = b.indexOfLast { it <= h }
        val groups = LinkedHashMap<Int, ArrayList<NetStats.Hour>>()
        day.hours.forEach { groups.getOrPut(idx(hourOfDay(it.start))) { ArrayList() }.add(it) }
        val slots = groups.toSortedMap().values.map { hs ->
            val rec = hs.filter { it.bytes != null }
            val st = when {
                hs.all { it.state == NetStats.State.NO_ACCESS } -> State.NO_ACCESS
                hs.all { it.state == NetStats.State.FUTURE } -> State.FUTURE
                rec.isEmpty() -> State.UNAVAILABLE
                hs.any { it.state == NetStats.State.CURRENT } -> State.CURRENT
                else -> State.RECORDED
            }
            val missing = hs.any { it.state == NetStats.State.UNAVAILABLE } || rec.any { it.partial }
            Slot(hs.first().start, hs.last().end, if (rec.isEmpty()) null else rec.sumOf { it.bytes!! }, st, missing)
        }
        var top = -1; var tv = 0L
        slots.forEachIndexed { i, s -> val v = s.bytes ?: return@forEachIndexed; if (v > tv) { tv = v; top = i } }
        return Result(day.start, slots, day.total, top, day.coarse)
    }

    /** Plain text, one line per slot, for sharing. */
    fun report(ctx: Context, r: Result, version: String): String {
        val sb = StringBuilder("COLTON $version Wi-Fi usage ${Fmt.fullDay(r.day)}\n")
        r.slots.forEach { s ->
            val v = when (s.state) { State.FUTURE -> "-"; else -> s.bytes?.let { "$it bytes (${Fmt.size(ctx, it)})" } ?: "unavailable" }
            sb.append("${Fmt.hourRange(s.start, s.end)}: $v${if (s.partial) " [partial]" else ""}\n")
        }
        sb.append("Day total: ${r.total?.let { "$it bytes (${Fmt.size(ctx, it)})" } ?: "unavailable"}\n")
        if (r.estimated) sb.append("Note: system history buckets are longer than 1 h; hour split is proportional.\n")
        return sb.toString()
    }
}

package com.colton.wifimeter

/**
 * Usage between two instants, defined the way Android defines it: ONE query of the system's own counter over
 * [from, to), clipped to what the system has actually recorded. No manual "reading2 - reading1" arithmetic
 * (a reset or a missing sample cannot make it negative or invent a number).
 *
 *  - no access            -> NoAccess
 *  - interval ends before the first system record, or starts in the future -> NoData (never 0)
 *  - interval starts before the first record -> clipped to the first record, flagged partial
 *  - the query fails      -> NoData with failed = true (never cached by callers)
 */
object UsageEngine {
    sealed class Usage {
        object NoAccess : Usage()
        data class NoData(val failed: Boolean) : Usage()
        data class Bytes(val bytes: Long, val partial: Boolean) : Usage()
    }

    fun between(src: NetStats.Source, from: Long, to: Long, now: Long): Usage {
        if (!src.access()) return Usage.NoAccess
        val end = minOf(to, now)
        if (from >= end) return Usage.NoData(false)
        val first = src.first(now) ?: return Usage.NoData(false)
        if (end <= first) return Usage.NoData(false)
        val s = maxOf(from, first)
        val b = src.total(s, end) ?: return Usage.NoData(true)
        return Usage.Bytes(b.coerceAtLeast(0L), partial = first > from)
    }

    fun day(src: NetStats.Source, dayStart: Long, now: Long) = between(src, dayStart, NetStats.addDays(dayStart, 1), now)
    fun week(src: NetStats.Source, t: Long, now: Long): Usage { val s = NetStats.weekStart(t); return between(src, s, NetStats.addDays(s, 7), now) }
    fun month(src: NetStats.Source, t: Long, now: Long): Usage { val s = NetStats.monthStart(t); return between(src, s, NetStats.addMonths(s, 1), now) }
}

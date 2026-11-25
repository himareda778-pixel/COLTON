package com.colton.wifimeter

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class SlotsTest {
    private fun at(tz: String, y: Int, m: Int, d: Int, h: Int = 0): Long {
        TimeZone.setDefault(TimeZone.getTimeZone(tz))
        return Calendar.getInstance(TimeZone.getTimeZone(tz)).apply { clear(); set(y, m, d, h, 0) }.timeInMillis
    }
    /** bytes per ms vary by hour so a wrong grouping cannot cancel out. */
    private class Var(val firstAt: Long, val access: Boolean = true) : NetStats.Source {
        private fun cum(t: Long): Long { val s = maxOf(t, firstAt) - firstAt; return s / 3_600_000L * 1000 + (s % 3_600_000L) / 3600 + (s / 3_600_000L) * (s / 3_600_000L) * 7 }
        override fun access() = access
        override fun total(start: Long, end: Long): Long? = if (end <= start) 0 else cum(end) - cum(start)
        override fun first(now: Long) = firstAt
        override fun span(start: Long, end: Long) = 3_600_000L
    }
    private fun day(src: NetStats.Source, s: Long, now: Long) = NetStats.compute(src, s, now)

    @Test fun slotsSumToDayTotalForEveryPreset() {
        val s = at("Africa/Cairo", 2026, 10, 20); val now = s + 3 * 24 * 3_600_000L
        val d = day(Var(s - 10 * 3_600_000L), s, now)
        for (h in Slots.PRESETS) {
            val r = Slots.group(d, Slots.preset(h))
            assertEquals(24 / h, r.slots.size)
            assertEquals(d.total, r.slots.sumOf { it.bytes!! })
            assertEquals(s, r.slots.first().start); assertEquals(s + 24 * 3_600_000L, r.slots.last().end)
            r.slots.zipWithNext { a, b -> assertEquals(a.end, b.start) }
        }
    }
    @Test fun customBoundariesAndHighest() {
        val s = at("Africa/Cairo", 2026, 10, 20); val now = s + 2 * 24 * 3_600_000L
        val r = Slots.group(day(Var(s - 3_600_000L), s, now), Slots.normalize(listOf(9, 17, 23)))
        assertEquals(listOf(0, 9, 17, 23), r.slots.map { Calendar.getInstance().apply { timeInMillis = it.start }.get(Calendar.HOUR_OF_DAY) })
        assertEquals(r.slots.maxByOrNull { it.bytes!! }, r.slots[r.top])
    }
    @Test fun runningDayFutureSlotsAreNotZero() {
        val s = at("Africa/Cairo", 2026, 10, 20); val now = s + 8 * 3_600_000L + 600_000L
        val r = Slots.group(day(Var(s - 3_600_000L), s, now), Slots.preset(6))
        assertEquals(Slots.State.RECORDED, r.slots[0].state); assertEquals(Slots.State.CURRENT, r.slots[1].state)
        assertEquals(Slots.State.FUTURE, r.slots[2].state); assertNull(r.slots[3].bytes)
        assertEquals(r.total, r.slots.mapNotNull { it.bytes }.sum())
    }
    @Test fun beforeFirstRecordIsUnavailableNotZero() {
        val s = at("Africa/Cairo", 2026, 10, 20); val now = s + 24 * 3_600_000L + 1000
        val r = Slots.group(day(Var(s + 7 * 3_600_000L + 1_800_000L), s, now), Slots.preset(6))
        assertEquals(Slots.State.UNAVAILABLE, r.slots[0].state); assertNull(r.slots[0].bytes)
        assertTrue(r.slots[1].partial); assertNotNull(r.slots[1].bytes)
    }
    @Test fun noAccessIsNotZero() {
        val s = at("Africa/Cairo", 2026, 10, 20)
        val r = Slots.group(day(Var(0, access = false), s, s + 5 * 3_600_000L), Slots.preset(6))
        assertTrue(r.slots.all { it.state == Slots.State.NO_ACCESS && it.bytes == null }); assertEquals(-1, r.top)
    }
    @Test fun dstDaysStillSumExactly() {
        val spring = at("America/New_York", 2026, 2, 8); val fall = at("America/New_York", 2026, 10, 1)
        for (s in listOf(spring, fall)) {
            val now = s + 3 * 24 * 3_600_000L
            val d = day(Var(s - 5 * 3_600_000L), s, now)
            for (h in Slots.PRESETS) { val r = Slots.group(d, Slots.preset(h)); assertEquals(d.total, r.slots.sumOf { it.bytes!! }); assertEquals(NetStats.addDays(s, 1), r.slots.last().end) }
        }
    }
    @Test fun normalizeAndPersistFormat() {
        assertEquals(listOf(0, 6, 12), Slots.normalize(listOf(12, 6, 6, 99, -1)))
        assertEquals(6, Slots.presetOf(Slots.preset(6)));assertNull(Slots.presetOf(listOf(0, 5)))
    }
}

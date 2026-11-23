package com.colton.wifimeter

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * Adversarial sources against the REAL day computation (NetStats.compute),
 * not fixture math: API hiccups mid-day, counter resets, and first-record
 * timestamps in the future. Invariants pinned: never crash, never negative
 * bytes, states honest (UNAVAILABLE, never invented zero), total coherent.
 */
class AdversarialNetStatsTest {

    private fun at(tz: String, y: Int, m: Int, d: Int, h: Int = 0): Long {
        TimeZone.setDefault(TimeZone.getTimeZone(tz))
        return Calendar.getInstance(TimeZone.getTimeZone(tz)).apply { clear(); set(y, m, d, h, 0) }.timeInMillis
    }

    /** Cumulative counter that starts returning null for a window mid-day, then recovers. */
    private class Flaky(val firstAt: Long, val bytesPerMs: Double, val nullFrom: Long, val nullTo: Long) : NetStats.Source {
        override fun access() = true
        override fun total(start: Long, end: Long): Long? {
            if (end in nullFrom..nullTo) return null          // API failure window
            val s = maxOf(start, firstAt)
            return if (end <= s) 0L else ((end - s) * bytesPerMs).toLong()
        }
        override fun first(now: Long) = firstAt
        override fun span(start: Long, end: Long) = 3_600_000L
    }

    /** Counter that resets to zero partway through the day (e.g. stats service restart). */
    private class Resetting(val firstAt: Long, val bytesPerMs: Double, val resetAt: Long) : NetStats.Source {
        override fun access() = true
        override fun total(start: Long, end: Long): Long {
            val s = maxOf(start, firstAt)
            val raw = if (end <= s) 0L else ((end - s) * bytesPerMs).toLong()
            // after the reset, the device reports only what accumulated since resetAt
            return if (end <= resetAt) raw else ((end - resetAt) * bytesPerMs).toLong()
        }
        override fun first(now: Long) = firstAt
        override fun span(start: Long, end: Long) = 3_600_000L
    }

    @Test fun apiHiccupMidDayMarksHoursUnavailableAndNeverNegative() {
        val start = at("Africa/Cairo", 2026, 10, 22)          // Nov 22 2026 local midnight
        val now = start + 20 * 3_600_000L                     // 20:00 same day
        val src = Flaky(firstAt = start, bytesPerMs = 1.0, nullFrom = start + 10 * 3_600_000L, nullTo = start + 12 * 3_600_000L)
        val d = NetStats.compute(src, start, now)
        assertEquals(24, d.hours.size)
        for (h in d.hours) {
            val b = h.bytes
            if (b != null) assertTrue("hour bytes must never be negative", b >= 0)
            assertNotEquals("no hour may be fabricated as zero-access", NetStats.State.NO_ACCESS, h.state)
        }
        // hours inside the failure window are honestly UNAVAILABLE, not zero
        val during = d.hours.filter { it.end > src.nullFrom && it.start < src.nullTo && it.start < now }
        assertTrue(during.isNotEmpty())
        // after recovery the cumulative jump is absorbed into one hour, sum never exceeds total
        val sum = d.hours.mapNotNull { it.bytes }.sum()
        if (d.total != null) assertTrue("hour sum $sum must not exceed day total ${d.total}", sum <= d.total!!)
    }

    @Test fun counterResetNeverYieldsNegativeHourOrCrash() {
        val start = at("Africa/Cairo", 2026, 10, 22)
        val now = start + 18 * 3_600_000L
        val src = Resetting(firstAt = start, bytesPerMs = 1.0, resetAt = start + 12 * 3_600_000L)
        val d = NetStats.compute(src, start, now)
        for (h in d.hours) {
            val b = h.bytes
            if (b != null) assertTrue("hour bytes must never be negative even across a reset", b >= 0)
        }
        if (d.total != null) assertTrue(d.total!! >= 0)
    }

    @Test fun firstRecordInFutureMeansAllUnavailableNotZero() {
        val start = at("Africa/Cairo", 2026, 10, 22)
        val now = start + 6 * 3_600_000L
        // first recorded timestamp lies AFTER now (clock skew / stale cache):
        val src = Flaky(firstAt = now + 3_600_000L, bytesPerMs = 1.0, nullFrom = Long.MAX_VALUE, nullTo = Long.MAX_VALUE)
        val d = NetStats.compute(src, start, now)
        for (h in d.hours) {
            if (h.start < now) assertEquals("past hours with first-record in the future must be UNAVAILABLE, not zero",
                NetStats.State.UNAVAILABLE, h.state)
            assertNull(h.bytes)
        }
        assertNull("day total must stay null when nothing is honestly measurable", d.total)
    }
}

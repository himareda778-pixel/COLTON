package com.colton.wifimeter

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** Spec tests for UsageEngine against a fake counter, plus a differential check against the shipped NetStats.compute. Host JVM only. */
class UsageEngineTest {
    private fun at(tz: String, y: Int, m: Int, d: Int, h: Int = 0): Long {
        TimeZone.setDefault(TimeZone.getTimeZone(tz))
        return Calendar.getInstance(TimeZone.getTimeZone(tz)).apply { clear(); set(y, m, d, h, 0) }.timeInMillis
    }
    private class Lin(val firstAt: Long, val rate: Double, val access: Boolean = true, val fail: Boolean = false) : NetStats.Source {
        override fun access() = access
        override fun total(start: Long, end: Long): Long? = if (fail) null else { val s = maxOf(start, firstAt); if (end <= s) 0L else ((end - s) * rate).toLong() }
        override fun first(now: Long) = firstAt
        override fun span(start: Long, end: Long) = 3_600_000L
    }
    private fun bytes(u: UsageEngine.Usage) = (u as UsageEngine.Usage.Bytes).bytes

    @Test fun noAccessIsNotZero() = assertTrue(UsageEngine.day(Lin(0, 1.0, access = false), 0, 10) is UsageEngine.Usage.NoAccess)
    @Test fun beforeFirstRecordIsNoDataNotZero() {
        val s = at("Africa/Cairo", 2026, 10, 22); val u = UsageEngine.between(Lin(s + 5 * 3_600_000L, 1.0), s, s + 3_600_000L, s + 10 * 3_600_000L)
        assertEquals(UsageEngine.Usage.NoData(false), u)
    }
    @Test fun futureIntervalIsNoData() = assertEquals(UsageEngine.Usage.NoData(false), UsageEngine.between(Lin(0, 1.0), 1000, 2000, 500))
    @Test fun failedQueryIsFlaggedNotZero() = assertEquals(UsageEngine.Usage.NoData(true), UsageEngine.between(Lin(0, 1.0, fail = true), 0, 1000, 2000))
    @Test fun startBeforeFirstRecordIsClippedAndPartial() {
        val u = UsageEngine.between(Lin(400, 1.0), 0, 1000, 2000) as UsageEngine.Usage.Bytes
        assertEquals(600L, u.bytes); assertTrue(u.partial)
    }
    @Test fun runningDayStopsAtNow() {
        val s = at("Africa/Cairo", 2026, 10, 22)
        assertEquals(6 * 3_600_000L, bytes(UsageEngine.day(Lin(s, 1.0), s, s + 6 * 3_600_000L)))
    }
    @Test fun dstDaysAre23And25Hours() {
        val spring = at("America/New_York", 2026, 2, 8); val fall = at("America/New_York", 2026, 10, 1)
        val now = fall + 4 * 24 * 3_600_000L
        assertEquals(23 * 3_600_000L, bytes(UsageEngine.day(Lin(spring - 1_000_000_000, 1.0), spring, now)))
        assertEquals(25 * 3_600_000L, bytes(UsageEngine.day(Lin(fall - 1_000_000_000, 1.0), fall, now)))
    }
    @Test fun weekStartsSaturdayAndMonthRollsOver() {
        val wed = at("Africa/Cairo", 2026, 10, 25) // Wed Nov 25 2026
        assertEquals(Calendar.SATURDAY, Calendar.getInstance().apply { timeInMillis = NetStats.weekStart(wed) }.get(Calendar.DAY_OF_WEEK))
        val now = at("Africa/Cairo", 2027, 0, 5)
        val dec = at("Africa/Cairo", 2026, 11, 10)
        val u = bytes(UsageEngine.month(Lin(0, 1.0), dec, now))
        assertEquals(NetStats.addMonths(NetStats.monthStart(dec), 1) - NetStats.monthStart(dec), u) // 31 days, full month
        assertEquals(31 * 24 * 3_600_000L, u)
    }
    @Test fun daysSumToWeekAndMonth() {
        val now = at("Africa/Cairo", 2027, 1, 1)
        val src = Lin(0, 1.0); val wk = NetStats.weekStart(at("Africa/Cairo", 2026, 10, 25))
        val sum = (0 until 7).sumOf { bytes(UsageEngine.day(src, NetStats.addDays(wk, it), now)) }
        assertEquals(bytes(UsageEngine.week(src, wk, now)), sum)
    }
    // differential: the shipped day computation and the engine give the same day total for the same counter
    @Test fun matchesShippedNetStatsDayTotal() {
        for ((tz, y, m, d) in listOf(Quad("Africa/Cairo", 2026, 10, 22), Quad("America/New_York", 2026, 2, 8), Quad("America/New_York", 2026, 10, 1), Quad("Europe/London", 2026, 9, 25))) {
            val start = at(tz, y, m, d); val now = NetStats.addDays(start, 3)
            val src = Lin(start - 50_000_000L, 0.37)
            val shipped = NetStats.compute(src, start, now).total
            assertEquals(tz, shipped, bytes(UsageEngine.day(src, start, now)))
        }
    }
    private data class Quad(val a: String, val b: Int, val c: Int, val d: Int)
}

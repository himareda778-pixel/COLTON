package com.colton.wifimeter

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** مصدر ثابت: معدل ثابت بالبايت/ساعة (متناسب مع الزمن) من أول تسجيل. */
private class Fixed(val firstAt: Long?, val bytesPerMs: Double, val access: Boolean = true, val span: Long? = 3_600_000L) : NetStats.Source {
    override fun access() = access
    override fun total(start: Long, end: Long): Long? {
        val f = firstAt ?: return 0L
        val s = maxOf(start, f); return if (end <= s) 0L else ((end - s) * bytesPerMs).toLong()
    }
    override fun first(now: Long) = firstAt
    override fun span(start: Long, end: Long) = span
}

class FixtureTest {
    private fun at(tz: String, y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0): Long {
        TimeZone.setDefault(TimeZone.getTimeZone(tz))
        return Calendar.getInstance(TimeZone.getTimeZone(tz)).apply { clear(); set(y, m, d, h, min) }.timeInMillis
    }

    @Test fun normalDay24HoursStartsAtLocalMidnightAndSumsExactly() {
        val start = at("Africa/Cairo", 2026, 10, 20)
        val now = at("Africa/Cairo", 2026, 10, 22, 12)
        val d = NetStats.compute(Fixed(start - 86_400_000L * 5, 0.001), start, now)
        assertEquals(24, d.hours.size)
        assertEquals(start, d.hours.first().start)
        assertEquals(NetStats.addDays(start, 1), d.hours.last().end)
        d.hours.zipWithNext().forEach { (a, b) -> assertEquals(a.end, b.start) }
        assertEquals(d.total, d.hours.sumOf { it.bytes!! })
        assertEquals(86_400_000L * 0.001, d.total!!.toDouble(), 1.0)
    }

    @Test fun midnightBoundaryNoLeakAcrossDays() {
        val d1 = at("Africa/Cairo", 2026, 10, 20); val d2 = NetStats.addDays(d1, 1)
        val now = at("Africa/Cairo", 2026, 10, 22, 12)
        val src = Fixed(d1 - 1_000_000_000L, 0.001)
        val a = NetStats.compute(src, d1, now); val b = NetStats.compute(src, d2, now)
        assertEquals(d2, a.hours.last().end); assertEquals(d2, b.hours.first().start)
        assertEquals(src.total(d1, NetStats.addDays(d2, 1)), a.total!! + b.total!!)
    }

    @Test fun dstShortAndLongDaysHaveRealLengths() {
        // أوروبا: 29 مارس 2026 = 23 ساعة، 25 أكتوبر 2026 = 25 ساعة (أي منطقة فيها DST)
        val now = at("Europe/Berlin", 2026, 11, 20)
        val spring = at("Europe/Berlin", 2026, 2, 29)
        val fall = at("Europe/Berlin", 2026, 9, 25)
        val ds = NetStats.compute(Fixed(spring - 10_000_000_000L, 0.001), spring, now)
        val df = NetStats.compute(Fixed(fall - 10_000_000_000L, 0.001), fall, now)
        assertEquals(23, ds.hours.size); assertEquals(25, df.hours.size)
        assertEquals(ds.total, ds.hours.sumOf { it.bytes!! }); assertEquals(df.total, df.hours.sumOf { it.bytes!! })
        TimeZone.setDefault(TimeZone.getTimeZone("Africa/Cairo"))
    }

    @Test fun clippedFirstObservationIsUnavailableNotZeroAndPartialIsLabelled() {
        val start = at("Africa/Cairo", 2026, 10, 21)
        val now = at("Africa/Cairo", 2026, 10, 21, 20)
        val first = at("Africa/Cairo", 2026, 10, 21, 9, 30)
        val d = NetStats.compute(Fixed(first, 0.001), start, now)
        (0..8).forEach { assertEquals(NetStats.State.UNAVAILABLE, d.hours[it].state); assertNull(d.hours[it].bytes) }
        assertTrue(d.hours[9].partial); assertNotNull(d.hours[9].bytes)
        assertEquals(30 * 60_000 * 0.001, d.hours[9].bytes!!.toDouble(), 1.0)
        (20..23).forEach { assertEquals(NetStats.State.FUTURE, d.hours[it].state); assertNull(d.hours[it].bytes) }
        assertEquals(d.total, d.hours.mapNotNull { it.bytes }.sum())
    }

    @Test fun recordedZeroIsZeroAndNoAccessIsNeverZero() {
        val start = at("Africa/Cairo", 2026, 10, 20); val now = at("Africa/Cairo", 2026, 10, 22)
        val z = NetStats.compute(Fixed(start - 1_000_000L, 0.0), start, now)
        assertEquals(0L, z.total); z.hours.forEach { assertEquals(0L, it.bytes) }
        val n = NetStats.compute(Fixed(start, 0.001, access = false), start, now)
        n.hours.forEach { assertNull(it.bytes); assertEquals(NetStats.State.NO_ACCESS, it.state) }
        assertNull(n.total)
    }

    @Test fun noRecordsAtAllIsUnavailable() {
        val start = at("Africa/Cairo", 2026, 10, 20); val now = at("Africa/Cairo", 2026, 10, 22)
        val d = NetStats.compute(Fixed(null, 0.0), start, now)
        assertNull(d.total); d.hours.forEach { assertEquals(NetStats.State.UNAVAILABLE, it.state) }
    }

    @Test fun weekAndMonthDaySumsReconcileWithWholePeriodQuery() {
        val ms = NetStats.monthStart(at("Africa/Cairo", 2026, 10, 15)); val end = NetStats.addMonths(ms, 1)
        val now = at("Africa/Cairo", 2026, 11, 5)
        val src = Fixed(ms - 5_000_000_000L, 0.0037)
        var sum = 0L; var d = ms
        while (d < end) { sum += NetStats.compute(src, d, now).total!!; d = NetStats.addDays(d, 1) }
        val whole = src.total(ms, end)!!
        assertTrue("diff ${kotlin.math.abs(whole - sum)}", kotlin.math.abs(whole - sum) <= 31 * 24)
    }

    @Test fun readingsExportStatesPeriodTimezoneUnitsAndFlags() {
        val start = at("Africa/Cairo", 2026, 10, 21)
        val now = at("Africa/Cairo", 2026, 10, 21, 20)
        val first = at("Africa/Cairo", 2026, 10, 21, 9, 30)
        val d = NetStats.compute(Fixed(first, 0.001), start, now)
        val tz = TimeZone.getTimeZone("Africa/Cairo")
        val txt = Readings.text(d, d.total, first, now, tz, "1.0")
        assertTrue(txt.contains("Timezone: Africa/Cairo (+02:00)"))
        assertTrue(txt.contains("Period: 2026-11-21 00:00:00 +02:00 to 2026-11-21 20:00:00 +02:00"))
        assertTrue(txt.contains("Units: exact bytes"))
        assertTrue(txt.contains("Hours split is an estimate: no"))
        assertTrue(txt.contains("00:00-01:00: - [unavailable (no record, not zero)]"))
        assertTrue(txt.contains("09:00-10:00:") && txt.contains("[partial"))
        assertTrue(txt.contains("20:00-21:00: - [future]"))
        assertTrue(txt.contains("Single query total: ${d.total} bytes"))
        assertTrue(txt.contains("Sum of hours: ${d.hours.mapNotNull { it.bytes }.sum()} bytes"))
        val coarse = Readings.text(NetStats.compute(Fixed(first, 0.001, span = 4 * 3_600_000L), start, now), d.total, first, now, tz, "1.0")
        assertTrue(coarse.contains("Hours split is an estimate: yes"))
        assertTrue(coarse.contains("[estimated]") || coarse.contains("[partial"))
        assertFalse(txt.contains("@") || txt.lowercase().contains("imei") || txt.lowercase().contains("token"))
    }
}

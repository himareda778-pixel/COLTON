package com.colton.wifimeter

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class LiveMeterTest {
    private fun s(sec: Double, rx: Long, tx: Long) = LiveMeter.Sample((sec * 1e9).toLong(), rx, tx)

    @Test fun rateIsByteDeltaOverElapsedTime() {
        val m = LiveMeter()
        assertNull(m.update(s(0.0, 1000, 500)))              // first reading: no baseline, no number
        val r = m.update(s(2.0, 1000 + 2_000_000, 500 + 400_000))!!
        assertEquals(1_000_000.0, r.downBps, 1e-6); assertEquals(200_000.0, r.upBps, 1e-6)
        assertEquals(2_000_000L, m.sessionRx); assertEquals(400_000L, m.sessionTx)
    }
    @Test fun noConnectionShowsNothingAndRebaselines() {
        val m = LiveMeter(); m.update(s(0.0, 0, 0)); m.update(s(1.0, 100, 100))
        assertNull(m.update(null))
        assertNull(m.update(s(5.0, 10_000_000, 10_000_000)))  // first after reconnect: not a 10 MB spike
        assertEquals(100L, m.sessionRx)
        val r = m.update(s(6.0, 10_000_500, 10_000_000))!!; assertEquals(500.0, r.downBps, 1e-9); assertEquals(0.0, r.upBps, 1e-9)
    }
    @Test fun counterGoingBackwardsNeverGivesNegativeOrHugeRate() {
        val m = LiveMeter(); m.update(s(0.0, 5000, 5000))
        assertNull(m.update(s(1.0, 100, 100)))               // interface switch / reboot
        val r = m.update(s(2.0, 1100, 100))!!; assertEquals(1000.0, r.downBps, 1e-9)
    }
    @Test fun zeroOrBackwardsTimeGivesNothing() {
        val m = LiveMeter(); m.update(s(1.0, 0, 0))
        assertNull(m.update(s(1.0, 10, 10))); assertNull(m.update(s(0.5, 20, 20)))
    }
    @Test fun unitsConvertCorrectly() {
        val bps = 1_250_000.0   // 10 Mbit/s
        assertEquals("10.0 Mbps", Rates.format(bps, RateUnit.MBITS, 1024.0))
        assertEquals("10000 Kb/s", Rates.format(bps, RateUnit.KBITS, 1024.0))
        assertEquals("1.19 MB/s", Rates.format(bps, RateUnit.MBPS, 1024.0))
        assertEquals("1.25 MB/s", Rates.format(bps, RateUnit.MBPS, 1000.0))
        assertEquals("1221 KB/s", Rates.format(bps, RateUnit.KBPS, 1024.0))
        assertEquals("0.00 Mbps", Rates.format(-5.0, RateUnit.MBITS, 1024.0))
    }
    @Test fun historyKeepsOnlyLastWindow() {
        val h = RateHistory(3); for (i in 1..5) h.add(i.toDouble(), 0.0)
        assertEquals(listOf(3.0, 4.0, 5.0), h.items.map { it.first })
    }
    @Test fun jitterIsMeanAbsoluteDifference() {
        assertEquals(0L, Jitter.of(listOf(20L)))
        assertEquals(0L, Jitter.of(listOf(20L, 20L, 20L)))
        assertEquals(10L, Jitter.of(listOf(20L, 30L, 20L, 30L)))
    }
    @Test fun cycleStartHandlesMonthEndsAndBeforeStartDay() {
        fun t(y: Int, m: Int, d: Int, h: Int = 12) = Calendar.getInstance().apply { clear(); set(y, m - 1, d, h, 0, 0) }.timeInMillis
        assertEquals(t(2026, 11, 20, 0), Cycle.start(t(2026, 11, 25), 20))
        assertEquals(t(2026, 10, 20, 0), Cycle.start(t(2026, 11, 5), 20))      // before this month's start day: previous month
        assertEquals(t(2026, 12, 31, 0), Cycle.start(t(2026, 12, 31, 12), 31))
        assertEquals(t(2026, 2, 28, 0), Cycle.start(t(2026, 3, 10), 31))        // Feb has 28 days: clamped
        assertEquals(t(2026, 11, 1, 0), Cycle.start(t(2026, 11, 1, 0), 1))
        assertEquals(t(2027, 1, 1, 0), Cycle.start(t(2027, 1, 1, 0), 1))
        assertEquals(t(2025, 12, 15, 0), Cycle.start(t(2026, 1, 3), 15))        // across the year
    }
    @Test fun csvWritesEmptyForMissingDays() {
        val tz = TimeZone.getTimeZone("UTC")
        val day = Calendar.getInstance(tz).apply { clear(); set(2026, 10, 24, 0, 0, 0) }.timeInMillis
        val csv = Export.csv(listOf(SpeedHistory.Entry(day, 20, 3, 55.5f, 12.25f, true)), listOf(day to 123L, day + 86_400_000 to null), tz)
        assertTrue(csv.contains("2026-11-24,123\n")); assertTrue(csv.contains("2026-11-25,\n"))
        assertTrue(csv.contains("2026-11-24 00:00:00,wifi,20,3,55.50,12.25"))
    }
}

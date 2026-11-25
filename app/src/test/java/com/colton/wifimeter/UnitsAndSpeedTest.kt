package com.colton.wifimeter

import org.junit.Assert.*
import org.junit.Test

class UnitsAndSpeedTest {
    @Test fun iecAndSiDifferAsExpected() {
        assertEquals("1 GB", Units.format(1_073_741_824L, Units.IEC, true))
        assertEquals("1.07 GB", Units.format(1_073_741_824L, Units.SI, true))
        assertEquals("1 GB", Units.format(1_000_000_000L, Units.SI, true))
        assertEquals("500 MB", Units.format(500L * 1_048_576, Units.IEC, true))
    }
    @Test fun bothLanguagesGiveTheSameNumber() {
        for (b in listOf(0L, 1023L, 1024L, 123_456_789L, 5_000_000_000L, 12_345_678_901_234L))
            for (base in listOf(Units.IEC, Units.SI)) assertEquals(Units.parts(b, base, true).first, Units.parts(b, base, false).first)
    }
    @Test fun snippetMegabytesMatches() {
        assertEquals(650.0 - 500.0, Units.megabytes(650L * 1_048_576 - 500L * 1_048_576, Units.IEC), 1e-9)
    }
    @Test fun roundingBoundaries() {
        assertEquals("9.99 KB", Units.format(10_230, Units.IEC, true))
        assertEquals("10 KB", Units.format(10_240, Units.IEC, true))
        assertEquals("99.9 KB", Units.format(102_300, Units.IEC, true))
        assertEquals("100 KB", Units.format(102_400, Units.IEC, true))
        assertEquals("0 B", Units.format(-5, Units.IEC, true))
    }
    @Test fun speedAverageIgnoresFailedRuns() {
        assertEquals(20f, SpeedTest.average(listOf(10f, 0f, 30f)), 1e-4f)
        assertEquals(0f, SpeedTest.average(listOf(0f, 0f, 0f)), 0f)
        assertEquals(3, SpeedTest.RUNS)
    }
}

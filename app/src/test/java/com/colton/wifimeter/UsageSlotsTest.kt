package com.colton.wifimeter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class UsageSlotsTest {
    private val H = 3_600_000L
    private val MB = 1024L * 1024
    private val D = 24 * H
    private val day: Long = Calendar.getInstance().apply {
        set(2026, Calendar.NOVEMBER, 20, 0, 0, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun r(uid: Int, sh: Double, eh: Double, mb: Long) =
        UsageHistory.Row(uid, day + (sh * H).toLong(), day + (eh * H).toLong(), mb * MB)

    @Test fun appBytesStayInTheirOwnBucket() {
        val rows = listOf(r(1, 8.0, 9.0, 759), r(1, 9.0, 10.0, 5), r(2, 9.0, 10.0, 995))
        val slots = UsageHistory.buildSlots(day, day + D, rows)
        val s8 = slots.first { it.start == day + 8 * H }
        val s9 = slots.first { it.start == day + 9 * H }
        assertEquals(759 * MB, s8.appBytes[1]); assertEquals(759 * MB, s8.bytes)
        assertEquals(5 * MB, s9.appBytes[1]); assertEquals(995 * MB, s9.appBytes[2])
        assertEquals(1000 * MB, s9.bytes)
    }

    @Test fun differingBoundariesNeverDropOrRelabelBytes() {
        // uid 2 اتسجل بفترة 2 ساعة بتتداخل مع فترة uid 1: كل حاجة بتتعرض بمداها، ولا بايت بيتحول لـ«نظام» ولا بيتحذف
        val rows = listOf(r(1, 9.0, 10.0, 100), r(2, 9.0, 11.0, 200), r(3, 10.0, 11.0, 50))
        val slots = UsageHistory.buildSlots(day, day + D, rows)
        val rec = slots.filter { it.recorded }
        assertEquals(3, rec.size)
        assertEquals(350 * MB, rec.sumOf { it.bytes })
        assertTrue(rec.all { it.overlapsOthers })
        assertEquals(setOf(1, 2, 3), rec.flatMap { it.appBytes.keys }.toSet())
        val data = UsageHistory.DayData(day, slots, emptyList())
        assertEquals(350 * MB, data.total)
        assertTrue(data.hasOverlap)
        assertEquals(200 * MB, data.appTotal(2))
    }

    @Test fun nonOverlappingSlotsAreNotFlagged() {
        val slots = UsageHistory.buildSlots(day, day + D, listOf(r(1, 1.0, 2.0, 1), r(1, 2.0, 3.0, 1)))
        assertFalse(slots.any { it.overlapsOthers })
    }

    @Test fun longBucketShownOnceAndNoFakeHours() {
        val slots = UsageHistory.buildSlots(day, day + D, listOf(r(1, 2.0, 5.0, 300)))
        assertEquals(1, slots.count { it.recorded })
        assertEquals(22, slots.size)
        assertEquals(300 * MB, slots.filter { it.recorded }.sumOf { it.bytes })
    }

    @Test fun slotsAreContiguousInOrderWithGaps() {
        val slots = UsageHistory.buildSlots(day, day + D, listOf(r(1, 0.0, 1.0, 1), r(1, 5.0, 6.0, 1)))
        assertEquals(24, slots.size)
        for (i in 1 until slots.size) assertTrue(slots[i].start >= slots[i - 1].start)
        assertFalse(slots[3].recorded)
    }

    @Test fun ongoingBucketKeepsItsBytesAndIsClippedForDisplay() {
        val now = day + (9.5 * H).toLong()
        val slots = UsageHistory.buildSlots(day, now, listOf(r(1, 9.0, 10.0, 40)))
        val last = slots.last()
        assertEquals(day + 9 * H, last.start)
        assertEquals(now, last.displayEnd)
        assertEquals(day + 10 * H, last.end)
        assertTrue(last.ongoing && last.recorded)
        assertEquals(40 * MB, last.bytes)
        assertEquals(10, slots.size)
    }

    @Test fun midnightCrossingBucketIsSeparateAndNotInDayTotalOrProportionallySplit() {
        val b = UsageHistory.Row(5, day - 2 * H, day + H, 90 * MB)
        val slots = UsageHistory.buildSlots(day, day + 6 * H, listOf(b, r(5, 3.0, 4.0, 10)))
        val crossing = slots.first { it.crossesDay }
        assertEquals(90 * MB, crossing.bytes)       // كاملة، مش متقسمة
        assertEquals(day - 2 * H, crossing.start)
        val data = UsageHistory.DayData(day, slots, emptyList())
        assertEquals(10 * MB, data.total)           // مش داخلة في إجمالي اليوم
        assertEquals(10 * MB, data.appTotal(5))
        assertTrue(slots.any { it.recorded && it.crossesDay })
    }

    @Test fun outOfDayAndFutureAreIgnored() {
        val slots = UsageHistory.buildSlots(day, day + 3 * H, listOf(r(1, 5.0, 6.0, 9), r(1, -5.0, -4.0, 9)))
        assertEquals(0, slots.count { it.recorded })
        assertEquals(3, slots.size)
    }

    @Test fun weekTotalsAreConsistentAcrossDaysAppsAndCrossings() {
        val weekStart = day
        val rows = listOf(
            r(1, 1.0, 2.0, 100),                                            // يوم 1
            UsageHistory.Row(1, day + D + H, day + D + 2 * H, 50 * MB),     // يوم 2
            UsageHistory.Row(2, day + D - H, day + D + H, 30 * MB),         // بتعدي منتصف الليل جوه الأسبوع
            UsageHistory.Row(1, day - H, day + H, 999 * MB)                 // بتعدي بداية الأسبوع: برة
        )
        val w = UsageHistory.buildWeek(weekStart, weekStart + 3 * D, weekStart + 3 * D, rows) { uids ->
            uids.map { UsageHistory.AppInfo("u$it", "p$it", null, it) }
        }
        assertEquals(100 * MB, w.days[0].bytes)
        assertEquals(50 * MB, w.days[1].bytes)
        assertEquals(30 * MB, w.crossDayBytes)
        assertEquals(180 * MB, w.total)
        assertEquals(w.total, w.apps.sumOf { it.bytes })
        assertEquals(150 * MB, w.apps.first { it.app.uid == 1 }.bytes)
    }

    @Test fun sanitizeDropsTaggedAndAvoidsAllPlusBreakdownDoubleCount() {
        val a = UsageHistory.Row(1, day, day + H, 100 * MB)                              // صف مجمّع عادي
        val tagged = UsageHistory.Row(1, day, day + H, 40 * MB, tag = 0x1234)            // وسم: مش بيتحسب تاني
        val partA = UsageHistory.Row(2, day, day + H, 30 * MB, isAll = false)            // تفصيل بدون مجمّع: يتجمع
        val partB = UsageHistory.Row(2, day, day + H, 20 * MB, isAll = false)
        val allP = UsageHistory.Row(3, day, day + H, 50 * MB)                            // مجمّع + تفصيل لنفس UID: المجمّع بس
        val brk = UsageHistory.Row(3, day, day + H, 50 * MB, isAll = false)
        val clean = UsageHistory.sanitize(listOf(a, tagged, partA, partB, allP, brk))
        val slot = UsageHistory.buildSlots(day, day + D, clean).first { it.recorded }
        assertEquals(100 * MB, slot.appBytes[1])
        assertEquals(50 * MB, slot.appBytes[2])
        assertEquals(50 * MB, slot.appBytes[3])
        assertEquals(200 * MB, slot.bytes)
    }

    @Test fun datedRangeShowsBothDatesWithYear() {
        val s = UsageHistory.datedRange(day - 2 * H, day + H)
        assertTrue(s, s.contains("19/11/2026") && s.contains("20/11/2026"))
        val ny = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 31, 23, 0, 0) }.timeInMillis
        val t = UsageHistory.datedRange(ny, ny + 2 * H)
        assertTrue(t, t.contains("31/12/2026") && t.contains("1/1/2027"))
    }

    @Test fun ongoingSlotKeepsFullRangeAndCoverageIsNotFullDay() {
        val now = day + (9.5 * H).toLong()
        val d = UsageHistory.DayData(day, UsageHistory.buildSlots(day, now, listOf(r(1, 8.0, 9.0, 5), r(1, 9.0, 10.0, 7))), emptyList())
        assertEquals(day + 10 * H, d.rangeEnd)
        assertTrue(d.hasOngoing)
        assertEquals(8, d.gapHours)
        assertEquals(day + 8 * H, d.rangeStart)
    }
}

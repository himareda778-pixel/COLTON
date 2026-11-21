package com.colton.wifimeter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class UsageSlotsTest {
    private val H = 3_600_000L
    private val MB = 1024L * 1024
    private val day: Long = Calendar.getInstance().apply {
        set(2026, Calendar.NOVEMBER, 20, 0, 0, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun rb(sh: Double, eh: Double, mb: Long) =
        UsageHistory.RawBucket(day + (sh * H).toLong(), day + (eh * H).toLong(), mb * MB)

    @Test fun appBytesStayInsideTheirOwnBucket() {
        val dev = listOf(rb(8.0, 9.0, 100), rb(9.0, 10.0, 1000))
        val chrome = listOf(rb(8.0, 9.0, 759), rb(9.0, 10.0, 5))
        val slots = UsageHistory.buildSlots(day, day + 24 * H, dev, mapOf(1 to chrome))
        val s8 = slots.first { it.start == day + 8 * H }
        val s9 = slots.first { it.start == day + 9 * H }
        assertEquals(759 * MB, s8.appBytes[1])
        assertEquals(5 * MB, s9.appBytes[1])
        // مجموع التطبيقات أكبر من الإجمالي في فترة 8: لازم يتعلّم، مش يتخبى بالقص
        assertTrue(s8.appsExceedTotal)
        assertEquals(0L, s8.systemBytes)
        assertFalse(s9.appsExceedTotal)
        assertEquals(995 * MB, s9.systemBytes)
    }

    @Test fun longBucketShownOnceAndNoFakeHours() {
        val slots = UsageHistory.buildSlots(day, day + 24 * H, listOf(rb(2.0, 5.0, 300)), emptyMap())
        val rec = slots.filter { it.recorded }
        assertEquals(1, rec.size)
        assertEquals(day + 2 * H, rec[0].start); assertEquals(day + 5 * H, rec[0].end)
        // ساعات 2,3,4 مغطاة بفترة واحدة؛ الباقي (21 ساعة) فراغات: المجموع 22 خانة، بدون تخطي
        assertEquals(22, slots.size)
        assertEquals(300 * MB, slots.filter { it.recorded }.sumOf { it.bytes })
    }

    @Test fun slotsAreContiguousInOrderWithGaps() {
        val slots = UsageHistory.buildSlots(day, day + 24 * H, listOf(rb(0.0, 1.0, 1), rb(5.0, 6.0, 1)), emptyMap())
        assertEquals(24, slots.size)
        for (i in 1 until slots.size) assertTrue(slots[i].start >= slots[i - 1].start)
        assertFalse(slots[3].recorded)
    }

    @Test fun currentHourIsClippedToNowAndOngoing() {
        val now = day + (9.5 * H).toLong()
        val slots = UsageHistory.buildSlots(day, now, listOf(rb(9.0, 10.0, 50)), mapOf(1 to listOf(rb(9.0, 10.0, 40))))
        val last = slots.last()
        assertEquals(day + 9 * H, last.start)
        assertEquals(now, last.displayEnd)
        assertTrue(last.ongoing)
        assertEquals(10, slots.size) // ساعات 0..9 بس، مفيش ساعة بعد الآن
    }

    @Test fun duplicateRangesAreSummedAndUidOnlyBucketsAreKept() {
        val dev = listOf(rb(1.0, 2.0, 10), rb(1.0, 2.0, 15))
        val uid = mapOf(7 to listOf(rb(1.0, 2.0, 5), rb(1.0, 2.0, 5), rb(3.0, 4.0, 20)))
        val slots = UsageHistory.buildSlots(day, day + 5 * H, dev, uid)
        assertEquals(25 * MB, slots.first { it.start == day + H }.bytes)
        assertEquals(10 * MB, slots.first { it.start == day + H }.appBytes[7])
        val s3 = slots.first { it.start == day + 3 * H }
        assertTrue(s3.recorded); assertEquals(20 * MB, s3.bytes) // مفيش إجمالي جهاز: بنستخدم مجموع التطبيقات بدل ما نخترع
    }

    @Test fun bucketStartingBeforeMidnightAppearsOnceAtDayStart() {
        val b = UsageHistory.RawBucket(day - 2 * H, day + H, 90 * MB)
        val slots = UsageHistory.buildSlots(day, day + 6 * H, listOf(b), emptyMap())
        assertEquals(1, slots.count { it.recorded })
        assertEquals(day - 2 * H, slots.first { it.recorded }.start)
        assertEquals(day - 2 * H, slots[0].start)
    }

    @Test fun futureAndOutOfDayBucketsAreIgnored() {
        val now = day + 3 * H
        val slots = UsageHistory.buildSlots(day, now, listOf(rb(5.0, 6.0, 9), rb(-5.0, -4.0, 9)), emptyMap())
        assertEquals(0, slots.count { it.recorded })
        assertEquals(3, slots.size)
    }
}

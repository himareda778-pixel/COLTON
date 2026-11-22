package com.colton.wifimeter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class FmtTest {
    @Test fun englishSizePartsKeepDecimals() {
        val ctx = RuntimeEnvironment.getApplication()
        Lang.setEn(ctx, true); T.load(ctx)
        // قيم أقل من 100: الكسور محفوظة في الرقم الكبير
        val (n, u) = Fmt.sizeParts(ctx, 2137700000L)
        assertEquals("1.99", n); assertEquals("GB", u)
        assertEquals("1.99 GB", Fmt.size(ctx, 2137700000L))
        // قيم 100 فأكثر: عدد صحيح بالتصميم (مطابق لسلوك Formatter في أندرويد)
        val (n2, u2) = Fmt.sizeParts(ctx, 254857000000L)
        assertTrue("integer without dot", n2.matches(Regex("\\d+"))); assertEquals("GB", u2)
        Lang.setEn(ctx, false); T.load(ctx)
    }

    @Test fun arabicSizePartsSplitNumberAndUnit() {
        val ctx = RuntimeEnvironment.getApplication()
        Lang.setEn(ctx, false); T.load(ctx)
        val (n, u) = Fmt.sizeParts(ctx, 2137700000L)
        assertTrue("number part has digits", n.any { it.isDigit() })
        assertTrue("unit part non-empty and has no digits", u.isNotEmpty() && u.none { it.isDigit() })
    }
}

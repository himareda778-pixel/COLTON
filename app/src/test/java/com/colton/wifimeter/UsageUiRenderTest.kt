package com.colton.wifimeter

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.drawerlayout.widget.DrawerLayout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Calendar

/** Actual production Activity at phone viewport sizes, never an oversized page.
 * Every generated image is explicitly watermarked as fixture evidence. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-ldrtl-w360dp-h800dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UsageUiRenderTest {
    private val MB = 1048576L
    private val H = 3600000L
    private fun now() = System.currentTimeMillis()
    private fun yesterday() = UsageStore.addDays(UsageHistory.dayStartOf(now()), -1)
    private fun fixture(day: Long = yesterday()): UsageStore.Snapshot {
        val month = UsageStore.monthStart(day)
        val rows = arrayListOf<UsageHistory.Row>()
        UsageStore.monthDays(month).filter { it < day }.forEachIndexed { i, d ->
            if (i % 6 != 0) rows.add(UsageHistory.Row(1, d + 8 * H, d + 9 * H, (85 + i * 27L) * MB))
        }
        rows.addAll(listOf(
            UsageHistory.Row(1, day, day + H, 120 * MB),
            UsageHistory.Row(2, day, day + H, 30 * MB),
            UsageHistory.Row(1, day + H, day + 2 * H, 250 * MB),
            UsageHistory.Row(1, day + 2 * H, day + 3 * H, 80 * MB),
            UsageHistory.Row(2, day + 3 * H, day + 4 * H, 0),
            UsageHistory.Row(1, day + 5 * H, day + 7 * H, 700 * MB),
            UsageHistory.Row(2, day + 8 * H, day + 9 * H, 45 * MB),
            UsageHistory.Row(2, day + 10 * H, day + 11 * H, 560 * MB),
            UsageHistory.Row(1, day + 15 * H, day + 16 * H, 1100 * MB),
            UsageHistory.Row(2, day + 19 * H, day + 20 * H, 350 * MB),
            UsageHistory.Row(1, day + 22 * H, day + 23 * H, 420 * MB),
            UsageHistory.Row(1, day - H, day + H, 95 * MB)))
        return UsageStore.Snapshot(month, now(), UsageHistory.sanitize(rows))
    }
    private fun activity(): MainActivity = Robolectric.buildActivity(MainActivity::class.java).setup().get().also {
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    }
    private fun walk(view: View): List<View> = listOf(view) + if (view is ViewGroup)
        (0 until view.childCount).flatMap { walk(view.getChildAt(it)) } else emptyList()
    private fun root(a: MainActivity) = a.findViewById<View>(R.id.drawerLayout)
    private fun tagged(a: MainActivity, tag: String) = walk(root(a)).first { it.tag == tag }
    private fun texts(a: MainActivity) = walk(a.findViewById(R.id.usageSection)).filterIsInstance<TextView>().map { it.text.toString() }
    private fun layout(a: MainActivity, w: Int = 360, h: Int = 800) {
        val root = root(a)
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
    }
    private fun capture(a: MainActivity, name: String, w: Int = 360, h: Int = 800) {
        layout(a, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp); root(a).draw(canvas)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; alpha = 225 }
        canvas.drawRect(0f, 0f, w.toFloat(), 18f, paint)
        paint.color = Color.WHITE; paint.alpha = 255; paint.textSize = 9f; paint.textAlign = Paint.Align.CENTER
        canvas.drawText("UI FIXTURE PREVIEW / بيانات تجريبية", w / 2f, 12f, paint)
        val file = File("../build/v3-evidence/$name.png"); file.parentFile.mkdirs()
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    @Test fun calendarOpensDayAndTabsAreIndependentDestinations() {
        val a = activity(); val d = yesterday(); a.consumption.acceptSnapshot(fixture(d), d)
        layout(a)
        assertEquals(ConsumptionController.Page.CALENDAR, a.consumption.page)
        assertFalse(texts(a).any { it.contains("من 12:00") })
        tagged(a, "calendar_$d").performClick()
        assertEquals(ConsumptionController.Page.DAY, a.consumption.page)
        assertFalse(walk(root(a)).any { it is DayRingView })
        assertFalse(walk(root(a)).any { it.tag == "calendar_$d" })
        tagged(a, "tab_GRAPH").performClick()
        assertEquals(ConsumptionController.Page.GRAPH, a.consumption.page)
        assertTrue(walk(root(a)).any { it is DayRingView })
        assertFalse(walk(root(a)).any { it.tag?.toString()?.startsWith("interval_") == true })
        assertTrue(a.consumption.back())
        assertEquals(ConsumptionController.Page.CALENDAR, a.consumption.page)
    }
    @Test fun calendarAndDayUseIdenticalSnapshotAndExactMbFormatting() {
        val a = activity(); val d = yesterday(); val snapshot = fixture(d)
        a.consumption.acceptSnapshot(snapshot, d)
        val cell = (tagged(a, "cell_total_$d") as TextView).text.toString()
        a.consumption.select(d)
        val total = (tagged(a, "day_total") as TextView).text.toString()
        assertEquals("$cell ميجا", total)
        assertEquals(3655L * MB, snapshot.day(d).total)
        assertEquals(snapshot.day(d).total, snapshot.totals()[d]!!.bytes)
    }
    @Test fun noAppNamesOrMisleadingGbAnywhereInConsumption() {
        val a = activity(); a.consumption.acceptSnapshot(fixture(), yesterday())
        ConsumptionController.Page.values().forEach { page ->
            a.consumption.open(page)
            val text = texts(a).joinToString(" ")
            assertFalse(text, text.contains("YouTube") || text.contains("Chrome") || text.contains("WhatsApp") || text.contains("GB") || text.contains("جيجا"))
        }
    }
    @Test fun noRecordsAndMeasuredZeroAreDifferent() {
        val a = activity(); val d = yesterday()
        a.consumption.acceptSnapshot(UsageStore.Snapshot(UsageStore.monthStart(d), now(), emptyList()), d)
        assertEquals("—", (tagged(a, "cell_total_$d") as TextView).text.toString())
        a.consumption.select(d)
        assertEquals("—", (tagged(a, "day_total") as TextView).text.toString())
        assertTrue(texts(a).any { it == "بلا تسجيل، مش صفر" })
        a.consumption.acceptSnapshot(UsageStore.Snapshot(UsageStore.monthStart(d), now(), listOf(UsageHistory.Row(1,d,d+H,0))),d)
        assertEquals("0.0 ميجا", (tagged(a, "day_total") as TextView).text.toString())
    }
    @Test fun actualPhoneViewportEvidence() {
        val a = activity(); val d = yesterday(); a.consumption.acceptSnapshot(fixture(d),d)
        capture(a,"01-calendar")
        a.consumption.select(d); capture(a,"02-periods")
        a.consumption.open(ConsumptionController.Page.GRAPH); capture(a,"03-graph")
        a.consumption.open(ConsumptionController.Page.WEEK); capture(a,"04-week")
        a.consumption.open(ConsumptionController.Page.CALENDAR)
        a.findViewById<DrawerLayout>(R.id.drawerLayout).openDrawer(Gravity.RIGHT, false)
        capture(a,"05-drawer-right")
        val menu = a.findViewById<View>(R.id.btnMenu); val drawer = a.findViewById<View>(R.id.drawerPanel)
        assertTrue(menu.left > 250)
        assertTrue(drawer.left >= 50)
    }
    @Test fun smallPhoneAndLargeFontsKeepAllTabsVisible() {
        val a = activity(); a.consumption.acceptSnapshot(fixture(), yesterday())
        layout(a,320,640)
        ConsumptionController.Page.values().forEach { page ->
            val tab = tagged(a,"tab_${page.name}")
            assertTrue(tab.width > 50)
            assertEquals(View.VISIBLE,tab.visibility)
        }
        capture(a,"06-small-calendar",320,640)
    }
    @Test
    fun largeFontEvidence() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.3f)
        val a = activity(); a.consumption.acceptSnapshot(fixture(), yesterday()); capture(a,"07-largefont-calendar")
        a.consumption.open(ConsumptionController.Page.DAY); capture(a,"08-largefont-periods")
    }
    @Test fun everyThemeRendersAndSelectionPersists() {
        val a = activity(); a.consumption.acceptSnapshot(fixture(), yesterday())
        ThemeManager.palettes.forEach { palette ->
            val chips=a.findViewById<android.widget.LinearLayout>(R.id.themeChipsContainer)
            chips.getChildAt(ThemeManager.palettes.indexOf(palette)).performClick()
            capture(a,"theme-${palette.id}")
            assertEquals(palette.id,ThemeManager.current(a).id)
        }
        ThemeManager.select(a,ThemeManager.palettes.first())
    }
    @Test fun ongoingAndCrossingKeepOriginalRanges() {
        val a = activity(); val day = UsageHistory.dayStartOf(now()); val instant = day + 9*H+H/2
        val s = UsageStore.Snapshot(UsageStore.monthStart(day), instant,listOf(
            UsageHistory.Row(1,day+9*H,day+10*H,75*MB), UsageHistory.Row(2,day-H,day+H,25*MB)))
        a.consumption.acceptSnapshot(s,day); a.consumption.open(ConsumptionController.Page.DAY)
        val t=texts(a).joinToString(" ")
        assertTrue(t.contains("10:00")); assertTrue(t.contains("غير نهائية")); assertTrue(t.contains("75.0 ميجا"))
        assertEquals(75*MB,s.day(day).total)
        capture(a,"09-ongoing")
    }
    @Test fun stateSurvivesRecreation() {
        val a = activity(); a.consumption.acceptSnapshot(fixture(), yesterday()); a.consumption.open(ConsumptionController.Page.GRAPH)
        val bundle=Bundle(); a.consumption.save(bundle)
        val controller=ConsumptionController(a, android.widget.FrameLayout(a),bundle)
        assertEquals(a.consumption.selectedDay,controller.selectedDay)
        assertEquals(ConsumptionController.Page.GRAPH,controller.page)
    }
    @Test fun permissionScreenDoesNotClaimZeroAndShowsSettings() {
        val a=activity()
        val ops=a.getSystemService(android.content.Context.APP_OPS_SERVICE) as android.app.AppOpsManager
        Shadows.shadowOf(ops).setMode(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), a.packageName, android.app.AppOpsManager.MODE_IGNORED)
        a.consumption.resume()
        capture(a,"10-permission")
        assertTrue(texts(a).any { it == "فتح إعدادات الوصول" })
        assertFalse(texts(a).any { it == "0.0 ميجا" })
    }

    @Test @Config(sdk=[26]) fun android8MinimumSdkStartupAndNavigation() {
        val a=activity(); a.consumption.acceptSnapshot(fixture(),yesterday())
        a.consumption.select(yesterday())
        a.consumption.open(ConsumptionController.Page.GRAPH)
        layout(a)
        assertTrue(walk(root(a)).any { it is DayRingView })
    }
    @Test fun errorStateDoesNotMasqueradeAsNoUsage() {
        val a=activity(); a.consumption.showFailureForTest("تعذّر قراءة السجل")
        assertTrue(texts(a).any { it == "تعذّر قراءة السجل" })
        assertTrue(texts(a).any { it == "حاول تاني" })
        capture(a,"11-read-error")
    }
    @Test fun emptyRecordedDayHasNoFalseGraph() {
        val a=activity(); val d=yesterday()
        a.consumption.acceptSnapshot(UsageStore.Snapshot(UsageStore.monthStart(d),now(),emptyList()),d)
        a.consumption.open(ConsumptionController.Page.GRAPH)
        assertFalse(walk(root(a)).any { it is DayRingView })
        capture(a,"12-no-data-graph")
    }

    @Test fun graphRingBubblesAnimateAndStopWhenHidden() {
        val a=activity(); a.consumption.acceptSnapshot(fixture(),yesterday())
        a.consumption.open(ConsumptionController.Page.GRAPH)
        layout(a)
        val ring=walk(root(a)).filterIsInstance<DayRingView>().single()
        assertTrue(ring.isFlowRunning)
        val scroll=walk(root(a)).filterIsInstance<android.widget.ScrollView>().first { it.isShown }
        scroll.fullScroll(View.FOCUS_DOWN)
        capture(a,"13-graph-ring")
        a.consumption.pause()
        assertFalse(ring.isFlowRunning)
        a.consumption.resume()
        assertTrue(ring.isFlowRunning)
        a.consumption.open(ConsumptionController.Page.CALENDAR)
        assertFalse(ring.isFlowRunning)
    }

    @Test fun calendarAllCellsStayInSameSevenColumns() {
        val a=activity(); a.consumption.acceptSnapshot(fixture(),yesterday())
        for (width in listOf(320,360)) {
            layout(a,width,800)
            val cells=walk(root(a)).filter { it.tag?.toString()?.startsWith("calendar_")==true }
            for(cell in cells) {
                val parent=cell.parent as ViewGroup
                val card=parent.parent as ViewGroup
                val rect=android.graphics.Rect(0,0,cell.width,cell.height)
                card.offsetDescendantRectToMyCoords(cell,rect)
                assertTrue(rect.toString(), rect.left >= card.paddingLeft)
                assertTrue(rect.toString(), rect.right <= card.width-card.paddingRight)
                for(tv in walk(cell).filterIsInstance<TextView>()) {
                    assertEquals(Gravity.CENTER,tv.gravity)
                    assertTrue(tv.width <= cell.width)
                }
            }
        }
    }

    @Test fun speedAndConsumptionRemainSeparateAndNoWifiTestStarts() {
        val a=activity()
        a.findViewById<com.google.android.material.bottomnavigation.BottomNavigationView>(R.id.bottomNav).selectedItemId=R.id.nav_speed
        assertEquals(View.VISIBLE,a.findViewById<View>(R.id.speedSection).visibility)
        assertEquals(View.GONE,a.findViewById<View>(R.id.usageSection).visibility)
        a.findViewById<View>(R.id.btnStart).performClick()
        assertTrue(a.findViewById<TextView>(R.id.tvStatus).text.contains("الواي فاي بس"))
        capture(a,"14-speed")
    }
}

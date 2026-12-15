package com.example.phoneapp.ui.charts

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ListView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BlinkChartViewsTest {

    private fun createChartWithEntries(widthPx: Int = 400): BlinkGroupBreakdownChartView {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val chart = BlinkGroupBreakdownChartView(context)
        chart.setEntries(
            listOf(
                BlinkGroupBreakdownChartView.BarEntry(
                    id = "VIP-BACKSTAGE",
                    title = "VIP Backstage Very Long Title That Must Truncate",
                    subtitle = "4 ESP32s • 5 broadcasts • 94% open",
                    value = 25,
                    badgeText = "25 fans",
                ),
                BlinkGroupBreakdownChartView.BarEntry(
                    id = "NOVA-2026",
                    title = "Main Fan Club",
                    subtitle = "9 ESP32s • 9 broadcasts • 88% open",
                    value = 50,
                    badgeText = "50 fans",
                ),
            ),
        )
        chart.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        chart.layout(0, 0, chart.measuredWidth, chart.measuredHeight)
        return chart
    }

    @Test
    fun breakdownChart_tapOnValidRow_firesOnRowClick() {
        val chart = createChartWithEntries()
        var clicked: BlinkGroupBreakdownChartView.BarEntry? = null
        chart.onRowClick = { clicked = it }

        val now = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 50f, 80f, 0)
        val up = MotionEvent.obtain(now, now + 40, MotionEvent.ACTION_UP, 51f, 81f, 0)
        chart.onTouchEvent(down)
        chart.onTouchEvent(up)
        down.recycle()
        up.recycle()

        assertEquals("NOVA-2026", clicked?.id)
    }

    @Test
    fun breakdownChart_releaseAtNegativeY_doesNotTriggerRowZero() {
        val chart = createChartWithEntries()
        var clicked: BlinkGroupBreakdownChartView.BarEntry? = null
        chart.onRowClick = { clicked = it }

        val now = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 50f, 5f, 0)
        val up = MotionEvent.obtain(now, now + 40, MotionEvent.ACTION_UP, 50f, -10f, 0)
        chart.onTouchEvent(down)
        chart.onTouchEvent(up)
        down.recycle()
        up.recycle()

        assertNull(clicked)
    }

    @Test
    fun breakdownChart_dragBeyondTouchSlopOrAcrossRows_doesNotFireOnRowClick() {
        val chart = createChartWithEntries()
        val slop = ViewConfiguration.get(chart.context).scaledTouchSlop.toFloat()
        var clicked: BlinkGroupBreakdownChartView.BarEntry? = null
        chart.onRowClick = { clicked = it }

        // Drag beyond touchSlop horizontally and release back near origin
        val t1 = SystemClock.uptimeMillis()
        val d1 = MotionEvent.obtain(t1, t1, MotionEvent.ACTION_DOWN, 50f, 20f, 0)
        val m1 = MotionEvent.obtain(t1, t1 + 20, MotionEvent.ACTION_MOVE, 50f + slop + 10f, 20f, 0)
        val u1 = MotionEvent.obtain(t1, t1 + 40, MotionEvent.ACTION_UP, 50f, 20f, 0)
        chart.onTouchEvent(d1)
        chart.onTouchEvent(m1)
        chart.onTouchEvent(u1)
        d1.recycle()
        m1.recycle()
        u1.recycle()
        assertNull(clicked)

        // Press on row 0 and release on row 1
        val t2 = SystemClock.uptimeMillis()
        val d2 = MotionEvent.obtain(t2, t2, MotionEvent.ACTION_DOWN, 50f, 20f, 0)
        val u2 = MotionEvent.obtain(t2, t2 + 40, MotionEvent.ACTION_UP, 50f, 80f, 0)
        chart.onTouchEvent(d2)
        chart.onTouchEvent(u2)
        d2.recycle()
        u2.recycle()
        assertNull(clicked)
    }

    @Test
    fun breakdownChart_narrowWidthWithZeroTitleSpace_drawsCleanlyWithoutError() {
        val chart = createChartWithEntries(widthPx = 20)
        val bitmap = Bitmap.createBitmap(
            chart.measuredWidth.coerceAtLeast(1),
            chart.measuredHeight.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(bitmap)
        chart.draw(canvas)
    }

    @Test
    fun expandListViewHeight_measuresRowsWithExactlyInnerWidth() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val listView = ListView(context).apply {
            layoutParams = ViewGroup.LayoutParams(320, ViewGroup.LayoutParams.WRAP_CONTENT)
            setPadding(20, 8, 20, 12)
            dividerHeight = 4
        }

        val recordedWidthModes = mutableListOf<Int>()
        val recordedWidthSizes = mutableListOf<Int>()

        listView.adapter = object : BaseAdapter() {
            override fun getCount(): Int = 2
            override fun getItem(position: Int): Any = position
            override fun getItemId(position: Int): Long = position.toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                return object : View(context) {
                    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                        val mode = MeasureSpec.getMode(widthMeasureSpec)
                        val size = MeasureSpec.getSize(widthMeasureSpec)
                        recordedWidthModes.add(mode)
                        recordedWidthSizes.add(size)
                        // Simulate taller wrapped row when width is narrower
                        val rowHeight = if (size <= 300) 120 else 60
                        setMeasuredDimension(size, rowHeight)
                    }
                }
            }
        }

        listView.measure(
            View.MeasureSpec.makeMeasureSpec(320, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.AT_MOST),
        )
        listView.layout(0, 0, 320, 400)

        recordedWidthModes.clear()
        recordedWidthSizes.clear()

        expandListViewHeight(listView)

        // Expected inner width = 320 - 20 - 20 = 280 with MeasureSpec.EXACTLY
        assertEquals(listOf(View.MeasureSpec.EXACTLY, View.MeasureSpec.EXACTLY), recordedWidthModes)
        assertEquals(listOf(280, 280), recordedWidthSizes)
        // Total height = topPadding(8) + bottomPadding(12) + 2*120 + 1*divider(4) = 264
        assertEquals(264, listView.layoutParams.height)
    }

    @Test
    fun monthlyBarChart_drawsCleanlyWithNarrowDenseAndNegativeValues() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val chart = BlinkMonthlyBarChartView(context)
        val densePoints = (1..24).map { i ->
            com.example.phoneapp.api.MonthlyActivityPoint(
                month = "M$i",
                broadcasts = if (i == 1) -5 else i,
                opens = if (i == 2) -10 else i * 10,
                newFans = i,
            )
        }
        chart.setData(densePoints)
        chart.measure(
            View.MeasureSpec.makeMeasureSpec(160, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(220, View.MeasureSpec.EXACTLY),
        )
        chart.layout(0, 0, chart.measuredWidth, chart.measuredHeight)

        val bitmap = Bitmap.createBitmap(160, 220, Bitmap.Config.ARGB_8888)
        chart.draw(Canvas(bitmap))
        assertEquals(24, chart.getData().size)
    }

    @Test
    fun breakdownChart_handlesZeroAndNegativeValues_withoutCrash() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val chart = BlinkGroupBreakdownChartView(context)
        chart.setEntries(
            listOf(
                BlinkGroupBreakdownChartView.BarEntry("A", "Zero Group", "0 ESP32s", 0, "0 fans"),
                BlinkGroupBreakdownChartView.BarEntry("B", "Negative Group", "0 ESP32s", -3, "0 fans"),
                BlinkGroupBreakdownChartView.BarEntry("C", "Leader Group", "5 ESP32s", 12, "12 fans"),
            ),
        )
        chart.measure(
            View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        chart.layout(0, 0, chart.measuredWidth, chart.measuredHeight)

        val bitmap = Bitmap.createBitmap(
            chart.measuredWidth.coerceAtLeast(1),
            chart.measuredHeight.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        chart.draw(Canvas(bitmap))
        assertEquals(3, chart.getEntries().size)
    }

    @Test
    fun expandListViewHeight_recyclesConvertView_andDeduplicatesPendingLayoutListeners() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        fun runScenario(preLayoutExpandCalls: Int): Pair<Int, Int> {
            val listView = ListView(context).apply {
                layoutParams = ViewGroup.LayoutParams(300, ViewGroup.LayoutParams.WRAP_CONTENT)
                dividerHeight = 0
            }
            var recycledCount = 0
            var getViewCalls = 0
            listView.adapter = object : BaseAdapter() {
                override fun getCount(): Int = 4
                override fun getItem(position: Int): Any = position
                override fun getItemId(position: Int): Long = position.toLong()
                override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                    getViewCalls += 1
                    if (convertView != null) {
                        recycledCount += 1
                        return convertView
                    }
                    return object : View(context) {
                        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                            setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), 50)
                        }
                    }
                }
            }

            repeat(preLayoutExpandCalls) { expandListViewHeight(listView) }
            assertEquals(0, getViewCalls)

            listView.measure(
                View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.AT_MOST),
            )
            listView.layout(0, 0, 300, 400)
            assertEquals(200, listView.layoutParams.height)
            return getViewCalls to recycledCount
        }

        val (singleCallViews, singleRecycled) = runScenario(preLayoutExpandCalls = 1)
        val (tripleCallViews, tripleRecycled) = runScenario(preLayoutExpandCalls = 3)

        // Repeated pre-layout expandListViewHeight calls register only ONE deferred listener
        assertEquals(singleCallViews, tripleCallViews)
        assertEquals(singleRecycled, tripleRecycled)
        // And expandListViewHeight recycles convertView across the 4 rows (at least 3 recycled views)
        assertEquals(true, singleRecycled >= 3)
    }
}

package com.example.phoneapp.ui.charts

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.ListView
import androidx.core.content.ContextCompat
import com.example.phoneapp.R
import com.example.phoneapp.api.MonthlyActivityPoint
import java.util.WeakHashMap
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private fun View.spToPx(sp: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, resources.displayMetrics)

/**
 * Custom Canvas chart displaying month-by-month activity:
 * - Rounded orange vertical bars for monthly broadcasts
 * - Smooth slate/green trend line with circular nodes for monthly alert opens
 */
class BlinkMonthlyBarChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private var points: List<MonthlyActivityPoint> = emptyList()
    private var barLegendLabel: String = "Broadcasts"
    private var lineLegendLabel: String = "Opens"

    private val density = resources.displayMetrics.density

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.brand_primary_mid)
        style = Paint.Style.FILL
    }
    private val barTopHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.brand_primary)
        style = Paint.Style.FILL
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.success_green)
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val dotFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.success_green)
        style = Paint.Style.FILL
    }
    private val dotStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.card_stroke)
        strokeWidth = 1f * density
    }
    private val axisTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_secondary)
        textSize = spToPx(11f)
        textAlign = Paint.Align.CENTER
    }
    private val valueTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_primary)
        textSize = spToPx(10.5f)
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val legendTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_secondary)
        textSize = spToPx(11f)
        textAlign = Paint.Align.LEFT
    }
    private val emptyTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_secondary)
        textSize = spToPx(13f)
        textAlign = Paint.Align.CENTER
    }
    private val barRect = RectF()
    private val linePath = Path()
    private var dotX = FloatArray(0)
    private var dotY = FloatArray(0)

    fun setData(
        data: List<MonthlyActivityPoint>,
        barLabel: String = "Broadcasts",
        lineLabel: String = "Opens",
    ) {
        points = data
        barLegendLabel = barLabel
        lineLegendLabel = lineLabel
        if (dotX.size < data.size) {
            dotX = FloatArray(data.size)
            dotY = FloatArray(data.size)
        }
        invalidate()
    }

    fun getData(): List<MonthlyActivityPoint> = points

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredHeight = (196 * density).toInt()
        val width = resolveSize((300 * density).toInt(), widthMeasureSpec)
        val height = resolveSize(desiredHeight, heightMeasureSpec)
        setMeasuredDimension(width, height)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        if (points.isEmpty()) {
            canvas.drawText("No monthly activity data yet", w / 2f, h / 2f, emptyTextPaint)
            return
        }

        val padLeft = 14f * density
        val padRight = 14f * density
        val legendY = 14f * density
        val chartTop = 36f * density
        val chartBottom = h - 26f * density
        val chartHeight = max(1f, chartBottom - chartTop)
        val chartWidth = max(1f, w - padLeft - padRight)

        // Legend row
        val swatchSize = 9f * density
        barRect.set(padLeft, legendY - swatchSize + 2f * density, padLeft + swatchSize, legendY + 2f * density)
        canvas.drawRoundRect(barRect, 2.5f * density, 2.5f * density, barPaint)
        val barLabelX = padLeft + swatchSize + 5f * density
        canvas.drawText(barLegendLabel, barLabelX, legendY + 1f * density, legendTextPaint)

        val secondLegendX = barLabelX + legendTextPaint.measureText(barLegendLabel) + 16f * density
        canvas.drawCircle(secondLegendX + swatchSize / 2f, legendY - 2.5f * density, 4f * density, dotFillPaint)
        canvas.drawText(lineLegendLabel, secondLegendX + swatchSize + 5f * density, legendY + 1f * density, legendTextPaint)

        // Horizontal subtle gridlines (3 levels)
        for (i in 0..2) {
            val y = chartTop + (chartHeight * i / 2f)
            canvas.drawLine(padLeft, y, w - padRight, y, gridPaint)
        }

        val maxBroadcasts = max(1, points.maxOf { it.broadcasts })
        val maxOpens = max(1, points.maxOf { it.opens })
        val slotWidth = chartWidth / points.size
        val maxAllowedBarWidth = min(34f * density, slotWidth * 0.8f)
        val barWidth = (slotWidth * 0.44f).coerceIn(min(14f * density, maxAllowedBarWidth), maxAllowedBarWidth)
        val cornerRadius = 6f * density
        val count = points.size

        points.forEachIndexed { index, pt ->
            val cx = padLeft + slotWidth * index + slotWidth / 2f
            val barRatio = (pt.broadcasts.toFloat() / maxBroadcasts.toFloat()).coerceIn(0f, 1f)
            val barHeight = max(4f * density, chartHeight * 0.68f * barRatio)
            val barTop = chartBottom - barHeight

            barRect.set(cx - barWidth / 2f, barTop, cx + barWidth / 2f, chartBottom)
            val paintToUse = if (index == points.lastIndex) barTopHighlightPaint else barPaint
            canvas.drawRoundRect(barRect, cornerRadius, cornerRadius, paintToUse)

            // Trend line point (opens)
            val openRatio = (pt.opens.toFloat() / maxOpens.toFloat()).coerceIn(0f, 1f)
            val lineY = chartBottom - (chartHeight * 0.86f * openRatio)
            dotX[index] = cx
            dotY[index] = lineY

            // Place value label above bar, avoiding collision with trend dot
            var labelY = barTop - 5f * density
            if (abs(labelY - lineY) < 12f * density) {
                labelY = min(barTop, lineY) - 9f * density
            }
            labelY = max(chartTop + 2f * density, labelY)
            canvas.drawText(
                pt.broadcasts.toString(),
                cx,
                labelY,
                valueTextPaint,
            )

            // Month label below bar
            canvas.drawText(pt.month, cx, h - 8f * density, axisTextPaint)
        }

        // Draw trend line + nodes
        if (count >= 2) {
            linePath.reset()
            for (idx in 0 until count) {
                if (idx == 0) linePath.moveTo(dotX[idx], dotY[idx]) else linePath.lineTo(dotX[idx], dotY[idx])
            }
            canvas.drawPath(linePath, linePaint)
        }
        for (idx in 0 until count) {
            canvas.drawCircle(dotX[idx], dotY[idx], 4.8f * density, dotStrokePaint)
            canvas.drawCircle(dotX[idx], dotY[idx], 3.2f * density, dotFillPaint)
        }
    }
}

/**
 * Custom Canvas horizontal bar comparison chart for Invite Group activity
 * or Approved Artist platform comparison.
 * Supports optional row tap callbacks so users can drill into a specific group or artist.
 */
class BlinkGroupBreakdownChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    data class BarEntry(
        val id: String,
        val title: String,
        val subtitle: String,
        val value: Int,
        val badgeText: String,
    )

    private var entries: List<BarEntry> = emptyList()
    var onRowClick: ((BarEntry) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var downX = 0f
    private var downY = 0f
    private var downRowIndex = -1
    private var touchCancelled = false

    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_primary)
        textSize = spToPx(13.5f)
        isFakeBoldText = true
    }
    private val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_secondary)
        textSize = spToPx(11.5f)
    }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.brand_primary_dark)
        textSize = spToPx(12f)
        isFakeBoldText = true
        textAlign = Paint.Align.RIGHT
    }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.brand_accent_container)
        style = Paint.Style.FILL
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.brand_primary_mid)
        style = Paint.Style.FILL
    }
    private val fillLeadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.brand_primary)
        style = Paint.Style.FILL
    }
    private val emptyTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_secondary)
        textSize = spToPx(13f)
        textAlign = Paint.Align.CENTER
    }
    private val rect = RectF()
    private val barHeightPx = 9f * density
    private val titleBaselineOffset: Float
    private val subBaselineOffset: Float
    private val barTopOffset: Float
    private val rowHeight: Float

    init {
        val topPad = 6f * density
        val titleFm = titlePaint.fontMetrics
        val subFm = subtitlePaint.fontMetrics
        val titleH = titleFm.descent - titleFm.ascent
        val subH = subFm.descent - subFm.ascent
        titleBaselineOffset = topPad - titleFm.ascent
        subBaselineOffset = topPad + titleH + 4f * density - subFm.ascent
        barTopOffset = topPad + titleH + 4f * density + subH + 6f * density
        rowHeight = max(58f * density, barTopOffset + barHeightPx + 10f * density)
    }

    fun setEntries(items: List<BarEntry>) {
        entries = items
        requestLayout()
        invalidate()
    }

    fun getEntries(): List<BarEntry> = entries

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val count = max(1, entries.size)
        val desiredHeight = (count * rowHeight + 8f * density).toInt()
        val width = resolveSize((300 * density).toInt(), widthMeasureSpec)
        val height = resolveSize(desiredHeight, heightMeasureSpec)
        setMeasuredDimension(width, height)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        if (entries.isEmpty()) {
            canvas.drawText("No activity breakdown yet", w / 2f, h / 2f, emptyTextPaint)
            return
        }

        val padH = 4f * density
        val maxVal = max(1, entries.maxOf { it.value })
        val barHeight = barHeightPx
        val radius = 5f * density
        val trackWidth = max(1f, w - padH * 2f)

        entries.forEachIndexed { index, entry ->
            val rowTop = index * rowHeight
            val titleY = rowTop + titleBaselineOffset
            val subY = rowTop + subBaselineOffset
            val barTop = rowTop + barTopOffset

            // Right-aligned metric badge
            canvas.drawText(entry.badgeText, w - padH, titleY, badgePaint)

            // Title (ellipsize if needed to avoid overlapping badge)
            val maxTitleWidth = trackWidth - badgePaint.measureText(entry.badgeText) - 10f * density
            val safeTitle = ellipsizeText(entry.title, titlePaint, maxTitleWidth)
            canvas.drawText(safeTitle, padH, titleY, titlePaint)

            // Subtitle
            val safeSub = ellipsizeText(entry.subtitle, subtitlePaint, trackWidth)
            canvas.drawText(safeSub, padH, subY, subtitlePaint)

            // Progress bar track
            rect.set(padH, barTop, padH + trackWidth, barTop + barHeight)
            canvas.drawRoundRect(rect, radius, radius, trackPaint)

            // Progress bar fill
            if (entry.value > 0) {
                val ratio = (entry.value.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                val fillWidth = max(barHeight, trackWidth * ratio).coerceAtMost(trackWidth)
                rect.set(padH, barTop, padH + fillWidth, barTop + barHeight)
                val isLeader = entry.value == maxVal
                canvas.drawRoundRect(rect, radius, radius, if (isLeader) fillLeadPaint else fillPaint)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val listener = onRowClick ?: return super.onTouchEvent(event)
        if (entries.isEmpty()) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val idx = rowIndexAt(event.x, event.y)
                if (idx < 0) {
                    downRowIndex = -1
                    touchCancelled = true
                    return false
                }
                downX = event.x
                downY = event.y
                downRowIndex = idx
                touchCancelled = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (downRowIndex >= 0 && !touchCancelled) {
                    if (hypot(event.x - downX, event.y - downY) > touchSlop) {
                        touchCancelled = true
                    }
                }
                return downRowIndex >= 0
            }
            MotionEvent.ACTION_CANCEL -> {
                downRowIndex = -1
                touchCancelled = true
                return true
            }
            MotionEvent.ACTION_UP -> {
                val startIdx = downRowIndex
                val wasCancelled = touchCancelled
                downRowIndex = -1
                touchCancelled = false
                if (startIdx < 0 || wasCancelled) return false
                val movedDistance = hypot(event.x - downX, event.y - downY)
                val upIdx = rowIndexAt(event.x, event.y)
                if (movedDistance <= touchSlop && upIdx == startIdx && upIdx in entries.indices) {
                    performClick()
                    listener(entries[upIdx])
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun rowIndexAt(x: Float, y: Float): Int {
        if (x < 0f || x > width.toFloat() || y < 0f || y >= entries.size * rowHeight) return -1
        val idx = floor(y / rowHeight).toInt()
        return if (idx in entries.indices) idx else -1
    }

    private fun ellipsizeText(text: String, paint: Paint, maxWidth: Float): String {
        if (maxWidth <= 0f) return ""
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        val availableWidth = maxWidth - paint.measureText(ellipsis)
        if (availableWidth <= 0f) return ""
        val count = paint.breakText(text, true, availableWidth, null)
        return if (count <= 0) "" else text.substring(0, count) + ellipsis
    }
}

/**
 * Expands a [ListView] inside a [android.widget.ScrollView] so all rows render
 * cleanly without nested scroll clipping.
 */
private val pendingExpandListeners = WeakHashMap<ListView, View.OnLayoutChangeListener>()

fun expandListViewHeight(listView: ListView) {
    val adapter = listView.adapter ?: return
    val rawWidth = listView.width.takeIf { it > 0 } ?: listView.measuredWidth
    val availableWidth = rawWidth - listView.paddingLeft - listView.paddingRight
    pendingExpandListeners.remove(listView)?.let(listView::removeOnLayoutChangeListener)
    if (availableWidth <= 0) {
        val listener = object : View.OnLayoutChangeListener {
            override fun onLayoutChange(
                v: View,
                left: Int,
                top: Int,
                right: Int,
                bottom: Int,
                oldLeft: Int,
                oldTop: Int,
                oldRight: Int,
                oldBottom: Int,
            ) {
                if (v.width - v.paddingLeft - v.paddingRight > 0) {
                    v.removeOnLayoutChangeListener(this)
                    pendingExpandListeners.remove(listView)
                    expandListViewHeight(listView)
                }
            }
        }
        pendingExpandListeners[listView] = listener
        listView.addOnLayoutChangeListener(listener)
        return
    }
    val widthSpec = View.MeasureSpec.makeMeasureSpec(availableWidth, View.MeasureSpec.EXACTLY)
    val unspecified = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
    var totalHeight = listView.paddingTop + listView.paddingBottom
    var convertView: View? = null
    val canRecycle = adapter.viewTypeCount == 1
    for (i in 0 until adapter.count) {
        val item = adapter.getView(i, if (canRecycle) convertView else null, listView)
        if (canRecycle) convertView = item
        item.measure(widthSpec, unspecified)
        totalHeight += item.measuredHeight
    }
    if (adapter.count > 1) {
        totalHeight += listView.dividerHeight * (adapter.count - 1)
    }
    val params = listView.layoutParams ?: ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        totalHeight,
    )
    params.height = totalHeight
    listView.layoutParams = params
    listView.requestLayout()
}

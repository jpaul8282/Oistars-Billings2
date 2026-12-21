package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.InvoiceEntity
import com.example.data.model.Order
import com.example.ui.theme.NavyLight
import com.example.ui.theme.OceanBlue
import com.example.ui.theme.StatusOverdue
import com.example.ui.theme.StatusPaid
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

/**
 * Monthly data model representing aggregated revenue metrics.
 */
data class RevenueChartPoint(
    val monthShort: String,
    val monthFull: String,
    val orderRevenue: Double,
    val billedRevenue: Double,
    val totalRevenue: Double = orderRevenue + billedRevenue,
    val orderCount: Int = 0,
    val paidOrderCount: Int = 0
) {
    val averageOrderValue: Double
        get() = if (orderCount > 0) orderRevenue / orderCount else 0.0
}

enum class RevenueSeriesMode(val label: String) {
    ALL("Combined"),
    ORDERS("Store Orders"),
    BILLED("Direct Invoices")
}

private fun RevenueChartPoint.valueFor(mode: RevenueSeriesMode): Double = when (mode) {
    RevenueSeriesMode.ALL -> totalRevenue
    RevenueSeriesMode.ORDERS -> orderRevenue
    RevenueSeriesMode.BILLED -> billedRevenue
}

private fun formatCompactEuro(value: Double): String = when {
    value >= 1_000_000.0 -> String.format(Locale.US, "€%.1fM", value / 1_000_000.0)
    value >= 1_000.0 -> {
        val k = value / 1_000.0
        if (abs(k - k.toInt()) < 0.05) String.format(Locale.US, "€%dk", k.toInt())
        else String.format(Locale.US, "€%.1fk", k)
    }
    else -> String.format(Locale.US, "€%.0f", value)
}

/**
 * Native Jetpack Compose Canvas monthly revenue trend line chart integrating with
 * Cloud Firestore Order records and local billing InvoiceEntity data.
 */
@Composable
fun RevenueChart(
    orders: List<Order>,
    invoices: List<InvoiceEntity> = emptyList(),
    modifier: Modifier = Modifier,
    title: String = "Monthly Revenue Trends",
    subtitle: String = "Store order volume & billing growth over time",
    onPointSelected: ((RevenueChartPoint) -> Unit)? = null
) {
    var selectedTimeframeIndex by remember { mutableIntStateOf(1) } // 0: 3M, 1: 6M, 2: 12M
    val monthsCount = when (selectedTimeframeIndex) {
        0 -> 3
        1 -> 6
        else -> 12
    }

    var seriesMode by remember { mutableStateOf(RevenueSeriesMode.ALL) }

    val chartData = remember(orders, invoices, monthsCount) {
        aggregateMonthlyData(orders, invoices, monthsCount)
    }

    var selectedIndex by remember(chartData.size) {
        mutableIntStateOf((chartData.size - 1).coerceAtLeast(0))
    }
    val safeSelectedIndex = selectedIndex.coerceIn(0, (chartData.size - 1).coerceAtLeast(0))
    val activePoint = chartData.getOrNull(safeSelectedIndex)
    val previousPoint = chartData.getOrNull(safeSelectedIndex - 1)

    val hasLiveData = orders.isNotEmpty() || invoices.isNotEmpty()

    // Animate smooth line sweep on mount, timeframe switch, or series change
    val drawProgress = remember { Animatable(0f) }
    LaunchedEffect(monthsCount, seriesMode, hasLiveData) {
        drawProgress.snapTo(0f)
        drawProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
        )
    }

    // Period growth trend percentage (supports both positive and negative movement)
    val firstVal = chartData.firstOrNull()?.valueFor(seriesMode) ?: 0.0
    val lastVal = chartData.lastOrNull()?.valueFor(seriesMode) ?: 0.0
    val growthPercentage = if (firstVal > 0.0) {
        (((lastVal - firstVal) / firstVal) * 100.0).coerceIn(-100.0, 999.0)
    } else 0.0
    val isPositiveGrowth = growthPercentage >= 0.0
    val growthColor = if (isPositiveGrowth) StatusPaid else StatusOverdue

    // Month-over-month delta for the currently selected point
    val momDeltaPercent = if (activePoint != null && previousPoint != null) {
        val prevVal = previousPoint.valueFor(seriesMode)
        if (prevVal > 0.0) {
            ((activePoint.valueFor(seriesMode) - prevVal) / prevVal) * 100.0
        } else null
    } else null

    val totalPeriodRevenue = chartData.sumOf { it.valueFor(seriesMode) }
    val totalOrdersCount = chartData.sumOf { it.orderCount }
    val totalOrderRevenue = chartData.sumOf { it.orderRevenue }
    val avgOrderVal = if (totalOrdersCount > 0) totalOrderRevenue / totalOrdersCount else 0.0

    val orderColor = OceanBlue
    val billedColor = NavyLight
    val combinedColor = MaterialTheme.colorScheme.tertiary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    val axisLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val textMeasurer = rememberTextMeasurer()

    val yAxisStyle = TextStyle(
        color = axisLabelColor,
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("revenue_chart_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // --- Header: Title, Sync Status, and Growth Badge ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = OceanBlue.copy(alpha = 0.12f),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.AutoMirrored.Filled.ShowChart,
                                contentDescription = "Monthly Revenue Trend",
                                tint = OceanBlue,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = title,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                orders.isNotEmpty() && invoices.isNotEmpty() ->
                                    "${orders.size} orders • ${invoices.size} invoices"
                                orders.isNotEmpty() ->
                                    "${orders.size} Firestore orders • live sync"
                                invoices.isNotEmpty() ->
                                    "${invoices.size} invoices tracked"
                                else -> subtitle
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = if (hasLiveData) StatusPaid.copy(alpha = 0.12f)
                        else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("revenue_chart_realtime_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (hasLiveData) StatusPaid else axisLabelColor)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (hasLiveData) "LIVE" else "NO DATA",
                                color = if (hasLiveData) StatusPaid else axisLabelColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Surface(
                        color = growthColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("revenue_chart_growth_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isPositiveGrowth) Icons.AutoMirrored.Filled.TrendingUp
                                else Icons.AutoMirrored.Filled.TrendingDown,
                                contentDescription = if (isPositiveGrowth) "Positive trend" else "Negative trend",
                                tint = growthColor,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isPositiveGrowth) "+%.1f%%".format(Locale.US, growthPercentage)
                                else "%.1f%%".format(Locale.US, growthPercentage),
                                color = growthColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // --- Metric Summary Strip ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Period Total",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Formatters.formatCurrency(totalPeriodRevenue),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = OceanBlue,
                        modifier = Modifier.testTag("revenue_chart_period_total")
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Orders Placed",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$totalOrdersCount orders",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Avg Order Value",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Formatters.formatCurrency(avgOrderVal),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // --- Controls: Series Mode Selector & Timeframe Switcher ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .testTag("revenue_chart_series_selector")
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RevenueSeriesMode.entries.forEach { mode ->
                        val isSelected = seriesMode == mode
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) OceanBlue else Color.Transparent)
                                .clickable { seriesMode = mode }
                                .testTag("revenue_series_${mode.name.lowercase(Locale.US)}")
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = when (mode) {
                                    RevenueSeriesMode.ALL -> "All"
                                    RevenueSeriesMode.ORDERS -> "Orders"
                                    RevenueSeriesMode.BILLED -> "Invoices"
                                },
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .testTag("revenue_chart_timeframe_selector")
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("3M", "6M", "1Y").forEachIndexed { idx, label ->
                        val isSelected = selectedTimeframeIndex == idx
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.secondary
                                    else Color.Transparent
                                )
                                .clickable {
                                    selectedTimeframeIndex = idx
                                    selectedIndex = when (idx) {
                                        0 -> 2
                                        1 -> 5
                                        else -> 11
                                    }
                                }
                                .testTag("revenue_timeframe_$label")
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.onSecondary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // --- Interactive Tooltip Banner for Selected Month ---
            if (activePoint != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("revenue_chart_tooltip")
                ) {
                    AnimatedContent(
                        targetState = activePoint,
                        transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) },
                        label = "tooltip_transition"
                    ) { point ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = point.monthFull,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (momDeltaPercent != null) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        val isMomUp = momDeltaPercent >= 0.0
                                        Text(
                                            text = if (isMomUp) "+%.0f%% MoM".format(Locale.US, momDeltaPercent)
                                            else "%.0f%% MoM".format(Locale.US, momDeltaPercent),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isMomUp) StatusPaid else StatusOverdue
                                        )
                                    }
                                }
                                Text(
                                    text = "${point.paidOrderCount}/${point.orderCount} orders paid • Total ${Formatters.formatCurrency(point.totalRevenue)}",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (seriesMode == RevenueSeriesMode.ALL || seriesMode == RevenueSeriesMode.ORDERS) {
                                    TooltipMetric(
                                        label = "Orders",
                                        value = Formatters.formatCurrency(point.orderRevenue),
                                        dotColor = orderColor
                                    )
                                }
                                if (seriesMode == RevenueSeriesMode.ALL || seriesMode == RevenueSeriesMode.BILLED) {
                                    TooltipMetric(
                                        label = "Invoices",
                                        value = Formatters.formatCurrency(point.billedRevenue),
                                        dotColor = billedColor
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // --- Native Compose Canvas Line & Area Chart with Y-Axis Labels (or Empty State) ---
            if (!hasLiveData) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .testTag("revenue_chart_empty_state")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ShowChart,
                            contentDescription = "No revenue data",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No revenue recorded yet",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Real store orders and issued invoices will appear here automatically once recorded.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .semantics {
                        contentDescription =
                            "Monthly revenue trend line chart showing ${chartData.size} months, period total ${Formatters.formatCurrency(totalPeriodRevenue)}"
                    }
                    .testTag("revenue_chart_canvas")
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(chartData) {
                            detectTapGestures { offset ->
                                val yLabelReserve = 48.dp.toPx()
                                val plotWidth = (size.width - yLabelReserve).coerceAtLeast(1f)
                                val localX = (offset.x - yLabelReserve).coerceIn(0f, plotWidth)
                                val stepX = plotWidth / (chartData.size - 1).coerceAtLeast(1)
                                val idx = ((localX + (stepX / 2f)) / stepX).toInt()
                                selectedIndex = idx.coerceIn(0, chartData.lastIndex)
                                onPointSelected?.invoke(chartData[selectedIndex])
                            }
                        }
                        .pointerInput(chartData) {
                            detectHorizontalDragGestures { change, _ ->
                                val yLabelReserve = 48.dp.toPx()
                                val plotWidth = (size.width - yLabelReserve).coerceAtLeast(1f)
                                val localX = (change.position.x - yLabelReserve).coerceIn(0f, plotWidth)
                                val stepX = plotWidth / (chartData.size - 1).coerceAtLeast(1)
                                val idx = ((localX + (stepX / 2f)) / stepX).toInt()
                                selectedIndex = idx.coerceIn(0, chartData.lastIndex)
                                onPointSelected?.invoke(chartData[selectedIndex])
                            }
                        }
                ) {
                    val pointCount = chartData.size
                    if (pointCount < 2) return@Canvas

                    val leftPadding = 48.dp.toPx()
                    val rightPadding = 8.dp.toPx()
                    val topPadding = 12.dp.toPx()
                    val bottomPadding = 10.dp.toPx()

                    val plotLeft = leftPadding
                    val plotRight = size.width - rightPadding
                    val plotTop = topPadding
                    val plotBottom = size.height - bottomPadding
                    val plotWidth = (plotRight - plotLeft).coerceAtLeast(1f)
                    val plotHeight = (plotBottom - plotTop).coerceAtLeast(1f)

                    val stepX = plotWidth / (pointCount - 1).toFloat()

                    val maxVal = chartData.maxOfOrNull { pt ->
                        when (seriesMode) {
                            RevenueSeriesMode.ALL -> maxOf(pt.orderRevenue, pt.billedRevenue, pt.totalRevenue)
                            RevenueSeriesMode.ORDERS -> pt.orderRevenue
                            RevenueSeriesMode.BILLED -> pt.billedRevenue
                        }
                    }?.takeIf { it > 0.0 } ?: 1000.0
                    val paddedMax = maxVal * 1.15

                    fun valueToY(value: Double): Float {
                        val normalized = (value / paddedMax).coerceIn(0.0, 1.0).toFloat()
                        return plotBottom - (normalized * plotHeight)
                    }

                    // 1. Horizontal dashed gridlines & native Y-axis euro scale labels
                    val gridSteps = 4
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                    for (i in 0..gridSteps) {
                        val fraction = i.toFloat() / gridSteps
                        val gridY = plotBottom - (fraction * plotHeight)
                        val tickValue = paddedMax * fraction

                        drawLine(
                            color = gridColor,
                            start = Offset(plotLeft, gridY),
                            end = Offset(plotRight, gridY),
                            strokeWidth = if (i == 0) 1.5f else 1f,
                            pathEffect = if (i == 0) null else dashEffect
                        )

                        val label = formatCompactEuro(tickValue)
                        val measured = textMeasurer.measure(label, style = yAxisStyle)
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(
                                x = (plotLeft - measured.size.width - 8.dp.toPx()).coerceAtLeast(0f),
                                y = (gridY - measured.size.height / 2f)
                                    .coerceIn(0f, size.height - measured.size.height)
                            )
                        )
                    }

                    // 2. Smooth cubic Bezier path builder
                    fun createSmoothPath(points: List<Offset>): Path {
                        val path = Path()
                        if (points.isEmpty()) return path
                        path.moveTo(points[0].x, points[0].y)
                        for (i in 0 until points.size - 1) {
                            val p0 = points[i]
                            val p1 = points[i + 1]
                            val controlX = (p0.x + p1.x) / 2f
                            path.cubicTo(controlX, p0.y, controlX, p1.y, p1.x, p1.y)
                        }
                        return path
                    }

                    val totalPoints = chartData.mapIndexed { idx, pt ->
                        Offset(plotLeft + idx * stepX, valueToY(pt.totalRevenue))
                    }
                    val orderPoints = chartData.mapIndexed { idx, pt ->
                        Offset(plotLeft + idx * stepX, valueToY(pt.orderRevenue))
                    }
                    val billedPoints = chartData.mapIndexed { idx, pt ->
                        Offset(plotLeft + idx * stepX, valueToY(pt.billedRevenue))
                    }

                    // Animated left-to-right clip reveal
                    val revealRight = plotLeft + (plotWidth + 12.dp.toPx()) * drawProgress.value
                    clipRect(left = plotLeft - 8.dp.toPx(), top = 0f, right = revealRight, bottom = size.height) {
                        val primaryPoints = when (seriesMode) {
                            RevenueSeriesMode.ALL -> totalPoints
                            RevenueSeriesMode.ORDERS -> orderPoints
                            RevenueSeriesMode.BILLED -> billedPoints
                        }
                        val primaryColor = when (seriesMode) {
                            RevenueSeriesMode.ALL -> combinedColor
                            RevenueSeriesMode.ORDERS -> orderColor
                            RevenueSeriesMode.BILLED -> billedColor
                        }

                        val fillPath = createSmoothPath(primaryPoints).apply {
                            lineTo(plotRight, plotBottom)
                            lineTo(plotLeft, plotBottom)
                            close()
                        }
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    primaryColor.copy(alpha = 0.24f),
                                    primaryColor.copy(alpha = 0.01f)
                                ),
                                startY = plotTop,
                                endY = plotBottom
                            )
                        )

                        if (seriesMode == RevenueSeriesMode.ALL) {
                            drawPath(
                                path = createSmoothPath(totalPoints),
                                color = combinedColor,
                                style = Stroke(
                                    width = 2.8.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }

                        if (seriesMode == RevenueSeriesMode.ALL || seriesMode == RevenueSeriesMode.BILLED) {
                            drawPath(
                                path = createSmoothPath(billedPoints),
                                color = billedColor,
                                style = Stroke(
                                    width = if (seriesMode == RevenueSeriesMode.BILLED) 3.dp.toPx() else 2.2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }

                        if (seriesMode == RevenueSeriesMode.ALL || seriesMode == RevenueSeriesMode.ORDERS) {
                            drawPath(
                                path = createSmoothPath(orderPoints),
                                color = orderColor,
                                style = Stroke(
                                    width = if (seriesMode == RevenueSeriesMode.ORDERS) 3.dp.toPx() else 2.4.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }

                    // 3. Highlight Selected Point with Vertical Guideline & Marker Rings
                    if (safeSelectedIndex in 0 until pointCount) {
                        val activeX = plotLeft + safeSelectedIndex * stepX
                        drawLine(
                            color = axisLabelColor.copy(alpha = 0.45f),
                            start = Offset(activeX, plotTop),
                            end = Offset(activeX, plotBottom),
                            strokeWidth = 1.5f,
                            pathEffect = dashEffect
                        )

                        fun drawMarker(center: Offset, color: Color) {
                            drawCircle(color = color.copy(alpha = 0.2f), radius = 9.dp.toPx(), center = center)
                            drawCircle(color = Color.White, radius = 5.dp.toPx(), center = center)
                            drawCircle(color = color, radius = 3.2.dp.toPx(), center = center)
                        }

                        if (seriesMode == RevenueSeriesMode.ALL) {
                            drawMarker(totalPoints[safeSelectedIndex], combinedColor)
                        }
                        if (seriesMode == RevenueSeriesMode.ALL || seriesMode == RevenueSeriesMode.BILLED) {
                            drawMarker(billedPoints[safeSelectedIndex], billedColor)
                        }
                        if (seriesMode == RevenueSeriesMode.ALL || seriesMode == RevenueSeriesMode.ORDERS) {
                            drawMarker(orderPoints[safeSelectedIndex], orderColor)
                        }
                    }
                }
            }

            // --- X-Axis Month Labels (aligned with plot area) ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 40.dp, end = 0.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                chartData.forEachIndexed { idx, point ->
                    val isSelected = idx == safeSelectedIndex
                    val showLabel = if (monthsCount <= 6) true else idx % 2 == 1 || isSelected || idx == 0
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                selectedIndex = idx
                                onPointSelected?.invoke(point)
                            }
                            .padding(horizontal = 2.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (showLabel) point.monthShort else "·",
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) OceanBlue else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // --- Legend Footer ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (seriesMode == RevenueSeriesMode.ALL) {
                    ChartLegendItem(label = "Total Revenue", color = combinedColor)
                }
                if (seriesMode == RevenueSeriesMode.ALL || seriesMode == RevenueSeriesMode.ORDERS) {
                    ChartLegendItem(label = "Store Orders", color = orderColor)
                }
                if (seriesMode == RevenueSeriesMode.ALL || seriesMode == RevenueSeriesMode.BILLED) {
                    ChartLegendItem(label = "Direct Invoices", color = billedColor)
                }
            }
            } // end else (hasLiveData)
        }
    }
}

@Composable
private fun TooltipMetric(label: String, value: String, dotColor: Color) {
    Column(horizontalAlignment = Alignment.End) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 10.sp,
                color = dotColor,
                fontWeight = FontWeight.SemiBold
            )
        }
        Text(
            text = value,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ChartLegendItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .width(12.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * Aggregates real Firestore Order entities and Invoice entities into monthly data points.
 * Months with no recorded orders or invoices honestly report 0.0 revenue and 0 counts.
 */
internal fun aggregateMonthlyData(
    orders: List<Order>,
    invoices: List<InvoiceEntity>,
    monthsCount: Int
): List<RevenueChartPoint> {
    val sdfShort = SimpleDateFormat("MMM", Locale.getDefault())
    val sdfFull = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
    val scratchCal = Calendar.getInstance()

    val result = mutableListOf<RevenueChartPoint>()

    for (i in (monthsCount - 1) downTo 0) {
        val monthCal = Calendar.getInstance()
        monthCal.add(Calendar.MONTH, -i)
        val monthIdx = monthCal.get(Calendar.MONTH)
        val year = monthCal.get(Calendar.YEAR)

        val monthShort = sdfShort.format(monthCal.time)
        val monthFull = sdfFull.format(monthCal.time)

        val matchingOrders = orders.filter { order ->
            scratchCal.timeInMillis = order.timestamp
            scratchCal.get(Calendar.MONTH) == monthIdx && scratchCal.get(Calendar.YEAR) == year
        }

        val actualOrderRevenue = matchingOrders.sumOf { it.amount }
        val orderCount = matchingOrders.size
        val paidOrderCount = matchingOrders.count {
            it.status.equals("PAID", ignoreCase = true) || it.status.equals("COMPLETED", ignoreCase = true)
        }

        val matchingInvoices = invoices.filter { inv ->
            scratchCal.timeInMillis = inv.issueDate
            scratchCal.get(Calendar.MONTH) == monthIdx && scratchCal.get(Calendar.YEAR) == year
        }
        val actualBilledRevenue = matchingInvoices.sumOf { it.totalAmount }

        result.add(
            RevenueChartPoint(
                monthShort = monthShort,
                monthFull = monthFull,
                orderRevenue = actualOrderRevenue,
                billedRevenue = actualBilledRevenue,
                orderCount = orderCount,
                paidOrderCount = paidOrderCount
            )
        )
    }

    return result
}

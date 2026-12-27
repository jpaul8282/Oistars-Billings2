package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ExpenseEntity
import com.example.data.local.InvoiceEntity
import com.example.data.local.PayoutEntity
import com.example.data.local.PayoutStatus
import com.example.data.model.InvoiceStatus
import com.example.data.model.Order
import com.example.ui.theme.OceanBlue
import com.example.ui.theme.StatusOverdue
import com.example.ui.theme.StatusPaid
import com.oistars.billings.R
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class MonthlyFinancialTrendPoint(
    val year: Int,
    val monthIndex: Int,
    val monthShort: String,
    val invoicedRevenue: Double,
    val expensesOrPayouts: Double,
    val vatCollected: Double
) {
    val netFlow: Double get() = invoicedRevenue - expensesOrPayouts
}

object FinancialTrendAggregator {
    fun aggregateMonthlyTrends(
        invoices: List<InvoiceEntity>,
        orders: List<Order> = emptyList(),
        payouts: List<PayoutEntity> = emptyList(),
        expenses: List<ExpenseEntity> = emptyList(),
        monthsCount: Int = 6,
        nowMillis: Long = System.currentTimeMillis()
    ): List<MonthlyFinancialTrendPoint> {
        val count = monthsCount.coerceAtLeast(1)
        val monthLabelFmt = SimpleDateFormat("MMM", Locale.US)

        data class BucketKey(val year: Int, val month: Int)
        val buckets = LinkedHashMap<BucketKey, Triple<Double, Double, Double>>() // rev, payouts, vat
        val labels = LinkedHashMap<BucketKey, String>()

        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, -(count - 1))
        }

        repeat(count) {
            val key = BucketKey(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH))
            buckets[key] = Triple(0.0, 0.0, 0.0)
            labels[key] = monthLabelFmt.format(cal.time)
            cal.add(Calendar.MONTH, 1)
        }

        val itemCal = Calendar.getInstance()

        // Finalized invoices (exclude DRAFT and QUOTE; credit notes offset revenue & VAT)
        for (invoice in invoices) {
            val st = invoice.invoiceStatus
            if (st == InvoiceStatus.DRAFT || st == InvoiceStatus.QUOTE) continue
            itemCal.timeInMillis = invoice.issueDate
            val key = BucketKey(itemCal.get(Calendar.YEAR), itemCal.get(Calendar.MONTH))
            val cur = buckets[key] ?: continue
            val isCn = st == InvoiceStatus.CREDIT_NOTE
            val signedRev = if (isCn && invoice.totalAmount > 0.0) -invoice.totalAmount else invoice.totalAmount
            val signedVat = if (isCn && invoice.taxTotal > 0.0) -invoice.taxTotal else invoice.taxTotal
            buckets[key] = Triple(
                (cur.first + signedRev).coerceAtLeast(0.0),
                cur.second,
                (cur.third + signedVat).coerceAtLeast(0.0)
            )
        }

        // Paid / completed store orders that aren't already mirrored as invoices
        val existingInvoiceIds = invoices.mapTo(HashSet()) { it.id }
        for (order in orders) {
            if (order.status.equals("CANCELLED", ignoreCase = true) ||
                order.status.equals("FAILED", ignoreCase = true)
            ) continue
            if (!order.invoiceId.isNullOrBlank() && order.invoiceId in existingInvoiceIds) continue
            itemCal.timeInMillis = order.timestamp
            val key = BucketKey(itemCal.get(Calendar.YEAR), itemCal.get(Calendar.MONTH))
            val cur = buckets[key] ?: continue
            buckets[key] = Triple(
                cur.first + order.amount.coerceAtLeast(0.0),
                cur.second,
                cur.third
            )
        }

        // Settled / processing owner payouts as monthly outflows/expenses
        for (payout in payouts) {
            val st = payout.payoutStatus
            if (st == PayoutStatus.CANCELLED || st == PayoutStatus.FAILED) continue
            itemCal.timeInMillis = payout.initiatedAt
            val key = BucketKey(itemCal.get(Calendar.YEAR), itemCal.get(Calendar.MONTH))
            val cur = buckets[key] ?: continue
            buckets[key] = Triple(
                cur.first,
                cur.second + payout.amount.coerceAtLeast(0.0),
                cur.third
            )
        }

        // Recorded business expenses also count toward monthly outflows
        for (expense in expenses) {
            itemCal.timeInMillis = expense.expenseDate
            val key = BucketKey(itemCal.get(Calendar.YEAR), itemCal.get(Calendar.MONTH))
            val cur = buckets[key] ?: continue
            buckets[key] = Triple(
                cur.first,
                cur.second + expense.grossAmount.coerceAtLeast(0.0),
                cur.third
            )
        }

        return buckets.entries.map { (key, values) ->
            MonthlyFinancialTrendPoint(
                year = key.year,
                monthIndex = key.month,
                monthShort = labels[key] ?: "",
                invoicedRevenue = values.first,
                expensesOrPayouts = values.second,
                vatCollected = values.third
            )
        }
    }
}

@Composable
fun FinancialTrendCharts(
    invoices: List<InvoiceEntity>,
    orders: List<Order> = emptyList(),
    payouts: List<PayoutEntity> = emptyList(),
    expenses: List<ExpenseEntity> = emptyList(),
    monthsCount: Int = 6,
    currency: String = "EUR",
    modifier: Modifier = Modifier
) {
    val points = remember(invoices, orders, payouts, expenses, monthsCount) {
        FinancialTrendAggregator.aggregateMonthlyTrends(
            invoices = invoices,
            orders = orders,
            payouts = payouts,
            expenses = expenses,
            monthsCount = monthsCount
        )
    }

    val totalRev = points.sumOf { it.invoicedRevenue }
    val totalOut = points.sumOf { it.expensesOrPayouts }
    val totalVat = points.sumOf { it.vatCollected }
    val netFlow = totalRev - totalOut
    val peakVat = points.maxOfOrNull { it.vatCollected } ?: 0.0
    val hasAnyActivity = totalRev > 0.0 || totalOut > 0.0 || totalVat > 0.0

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("financial_trend_charts"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Card 1: Revenue vs Payouts / Expenses Grouped Bar Chart
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("chart_revenue_vs_payouts"),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.BarChart,
                            contentDescription = null,
                            tint = OceanBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.trends_rev_vs_exp_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.trends_rev_vs_exp_subtitle, monthsCount),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        color = (if (netFlow >= 0) StatusPaid else StatusOverdue).copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "${stringResource(R.string.trends_net_label)}: ${Formatters.formatCurrency(netFlow, currency)}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (netFlow >= 0) StatusPaid else StatusOverdue,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    TrendLegendDot(
                        color = OceanBlue,
                        label = "${stringResource(R.string.trends_legend_revenue)}: ${Formatters.formatCurrency(totalRev, currency)}"
                    )
                    TrendLegendDot(
                        color = StatusOverdue,
                        label = "${stringResource(R.string.trends_legend_payouts)}: ${Formatters.formatCurrency(totalOut, currency)}"
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (!hasAnyActivity) {
                    Text(
                        text = stringResource(R.string.trends_no_data),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 18.dp)
                    )
                } else {
                    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
                    val maxValue = points.maxOf { maxOf(it.invoicedRevenue, it.expensesOrPayouts) }.coerceAtLeast(1.0)

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(148.dp)
                    ) {
                        val bottomPad = 6.dp.toPx()
                        val topPad = 8.dp.toPx()
                        val usableHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)

                        // Horizontal baseline & guide lines
                        for (i in 0..2) {
                            val y = topPad + usableHeight * (i / 2f)
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1.dp.toPx()
                            )
                        }

                        val groupWidth = size.width / points.size.toFloat()
                        val barWidth = (groupWidth * 0.28f).coerceAtMost(22.dp.toPx())
                        val gap = 4.dp.toPx()

                        points.forEachIndexed { idx, point ->
                            val centerX = groupWidth * idx + groupWidth / 2f
                            val revH = ((point.invoicedRevenue / maxValue).toFloat() * usableHeight)
                                .coerceAtLeast(if (point.invoicedRevenue > 0) 4.dp.toPx() else 0f)
                            val expH = ((point.expensesOrPayouts / maxValue).toFloat() * usableHeight)
                                .coerceAtLeast(if (point.expensesOrPayouts > 0) 4.dp.toPx() else 0f)

                            if (revH > 0f) {
                                drawRoundRect(
                                    color = OceanBlue,
                                    topLeft = Offset(centerX - barWidth - gap / 2f, topPad + usableHeight - revH),
                                    size = Size(barWidth, revH),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                )
                            }
                            if (expH > 0f) {
                                drawRoundRect(
                                    color = StatusOverdue,
                                    topLeft = Offset(centerX + gap / 2f, topPad + usableHeight - expH),
                                    size = Size(barWidth, expH),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        points.forEach { point ->
                            Text(
                                text = point.monthShort,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // Card 2: Monthly VAT Collected Area Line Chart
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("chart_vat_trend"),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                            contentDescription = null,
                            tint = StatusPaid,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.trends_vat_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.trends_vat_subtitle),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = Formatters.formatCurrency(totalVat, currency),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = StatusPaid
                        )
                        Text(
                            text = stringResource(R.string.trends_vat_peak, Formatters.formatCurrency(peakVat, currency)),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (totalVat <= 0.0) {
                    Text(
                        text = stringResource(R.string.trends_no_data),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
                    val surfaceColor = MaterialTheme.colorScheme.surface
                    val maxVat = peakVat.coerceAtLeast(1.0)

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(112.dp)
                    ) {
                        val topPad = 10.dp.toPx()
                        val bottomPad = 8.dp.toPx()
                        val usableHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                        val stepX = if (points.size > 1) size.width / (points.size - 1).toFloat() else size.width

                        drawLine(
                            color = gridColor,
                            start = Offset(0f, topPad + usableHeight),
                            end = Offset(size.width, topPad + usableHeight),
                            strokeWidth = 1.dp.toPx()
                        )

                        val linePath = Path()
                        val fillPath = Path()
                        val coords = points.mapIndexed { idx, p ->
                            val x = idx * stepX
                            val y = topPad + usableHeight - ((p.vatCollected / maxVat).toFloat() * usableHeight)
                            Offset(x, y)
                        }

                        coords.forEachIndexed { idx, pt ->
                            if (idx == 0) {
                                linePath.moveTo(pt.x, pt.y)
                                fillPath.moveTo(pt.x, topPad + usableHeight)
                                fillPath.lineTo(pt.x, pt.y)
                            } else {
                                linePath.lineTo(pt.x, pt.y)
                                fillPath.lineTo(pt.x, pt.y)
                            }
                        }
                        fillPath.lineTo(coords.last().x, topPad + usableHeight)
                        fillPath.close()

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(StatusPaid.copy(alpha = 0.28f), StatusPaid.copy(alpha = 0.02f)),
                                startY = topPad,
                                endY = topPad + usableHeight
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = StatusPaid,
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        coords.forEachIndexed { idx, pt ->
                            val isPeak = points[idx].vatCollected == peakVat && peakVat > 0.0
                            drawCircle(
                                color = if (isPeak) OceanBlue else StatusPaid,
                                radius = if (isPeak) 5.dp.toPx() else 3.5.dp.toPx(),
                                center = pt
                            )
                            drawCircle(
                                color = surfaceColor,
                                radius = if (isPeak) 2.2.dp.toPx() else 1.5.dp.toPx(),
                                center = pt
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        points.forEach { point ->
                            Text(
                                text = point.monthShort,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrendLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium
        )
    }
}

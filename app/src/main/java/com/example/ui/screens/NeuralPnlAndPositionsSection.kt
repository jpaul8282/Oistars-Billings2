package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.BotConfigEntity
import com.example.data.local.BotPositionEntity
import com.example.data.service.MarketPricesSnapshot
import com.example.data.service.NeuralPnlCalculator
import com.example.data.service.NeuralPnlSummary
import com.example.data.service.TradingMode
import com.example.ui.theme.OceanBlue
import com.example.ui.theme.StatusOverdue
import com.example.ui.theme.StatusPaid
import com.example.ui.theme.StatusPending
import com.oistars.billings.R
import java.util.Locale

@Composable
internal fun NeuralPnlChartCard(
    mode: TradingMode,
    config: BotConfigEntity,
    pnlSummary: NeuralPnlSummary,
    marketPrices: MarketPricesSnapshot,
    isRefreshingPrices: Boolean,
    onRefreshPrices: () -> Unit
) {
    val netTotal = pnlSummary.realizedPnlTotal + pnlSummary.unrealizedPnl
    val lineColor = if (netTotal >= 0.0) StatusPaid else StatusOverdue
    val feedColor = if (marketPrices.isLiveCrypto || marketPrices.isLiveFx) StatusPaid else StatusPending
    val feedLabel = when {
        marketPrices.isLiveCrypto && marketPrices.isLiveFx -> stringResource(R.string.neural_feed_live)
        marketPrices.isLiveCrypto || marketPrices.isLiveFx -> stringResource(R.string.neural_feed_partial)
        else -> stringResource(R.string.neural_feed_offline)
    }
    val lossProgress = if (config.maxDailyLoss > 0.0) {
        (pnlSummary.dailyLossUsed / config.maxDailyLoss).toFloat().coerceIn(0f, 1f)
    } else 0f

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("neural_pnl_chart_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                        contentDescription = null,
                        tint = lineColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "${stringResource(R.string.neural_pnl_title)} (${mode.label})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = feedColor.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = feedLabel,
                                    color = feedColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = "BTC $${String.format(Locale.US, "%,.0f", marketPrices.priceForSymbol("BTC/USDT"))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onRefreshPrices,
                    enabled = !isRefreshingPrices,
                    modifier = Modifier.testTag("neural_refresh_prices_button")
                ) {
                    if (isRefreshingPrices) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.neural_refresh_prices),
                            tint = OceanBlue
                        )
                    }
                }
            }

            // Compact P&L KPI row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PnlStatPill(
                    label = stringResource(R.string.neural_pnl_today),
                    value = formatSigned(pnlSummary.realizedPnlToday),
                    color = if (pnlSummary.realizedPnlToday >= 0.0) StatusPaid else StatusOverdue,
                    modifier = Modifier.weight(1f)
                )
                PnlStatPill(
                    label = stringResource(R.string.neural_pnl_unrealized),
                    value = formatSigned(pnlSummary.unrealizedPnl),
                    color = if (pnlSummary.unrealizedPnl >= 0.0) StatusPaid else StatusOverdue,
                    modifier = Modifier.weight(1f)
                )
                PnlStatPill(
                    label = stringResource(R.string.neural_pnl_win_rate),
                    value = if (pnlSummary.closedCount > 0) "${(pnlSummary.winCount * 100) / pnlSummary.closedCount}%" else "—",
                    color = OceanBlue,
                    modifier = Modifier.weight(1f)
                )
            }

            // Equity / cumulative P&L curve
            val points = pnlSummary.curvePoints
            if (points.size < 2) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = stringResource(R.string.neural_pnl_empty_chart),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                val baselineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                        .padding(vertical = 4.dp)
                ) {
                    val values = points.map { it.cumulativePnl }
                    val minVal = minOf(values.minOrNull() ?: 0.0, 0.0)
                    val maxVal = maxOf(values.maxOrNull() ?: 0.0, 0.0)
                    val span = (maxVal - minVal).takeIf { it > 0.0001 } ?: 1.0
                    val stepX = size.width / (points.size - 1).coerceAtLeast(1)

                    fun yFor(v: Double): Float {
                        val norm = ((v - minVal) / span).toFloat()
                        return size.height - (norm * (size.height - 16f)) - 8f
                    }

                    val zeroY = yFor(0.0)
                    drawLine(
                        color = baselineColor,
                        start = Offset(0f, zeroY),
                        end = Offset(size.width, zeroY),
                        strokeWidth = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )

                    val strokePath = Path()
                    val fillPath = Path()
                    points.forEachIndexed { idx, pt ->
                        val x = idx * stepX
                        val y = yFor(pt.cumulativePnl)
                        if (idx == 0) {
                            strokePath.moveTo(x, y)
                            fillPath.moveTo(x, zeroY)
                            fillPath.lineTo(x, y)
                        } else {
                            strokePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(size.width, zeroY)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent)
                        )
                    )
                    drawPath(
                        path = strokePath,
                        color = lineColor,
                        style = Stroke(width = 5f, cap = StrokeCap.Round)
                    )
                    val lastPt = points.last()
                    drawCircle(
                        color = lineColor,
                        radius = 8f,
                        center = Offset(size.width, yFor(lastPt.cumulativePnl))
                    )
                }
            }

            // Daily loss cap progress bar
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.neural_daily_loss_usage),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${String.format(Locale.US, "%.2f", pnlSummary.dailyLossUsed)} / ${String.format(Locale.US, "%.2f", config.maxDailyLoss)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (lossProgress >= 0.85f) StatusOverdue else MaterialTheme.colorScheme.onSurface
                    )
                }
                LinearProgressIndicator(
                    progress = { lossProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp),
                    color = if (lossProgress >= 0.85f) StatusOverdue else if (lossProgress >= 0.5f) StatusPending else StatusPaid,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PnlStatPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.10f),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun OpenPositionsSection(
    mode: TradingMode,
    positions: List<BotPositionEntity>,
    marketPrices: MarketPricesSnapshot,
    onClosePosition: (BotPositionEntity) -> Unit,
    onCheckSlTp: () -> Unit = {}
) {
    val openPositions = positions.filter {
        it.mode.equals(mode.label, ignoreCase = true) && it.status.equals("OPEN", ignoreCase = true)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${stringResource(R.string.neural_positions_title)} (${openPositions.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            if (mode == TradingMode.PAPER && openPositions.isNotEmpty()) {
                OutlinedButton(
                    onClick = onCheckSlTp,
                    modifier = Modifier.testTag("neural_check_sl_tp_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = stringResource(R.string.neural_check_sl_tp),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.neural_check_sl_tp), maxLines = 1)
                }
            }
        }
        if (openPositions.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.neural_positions_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            openPositions.forEach { pos ->
                val mark = marketPrices.priceForSymbol(pos.symbol)
                val unrealized = NeuralPnlCalculator.unrealizedPnl(pos, mark)
                val pnlColor = if (unrealized >= 0.0) StatusPaid else StatusOverdue
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, pnlColor.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${pos.side} ${pos.symbol}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Entry ${String.format(Locale.US, "%.2f", pos.entryPrice)} • Mark ${String.format(Locale.US, "%.2f", mark)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "P&L: ${formatSigned(unrealized)} ${pos.quoteCurrency}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = pnlColor
                            )
                            val sl = pos.stopLossPrice
                            val tp = pos.takeProfitPrice
                            if (sl != null || tp != null) {
                                val parts = buildList {
                                    if (sl != null) add("${stringResource(R.string.neural_sl_short)} ${String.format(Locale.US, "%.2f", sl)}")
                                    if (tp != null) add("${stringResource(R.string.neural_tp_short)} ${String.format(Locale.US, "%.2f", tp)}")
                                }
                                Text(
                                    text = parts.joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (mode == TradingMode.PAPER) {
                            OutlinedButton(
                                onClick = { onClosePosition(pos) },
                                modifier = Modifier.testTag("neural_close_pos_${pos.id}")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.neural_position_close), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatSigned(value: Double): String {
    val prefix = if (value >= 0.0) "+" else ""
    return "$prefix${String.format(Locale.US, "%.2f", value)}"
}

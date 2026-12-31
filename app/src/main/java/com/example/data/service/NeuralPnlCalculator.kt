package com.example.data.service

import com.example.data.local.BotPositionEntity
import java.util.Calendar
import java.util.TimeZone

data class NeuralPnlPoint(
    val timestamp: Long,
    val cumulativePnl: Double,
    val label: String
)

data class NeuralPnlSummary(
    val realizedPnlTotal: Double = 0.0,
    val realizedPnlToday: Double = 0.0,
    val dailyLossUsed: Double = 0.0,
    val unrealizedPnl: Double = 0.0,
    val openPositionsCount: Int = 0,
    val winCount: Int = 0,
    val closedCount: Int = 0,
    val curvePoints: List<NeuralPnlPoint> = emptyList()
)

object NeuralPnlCalculator {

    fun unrealizedPnl(position: BotPositionEntity, markPrice: Double): Double {
        if (!position.status.equals("OPEN", ignoreCase = true)) return 0.0
        val diff = if (position.side.equals("BUY", ignoreCase = true)) {
            markPrice - position.entryPrice
        } else {
            position.entryPrice - markPrice
        }
        return diff * position.qty
    }

    fun realizedPnlOnClose(position: BotPositionEntity, exitPrice: Double): Double {
        val diff = if (position.side.equals("BUY", ignoreCase = true)) {
            exitPrice - position.entryPrice
        } else {
            position.entryPrice - exitPrice
        }
        return diff * position.qty
    }

    fun summarize(
        mode: TradingMode,
        positions: List<BotPositionEntity>,
        marketPrices: MarketPricesSnapshot,
        nowMs: Long = System.currentTimeMillis()
    ): NeuralPnlSummary {
        val startOfDayMs = startOfUtcDay(nowMs)
        val scoped = positions.filter { it.mode.equals(mode.label, ignoreCase = true) }
        val open = scoped.filter { it.status.equals("OPEN", ignoreCase = true) }
        val closed = scoped
            .filter { it.status.equals("CLOSED", ignoreCase = true) }
            .sortedBy { it.closedAt ?: it.openedAt }

        val realizedTotal = closed.sumOf { it.realizedPnl }
        val realizedToday = closed
            .filter { (it.closedAt ?: 0L) >= startOfDayMs }
            .sumOf { it.realizedPnl }
        val dailyLossUsed = (-realizedToday).coerceAtLeast(0.0)
        val unrealized = open.sumOf { pos ->
            unrealizedPnl(pos, marketPrices.priceForSymbol(pos.symbol))
        }
        val wins = closed.count { it.realizedPnl >= 0.0 }

        var running = 0.0
        val curve = mutableListOf<NeuralPnlPoint>()
        if (closed.isNotEmpty() || open.isNotEmpty()) {
            val startTs = closed.firstOrNull()?.openedAt ?: open.firstOrNull()?.openedAt ?: nowMs
            curve.add(NeuralPnlPoint(startTs, 0.0, "Start"))
            closed.forEachIndexed { idx, pos ->
                running += pos.realizedPnl
                curve.add(NeuralPnlPoint(pos.closedAt ?: pos.openedAt, running, "#${idx + 1}"))
            }
            if (open.isNotEmpty()) {
                curve.add(NeuralPnlPoint(nowMs, running + unrealized, "Now"))
            }
        }

        return NeuralPnlSummary(
            realizedPnlTotal = realizedTotal,
            realizedPnlToday = realizedToday,
            dailyLossUsed = dailyLossUsed,
            unrealizedPnl = unrealized,
            openPositionsCount = open.size,
            winCount = wins,
            closedCount = closed.size,
            curvePoints = curve
        )
    }

    private fun startOfUtcDay(timestampMs: Long): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.timeInMillis = timestampMs
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
}

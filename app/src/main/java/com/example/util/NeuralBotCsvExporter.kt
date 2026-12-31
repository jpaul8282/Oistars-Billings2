package com.example.util

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.local.BotOrderEntity
import com.example.data.local.BotPositionEntity
import com.example.data.service.TradingMode
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates formula-safe UTF-8 CSV exports for Neural Trading Bot orders and realized P&L history.
 */
object NeuralBotCsvExporter {

    private const val UTF8_BOM = "\uFEFF"

    private val HEADER = listOf(
        "Type",
        "ID",
        "Mode",
        "Symbol",
        "Side",
        "Qty",
        "Price / Entry",
        "Exit Price",
        "Notional",
        "Realized P&L",
        "Confidence (%)",
        "Status",
        "Broker Ref",
        "Timestamp"
    )

    fun buildCsvContent(
        mode: TradingMode,
        orders: List<BotOrderEntity>,
        positions: List<BotPositionEntity>
    ): String {
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder(UTF8_BOM)
        sb.appendLine(HEADER.joinToString(",") { InvoiceCsvExporter.escapeCsvField(it) })

        orders.filter { it.mode.equals(mode.label, ignoreCase = true) }.forEach { o ->
            val row = listOf(
                "ORDER",
                o.id,
                o.mode,
                o.symbol,
                o.side,
                String.format(Locale.US, "%.6f", o.qty),
                String.format(Locale.US, "%.4f", o.price),
                "",
                String.format(Locale.US, "%.2f", o.notionalAmount),
                String.format(Locale.US, "%.2f", o.realizedPnl),
                String.format(Locale.US, "%.1f", o.signalConfidence * 100.0),
                o.status,
                o.brokerOrderId,
                df.format(Date(o.createdAt))
            )
            sb.appendLine(row.joinToString(",") { InvoiceCsvExporter.escapeCsvField(it) })
        }

        positions.filter { it.mode.equals(mode.label, ignoreCase = true) }.forEach { p ->
            val row = listOf(
                "POSITION",
                p.id,
                p.mode,
                p.symbol,
                p.side,
                String.format(Locale.US, "%.6f", p.qty),
                String.format(Locale.US, "%.4f", p.entryPrice),
                p.exitPrice?.let { String.format(Locale.US, "%.4f", it) }.orEmpty(),
                String.format(Locale.US, "%.2f", p.notionalAmount),
                String.format(Locale.US, "%.2f", p.realizedPnl),
                "",
                p.status,
                "",
                df.format(Date(p.openedAt))
            )
            sb.appendLine(row.joinToString(",") { InvoiceCsvExporter.escapeCsvField(it) })
        }
        return sb.toString()
    }

    fun exportAndShareCsv(
        context: Context,
        mode: TradingMode,
        orders: List<BotOrderEntity>,
        positions: List<BotPositionEntity>
    ) {
        val scopedOrders = orders.filter { it.mode.equals(mode.label, ignoreCase = true) }
        val scopedPositions = positions.filter { it.mode.equals(mode.label, ignoreCase = true) }
        if (scopedOrders.isEmpty() && scopedPositions.isEmpty()) {
            Toast.makeText(context, "No ${mode.label} orders or positions to export", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val dir = File(context.cacheDir, "exported_invoices").apply { if (!exists()) mkdirs() }
            val file = File(dir, "NeuralBot_${mode.label}_History.csv")
            file.writeText(buildCsvContent(mode, orders, positions), Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Neural Bot ${mode.label} Orders & P&L CSV")
                putExtra(Intent.EXTRA_TEXT, "Attached are ${scopedOrders.size} orders and ${scopedPositions.size} positions (${mode.label} mode).")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Export Bot History CSV").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            Toast.makeText(context, "Exported ${mode.label} bot CSV", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error exporting bot CSV: ${e.localizedMessage ?: "Error"}", Toast.LENGTH_LONG).show()
        }
    }
}

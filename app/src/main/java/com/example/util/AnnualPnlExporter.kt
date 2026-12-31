package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.local.ExpenseEntity
import com.example.data.local.InvoiceEntity
import com.example.data.model.BusinessProfile
import com.example.data.model.InvoiceStatus
import com.example.ui.components.Formatters
import java.io.File
import java.io.FileOutputStream
import java.text.DateFormatSymbols
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

data class MonthlyPnlRow(
    val monthIndex: Int, // 0 = Jan .. 11 = Dec
    val monthLabel: String,
    val grossRevenue: Double,
    val creditNotes: Double,
    val netRevenue: Double,
    val expensesNet: Double,
    val outputVat: Double,
    val inputVat: Double
) {
    val netProfit: Double get() = netRevenue - expensesNet
    val netVat: Double get() = outputVat - inputVat
}

data class AnnualPnlSummary(
    val year: Int,
    val grossRevenue: Double,
    val creditNotesTotal: Double,
    val netRevenue: Double,
    val expensesNetTotal: Double,
    val expensesGrossTotal: Double,
    val outputVatTotal: Double,
    val inputVatTotal: Double,
    val netVatDue: Double,
    val netProfit: Double,
    val invoiceCount: Int,
    val creditNoteCount: Int,
    val expenseCount: Int,
    val monthlyRows: List<MonthlyPnlRow>
) {
    val profitMarginPercent: Double
        get() = if (netRevenue > 0.0) (netProfit / netRevenue) * 100.0 else 0.0
}

/**
 * Computes annual Profit & Loss summaries (revenue minus credit notes, expenses,
 * net VAT, net profit, and 12 monthly rows) and exports formula-safe CSV and A4 PDF reports.
 */
object AnnualPnlExporter {

    private const val UTF8_BOM = "\uFEFF"

    private val CSV_HEADER = listOf(
        "Year",
        "Month",
        "Gross Revenue (Excl. VAT)",
        "Credit Notes (Excl. VAT)",
        "Net Revenue (Excl. VAT)",
        "Expenses (Excl. VAT)",
        "Net Profit",
        "Output VAT",
        "Input VAT",
        "Net VAT Payable/Reclaim"
    )

    fun currentYear(): Int = Calendar.getInstance().get(Calendar.YEAR)

    fun computeAnnualSummary(
        invoices: List<InvoiceEntity>,
        expenses: List<ExpenseEntity>,
        year: Int
    ): AnnualPnlSummary {
        val monthNames = DateFormatSymbols(Locale.ENGLISH).shortMonths
        val grossByMonth = DoubleArray(12)
        val creditsByMonth = DoubleArray(12)
        val outputVatByMonth = DoubleArray(12)
        val expensesNetByMonth = DoubleArray(12)
        val inputVatByMonth = DoubleArray(12)

        var invoiceCount = 0
        var creditNoteCount = 0
        var expenseCount = 0
        var expensesGrossTotal = 0.0

        val cal = Calendar.getInstance()

        for (inv in invoices) {
            val status = inv.invoiceStatus
            if (status == InvoiceStatus.DRAFT || status == InvoiceStatus.QUOTE) continue
            cal.timeInMillis = inv.issueDate
            if (cal.get(Calendar.YEAR) != year) continue
            val m = cal.get(Calendar.MONTH).coerceIn(0, 11)

            val netBase = (inv.subtotal - inv.discountTotal)
            if (status == InvoiceStatus.CREDIT_NOTE || inv.totalAmount < 0.0) {
                creditNoteCount++
                val absCredit = abs(netBase)
                creditsByMonth[m] += absCredit
                outputVatByMonth[m] -= abs(inv.taxTotal)
            } else {
                invoiceCount++
                grossByMonth[m] += netBase
                outputVatByMonth[m] += inv.taxTotal
            }
        }

        for (exp in expenses) {
            cal.timeInMillis = exp.expenseDate
            if (cal.get(Calendar.YEAR) != year) continue
            val m = cal.get(Calendar.MONTH).coerceIn(0, 11)
            expenseCount++
            expensesNetByMonth[m] += exp.netAmount
            expensesGrossTotal += exp.grossAmount
            inputVatByMonth[m] += exp.vatAmount
        }

        val monthlyRows = (0 until 12).map { m ->
            val gross = grossByMonth[m]
            val credit = creditsByMonth[m]
            val label = monthNames.getOrNull(m)?.takeIf { it.isNotBlank() } ?: "M${m + 1}"
            MonthlyPnlRow(
                monthIndex = m,
                monthLabel = label,
                grossRevenue = gross,
                creditNotes = credit,
                netRevenue = gross - credit,
                expensesNet = expensesNetByMonth[m],
                outputVat = outputVatByMonth[m],
                inputVat = inputVatByMonth[m]
            )
        }

        val grossRevenue = monthlyRows.sumOf { it.grossRevenue }
        val creditNotesTotal = monthlyRows.sumOf { it.creditNotes }
        val netRevenue = grossRevenue - creditNotesTotal
        val expensesNetTotal = monthlyRows.sumOf { it.expensesNet }
        val outputVatTotal = monthlyRows.sumOf { it.outputVat }
        val inputVatTotal = monthlyRows.sumOf { it.inputVat }

        return AnnualPnlSummary(
            year = year,
            grossRevenue = grossRevenue,
            creditNotesTotal = creditNotesTotal,
            netRevenue = netRevenue,
            expensesNetTotal = expensesNetTotal,
            expensesGrossTotal = expensesGrossTotal,
            outputVatTotal = outputVatTotal,
            inputVatTotal = inputVatTotal,
            netVatDue = outputVatTotal - inputVatTotal,
            netProfit = netRevenue - expensesNetTotal,
            invoiceCount = invoiceCount,
            creditNoteCount = creditNoteCount,
            expenseCount = expenseCount,
            monthlyRows = monthlyRows
        )
    }

    fun buildCsvContent(
        summary: AnnualPnlSummary,
        businessProfile: BusinessProfile = BusinessProfile()
    ): String {
        val sb = StringBuilder(UTF8_BOM)
        sb.appendLine(
            listOf(
                "Annual Profit & Loss Report",
                businessProfile.legalName,
                "VAT ${businessProfile.vatNumber}",
                summary.year.toString(),
                businessProfile.currency
            ).joinToString(",") { InvoiceCsvExporter.escapeCsvField(it) }
        )
        sb.appendLine(CSV_HEADER.joinToString(",") { InvoiceCsvExporter.escapeCsvField(it) })
        for (row in summary.monthlyRows) {
            val cols = listOf(
                summary.year.toString(),
                row.monthLabel,
                formatDec(row.grossRevenue),
                formatDec(row.creditNotes),
                formatDec(row.netRevenue),
                formatDec(row.expensesNet),
                formatDec(row.netProfit),
                formatDec(row.outputVat),
                formatDec(row.inputVat),
                formatDec(row.netVat)
            )
            sb.appendLine(cols.joinToString(",") { InvoiceCsvExporter.escapeCsvField(it) })
        }
        val totals = listOf(
            summary.year.toString(),
            "TOTAL",
            formatDec(summary.grossRevenue),
            formatDec(summary.creditNotesTotal),
            formatDec(summary.netRevenue),
            formatDec(summary.expensesNetTotal),
            formatDec(summary.netProfit),
            formatDec(summary.outputVatTotal),
            formatDec(summary.inputVatTotal),
            formatDec(summary.netVatDue)
        )
        sb.appendLine(totals.joinToString(",") { InvoiceCsvExporter.escapeCsvField(it) })
        return sb.toString()
    }

    fun generatePdf(
        context: Context,
        summary: AnnualPnlSummary,
        businessProfile: BusinessProfile = BusinessProfile()
    ): File {
        val outputDir = File(context.cacheDir, "exported_invoices").apply { if (!exists()) mkdirs() }
        val file = File(outputDir, "Annual_PnL_${summary.year}.pdf")

        try {
            val pdfDocument = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas = page.canvas
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val left = 36f
            val right = 559f
            var y = 48f

            // Header bar
            paint.color = Color.parseColor("#FF6200")
            canvas.drawRect(0f, 0f, 595f, 10f, paint)

            paint.color = Color.parseColor("#1F244B")
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = 20f
            canvas.drawText("Annual Profit & Loss Summary (${summary.year})", left, y, paint)
            y += 20f

            paint.textSize = 11f
            paint.color = Color.DKGRAY
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            canvas.drawText("${businessProfile.legalName}  |  VAT: ${businessProfile.vatNumber}  |  KvK: ${businessProfile.kvkNumber}", left, y, paint)
            y += 18f

            paint.color = Color.parseColor("#E3E6EE")
            canvas.drawLine(left, y, right, y, paint)
            y += 20f

            fun drawKvRow(label: String, value: String, bold: Boolean = false, accentColor: Int = Color.parseColor("#1F244B")) {
                paint.color = if (bold) accentColor else Color.DKGRAY
                paint.typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
                paint.textSize = if (bold) 12.5f else 11f
                canvas.drawText(label, left, y, paint)
                val valW = paint.measureText(value)
                canvas.drawText(value, right - valW, y, paint)
                y += 18f
            }

            val cur = businessProfile.currency
            drawKvRow("Invoices / Credit Notes / Expenses", "${summary.invoiceCount} / ${summary.creditNoteCount} / ${summary.expenseCount}")
            y += 4f
            drawKvRow("Gross Revenue (Excl. VAT)", Formatters.formatCurrency(summary.grossRevenue, cur))
            drawKvRow("Less: Credit Notes (Excl. VAT)", "-${Formatters.formatCurrency(summary.creditNotesTotal, cur)}")
            drawKvRow("Net Revenue", Formatters.formatCurrency(summary.netRevenue, cur), bold = true)
            drawKvRow("Operating Expenses (Excl. VAT)", "-${Formatters.formatCurrency(summary.expensesNetTotal, cur)}")
            paint.color = Color.parseColor("#E3E6EE")
            canvas.drawLine(left, y - 8f, right, y - 8f, paint)
            val profitColor = if (summary.netProfit >= 0.0) Color.parseColor("#059669") else Color.parseColor("#DC2626")
            drawKvRow("Net Profit (${String.format(Locale.US, "%.1f%%", summary.profitMarginPercent)} margin)", Formatters.formatCurrency(summary.netProfit, cur), bold = true, accentColor = profitColor)
            y += 6f
            drawKvRow("Output VAT / Input VAT", "${Formatters.formatCurrency(summary.outputVatTotal, cur)} / ${Formatters.formatCurrency(summary.inputVatTotal, cur)}")
            val vatLabel = if (summary.netVatDue >= 0.0) "Net VAT Payable" else "Net VAT Reclaimable"
            drawKvRow(vatLabel, Formatters.formatCurrency(abs(summary.netVatDue), cur), bold = true, accentColor = Color.parseColor("#FF6200"))

            y += 22f
            paint.color = Color.parseColor("#1F244B")
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = 12f
            canvas.drawText("Monthly Breakdown", left, y, paint)
            y += 18f

            paint.textSize = 9.5f
            canvas.drawText("Month", left, y, paint)
            canvas.drawText("Net Revenue", 120f, y, paint)
            canvas.drawText("Expenses", 225f, y, paint)
            canvas.drawText("Net Profit", 325f, y, paint)
            canvas.drawText("Net VAT", 445f, y, paint)
            y += 8f
            paint.color = Color.parseColor("#E3E6EE")
            canvas.drawLine(left, y, right, y, paint)
            y += 14f

            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            for (row in summary.monthlyRows) {
                paint.color = Color.DKGRAY
                canvas.drawText(row.monthLabel, left, y, paint)
                canvas.drawText(Formatters.formatCurrency(row.netRevenue, cur), 120f, y, paint)
                canvas.drawText(Formatters.formatCurrency(row.expensesNet, cur), 225f, y, paint)
                paint.color = if (row.netProfit >= 0.0) Color.parseColor("#059669") else Color.parseColor("#DC2626")
                canvas.drawText(Formatters.formatCurrency(row.netProfit, cur), 325f, y, paint)
                paint.color = Color.DKGRAY
                canvas.drawText(Formatters.formatCurrency(row.netVat, cur), 445f, y, paint)
                y += 18f
            }

            paint.textSize = 9f
            paint.color = Color.GRAY
            canvas.drawText(
                "Excludes drafts & quotes. Generated by Oistars Billings for annual accounting review.",
                left,
                805f,
                paint
            )

            pdfDocument.finishPage(page)
            FileOutputStream(file).use { pdfDocument.writeTo(it) }
            pdfDocument.close()
        } catch (_: IllegalStateException) {
            val fallback = buildString {
                appendLine("%PDF-1.4")
                appendLine("1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj")
                appendLine("2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj")
                appendLine("3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R >> endobj")
                val body = "BT /F1 14 Tf 50 780 Td (Annual P&L ${summary.year} - ${businessProfile.legalName} - Net Revenue: ${formatDec(summary.netRevenue)} - Expenses: ${formatDec(summary.expensesNetTotal)} - Net Profit: ${formatDec(summary.netProfit)}) Tj ET"
                appendLine("4 0 obj << /Length ${body.length} >> stream\n$body\nendstream endobj")
                appendLine("%%EOF")
            }
            file.writeText(fallback, Charsets.UTF_8)
        }
        return file
    }

    fun exportAndShareCsv(
        context: Context,
        summary: AnnualPnlSummary,
        businessProfile: BusinessProfile = BusinessProfile()
    ) {
        try {
            val dir = File(context.cacheDir, "exported_invoices").apply { if (!exists()) mkdirs() }
            val file = File(dir, "Annual_PnL_${summary.year}.csv")
            file.writeText(buildCsvContent(summary, businessProfile), Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Annual P&L CSV (${summary.year})")
                putExtra(Intent.EXTRA_TEXT, "Annual Profit & Loss CSV report for ${businessProfile.legalName} (${summary.year}).")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Annual P&L CSV").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            Toast.makeText(context, "Exported ${summary.year} P&L CSV", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error exporting P&L CSV: ${e.localizedMessage ?: "Error"}", Toast.LENGTH_LONG).show()
        }
    }

    fun exportAndSharePdf(
        context: Context,
        summary: AnnualPnlSummary,
        businessProfile: BusinessProfile = BusinessProfile()
    ) {
        try {
            val pdfFile = generatePdf(context, summary, businessProfile)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Annual P&L PDF (${summary.year})")
                putExtra(Intent.EXTRA_TEXT, "Annual Profit & Loss summary PDF for ${businessProfile.legalName} (${summary.year}).")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Annual P&L PDF").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            Toast.makeText(context, "Exported ${summary.year} P&L PDF", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error exporting P&L PDF: ${e.localizedMessage ?: "Error"}", Toast.LENGTH_LONG).show()
        }
    }

    private fun formatDec(v: Double): String = String.format(Locale.US, "%.2f", v)
}

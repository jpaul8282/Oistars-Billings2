package com.example.util

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.local.ExpenseEntity
import com.example.data.local.InvoiceEntity
import com.example.data.model.BusinessProfile
import com.example.data.model.InvoiceStatus
import java.io.File
import java.util.Calendar
import java.util.Locale

data class VatRateBreakdown(
    val ratePercent: Double,
    val netBase: Double,
    val vatAmount: Double
)

data class QuarterlyVatSummary(
    val year: Int,
    val quarter: Int,
    val invoiceCount: Int,
    val paidCount: Int,
    val netTaxableTotal: Double,
    val vatTotal: Double,
    val grossTotal: Double,
    val rateBreakdowns: List<VatRateBreakdown>,
    val creditNoteCount: Int = 0,
    val expenseCount: Int = 0,
    val inputNetTotal: Double = 0.0,
    val inputVatTotal: Double = 0.0,
    val inputGrossTotal: Double = 0.0,
    val netVatDue: Double = vatTotal - inputVatTotal
) {
    val quarterLabel: String get() = "Q$quarter $year"
}

/**
 * Calculates quarterly VAT (Dutch BTW-aangifte) totals from finalized invoices,
 * credit notes (reducing output VAT), and recorded business expenses (input VAT / voorbelasting),
 * and exports formula-safe RFC-4180 CSV reports via FileProvider.
 */
object VatSummaryCalculator {

    private const val UTF8_BOM = "\uFEFF"

    fun computeQuarterSummary(
        invoices: List<InvoiceEntity>,
        year: Int,
        quarter: Int
    ): QuarterlyVatSummary = computeQuarterSummary(
        invoices = invoices,
        expenses = emptyList(),
        year = year,
        quarter = quarter
    )

    fun computeQuarterSummary(
        invoices: List<InvoiceEntity>,
        expenses: List<ExpenseEntity>,
        year: Int,
        quarter: Int
    ): QuarterlyVatSummary {
        val matchingInvoices = invoices.filter { inv ->
            inv.invoiceStatus != InvoiceStatus.DRAFT &&
                inv.invoiceStatus != InvoiceStatus.QUOTE &&
                isInvoiceInQuarter(inv.issueDate, year, quarter)
        }

        val matchingExpenses = expenses.filter { exp ->
            isInvoiceInQuarter(exp.expenseDate, year, quarter)
        }

        val rateBuckets = sortedMapOf<Double, Pair<Double, Double>>()
        for (inv in matchingInvoices) {
            val isCreditNote = inv.invoiceStatus == InvoiceStatus.CREDIT_NOTE
            val items = inv.items
            if (items.isNotEmpty()) {
                for (item in items) {
                    val key = item.taxRate
                    val prev = rateBuckets[key] ?: (0.0 to 0.0)
                    val rawNet = item.subtotal - item.discountAmount
                    val signedNet = if (isCreditNote && rawNet > 0.0) -rawNet else rawNet
                    val signedTax = if (isCreditNote && item.taxAmount > 0.0) -item.taxAmount else item.taxAmount
                    rateBuckets[key] = (prev.first + signedNet) to (prev.second + signedTax)
                }
            } else if (inv.taxTotal != 0.0 || inv.subtotal != 0.0) {
                val rawNet = inv.subtotal - inv.discountTotal
                val signedNet = if (isCreditNote && rawNet > 0.0) -rawNet else rawNet
                val signedTax = if (isCreditNote && inv.taxTotal > 0.0) -inv.taxTotal else inv.taxTotal
                val absNet = kotlin.math.abs(signedNet)
                val absTax = kotlin.math.abs(signedTax)
                val inferredRate = if (absNet > 0.0) kotlin.math.round((absTax / absNet) * 100.0) else 0.0
                val prev = rateBuckets[inferredRate] ?: (0.0 to 0.0)
                rateBuckets[inferredRate] = (prev.first + signedNet) to (prev.second + signedTax)
            }
        }

        val breakdowns = rateBuckets.entries.sortedByDescending { it.key }.map { (rate, totals) ->
            VatRateBreakdown(ratePercent = rate, netBase = totals.first, vatAmount = totals.second)
        }

        val netTaxableTotal = matchingInvoices.sumOf { inv ->
            val rawNet = inv.subtotal - inv.discountTotal
            if (inv.invoiceStatus == InvoiceStatus.CREDIT_NOTE && rawNet > 0.0) -rawNet else rawNet
        }
        val outputVatTotal = matchingInvoices.sumOf { inv ->
            if (inv.invoiceStatus == InvoiceStatus.CREDIT_NOTE && inv.taxTotal > 0.0) -inv.taxTotal else inv.taxTotal
        }
        val grossTotal = matchingInvoices.sumOf { inv ->
            if (inv.invoiceStatus == InvoiceStatus.CREDIT_NOTE && inv.totalAmount > 0.0) -inv.totalAmount else inv.totalAmount
        }

        val inputNetTotal = matchingExpenses.sumOf { it.netAmount }
        val inputVatTotal = matchingExpenses.sumOf { it.vatAmount }
        val inputGrossTotal = matchingExpenses.sumOf { it.grossAmount }
        val netVatDue = outputVatTotal - inputVatTotal

        return QuarterlyVatSummary(
            year = year,
            quarter = quarter,
            invoiceCount = matchingInvoices.count { it.invoiceStatus != InvoiceStatus.CREDIT_NOTE },
            paidCount = matchingInvoices.count { it.invoiceStatus == InvoiceStatus.PAID },
            netTaxableTotal = netTaxableTotal,
            vatTotal = outputVatTotal,
            grossTotal = grossTotal,
            rateBreakdowns = breakdowns,
            creditNoteCount = matchingInvoices.count { it.invoiceStatus == InvoiceStatus.CREDIT_NOTE },
            expenseCount = matchingExpenses.size,
            inputNetTotal = inputNetTotal,
            inputVatTotal = inputVatTotal,
            inputGrossTotal = inputGrossTotal,
            netVatDue = netVatDue
        )
    }

    fun isInvoiceInQuarter(timestampMs: Long, year: Int, quarter: Int): Boolean {
        val cal = Calendar.getInstance().apply { timeInMillis = timestampMs }
        val invYear = cal.get(Calendar.YEAR)
        val invQuarter = (cal.get(Calendar.MONTH) / 3) + 1
        return invYear == year && invQuarter == quarter
    }

    fun currentYearAndQuarter(nowMs: Long = System.currentTimeMillis()): Pair<Int, Int> {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        return cal.get(Calendar.YEAR) to ((cal.get(Calendar.MONTH) / 3) + 1)
    }

    fun buildVatCsv(
        summary: QuarterlyVatSummary,
        businessProfile: BusinessProfile = BusinessProfile()
    ): String {
        val sb = StringBuilder(UTF8_BOM)
        val header = listOf(
            "Period",
            "Issuer Legal Name",
            "VAT Number",
            "KvK Number",
            "Invoices Included",
            "Paid Invoices",
            "VAT Rate (%)",
            "Net Taxable Base",
            "VAT Amount",
            "Gross Total",
            "Currency"
        )
        sb.appendLine(header.joinToString(",") { InvoiceCsvExporter.escapeCsvField(it) })

        if (summary.rateBreakdowns.isEmpty()) {
            val row = listOf(
                summary.quarterLabel,
                businessProfile.legalName,
                businessProfile.vatNumber,
                businessProfile.kvkNumber,
                summary.invoiceCount.toString(),
                summary.paidCount.toString(),
                "0.0",
                formatDec(0.0),
                formatDec(0.0),
                formatDec(0.0),
                businessProfile.currency
            )
            sb.appendLine(row.joinToString(",") { InvoiceCsvExporter.escapeCsvField(it) })
        } else {
            for (b in summary.rateBreakdowns) {
                val row = listOf(
                    summary.quarterLabel,
                    businessProfile.legalName,
                    businessProfile.vatNumber,
                    businessProfile.kvkNumber,
                    summary.invoiceCount.toString(),
                    summary.paidCount.toString(),
                    String.format(Locale.US, "%.1f", b.ratePercent),
                    formatDec(b.netBase),
                    formatDec(b.vatAmount),
                    formatDec(b.netBase + b.vatAmount),
                    businessProfile.currency
                )
                sb.appendLine(row.joinToString(",") { InvoiceCsvExporter.escapeCsvField(it) })
            }
            val totalRow = listOf(
                "${summary.quarterLabel} TOTAL",
                businessProfile.legalName,
                businessProfile.vatNumber,
                businessProfile.kvkNumber,
                summary.invoiceCount.toString(),
                summary.paidCount.toString(),
                "ALL",
                formatDec(summary.netTaxableTotal),
                formatDec(summary.vatTotal),
                formatDec(summary.grossTotal),
                businessProfile.currency
            )
            sb.appendLine(totalRow.joinToString(",") { InvoiceCsvExporter.escapeCsvField(it) })
        }

        if (summary.expenseCount > 0 || summary.inputVatTotal > 0.0 || summary.creditNoteCount > 0) {
            val inputRow = listOf(
                "${summary.quarterLabel} INPUT VAT (EXPENSES)",
                businessProfile.legalName,
                businessProfile.vatNumber,
                businessProfile.kvkNumber,
                summary.expenseCount.toString(),
                summary.creditNoteCount.toString(),
                "DEDUCTIBLE",
                formatDec(summary.inputNetTotal),
                formatDec(-summary.inputVatTotal),
                formatDec(summary.inputGrossTotal),
                businessProfile.currency
            )
            sb.appendLine(inputRow.joinToString(",") { InvoiceCsvExporter.escapeCsvField(it) })

            val netRow = listOf(
                "${summary.quarterLabel} NET VAT DUE",
                businessProfile.legalName,
                businessProfile.vatNumber,
                businessProfile.kvkNumber,
                summary.invoiceCount.toString(),
                summary.paidCount.toString(),
                "NET",
                formatDec(summary.netTaxableTotal - summary.inputNetTotal),
                formatDec(summary.netVatDue),
                formatDec(summary.grossTotal - summary.inputGrossTotal),
                businessProfile.currency
            )
            sb.appendLine(netRow.joinToString(",") { InvoiceCsvExporter.escapeCsvField(it) })
        }
        return sb.toString()
    }

    fun exportAndShareVatCsv(
        context: Context,
        summary: QuarterlyVatSummary,
        businessProfile: BusinessProfile = BusinessProfile()
    ) {
        try {
            val outputDir = File(context.cacheDir, "exported_invoices").apply { if (!exists()) mkdirs() }
            val file = File(outputDir, "VAT_Report_${summary.year}_Q${summary.quarter}.csv")
            file.writeText(buildVatCsv(summary, businessProfile), Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "VAT / BTW Summary ${summary.quarterLabel}")
                putExtra(Intent.EXTRA_TEXT, "Quarterly VAT report for ${businessProfile.legalName} (${summary.quarterLabel}).")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Export VAT Report CSV").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            Toast.makeText(context, "Exported ${summary.quarterLabel} VAT CSV", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error exporting VAT CSV: ${e.localizedMessage ?: "Error"}", Toast.LENGTH_LONG).show()
        }
    }

    private fun formatDec(value: Double): String = String.format(Locale.US, "%.2f", value)
}

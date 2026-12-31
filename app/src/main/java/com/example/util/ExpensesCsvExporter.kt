package com.example.util

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.local.ExpenseEntity
import com.example.data.model.BusinessProfile
import com.example.ui.components.Formatters
import java.io.File
import java.util.Locale

/**
 * Generates RFC-4180 formula-safe UTF-8 CSV exports for business expense ledgers & deductible input VAT.
 */
object ExpensesCsvExporter {

    private const val UTF8_BOM = "\uFEFF"

    private val HEADER = listOf(
        "Expense ID",
        "Vendor",
        "Category",
        "Description",
        "Expense Date",
        "Currency",
        "Net Amount",
        "VAT Rate (%)",
        "VAT Amount (Deductible)",
        "Gross Amount",
        "Receipt Ref",
        "Notes",
        "Business Legal Name",
        "Business VAT"
    )

    fun buildCsvContent(
        expenses: List<ExpenseEntity>,
        businessProfile: BusinessProfile = BusinessProfile()
    ): String {
        val sb = StringBuilder(UTF8_BOM)
        sb.appendLine(HEADER.joinToString(",") { InvoiceCsvExporter.escapeCsvField(it) })
        for (exp in expenses) {
            val row = listOf(
                exp.id,
                exp.vendorName,
                exp.expenseCategory.label,
                exp.description,
                Formatters.formatDate(exp.expenseDate),
                exp.currency.ifBlank { businessProfile.currency },
                formatDec(exp.netAmount),
                String.format(Locale.US, "%.1f", exp.vatRate),
                formatDec(exp.vatAmount),
                formatDec(exp.grossAmount),
                exp.receiptRef,
                exp.notes,
                businessProfile.legalName,
                businessProfile.vatNumber
            )
            sb.appendLine(row.joinToString(",") { InvoiceCsvExporter.escapeCsvField(it) })
        }
        return sb.toString()
    }

    fun exportAndShareCsv(
        context: Context,
        expenses: List<ExpenseEntity>,
        businessProfile: BusinessProfile = BusinessProfile()
    ) {
        if (expenses.isEmpty()) {
            Toast.makeText(context, "No expenses to export", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val dir = File(context.cacheDir, "exported_invoices").apply { if (!exists()) mkdirs() }
            val file = File(dir, "Oistars_Expenses.csv")
            file.writeText(buildCsvContent(expenses, businessProfile), Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Oistars Expenses CSV (${expenses.size} entries)")
                putExtra(Intent.EXTRA_TEXT, "Attached are ${expenses.size} recorded business expenses from ${businessProfile.legalName}.")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Export Expenses CSV").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            Toast.makeText(context, "Exported ${expenses.size} expense(s) to CSV", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error exporting expenses CSV: ${e.localizedMessage ?: "Error"}", Toast.LENGTH_LONG).show()
        }
    }

    private fun formatDec(v: Double): String = String.format(Locale.US, "%.2f", v)
}

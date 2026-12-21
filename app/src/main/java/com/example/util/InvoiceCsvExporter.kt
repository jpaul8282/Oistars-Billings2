package com.example.util

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.local.InvoiceEntity
import com.example.data.model.BusinessProfile
import com.example.ui.components.Formatters
import java.io.File
import java.util.Locale

/**
 * Generates RFC-4180 compliant UTF-8 CSV exports (with UTF-8 BOM for Excel compatibility
 * and spreadsheet formula-injection neutralization) for single invoices or filtered ledgers.
 */
object InvoiceCsvExporter {

    private const val UTF8_BOM = "\uFEFF"

    private val CSV_HEADER = listOf(
        "Invoice ID",
        "Client Name",
        "Client Email",
        "Status",
        "Issue Date",
        "Due Date",
        "Currency",
        "Subtotal",
        "Tax Total",
        "Discount Total",
        "Total Amount",
        "Amount Paid",
        "Balance Due",
        "Payment Terms",
        "Notes",
        "Issuer Legal Name",
        "Issuer VAT",
        "Issuer KvK",
        "Beneficiary",
        "Bank",
        "IBAN",
        "BIC"
    )

    fun buildCsvContent(
        invoices: List<InvoiceEntity>,
        businessProfile: BusinessProfile = BusinessProfile()
    ): String {
        val sb = StringBuilder(UTF8_BOM)
        sb.appendLine(CSV_HEADER.joinToString(",") { escapeCsvField(it) })

        for (invoice in invoices) {
            val row = listOf(
                invoice.id,
                invoice.clientName,
                invoice.clientEmail,
                invoice.invoiceStatus.label,
                Formatters.formatDate(invoice.issueDate),
                Formatters.formatDate(invoice.dueDate),
                invoice.currency.ifBlank { businessProfile.currency },
                formatDecimal(invoice.subtotal),
                formatDecimal(invoice.taxTotal),
                formatDecimal(invoice.discountTotal),
                formatDecimal(invoice.totalAmount),
                formatDecimal(invoice.amountPaid),
                formatDecimal(invoice.balanceDue),
                invoice.paymentTerms,
                invoice.notes,
                businessProfile.legalName,
                businessProfile.vatNumber,
                businessProfile.kvkNumber,
                businessProfile.billingOwnerName,
                businessProfile.bankName,
                businessProfile.normalizedIban,
                businessProfile.normalizedBic
            )
            sb.appendLine(row.joinToString(",") { escapeCsvField(it) })
        }

        return sb.toString()
    }

    /**
     * Neutralizes spreadsheet formula injection (CWE-1236) and applies RFC-4180 quoting.
     */
    internal fun escapeCsvField(raw: String): String {
        val sanitized = if (raw.isNotEmpty() && raw[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            "'$raw"
        } else {
            raw
        }
        val needsQuoting = sanitized.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuoting) {
            "\"${sanitized.replace("\"", "\"\"")}\""
        } else {
            sanitized
        }
    }

    private fun formatDecimal(amount: Double): String =
        String.format(Locale.US, "%.2f", amount)

    fun generateCsvFile(
        context: Context,
        invoices: List<InvoiceEntity>,
        fileNamePrefix: String = "Oistars_Invoices",
        businessProfile: BusinessProfile = BusinessProfile()
    ): File {
        val outputDir = File(context.cacheDir, "exported_invoices")
        if (!outputDir.exists()) {
            outputDir.mkdirs()
        }
        val safePrefix = fileNamePrefix.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val outputFile = File(outputDir, "$safePrefix.csv")
        outputFile.writeText(buildCsvContent(invoices, businessProfile), Charsets.UTF_8)
        return outputFile
    }

    fun exportAndShareCsv(
        context: Context,
        invoices: List<InvoiceEntity>,
        fileNamePrefix: String = "Oistars_Invoices",
        businessProfile: BusinessProfile = BusinessProfile()
    ) {
        if (invoices.isEmpty()) {
            Toast.makeText(context, "No invoices to export", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val csvFile = generateCsvFile(context, invoices, fileNamePrefix, businessProfile)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                csvFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(
                    Intent.EXTRA_SUBJECT,
                    if (invoices.size == 1) "Invoice CSV #${invoices.first().id}"
                    else "Oistars Invoices Export (${invoices.size} invoices)"
                )
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Attached is the CSV export for ${invoices.size} invoice(s) from ${businessProfile.legalName}."
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Export Invoices CSV")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            Toast.makeText(context, "Exported ${invoices.size} invoice(s) to CSV", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error exporting CSV: ${e.localizedMessage ?: "Unknown error"}", Toast.LENGTH_LONG).show()
        }
    }
}

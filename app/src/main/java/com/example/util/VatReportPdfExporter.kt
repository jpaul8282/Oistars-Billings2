package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.model.BusinessProfile
import com.example.ui.components.Formatters
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * Generates an A4 PDF Quarterly VAT / BTW Return Summary report from [QuarterlyVatSummary].
 */
object VatReportPdfExporter {

    fun generateVatReportPdf(
        context: Context,
        summary: QuarterlyVatSummary,
        businessProfile: BusinessProfile = BusinessProfile()
    ): File {
        val outputDir = File(context.cacheDir, "exported_invoices").apply { if (!exists()) mkdirs() }
        val file = File(outputDir, "VAT_Return_${summary.year}_Q${summary.quarter}.pdf")

        try {
            val pdfDocument = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas = page.canvas
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val left = 40f
            val right = 555f
            var y = 52f

            paint.color = Color.parseColor("#FF6200")
            canvas.drawRect(0f, 0f, 595f, 10f, paint)

            paint.color = Color.parseColor("#1F244B")
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = 20f
            canvas.drawText("Quarterly VAT / BTW Return Summary", left, y, paint)
            y += 22f

            paint.textSize = 12f
            paint.color = Color.DKGRAY
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            canvas.drawText("${businessProfile.legalName}  •  Period: ${summary.quarterLabel}", left, y, paint)
            y += 16f
            canvas.drawText("VAT: ${businessProfile.vatNumber}  |  KvK: ${businessProfile.kvkNumber}", left, y, paint)
            y += 24f

            paint.color = Color.parseColor("#E3E6EE")
            canvas.drawLine(left, y, right, y, paint)
            y += 24f

            fun drawKvRow(label: String, value: String, bold: Boolean = false, accentColor: Int = Color.parseColor("#1F244B")) {
                paint.color = if (bold) accentColor else Color.DKGRAY
                paint.typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
                paint.textSize = if (bold) 13f else 11.5f
                canvas.drawText(label, left, y, paint)
                val valW = paint.measureText(value)
                canvas.drawText(value, right - valW, y, paint)
                y += 22f
            }

            drawKvRow("Finalized Invoices / Paid", "${summary.invoiceCount} / ${summary.paidCount}")
            drawKvRow("Credit Notes / Expenses Included", "${summary.creditNoteCount} / ${summary.expenseCount}")
            y += 6f
            drawKvRow("Net Taxable Sales Base", Formatters.formatCurrency(summary.netTaxableTotal, businessProfile.currency))
            drawKvRow("Output VAT (Verschuldigde BTW)", Formatters.formatCurrency(summary.vatTotal, businessProfile.currency), bold = true)
            drawKvRow("Input VAT Deductible (Voorbelasting)", "-${Formatters.formatCurrency(summary.inputVatTotal, businessProfile.currency)}")
            y += 6f
            paint.color = Color.parseColor("#E3E6EE")
            canvas.drawLine(left, y - 10f, right, y - 10f, paint)
            val netLabel = if (summary.netVatDue >= 0.0) "Net VAT Payable" else "Net VAT Reclaimable"
            val netColor = if (summary.netVatDue >= 0.0) Color.parseColor("#FF6200") else Color.parseColor("#059669")
            drawKvRow(netLabel, Formatters.formatCurrency(kotlin.math.abs(summary.netVatDue), businessProfile.currency), bold = true, accentColor = netColor)

            y += 20f
            paint.color = Color.parseColor("#1F244B")
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = 13f
            canvas.drawText("Breakdown by VAT Rate", left, y, paint)
            y += 18f

            paint.textSize = 11f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("Rate", left, y, paint)
            canvas.drawText("Net Base", 240f, y, paint)
            canvas.drawText("VAT Amount", 430f, y, paint)
            y += 16f

            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            paint.color = Color.DKGRAY
            if (summary.rateBreakdowns.isEmpty()) {
                canvas.drawText("No taxable invoice lines recorded for this period.", left, y, paint)
            } else {
                for (b in summary.rateBreakdowns) {
                    canvas.drawText(String.format(Locale.US, "%.1f%%", b.ratePercent), left, y, paint)
                    canvas.drawText(Formatters.formatCurrency(b.netBase, businessProfile.currency), 240f, y, paint)
                    canvas.drawText(Formatters.formatCurrency(b.vatAmount, businessProfile.currency), 430f, y, paint)
                    y += 18f
                }
            }

            paint.textSize = 9.5f
            paint.color = Color.GRAY
            canvas.drawText(
                "Excludes drafts & quotes. Generated by Oistars Billings for accounting review.",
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
                val body = "BT /F1 14 Tf 50 780 Td (VAT Return ${summary.quarterLabel} - ${businessProfile.legalName} - Output: ${summary.vatTotal} - Input: ${summary.inputVatTotal} - Net: ${summary.netVatDue}) Tj ET"
                appendLine("4 0 obj << /Length ${body.length} >> stream\n$body\nendstream endobj")
                appendLine("%%EOF")
            }
            file.writeText(fallback, Charsets.UTF_8)
        }
        return file
    }

    fun exportAndShareVatPdf(
        context: Context,
        summary: QuarterlyVatSummary,
        businessProfile: BusinessProfile = BusinessProfile()
    ) {
        try {
            val pdfFile = generateVatReportPdf(context, summary, businessProfile)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "VAT / BTW Return ${summary.quarterLabel}")
                putExtra(Intent.EXTRA_TEXT, "Quarterly VAT / BTW return summary for ${businessProfile.legalName} (${summary.quarterLabel}).")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Share VAT Report PDF").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            Toast.makeText(context, "Exported ${summary.quarterLabel} VAT PDF", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error exporting VAT PDF: ${e.localizedMessage ?: "Error"}", Toast.LENGTH_LONG).show()
        }
    }
}

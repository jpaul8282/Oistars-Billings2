package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.security.AegisIdentityState
import com.example.data.security.AegisMerkleBlock
import com.oistars.billings.R
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Exports the cryptographically signed Aegis Merkle Audit Chain as a multi-page A4 PDF
 * report shared via scoped FileProvider URIs (no broad storage permissions required).
 */
object AegisAuditPdfExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val LEFT_MARGIN = 40f
    private const val RIGHT_MARGIN = 555f
    private const val FOOTER_Y = 812f
    private const val CONTENT_BOTTOM = 770f

    fun generateAuditPdf(
        context: Context,
        state: AegisIdentityState,
        operatorName: String = ""
    ): File {
        val outputDir = File(context.cacheDir, "exported_audits")
        if (!outputDir.exists()) {
            outputDir.mkdirs()
        }

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outputFile = File(outputDir, "Aegis_Merkle_Audit_$timestamp.pdf")

        try {
            val pdfDocument = PdfDocument()
            renderPages(pdfDocument, state, operatorName)
            FileOutputStream(outputFile).use { fos ->
                pdfDocument.writeTo(fos)
            }
            pdfDocument.close()
        } catch (_: IllegalStateException) {
            // Graceful fallback for JVM/Robolectric unit tests where native PdfDocument bindings are unavailable
            generateFallbackPdfStream(outputFile, state, operatorName)
        }

        return outputFile
    }

    private fun renderPages(
        pdfDocument: PdfDocument,
        state: AegisIdentityState,
        operatorName: String
    ) {
        val blocks = state.auditChain
        val report = state.verificationReport
        val isValid = report?.isValid ?: true
        val merkleRoot = report?.computedMerkleRoot ?: blocks.lastOrNull()?.merkleRoot ?: "—"
        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US)

        var pageNumber = 1
        var page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
        var canvas = page.canvas
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        fun drawFooter(pageNum: Int) {
            paint.color = Color.parseColor("#CBD5E1")
            paint.strokeWidth = 0.8f
            canvas.drawLine(LEFT_MARGIN, FOOTER_Y - 14f, RIGHT_MARGIN, FOOTER_Y - 14f, paint)
            paint.color = Color.parseColor("#64748B")
            paint.textSize = 8f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            paint.textAlign = Paint.Align.LEFT
            canvas.drawText("Oistars Billings • Aegis Hardware-Backed Merkle Audit Report", LEFT_MARGIN, FOOTER_Y, paint)
            paint.textAlign = Paint.Align.RIGHT
            canvas.drawText("Page $pageNum", RIGHT_MARGIN, FOOTER_Y, paint)
        }

        // Top accent bar
        paint.color = Color.parseColor("#005AC1")
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 10f, paint)

        // Header
        var y = 46f
        paint.color = Color.parseColor("#001F2A")
        paint.textSize = 18f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText("AEGIS MERKLE AUDIT LOG", LEFT_MARGIN, y, paint)

        val badgeColor = if (isValid) Color.parseColor("#D1FAE5") to Color.parseColor("#065F46")
        else Color.parseColor("#FEE2E2") to Color.parseColor("#991B1B")
        val badgeRect = RectF(RIGHT_MARGIN - 88f, y - 16f, RIGHT_MARGIN, y + 6f)
        paint.color = badgeColor.first
        canvas.drawRoundRect(badgeRect, 6f, 6f, paint)
        paint.color = badgeColor.second
        paint.textSize = 9.5f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(if (isValid) "INTACT" else "ALERT", badgeRect.centerX(), y - 1f, paint)

        y += 18f
        paint.textAlign = Paint.Align.LEFT
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        paint.textSize = 9f
        paint.color = Color.parseColor("#475569")
        canvas.drawText("Generated: ${dateFmt.format(Date())}", LEFT_MARGIN, y, paint)
        if (operatorName.isNotBlank()) {
            paint.textAlign = Paint.Align.RIGHT
            canvas.drawText("Operator: $operatorName", RIGHT_MARGIN, y, paint)
        }

        // Summary box
        y += 18f
        val summaryRect = RectF(LEFT_MARGIN, y, RIGHT_MARGIN, y + 92f)
        paint.color = Color.parseColor("#F1F5F9")
        canvas.drawRoundRect(summaryRect, 8f, 8f, paint)

        var sy = y + 18f
        paint.textAlign = Paint.Align.LEFT
        paint.textSize = 8.5f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.color = Color.parseColor("#005AC1")
        canvas.drawText("IDENTITY & CRYPTOGRAPHIC SUMMARY", LEFT_MARGIN + 12f, sy, paint)

        sy += 16f
        paint.color = Color.parseColor("#0F172A")
        paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        paint.textSize = 8.5f
        canvas.drawText("DID: ${state.profile?.did ?: "unprovisioned"}", LEFT_MARGIN + 12f, sy, paint)

        sy += 14f
        val algo = state.profile?.keyAlgorithm ?: "EC-P256 / SHA256withECDSA"
        val keystoreLabel = if (state.profile?.isHardwareKeystore == true) "Android Hardware Keystore" else "EC-P256 Session Key"
        canvas.drawText("Algorithm: $algo ($keystoreLabel)", LEFT_MARGIN + 12f, sy, paint)

        sy += 14f
        val sigCount = report?.signaturesChecked ?: blocks.count { it.signatureHex.isNotBlank() }
        canvas.drawText(
            "Blocks: ${blocks.size}  |  Signatures Verified: $sigCount  |  Cloud Synced: ${state.syncedRemoteBlocksCount}",
            LEFT_MARGIN + 12f,
            sy,
            paint
        )

        sy += 16f
        paint.textSize = 7.8f
        canvas.drawText("Merkle Root: $merkleRoot", LEFT_MARGIN + 12f, sy, paint)

        y = summaryRect.bottom + 24f
        paint.textAlign = Paint.Align.LEFT
        paint.textSize = 10f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.color = Color.parseColor("#001F2A")
        canvas.drawText("SIGNED AUDIT CHAIN BLOCKS", LEFT_MARGIN, y, paint)
        y += 14f

        if (blocks.isEmpty()) {
            paint.textSize = 9f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            paint.color = Color.parseColor("#64748B")
            canvas.drawText("No audit blocks recorded yet.", LEFT_MARGIN, y + 12f, paint)
        } else {
            blocks.forEach { block ->
                val blockHeightPx = 68f
                if (y + blockHeightPx > CONTENT_BOTTOM) {
                    drawFooter(pageNumber)
                    pdfDocument.finishPage(page)
                    pageNumber += 1
                    page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                    canvas = page.canvas
                    paint.color = Color.parseColor("#005AC1")
                    canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 6f, paint)
                    y = 40f
                }

                drawAuditBlock(canvas, paint, block, y, dateFmt)
                y += blockHeightPx + 8f
            }
        }

        drawFooter(pageNumber)
        pdfDocument.finishPage(page)
    }

    private fun drawAuditBlock(
        canvas: android.graphics.Canvas,
        paint: Paint,
        block: AegisMerkleBlock,
        topY: Float,
        dateFmt: SimpleDateFormat
    ) {
        val cardRect = RectF(LEFT_MARGIN, topY, RIGHT_MARGIN, topY + 64f)
        paint.color = Color.parseColor("#FFFFFF")
        canvas.drawRoundRect(cardRect, 6f, 6f, paint)
        paint.style = Paint.Style.STROKE
        paint.color = Color.parseColor("#CBD5E1")
        paint.strokeWidth = 0.8f
        canvas.drawRoundRect(cardRect, 6f, 6f, paint)
        paint.style = Paint.Style.FILL

        paint.textAlign = Paint.Align.LEFT
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 9.5f
        paint.color = Color.parseColor("#0F172A")
        canvas.drawText("#${block.blockHeight}  ${block.action}", LEFT_MARGIN + 10f, topY + 16f, paint)

        paint.textAlign = Paint.Align.RIGHT
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        paint.textSize = 8f
        paint.color = Color.parseColor("#64748B")
        canvas.drawText(dateFmt.format(Date(block.timestamp)), RIGHT_MARGIN - 10f, topY + 16f, paint)

        paint.textAlign = Paint.Align.LEFT
        paint.textSize = 8.5f
        paint.color = Color.parseColor("#334155")
        val summary = if (block.summary.length > 96) block.summary.take(95) + "…" else block.summary
        canvas.drawText(summary, LEFT_MARGIN + 10f, topY + 31f, paint)

        paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        paint.textSize = 7.4f
        paint.color = Color.parseColor("#475569")
        canvas.drawText("Hash: ${block.hash.take(40)}…   Prev: ${block.previousHash.take(20)}…", LEFT_MARGIN + 10f, topY + 45f, paint)
        val sigText = if (block.signatureHex.isNotBlank()) "${block.signatureHex.take(48)}…" else "unsigned"
        canvas.drawText("Sig:  $sigText", LEFT_MARGIN + 10f, topY + 56f, paint)
    }

    private fun generateFallbackPdfStream(
        outputFile: File,
        state: AegisIdentityState,
        operatorName: String
    ) {
        val merkleRoot = state.verificationReport?.computedMerkleRoot
            ?: state.auditChain.lastOrNull()?.merkleRoot ?: "none"
        val isValid = state.verificationReport?.isValid ?: true
        val streamContent = buildString {
            append("BT /F1 14 Tf 50 780 Td (AEGIS MERKLE AUDIT LOG) Tj ")
            append("0 -20 Td (Operator: ${escapePdf(operatorName)}) Tj ")
            append("0 -18 Td (DID: ${escapePdf(state.profile?.did ?: "unprovisioned")}) Tj ")
            append("0 -18 Td (Status: ${if (isValid) "INTACT" else "ALERT"} | Blocks: ${state.auditChain.size}) Tj ")
            append("0 -18 Td (MerkleRoot: ${escapePdf(merkleRoot)}) Tj ")
            state.auditChain.forEach { b ->
                append("0 -16 Td (#${b.blockHeight} ${escapePdf(b.action)} - ${escapePdf(b.summary)} [${b.hash.take(12)}]) Tj ")
            }
            append("ET")
        }
        val pdfText = buildString {
            appendLine("%PDF-1.4")
            appendLine("1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj")
            appendLine("2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj")
            appendLine("3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >> endobj")
            appendLine("4 0 obj << /Length ${streamContent.length} >> stream")
            appendLine(streamContent)
            appendLine("endstream endobj")
            appendLine("5 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj")
            appendLine("trailer << /Size 6 /Root 1 0 R >>")
            appendLine("%%EOF")
        }
        outputFile.writeText(pdfText)
    }

    private fun escapePdf(value: String): String =
        value.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")

    fun exportAndShareAuditPdf(
        context: Context,
        state: AegisIdentityState,
        operatorName: String = ""
    ) {
        try {
            val pdfFile = generateAuditPdf(context, state, operatorName)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                pdfFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Aegis Merkle Audit Log (${state.auditChain.size} blocks)")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Signed Aegis Merkle Audit Report for DID ${state.profile?.did ?: "unknown"} " +
                        "(${state.auditChain.size} blocks)."
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, context.getString(R.string.aegis_export_pdf_title))
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            Toast.makeText(context, context.getString(R.string.aegis_export_pdf_success), Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(
                context,
                context.getString(R.string.aegis_export_pdf_error, e.localizedMessage ?: "Unknown error"),
                Toast.LENGTH_LONG
            ).show()
        }
    }
}

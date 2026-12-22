package com.example.util

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.data.local.InvoiceEntity
import com.example.data.model.BusinessProfile
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.util.Locale

/**
 * Generates European Payments Council (EPC069-12) SEPA Credit Transfer QR payloads
 * and crisp vector QR matrices for both Jetpack Compose Canvas and A4 PDF invoices.
 */
object SepaQrCodeGenerator {

    private const val MAX_SEPA_AMOUNT = 999_999_999.99

    /**
     * Builds a strict EPC069-12 payload for instant scan-to-pay in European banking apps.
     * Returns null if currency is not EUR, balanceDue <= 0, or IBAN/BIC are invalid.
     */
    fun buildEpcPayload(
        invoice: InvoiceEntity,
        businessProfile: BusinessProfile
    ): String? {
        if (!invoice.currency.equals("EUR", ignoreCase = true)) return null
        val amount = invoice.balanceDue
        if (amount < 0.01 || amount > MAX_SEPA_AMOUNT) return null

        val iban = businessProfile.normalizedIban
        val bic = businessProfile.normalizedBic
        if (!BusinessProfile.isValidIbanFormat(iban) || !BusinessProfile.isValidBicFormat(bic)) {
            return null
        }

        val beneficiary = businessProfile.billingOwnerName
            .replace("\n", " ")
            .trim()
            .take(70)
            .ifBlank { return null }

        val formattedAmount = String.format(Locale.US, "EUR%.2f", amount)
        val unstructuredRef = "Invoice ${invoice.id}"
            .replace("\n", " ")
            .trim()
            .take(140)

        return listOf(
            "BCD",          // Service Tag
            "002",          // Version
            "1",            // Character set: UTF-8
            "SCT",          // Identification: SEPA Credit Transfer
            bic,            // BIC of beneficiary bank
            beneficiary,    // Name of beneficiary
            iban,           // IBAN of beneficiary
            formattedAmount,// Amount in EUR
            "",             // Purpose (optional)
            "",             // Structured remittance reference (optional)
            unstructuredRef,// Unstructured remittance information
            ""              // Information to user (optional)
        ).joinToString("\n")
    }

    /**
     * Encodes any payload into a square ZXing [BitMatrix] (pure Java, Robolectric-safe).
     */
    fun encodeQrMatrix(payload: String, marginModules: Int = 1): BitMatrix {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.MARGIN to marginModules
        )
        return QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 0, 0, hints)
    }

    /**
     * Draws a crisp vector QR code directly onto an Android PDF [Canvas].
     */
    fun drawQrOnPdfCanvas(
        canvas: Canvas,
        matrix: BitMatrix,
        left: Float,
        top: Float,
        sizePx: Float
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawRect(left, top, left + sizePx, top + sizePx, paint)

        paint.color = Color.BLACK
        val modules = matrix.width
        val cell = sizePx / modules.toFloat()
        for (y in 0 until matrix.height) {
            for (x in 0 until modules) {
                if (matrix.get(x, y)) {
                    val rx = left + x * cell
                    val ry = top + y * cell
                    // Slight 0.1f overlap prevents hairline seams in PDF viewers
                    canvas.drawRect(rx, ry, rx + cell + 0.1f, ry + cell + 0.1f, paint)
                }
            }
        }
    }
}

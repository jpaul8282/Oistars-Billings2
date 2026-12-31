package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Stores resized private copies of expense receipt images selected via
 * Android's zero-permission Photo Picker (ActivityResultContracts.PickVisualMedia).
 * No READ_EXTERNAL_STORAGE or READ_MEDIA_IMAGES permissions are required.
 */
object ExpenseReceiptStorage {
    private const val RECEIPTS_DIR = "expense_receipts"
    private const val MAX_DIMENSION_PX = 1024
    private const val JPEG_QUALITY = 85

    fun saveReceiptFromUri(context: Context, uri: Uri, expenseIdHint: String = "exp"): Result<String> = runCatching {
        val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        } ?: error("Unable to read selected receipt image")

        val scaled = scaleDownKeepingAspect(rawBitmap, MAX_DIMENSION_PX)
        val dir = File(context.filesDir, RECEIPTS_DIR).apply { if (!exists()) mkdirs() }
        val safeHint = expenseIdHint.replace(Regex("[^A-Za-z0-9_-]"), "_").take(24).ifBlank { "exp" }
        val target = File(dir, "receipt_${safeHint}_${UUID.randomUUID().toString().take(8)}.jpg")

        FileOutputStream(target).use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        }
        if (scaled !== rawBitmap) scaled.recycle()
        rawBitmap.recycle()
        target.absolutePath
    }

    fun loadReceiptBitmap(path: String?, maxSampleDim: Int = 512): Bitmap? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists() || !file.isFile) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxSampleDim || bounds.outHeight / sampleSize > maxSampleDim) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    fun deleteReceipt(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val file = File(path)
            if (file.exists() && file.parentFile?.name == RECEIPTS_DIR) {
                file.delete()
            }
        }
    }

    private fun scaleDownKeepingAspect(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = minOf(maxDim.toFloat() / w.toFloat(), maxDim.toFloat() / h.toFloat())
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }
}

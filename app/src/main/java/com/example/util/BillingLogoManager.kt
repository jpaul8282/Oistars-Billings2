package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/**
 * Manages a private on-device copy of the user's custom business logo selected
 * via Android's zero-permission Photo Picker (PickVisualMedia).
 * Downscales to max 256x256 px so PDF rendering is fast and memory-safe.
 */
object BillingLogoManager {
    private const val LOGO_DIR = "branding"
    private const val LOGO_FILE_NAME = "business_logo.png"
    private const val MAX_DIMENSION_PX = 256

    fun saveLogoFromUri(context: Context, uri: Uri): Result<String> = runCatching {
        val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        } ?: error("Unable to read selected image")

        val scaled = scaleDownKeepingAspect(rawBitmap, MAX_DIMENSION_PX)
        val dir = File(context.filesDir, LOGO_DIR).apply { if (!exists()) mkdirs() }
        val target = File(dir, LOGO_FILE_NAME)
        FileOutputStream(target).use { out ->
            scaled.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        if (scaled !== rawBitmap) scaled.recycle()
        rawBitmap.recycle()
        target.absolutePath
    }

    fun loadLogoBitmap(logoPath: String?): Bitmap? {
        if (logoPath.isNullOrBlank()) return null
        val file = File(logoPath)
        if (!file.exists() || !file.isFile) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    fun clearLogo(logoPath: String?) {
        if (logoPath.isNullOrBlank()) return
        runCatching {
            val file = File(logoPath)
            if (file.exists()) file.delete()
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

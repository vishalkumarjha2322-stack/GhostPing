package com.ghostping.chat.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import java.util.Base64
import kotlin.math.min

/**
 * Safely crops, resizes (144x144), compresses (~4-8 KB JPEG) and decodes Profile Pictures (DP).
 * Zero external image libraries -> ultra-small APK and zero OOM crashes.
 */
object AvatarUtils {

    private val imageCache = LruCache<String, ImageBitmap>(40)

    fun uriToCompactBase64(context: Context, uri: Uri, targetSizePx: Int = 144): String? {
        return try {
            // Pass 1: Read image bounds safely without loading full multi-MB photo into RAM
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

            var sampleSize = 1
            val minDim = min(boundsOpts.outWidth, boundsOpts.outHeight)
            while (minDim / (sampleSize * 2) >= targetSizePx) {
                sampleSize *= 2
            }

            // Pass 2: Decode downsampled bitmap
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            // Center-crop square
            val side = min(decoded.width, decoded.height)
            val xOffset = (decoded.width - side) / 2
            val yOffset = (decoded.height - side) / 2
            val square = Bitmap.createBitmap(decoded, xOffset, yOffset, side, side)
            if (square != decoded) decoded.recycle()

            // Scale to exact crisp thumbnail
            val scaled = Bitmap.createScaledBitmap(square, targetSizePx, targetSizePx, true)
            if (scaled != square) square.recycle()

            // Compress to compact JPEG (safe for fast E2EE relay sync)
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 72, baos)
            scaled.recycle()

            val bytes = baos.toByteArray()
            if (bytes.size > 24_000) return null // Hard safety cap
            Base64.getEncoder().encodeToString(bytes)
        } catch (_: Throwable) {
            null
        }
    }

    fun base64ToImageBitmap(base64: String?): ImageBitmap? {
        if (base64.isNullOrBlank()) return null
        val cacheKey = base64.hashCode().toString() + "_" + base64.length
        imageCache.get(cacheKey)?.let { return it }

        return try {
            val bytes = Base64.getDecoder().decode(base64)
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            val img = bmp.asImageBitmap()
            imageCache.put(cacheKey, img)
            img
        } catch (_: Throwable) {
            null
        }
    }
}

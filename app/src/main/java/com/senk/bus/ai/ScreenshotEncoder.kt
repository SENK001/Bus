package com.senk.bus.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Base64
import java.util.Locale

/**
 * Reads a picker URI and turns it into a data URL suitable for a vision model. Small PNG/JPEG/WebP
 * screenshots are sent unchanged to preserve text crispness; large images are downsampled and
 * recompressed as JPEG to stay within request-size limits.
 */
object ScreenshotEncoder {

    private const val MAX_DIMENSION = 2048
    private const val MAX_ORIGINAL_BYTES = 4 * 1024 * 1024
    private const val JPEG_QUALITY = 90
    private val SUPPORTED_ORIGINAL_MIMES = setOf("image/jpeg", "image/jpg", "image/png", "image/webp")

    data class EncodedScreenshot(
        val dataUrl: String,
        val width: Int,
        val height: Int,
        val mimeType: String,
        val byteCount: Int,
    )

    fun encode(context: Context, uri: Uri): EncodedScreenshot {
        val resolver = context.contentResolver
        val rawMime = resolver.getType(uri)
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase(Locale.ROOT)
        val mime = rawMime?.let { if (it == "image/jpg") "image/jpeg" else it }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
        } catch (e: Exception) {
            throw AiException(AiException.Kind.IMAGE_UNREADABLE, cause = e)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw AiException(AiException.Kind.IMAGE_UNREADABLE)
        }
        val maxDimension = maxOf(bounds.outWidth, bounds.outHeight)

        val originalMime = mime?.takeIf { it in SUPPORTED_ORIGINAL_MIMES }
        if (maxDimension <= MAX_DIMENSION && originalMime != null) {
            val original = try {
                readOriginalIfSmall(resolver.openInputStream(uri))
            } catch (e: Exception) {
                throw AiException(AiException.Kind.IMAGE_UNREADABLE, cause = e)
            }
            if (original != null && original.isNotEmpty()) {
                return EncodedScreenshot(
                    dataUrl = "data:$originalMime;base64," +
                        Base64.getEncoder().encodeToString(original),
                    width = bounds.outWidth,
                    height = bounds.outHeight,
                    mimeType = originalMime,
                    byteCount = original.size,
                )
            }
        }

        val sampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight)
        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = try {
            resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOptions)
            }
        } catch (e: Exception) {
            throw AiException(AiException.Kind.IMAGE_UNREADABLE, cause = e)
        } ?: throw AiException(AiException.Kind.IMAGE_UNREADABLE)

        try {
            val output = ByteArrayOutputStream()
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)) {
                throw AiException(AiException.Kind.IMAGE_UNREADABLE)
            }
            val jpeg = output.toByteArray()
            if (jpeg.isEmpty()) {
                throw AiException(AiException.Kind.IMAGE_UNREADABLE)
            }
            return EncodedScreenshot(
                dataUrl = "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(jpeg),
                width = bitmap.width,
                height = bitmap.height,
                mimeType = "image/jpeg",
                byteCount = jpeg.size,
            )
        } finally {
            bitmap.recycle()
        }
    }

    /** Reads up to [MAX_ORIGINAL_BYTES]; returns null when the stream is larger. */
    private fun readOriginalIfSmall(input: InputStream?): ByteArray? {
        if (input == null) {
            return null
        }
        input.use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) {
                    break
                }
                total += read
                if (total > MAX_ORIGINAL_BYTES) {
                    return null
                }
                output.write(buffer, 0, read)
            }
            return output.toByteArray()
        }
    }

    private fun computeSampleSize(width: Int, height: Int): Int {
        var sampleSize = 1
        while (
            (width / sampleSize) > MAX_DIMENSION ||
            (height / sampleSize) > MAX_DIMENSION
        ) {
            sampleSize *= 2
        }
        return sampleSize
    }
}

package com.senk.bus.ai

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.net.Uri
import android.util.Log
import androidx.core.graphics.scale
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Base64
import java.util.Locale
import kotlin.math.ceil

/**
 * Reads a picker URI and turns it into one or more data URLs for a vision model.
 *
 * Small images are sent unchanged to preserve text crispness. Larger images are split by
 * [ScreenshotTiling] into overlapping tiles; [BitmapRegionDecoder] decodes only the requested band,
 * so very tall screenshots do not require loading the whole bitmap into memory.
 */
object ScreenshotEncoder {

    private const val TAG = "ScreenshotEncoder"
    private const val MAX_ORIGINAL_BYTES = 4 * 1024 * 1024
    private const val TILE_JPEG_QUALITY = 92
    private val SUPPORTED_ORIGINAL_MIMES = setOf("image/jpeg", "image/jpg", "image/png", "image/webp")

    data class EncodedScreenshot(val imageDataUrls: List<String>)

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
            throw unreadable(e)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw AiException(AiException.Kind.IMAGE_UNREADABLE)
        }

        val plan = ScreenshotTiling.plan(bounds.outWidth, bounds.outHeight)
        val originalMime = mime?.takeIf { it in SUPPORTED_ORIGINAL_MIMES }
        if (plan.isUnscaledSingleTile && originalMime != null) {
            val original = try {
                readOriginalIfSmall(resolver.openInputStream(uri))
            } catch (e: Exception) {
                throw unreadable(e)
            }
            if (original != null && original.isNotEmpty()) {
                return EncodedScreenshot(listOf(toDataUrl(originalMime, original)))
            }
        }

        val outputMime = if (mime == "image/png") "image/png" else "image/jpeg"
        val dataUrls = try {
            encodeTilesWithRegionDecoder(resolver, uri, plan, outputMime)
        } catch (e: Exception) {
            Log.w(TAG, "Region decode failed; falling back to full bitmap tiling", e)
            try {
                encodeTilesFromFullBitmap(resolver, uri, plan, outputMime)
            } catch (fallbackError: Exception) {
                throw unreadable(fallbackError)
            }
        }
        if (dataUrls.isEmpty()) {
            throw AiException(AiException.Kind.IMAGE_UNREADABLE)
        }
        return EncodedScreenshot(dataUrls)
    }

    private fun encodeTilesWithRegionDecoder(
        resolver: ContentResolver,
        uri: Uri,
        plan: ScreenshotTiling.Plan,
        outputMime: String,
    ): List<String> {
        val stream = resolver.openInputStream(uri)
            ?: throw AiException(AiException.Kind.IMAGE_UNREADABLE)
        stream.use { input ->
            val decoder = newRegionDecoder(input)
                ?: throw AiException(AiException.Kind.IMAGE_UNREADABLE)
            try {
                val options = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                    inSampleSize = ScreenshotTiling.decodeSampleSize(
                        plan.sourceWidth,
                        plan.outputWidth,
                    )
                }
                val dataUrls = ArrayList<String>(plan.tiles.size)
                for (tile in plan.tiles) {
                    val decoded = decoder.decodeRegion(sourceRectFor(tile, plan), options)
                        ?: throw AiException(AiException.Kind.IMAGE_UNREADABLE)
                    try {
                        val output = scaleTo(decoded, tile.width, tile.height)
                        try {
                            dataUrls.add(encodeBitmap(output, outputMime))
                        } finally {
                            if (output !== decoded) {
                                output.recycle()
                            }
                        }
                    } finally {
                        decoded.recycle()
                    }
                }
                return dataUrls
            } finally {
                decoder.recycle()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun newRegionDecoder(input: InputStream): BitmapRegionDecoder? {
        return BitmapRegionDecoder.newInstance(input, false)
    }

    private fun encodeTilesFromFullBitmap(
        resolver: ContentResolver,
        uri: Uri,
        plan: ScreenshotTiling.Plan,
        outputMime: String,
    ): List<String> {
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inSampleSize = ScreenshotTiling.decodeSampleSize(plan.sourceWidth, plan.outputWidth)
        }
        val decoded = try {
            resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            }
        } catch (e: Exception) {
            throw unreadable(e)
        } ?: throw AiException(AiException.Kind.IMAGE_UNREADABLE)

        try {
            val output = scaleTo(decoded, plan.outputWidth, plan.outputHeight)
            try {
                val dataUrls = ArrayList<String>(plan.tiles.size)
                for (tile in plan.tiles) {
                    val cropped = Bitmap.createBitmap(
                        output,
                        tile.left,
                        tile.top,
                        tile.width,
                        tile.height,
                    )
                    try {
                        dataUrls.add(encodeBitmap(cropped, outputMime))
                    } finally {
                        cropped.recycle()
                    }
                }
                return dataUrls
            } finally {
                if (output !== decoded) {
                    output.recycle()
                }
            }
        } finally {
            decoded.recycle()
        }
    }

    private fun sourceRectFor(
        tile: ScreenshotTiling.Tile,
        plan: ScreenshotTiling.Plan,
    ): Rect {
        val top = (tile.top.toDouble() * plan.sourceHeight / plan.outputHeight)
            .toInt()
            .coerceIn(0, plan.sourceHeight - 1)
        val bottom = ceil(tile.bottom.toDouble() * plan.sourceHeight / plan.outputHeight)
            .toInt()
            .coerceIn(top + 1, plan.sourceHeight)
        return Rect(0, top, plan.sourceWidth, bottom)
    }

    private fun scaleTo(bitmap: Bitmap, width: Int, height: Int): Bitmap {
        return if (bitmap.width == width && bitmap.height == height) {
            bitmap
        } else {
            bitmap.scale(width, height)
        }
    }

    private fun encodeBitmap(bitmap: Bitmap, outputMime: String): String {
        val output = ByteArrayOutputStream()
        val format = if (outputMime == "image/png") {
            Bitmap.CompressFormat.PNG
        } else {
            Bitmap.CompressFormat.JPEG
        }
        val quality = if (format == Bitmap.CompressFormat.PNG) 100 else TILE_JPEG_QUALITY
        if (!bitmap.compress(format, quality, output)) {
            throw AiException(AiException.Kind.IMAGE_UNREADABLE)
        }
        val bytes = output.toByteArray()
        if (bytes.isEmpty()) {
            throw AiException(AiException.Kind.IMAGE_UNREADABLE)
        }
        return toDataUrl(outputMime, bytes)
    }

    private fun toDataUrl(mime: String, bytes: ByteArray): String {
        return "data:$mime;base64," + Base64.getEncoder().encodeToString(bytes)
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

    private fun unreadable(cause: Throwable): AiException {
        return AiException(AiException.Kind.IMAGE_UNREADABLE, cause = cause)
    }
}

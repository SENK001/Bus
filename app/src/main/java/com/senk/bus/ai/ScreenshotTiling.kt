package com.senk.bus.ai

import kotlin.math.roundToInt

/**
 * Pure geometry for splitting a screenshot into model-friendly image tiles.
 *
 * Wide images are scaled to [MAX_TILE_WIDTH]. Images taller than [MAX_TILE_HEIGHT] are then split
 * into overlapping vertical tiles so no row is cut in half. Each tile stays within the vision
 * model's per-image resolution budget, while dense timetable text stays at a readable size.
 */
object ScreenshotTiling {
    const val MAX_TILE_WIDTH: Int = 1600
    const val MAX_TILE_HEIGHT: Int = 1600
    const val TILE_OVERLAP: Int = 120

    data class Tile(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
    ) {
        val width: Int get() = right - left
        val height: Int get() = bottom - top
    }

    data class Plan(
        val sourceWidth: Int,
        val sourceHeight: Int,
        val outputWidth: Int,
        val outputHeight: Int,
        val tiles: List<Tile>,
    ) {
        val isUnscaledSingleTile: Boolean
            get() = tiles.size == 1 &&
                outputWidth == sourceWidth &&
                outputHeight == sourceHeight
    }

    fun plan(sourceWidth: Int, sourceHeight: Int): Plan {
        require(sourceWidth > 0 && sourceHeight > 0) { "Image dimensions must be positive" }
        val outputWidth = minOf(sourceWidth, MAX_TILE_WIDTH)
        val outputHeight = if (outputWidth == sourceWidth) {
            sourceHeight
        } else {
            (sourceHeight.toDouble() * outputWidth / sourceWidth).roundToInt().coerceAtLeast(1)
        }

        if (outputHeight <= MAX_TILE_HEIGHT) {
            return Plan(
                sourceWidth = sourceWidth,
                sourceHeight = sourceHeight,
                outputWidth = outputWidth,
                outputHeight = outputHeight,
                tiles = listOf(Tile(0, 0, outputWidth, outputHeight)),
            )
        }

        val tiles = ArrayList<Tile>()
        var top = 0
        while (top < outputHeight) {
            val bottom = minOf(outputHeight, top + MAX_TILE_HEIGHT)
            tiles.add(Tile(0, top, outputWidth, bottom))
            if (bottom == outputHeight) {
                break
            }
            top = bottom - TILE_OVERLAP
        }
        return Plan(
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            outputWidth = outputWidth,
            outputHeight = outputHeight,
            tiles = tiles,
        )
    }

    /**
     * Power-of-two sample size for [android.graphics.BitmapRegionDecoder]. It keeps at least
     * [outputWidth] decoded pixels so tiles never lose text detail during pre-sampling.
     */
    fun decodeSampleSize(sourceWidth: Int, outputWidth: Int): Int {
        require(sourceWidth > 0 && outputWidth > 0) { "Image dimensions must be positive" }
        var sampleSize = 1
        while (sourceWidth / (sampleSize * 2) >= outputWidth) {
            sampleSize *= 2
        }
        return sampleSize
    }
}

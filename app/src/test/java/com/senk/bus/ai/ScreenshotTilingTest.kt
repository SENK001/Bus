package com.senk.bus.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenshotTilingTest {

    @Test
    fun tallTimetableScreenshot_isSplitIntoOverlappingTiles() {
        val plan = ScreenshotTiling.plan(991, 2101)

        assertEquals(991, plan.outputWidth)
        assertEquals(2101, plan.outputHeight)
        assertEquals(2, plan.tiles.size)
        assertEquals(ScreenshotTiling.Tile(0, 0, 991, 1600), plan.tiles[0])
        assertEquals(ScreenshotTiling.Tile(0, 1480, 991, 2101), plan.tiles[1])
        assertEquals(
            ScreenshotTiling.TILE_OVERLAP,
            plan.tiles[0].bottom - plan.tiles[1].top,
        )
    }

    @Test
    fun wideScreenshot_isScaledToTileWidthBeforeTiling() {
        val plan = ScreenshotTiling.plan(3000, 1000)

        assertEquals(1600, plan.outputWidth)
        assertEquals(533, plan.outputHeight)
        assertEquals(1, plan.tiles.size)
        assertEquals(ScreenshotTiling.Tile(0, 0, 1600, 533), plan.tiles.single())
    }

    @Test
    fun longScreenshot_hasNoGapsAndEveryTileStaysWithinTheLimit() {
        val plan = ScreenshotTiling.plan(1080, 5000)

        assertEquals(1080, plan.outputWidth)
        assertEquals(5000, plan.outputHeight)
        assertEquals(0, plan.tiles.first().top)
        assertEquals(5000, plan.tiles.last().bottom)
        for (index in plan.tiles.indices) {
            val tile = plan.tiles[index]
            assertEquals(0, tile.left)
            assertEquals(1080, tile.right)
            assertTrue(tile.height in 1..ScreenshotTiling.MAX_TILE_HEIGHT)
            if (index > 0) {
                val previous = plan.tiles[index - 1]
                assertTrue(tile.top > previous.top)
                assertTrue(tile.top <= previous.bottom)
            }
        }
    }

    @Test
    fun decodeSampleSize_keepsAtLeastTargetWidth() {
        assertEquals(1, ScreenshotTiling.decodeSampleSize(991, 991))
        assertEquals(1, ScreenshotTiling.decodeSampleSize(3000, 1600))
        assertEquals(2, ScreenshotTiling.decodeSampleSize(3200, 1600))
        assertEquals(4, ScreenshotTiling.decodeSampleSize(12000, 1600))
    }
}

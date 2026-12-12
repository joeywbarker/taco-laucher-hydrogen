package com.pockettaco.salsa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Game window placement. Core rule: the window bottom never goes past the
 * space above the Taco, whatever the settings ask for.
 */
class FittedLaunchTest {

    private val w = 1080
    private val h = 2400

    @Test
    fun windowBottomNeverCrossesTheTacoLine() {
        for (covered in listOf(0.25f, 0.32f, 0.40f)) {
            for (position in listOf(0f, 0.5f, 1f)) {
                val b = gameWindowBounds(
                    covered = covered, autoFit = true, heightShare = 1f,
                    position = position, width = w, height = h, shape = 4f / 3f,
                )
                val available = (h * (1f - covered)).toInt()
                assertTrue(
                    "covered=$covered position=$position bottom=${b.bottom}",
                    b.bottom <= available,
                )
                assertTrue(b.top >= 0)
            }
        }
    }

    @Test
    fun oversizedWindowIsCappedAtTheVisibleArea() {
        val b = gameWindowBounds(
            covered = 0.40f, autoFit = false, heightShare = 1f,
            position = 1f, width = w, height = h, shape = null,
        )
        assertEquals(1440, b.bottom)
        assertEquals(0, b.top)
    }

    @Test
    fun positionSlidesTheWindowInsideTheVisibleArea() {
        val top = gameWindowBounds(0.40f, true, 1f, 0f, w, h, 4f / 3f)
        val bottom = gameWindowBounds(0.40f, true, 1f, 1f, w, h, 4f / 3f)
        assertEquals(0, top.top)
        assertEquals(1440, bottom.bottom)
        assertEquals(top.bottom - top.top, bottom.bottom - bottom.top)
    }

    @Test
    fun stretchFillsTheRegion() {
        val r = pictureInRegion(
            FloatRect(0f, 0f, 1080f, 1440f),
            position = 0.5f, mode = "stretch", pixelScale = 0,
            shape = 4f / 3f, native = null,
        )
        assertEquals(FloatRect(0f, 0f, 1080f, 1440f), r)
    }

    @Test
    fun aspectKeepsTheGameShapeAndCentres() {
        val r = pictureInRegion(
            FloatRect(0f, 0f, 1080f, 1440f),
            position = 1f, mode = "aspect", pixelScale = 0,
            shape = 4f / 3f, native = null,
        )
        assertEquals(1080f, r.width, 0.01f)
        assertEquals(810f, r.height, 0.01f)
        assertEquals(1440f, r.bottom, 0.01f)
    }

    @Test
    fun pixelModeUsesWholeNumberScaling() {
        // Game Boy native 160x144 in a 1080x1440 region: largest whole scale is 6.
        val r = pictureInRegion(
            FloatRect(0f, 0f, 1080f, 1440f),
            position = 1f, mode = "pixel", pixelScale = 0,
            shape = 10f / 9f, native = 160 to 144,
        )
        assertEquals(960f, r.width, 0.01f)
        assertEquals(864f, r.height, 0.01f)
        assertEquals(1440f, r.bottom, 0.01f)
        assertEquals(60f, r.left, 0.01f)
    }

    @Test
    fun screenShapesAndNativeResAreSane() {
        val ids = SYSTEMS.map { it.id }.toSet()
        assertTrue(SCREEN_SHAPES.keys.all { it in ids })
        assertTrue(SCREEN_SHAPES.values.all { it > 0f })
        assertTrue(NATIVE_RES.keys.all { it in ids })
        assertTrue(NATIVE_RES.values.all { it.first > 0 && it.second > 0 })
    }
}

package com.pockettaco.salsa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * RetroArch picture placement. The core rule is checked directly: in Taco mode
 * the bottom of the game picture never goes past the Taco Line, at the covered
 * shares real phones have (roughly 25 to 40 percent).
 */
class RetroArchPlacementTest {

    private val w = 1080f
    private val h = 2400f

    @Test
    fun autoPictureStaysAboveTheTacoLine() {
        for (covered in listOf(0.25f, 0.32f, 0.40f)) {
            val r = RetroArchPlacement.pictureFractions(
                RetroArchPlacement.Layout.AUTO, w, h, covered,
                spotCenterY = h, // centred as low as it could possibly be asked for
                shape = 4f / 3f,
            )
            assertTrue("covered=$covered bottom=${r.bottom}", r.bottom <= 1f - covered + 0.001f)
            assertTrue(r.top >= 0f)
        }
    }

    @Test
    fun tallPictureIsCappedAtTheVisibleArea() {
        // DS shape is tall and narrow; uncapped it would run under the Taco.
        val covered = 0.40f
        val r = RetroArchPlacement.pictureFractions(
            RetroArchPlacement.Layout.AUTO, w, h, covered,
            spotCenterY = h / 2f, shape = 2f / 3f,
        )
        assertTrue(r.bottom <= 1f - covered + 0.001f)
    }

    @Test
    fun topLayoutStartsAtTheTop() {
        val r = RetroArchPlacement.pictureFractions(
            RetroArchPlacement.Layout.TOP, w, h, covered = 0.40f,
            spotCenterY = 700f, shape = 4f / 3f,
        )
        assertEquals(0f, r.top, 0.001f)
        assertTrue(r.bottom <= 0.60f + 0.001f)
    }

    @Test
    fun tallArcadeLayoutFillsDownToTheTacoLine() {
        val covered = 0.40f
        val r = RetroArchPlacement.pictureFractions(
            RetroArchPlacement.Layout.TALL, w, h, covered,
            spotCenterY = 0f, shape = 3f / 4f,
        )
        assertEquals(0f, r.top, 0.001f)
        assertEquals(1f - covered, r.bottom, 0.001f)
        assertTrue(r.left >= 0f && r.right <= 1f)
    }

    @Test
    fun tallArcadeOnANarrowScreenStaysInside() {
        val r = RetroArchPlacement.pictureFractions(
            RetroArchPlacement.Layout.TALL, w = 800f, h = 2400f, covered = 0.25f,
            spotCenterY = 0f, shape = 3f / 4f,
        )
        assertEquals(0f, r.left, 0.001f)
        assertEquals(1f, r.right, 0.001f)
        assertTrue(r.bottom <= 0.75f + 0.001f)
    }

    @Test
    fun tallArcadeRomsetsAreRecognised() {
        assertTrue(RetroArchPlacement.isTallArcade("arcade", "pacman.zip"))
        assertTrue(RetroArchPlacement.isTallArcade("arcade", "galaga88.zip"))
        assertTrue(RetroArchPlacement.isTallArcade("arcade", "dkong.zip"))
        assertFalse(RetroArchPlacement.isTallArcade("snes", "pacman.zip"))
        assertFalse(RetroArchPlacement.isTallArcade("arcade", "sf2.zip"))
        assertFalse(RetroArchPlacement.isTallArcade("arcade", null))
    }

    @Test
    fun layoutKeysFallBackToAuto() {
        assertEquals(RetroArchPlacement.Layout.AUTO, RetroArchPlacement.Layout.of(null))
        assertEquals(RetroArchPlacement.Layout.AUTO, RetroArchPlacement.Layout.of("nonsense"))
        assertEquals(RetroArchPlacement.Layout.TALL, RetroArchPlacement.Layout.of("tall"))
        assertEquals(RetroArchPlacement.Layout.TOP, RetroArchPlacement.Layout.of("top"))
    }

    @Test
    fun coreIdComesFromTheLibretroPath() {
        assertEquals(
            "genesis_plus_gx",
            coreIdFromPath("/data/cores/genesis_plus_gx_libretro_android.so"),
        )
        assertNull(coreIdFromPath(null))
        assertNull(coreIdFromPath("/data/cores/_libretro_android.so"))
    }

    @Test
    fun forcedCoreOptionsPickTheRightConsole() {
        assertEquals(
            mapOf("genesis_plus_gx_system_hw" to "game gear"),
            forcedCoreOptions("genesis_plus_gx", "gg"),
        )
        assertTrue(forcedCoreOptions("genesis_plus_gx", "nes").isEmpty())
        assertTrue(forcedCoreOptions("unknown_core", "gg").isEmpty())
    }

    @Test
    fun mergeCoreOptionsKeepsOtherLines() {
        val existing = "genesis_plus_gx_system_hw = \"auto\"\nother_option = \"keep me\"\n"
        val merged = mergeCoreOptions(
            existing,
            mapOf("genesis_plus_gx_system_hw" to "mega drive / genesis", "new_option" to "on"),
        )
        assertTrue(merged.contains("genesis_plus_gx_system_hw = \"mega drive / genesis\""))
        assertTrue(merged.contains("other_option = \"keep me\""))
        assertTrue(merged.contains("new_option = \"on\""))
        assertTrue(merged.endsWith("\n"))
        // The replaced key appears once, not twice.
        assertEquals(1, merged.lines().count { it.startsWith("genesis_plus_gx_system_hw") })
    }
}

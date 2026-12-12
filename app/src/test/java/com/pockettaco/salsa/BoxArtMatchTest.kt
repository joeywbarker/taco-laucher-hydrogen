package com.pockettaco.salsa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Box art name matching against the libretro-thumbnails collection names. */
class BoxArtMatchTest {

    @Test
    fun plainStripsBracketsAndPunctuation() {
        assertEquals(
            "pokemoncrystalversion",
            BoxArt.plain("Pokemon - Crystal Version (USA) [!]"),
        )
        assertEquals("tomandjerry", BoxArt.plain("Tom & Jerry (USA)"))
    }

    @Test
    fun exactMatchWins() {
        val names = listOf("Tetris (Europe)", "Tetris (USA)")
        assertEquals("Tetris (USA)", BoxArt.closest("Tetris (USA)", names))
    }

    @Test
    fun usaBeatsEuropeAndWorld() {
        val names = listOf("Tetris (Europe)", "Tetris (World)", "Tetris (USA)")
        assertEquals("Tetris (USA)", BoxArt.closest("Tetris", names))
    }

    @Test
    fun revisionIsPenalisedWithinARegion() {
        val names = listOf("Tetris (USA) (Rev 1)", "Tetris (USA)")
        assertEquals("Tetris (USA)", BoxArt.closest("Tetris", names))
    }

    @Test
    fun subtitlePunctuationDifferencesStillMatch() {
        val names = listOf("Game - Subtitle (USA)")
        assertEquals("Game - Subtitle (USA)", BoxArt.closest("Game: Subtitle (USA)", names))
    }

    @Test
    fun noMatchReturnsNull() {
        assertNull(BoxArt.closest("Unknown Game", listOf("Tetris (USA)")))
        assertNull(BoxArt.closest("Tetris", emptyList()))
    }

    @Test
    fun supportedSystems() {
        assertTrue(BoxArt.supports("gba"))
        assertTrue(BoxArt.supports("psx"))
        assertTrue(BoxArt.supports("neogeo"))
        assertTrue(BoxArt.supports("arcade"))
        // libretro-thumbnails has no Switch collection, so Switch stays unsupported.
        assertFalse(BoxArt.supports("switch"))
        assertFalse(BoxArt.supports("switch2"))
    }

    @Test
    fun theIsNormalised() {
        assertEquals("legendofzelda", BoxArt.plain("The Legend of Zelda (USA)"))
        assertEquals("legendofzelda", BoxArt.plain("Legend of Zelda, The (USA)"))
        assertEquals(
            "Legend of Zelda, The (USA)",
            BoxArt.closest("The Legend of Zelda (USA)", listOf("Legend of Zelda, The (USA)")),
        )
    }

    @Test
    fun discNumbersAndRomanNumeralsAreNormalised() {
        assertEquals("finalfantasy7", BoxArt.plain("Final Fantasy VII (Disc 1)"))
        assertEquals("finalfantasy7", BoxArt.plain("Final Fantasy 7 (USA)"))
        assertEquals(
            "Final Fantasy VII (USA)",
            BoxArt.closest("Final Fantasy 7 (Disc 2)", listOf("Final Fantasy VII (USA)")),
        )
        assertEquals("megaman2", BoxArt.plain("Mega Man II (USA)"))
    }

    @Test
    fun subtitleDifferenceMatchesOnlyWhenUnambiguous() {
        val one = listOf("Chrono Trigger - Special Edition (USA)")
        assertEquals(one[0], BoxArt.closest("Chrono Trigger: Director's Cut (USA)", one))
        val two = listOf("Game - Part One (USA)", "Game - Part Two (USA)")
        assertNull(BoxArt.closest("Game: Something Else (USA)", two))
    }

    @Test
    fun arcadeShortCodesResolveToFullTitles() {
        assertEquals("Pac-Man", BoxArt.ARCADE_ALIASES["pacman"])
        assertEquals(
            "Metal Slug (World)",
            BoxArt.closest(BoxArt.ARCADE_ALIASES.getValue("mslug"), listOf("Metal Slug (World)")),
        )
    }

    @Test
    fun urlPiecesAreEncoded() {
        assertEquals("Nintendo%20-%20Game%20Boy", BoxArt.encodePathSegment("Nintendo - Game Boy"))
        assertEquals("Nintendo_-_Game_Boy", BoxArt.repo("Nintendo - Game Boy"))
    }
}

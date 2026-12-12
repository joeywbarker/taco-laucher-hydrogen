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
        // Known gaps today: arcade file names are short codes, and Switch and
        // Neo Geo have no collection mapping yet. The artwork overhaul revisits these.
        assertFalse(BoxArt.supports("arcade"))
        assertFalse(BoxArt.supports("switch"))
        assertFalse(BoxArt.supports("neogeo"))
    }

    @Test
    fun urlPiecesAreEncoded() {
        assertEquals("Nintendo%20-%20Game%20Boy", BoxArt.encodePathSegment("Nintendo - Game Boy"))
        assertEquals("Nintendo_-_Game_Boy", BoxArt.repo("Nintendo - Game Boy"))
    }
}

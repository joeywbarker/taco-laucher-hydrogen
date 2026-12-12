package com.pockettaco.salsa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** ROM classification, folder naming, one entry per game, and library ordering. */
class RomLibraryTest {

    private fun system(id: String) = SYSTEMS.first { it.id == id }

    @Test
    fun systemIdsAreUnique() {
        assertEquals(SYSTEMS.size, SYSTEMS.map { it.id }.toSet().size)
    }

    @Test
    fun everySystemHasFolderNames() {
        assertEquals(SYSTEMS.map { it.id }.toSet(), FOLDER_NAMES.keys)
    }

    @Test
    fun folderNamesResolveToSystems() {
        assertEquals("gba", systemFromText("GBA")?.id)
        assertEquals("gg", systemFromText("Sega - Game Gear")?.id)
        assertEquals("snes", systemFromText("SNES ROMs")?.id)
        assertEquals("ps2", systemFromText("PS2 [ISOs]")?.id)
        assertEquals("segacd", systemFromText("Sega CD (USA)")?.id)
        assertEquals("gba", systemFromText("Roms - GBA")?.id)
        assertEquals("arcade", systemFromText("MAME")?.id)
        assertEquals("gw", systemFromText("Game & Watch")?.id)
    }

    @Test
    fun unknownFolderNamesResolveToNothing() {
        assertNull(systemFromText("not a console"))
        assertNull(systemFromText(""))
        assertNull(systemFromText("USA"))
    }

    @Test
    fun tagsInFileNamesResolveToSystems() {
        assertEquals("nds", systemFromTag("Contra 4 # NDS")?.id)
        assertEquals("gba", systemFromTag("Advance Wars [GBA]")?.id)
        assertNull(systemFromTag("Tetris (USA)"))
        assertNull(systemFromTag("Tetris"))
    }

    @Test
    fun fitsChecksExtensionsAndArchives() {
        assertTrue(fits(system("gba"), "gba"))
        assertTrue(fits(system("gba"), "zip"))
        assertFalse(fits(system("gba"), "iso"))
        // Shared disc endings only count inside that system's own folder.
        assertTrue(fits(system("psx"), "iso"))
        assertFalse(fits(system("nes"), "iso"))
    }

    @Test
    fun filesNamedInCueSheet() {
        val cue = """
            FILE "Game (Track 1).bin" BINARY
              TRACK 01 MODE2/2352
                INDEX 01 00:00:00
            FILE "Game (Track 2).bin" BINARY
              TRACK 02 AUDIO
                INDEX 01 00:00:00
        """.trimIndent()
        assertEquals(
            listOf("game (track 1).bin", "game (track 2).bin"),
            filesNamedIn(cue),
        )
    }

    @Test
    fun filesNamedInM3uAndGdi() {
        val m3u = "# comment\nDisc 1.cue\nsub/Disc 2.cue\n"
        assertEquals(listOf("disc 1.cue", "disc 2.cue"), filesNamedIn(m3u))
        assertEquals(listOf("track01.bin"), filesNamedIn("1 0 4 2352 track01.bin 0"))
    }

    private fun entry(title: String, file: String, systemId: String = "psx") =
        RomEntry(title, file, systemId)

    @Test
    fun cueSheetHidesItsTrackFiles() {
        val entries = listOf(
            entry("Game (USA)", "Game (USA).cue"),
            entry("Game (USA) (Track 01)", "Game (USA) (Track 01).bin"),
            entry("Game (USA) (Track 02)", "Game (USA) (Track 02).bin"),
            entry("Other Game", "Other Game.chd"),
        )
        val kept = dedupeRomEntries(entries) { null }
        assertEquals(listOf("Game (USA).cue", "Other Game.chd"), kept.map { it.file })
    }

    @Test
    fun m3uHidesTheDiscsItNames() {
        val entries = listOf(
            entry("Game", "Game.m3u"),
            entry("Game (Disc 1)", "Game (Disc 1).cue"),
            entry("Game (Disc 2)", "Game (Disc 2).cue"),
        )
        val kept = dedupeRomEntries(entries) { e ->
            if (e.file.endsWith(".m3u")) "Game (Disc 1).cue\nGame (Disc 2).cue\n" else null
        }
        assertEquals(listOf("Game.m3u"), kept.map { it.file })
    }

    @Test
    fun sameGameInTwoFormsKeepsTheBetterOne() {
        val entries = listOf(
            entry("Game", "Game.cdi", "dreamcast"),
            entry("Game", "Game.gdi", "dreamcast"),
        )
        val kept = dedupeRomEntries(entries) { null }
        assertEquals(listOf("Game.gdi"), kept.map { it.file })
    }

    @Test
    fun sameTitleOnDifferentSystemsIsKeptTwice() {
        val entries = listOf(
            entry("Tetris", "Tetris.gb", "gb"),
            entry("Tetris", "Tetris.nes", "nes"),
        )
        assertEquals(2, dedupeRomEntries(entries) { null }.size)
    }

    @Test
    fun organiseOrdersSystemsAndTitles() {
        val entries = listOf(
            entry("Zelda II", "Zelda II.nes", "nes"),
            entry("Metroid Fusion", "Metroid Fusion.gba", "gba"),
            entry("Advance Wars", "Advance Wars.gba", "gba"),
            entry("Super Mario Bros", "Super Mario Bros.nes", "nes"),
        )
        val organised = organiseEntries(entries)
        // GBA comes before NES in the screen order, titles sort A to Z inside a system.
        assertEquals(listOf("gba", "nes"), organised.keys.toList())
        assertEquals(
            listOf("Advance Wars", "Metroid Fusion"),
            organised.getValue("gba").map { it.title },
        )
        assertEquals(
            listOf("Super Mario Bros", "Zelda II"),
            organised.getValue("nes").map { it.title },
        )
    }
}

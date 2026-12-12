package com.pockettaco.salsa

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Game file name parsing: title, region, year, version, tags, publisher, disc. */
class GameNamesTest {

    @After
    fun clearSystemFlags() {
        GameNames.systemFlags.clear()
    }

    @Test
    fun regionAndGoodDumpCode() {
        val p = GameNames.parse("Super Mario World (USA) [!]")
        assertEquals("Super Mario World", p.title)
        assertEquals(listOf("US"), p.regions)
        assertEquals(emptyList<String>(), p.tags)
    }

    @Test
    fun theMovesToTheFrontAndRevisionIsKept() {
        val p = GameNames.parse("Legend of Zelda, The (USA) (Rev 1)")
        assertEquals("The Legend of Zelda", p.title)
        assertEquals(listOf("US"), p.regions)
        assertEquals("Rev 1", p.version)
    }

    @Test
    fun worldRegionAndYear() {
        val p = GameNames.parse("Tetris (World) (1989)")
        assertEquals("Tetris", p.title)
        assertEquals(listOf("World"), p.regions)
        assertEquals("1989", p.year)
    }

    @Test
    fun yearThatIsPartOfTheTitleStays() {
        val p = GameNames.parse("FIFA 2002")
        assertEquals("FIFA 2002", p.title)
        assertNull(p.year)
    }

    @Test
    fun worldWithoutBracketsIsNotPeeledOff() {
        val p = GameNames.parse("Super Mario World")
        assertEquals("Super Mario World", p.title)
        assertEquals(emptyList<String>(), p.regions)
    }

    @Test
    fun discAndRegion() {
        val p = GameNames.parse("Final Fantasy VII (Disc 2) (Europe)")
        assertEquals("Final Fantasy VII", p.title)
        assertEquals("Disc 2", p.disc)
        assertEquals(listOf("EU"), p.regions)
    }

    @Test
    fun translationTag() {
        val p = GameNames.parse("Mother 3 [T+Eng]")
        assertEquals("Mother 3", p.title)
        assertEquals(listOf("Translated"), p.tags)
    }

    @Test
    fun betaTag() {
        val p = GameNames.parse("Sonic the Hedgehog (Beta)")
        assertEquals("Sonic the Hedgehog", p.title)
        assertEquals(listOf("Beta"), p.tags)
    }

    @Test
    fun underscoresBecomeSpaces() {
        val p = GameNames.parse("Sonic_The_Hedgehog_(USA)")
        assertEquals("Sonic The Hedgehog", p.title)
        assertEquals(listOf("US"), p.regions)
    }

    @Test
    fun looseDetailsAtTheEnd() {
        val p = GameNames.parse("Tetris NINTENDO 1989 USA")
        assertEquals("Tetris", p.title)
        assertEquals("Nintendo", p.publisher)
        assertEquals("1989", p.year)
        assertEquals(listOf("US"), p.regions)
    }

    @Test
    fun goodToolsLetterRegions() {
        val p = GameNames.parse("Chrono Trigger (U)")
        assertEquals("Chrono Trigger", p.title)
        assertEquals(listOf("US"), p.regions)
    }

    @Test
    fun sortKeyIgnoresTheAndBrackets() {
        assertEquals("legend of zelda", GameNames.sortKey("The Legend of Zelda (USA)"))
        assertTrue(
            GameNames.sortKey("The Legend of Zelda (USA)") <
                GameNames.sortKey("Zelda II (USA)")
        )
    }

    @Test
    fun fullNameSwitchTurnsEveryDetailOn() {
        val on = GameNames.toggled(emptySet(), "nameFull", true)
        assertTrue("nameFull" in on)
        assertTrue(GameNames.DETAILS.all { it in on })
    }

    @Test
    fun turningOneDetailOffTurnsFullNameOff() {
        val all = GameNames.toggled(emptySet(), "nameFull", true)
        val off = GameNames.toggled(all, "nameRegion", false)
        assertTrue("nameFull" !in off)
        assertTrue("nameRegion" !in off)
        assertTrue("nameYear" in off)
    }

    @Test
    fun turningTheLastDetailOnTurnsFullNameOn() {
        var flags = emptySet<String>()
        for (detail in GameNames.DETAILS) flags = GameNames.toggled(flags, detail, true)
        assertTrue("nameFull" in flags)
    }

    @Test
    fun labelFollowsSystemFlags() {
        GameNames.systemFlags["nes"] = setOf("nameRegion", "nameYear")
        assertEquals(
            "Tetris (US) (1989)",
            GameNames.label("Tetris (USA) (1989).nes", "Tetris (USA) (1989)", "nes"),
        )
    }

    @Test
    fun labelKeepsDiscNumber() {
        GameNames.systemFlags["psx"] = emptySet()
        assertEquals(
            "Final Fantasy VII (Disc 2)",
            GameNames.label(
                "Final Fantasy VII (Disc 2) (Europe).cue",
                "Final Fantasy VII (Disc 2) (Europe)",
                "psx",
            ),
        )
    }
}

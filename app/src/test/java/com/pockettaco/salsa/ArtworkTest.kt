package com.pockettaco.salsa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Typed art slots, miss expiry, visual-area sizing and box shapes. */
class ArtworkTest {

    @Test
    fun slotsAreDistinctAndOnlyGameSlotsScrape() {
        assertEquals(6, ArtSlot.entries.size)
        assertEquals(
            listOf(ArtSlot.BOXART, ArtSlot.TITLE, ArtSlot.SNAP),
            ArtSlot.scrapable,
        )
        assertEquals("Named_Boxarts", ArtSlot.BOXART.libretroFolder)
        assertEquals("Named_Titles", ArtSlot.TITLE.libretroFolder)
        assertEquals("Named_Snaps", ArtSlot.SNAP.libretroFolder)
        // System slots are picked by the user, never scraped or substituted.
        assertNull(ArtSlot.SYSTEM_LOGO.libretroFolder)
        assertNull(ArtSlot.CONSOLE.libretroFolder)
        assertNull(ArtSlot.CONTROLLER.libretroFolder)
        assertTrue(ArtSlot.SYSTEM_LOGO.systemSlot)
        assertTrue(ArtSlot.CONSOLE.systemSlot)
        assertTrue(ArtSlot.CONTROLLER.systemSlot)
        assertFalse(ArtSlot.BOXART.systemSlot)
        // Every slot stores in its own folder.
        assertEquals(6, ArtSlot.entries.map { it.folder }.distinct().size)
    }

    @Test
    fun missesExpireAfterThirtyDays() {
        val day = 24L * 3600 * 1000
        val marked = 1_000_000_000_000L
        assertFalse(Artwork.missExpired(marked.toString(), 0, marked + 29 * day))
        assertTrue(Artwork.missExpired(marked.toString(), 0, marked + 30 * day))
        assertTrue(Artwork.missExpired(marked.toString(), 0, marked + 90 * day))
    }

    @Test
    fun oldEmptyMissMarkersUseFileTime() {
        val day = 24L * 3600 * 1000
        val modified = 1_000_000_000_000L
        assertFalse(Artwork.missExpired("", modified, modified + day))
        assertTrue(Artwork.missExpired("", modified, modified + 31 * day))
        assertTrue(Artwork.missExpired(null, 0, modified))
    }

    @Test
    fun visualAreaSizeKeepsAspectAndStaysInBox() {
        // Square picture in a square box fills it.
        val (w1, h1) = Artwork.visualAreaSize(100f, 100f, 80f, 80f)
        assertEquals(80f, w1, 0.01f)
        assertEquals(80f, h1, 0.01f)
        // Tall picture: height is the limit, aspect kept.
        val (w2, h2) = Artwork.visualAreaSize(50f, 200f, 80f, 80f)
        assertEquals(80f, h2, 0.01f)
        assertEquals(20f, w2, 0.01f)
        // Wide picture: width is the limit.
        val (w3, h3) = Artwork.visualAreaSize(200f, 50f, 80f, 80f)
        assertEquals(80f, w3, 0.01f)
        assertEquals(20f, h3, 0.01f)
        // A small picture is scaled up to a similar visual area, not left tiny.
        val (w4, h4) = Artwork.visualAreaSize(10f, 10f, 80f, 80f)
        assertEquals(80f, w4, 0.01f)
        assertEquals(80f, h4, 0.01f)
    }

    @Test
    fun boxAspectPerSystem() {
        assertEquals(1.0f, Artwork.boxAspect("gb"), 0.001f)
        assertEquals(1.0f, Artwork.boxAspect("psx"), 0.001f)
        assertEquals(0.62f, Artwork.boxAspect("switch"), 0.001f)
        assertEquals(Artwork.DEFAULT_BOX_ASPECT, Artwork.boxAspect("unknown"), 0.001f)
        // Every defined system has a sane shape.
        for (system in SYSTEMS) {
            val aspect = Artwork.boxAspect(system.id)
            assertTrue(system.id, aspect in 0.4f..1.6f)
        }
    }

    @Test
    fun scrapeReportCounts() {
        var report = ScrapeReport()
        report += ScrapeOutcome.FOUND
        report += ScrapeOutcome.FOUND
        report += ScrapeOutcome.MISSING
        report += ScrapeOutcome.SKIPPED
        report += ScrapeOutcome.UNSUPPORTED
        assertEquals(ScrapeReport(2, 1, 1, 1), report)
    }
}

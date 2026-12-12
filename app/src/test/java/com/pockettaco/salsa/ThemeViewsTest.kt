package com.pockettaco.salsa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeViewsTest {

    @Test fun everyThemeSetHasExactlyThreeViews() {
        Theme.entries.forEach { assertEquals(it.label, 3, it.views.size) }
    }

    @Test fun noViewBelongsToTwoSets() {
        val all = Theme.entries.flatMap { it.views }
        assertEquals(all.size, all.toSet().size)
    }

    @Test fun selectCyclesWithinSetAndWraps() {
        Theme.entries.forEach { theme ->
            var v = theme.views.first()
            val seen = mutableListOf(v)
            repeat(3) { v = nextHomeView(theme, v); seen.add(v) }
            assertEquals(theme.label, theme.views + theme.views.first(), seen)
        }
    }

    @Test fun selectNeverCrossesIntoAnotherSet() {
        Theme.entries.forEach { theme ->
            var v = theme.views.first()
            repeat(12) {
                v = nextHomeView(theme, v)
                assertTrue("$v escaped ${theme.label}", v in theme.views)
            }
        }
    }

    @Test fun eachSetRemembersItsOwnView() {
        // Stored values are per theme (view_<THEME>); migration keeps each set's own choice.
        assertEquals(HomeView.NEON_LIST, migratedHomeView(Theme.NEON, "NEON_LIST"))
        assertEquals(HomeView.STORE_COUNTER, migratedHomeView(Theme.VIDEO_STORE, "STORE_COUNTER"))
        assertEquals(HomeView.COMIC_SPLASH, migratedHomeView(Theme.COMIC, "COMIC_SPLASH"))
        assertEquals(HomeView.GOLD_VAULT, migratedHomeView(Theme.GOLD, "GOLD_VAULT"))
        assertEquals(HomeView.CAROUSEL, migratedHomeView(Theme.CLASSIC, "CAROUSEL"))
    }

    @Test fun migrationKeepsCurrentThemeViews() {
        assertEquals(HomeView.GOLD, migratedHomeView(Theme.GOLD, "GOLD"))
        assertEquals(HomeView.NEON, migratedHomeView(Theme.NEON, "NEON"))
        assertEquals(HomeView.STORE, migratedHomeView(Theme.VIDEO_STORE, "STORE"))
        assertEquals(HomeView.COMIC, migratedHomeView(Theme.COMIC, "COMIC"))
        assertEquals(HomeView.LIST, migratedHomeView(Theme.CLASSIC, "LIST"))
        assertEquals(HomeView.SMALL, migratedHomeView(Theme.CLASSIC, "SMALL"))
    }

    @Test fun oldBigIconsBecomesIconGrid() {
        assertEquals(HomeView.SMALL, migratedHomeView(Theme.CLASSIC, "BIG"))
    }

    @Test fun foreignOrUnknownViewFallsBackToFirst() {
        assertEquals(HomeView.NEON, migratedHomeView(Theme.NEON, "GOLD"))
        assertEquals(HomeView.GOLD, migratedHomeView(Theme.GOLD, "COMIC_SPLASH"))
        assertEquals(HomeView.LIST, migratedHomeView(Theme.CLASSIC, "NOPE"))
        assertEquals(HomeView.COMIC, migratedHomeView(Theme.COMIC, null))
        assertEquals(HomeView.STORE, migratedHomeView(Theme.VIDEO_STORE, ""))
    }
}

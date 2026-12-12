package com.pockettaco.salsa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * The defaults that carry the core rule: Taco mode by default, full screen and
 * sideways switching opt-in only, and a sane first guess at the Taco Line.
 */
class SettingsDefaultsTest {

    @Test
    fun tacoModeIsTheDefault() {
        assertEquals("taco", SettingsDefaults.SCREEN_MODE)
        assertEquals("taco", SettingsDefaults.validScreenMode(null))
        assertEquals("taco", SettingsDefaults.validScreenMode("nonsense"))
        assertEquals("full", SettingsDefaults.validScreenMode("full"))
    }

    @Test
    fun sidewaysFullScreenIsOptInOnly() {
        assertFalse(SettingsDefaults.AUTO_FULL_SIDEWAYS)
    }

    @Test
    fun fullRotationFallsBackToSideways() {
        assertEquals("sideways", SettingsDefaults.validFullRotation(null))
        assertEquals("sideways", SettingsDefaults.validFullRotation("diagonal"))
        assertEquals("upright", SettingsDefaults.validFullRotation("upright"))
        assertEquals("turn", SettingsDefaults.validFullRotation("turn"))
    }

    @Test
    fun guessedCoverMatchesTheTacoSize() {
        // 6.3 cm of a 15.75 cm tall screen is 40 percent, the S26 Ultra case.
        assertEquals(0.40f, SettingsDefaults.guessedCover(15.75f), 0.001f)
        // Shorter phones lose a bigger share, taller phones a smaller share.
        assertEquals(0.75f, SettingsDefaults.guessedCover(8f), 0.001f)
        assertEquals(0.25f, SettingsDefaults.guessedCover(30f), 0.001f)
    }

    @Test
    fun guessedCoverFallsBackWhenTheSizeIsImplausible() {
        assertEquals(0.40f, SettingsDefaults.guessedCover(5f), 0.001f)
        assertEquals(0.40f, SettingsDefaults.guessedCover(0f), 0.001f)
        assertEquals(0.40f, SettingsDefaults.guessedCover(Float.NaN), 0.001f)
    }

    @Test
    fun coveredFractionIsClamped() {
        assertEquals(0f, SettingsDefaults.clampCovered(-0.5f), 0.001f)
        assertEquals(0.4f, SettingsDefaults.clampCovered(0.4f), 0.001f)
        assertEquals(0.75f, SettingsDefaults.clampCovered(0.95f), 0.001f)
    }
}

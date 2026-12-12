package com.pockettaco.salsa

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Backup file format: settings round trip and zip entry safety. */
class BackupTest {

    @Test
    fun settingsRoundTripThroughJson() {
        val original = mapOf<String, Any>(
            "covered" to 0.4f,
            "setupDone" to true,
            "launchCount" to 12,
            "setupInstall" to 123456789L,
            "screenMode" to "taco",
            "hiddenGames" to setOf("gba|Game.gba", "nes|Tetris.nes"),
        )
        val restored = Backup.prefsFromJson(Backup.prefsToJson(original))
        assertEquals(original, restored)
    }

    @Test
    fun unknownTypesAreDropped() {
        // A Double is not a SharedPreferences type, so it is not written.
        val json = Backup.prefsToJson(mapOf("bad" to 1.5, "good" to "yes"))
        assertFalse(json.has("bad"))
        assertTrue(json.has("good"))

        // And an unknown type tag in a backup file is skipped, not fatal.
        val foreign = JSONObject(
            """{"mystery": {"t": "z", "v": 1}, "known": {"t": "s", "v": "ok"}}"""
        )
        assertEquals(mapOf("known" to "ok"), Backup.prefsFromJson(foreign))
    }

    @Test
    fun safeBackupEntries() {
        assertTrue(Backup.isSafeBackupEntry("files/library.tsv"))
        assertTrue(Backup.isSafeBackupEntry("files/pictures/gba/own1.jpg"))
    }

    @Test
    fun unsafeBackupEntriesAreRejected() {
        assertFalse(Backup.isSafeBackupEntry("../evil.txt"))
        assertFalse(Backup.isSafeBackupEntry("files/../evil.txt"))
        assertFalse(Backup.isSafeBackupEntry("files/pictures/../../evil.txt"))
        assertFalse(Backup.isSafeBackupEntry("/etc/passwd"))
        assertFalse(Backup.isSafeBackupEntry("files/"))
        assertFalse(Backup.isSafeBackupEntry("taco-launcher-backup.json"))
    }
}

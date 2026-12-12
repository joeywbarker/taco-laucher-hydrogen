package com.pockettaco.salsa

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Typed artwork slots. A slot is never substituted for another: a controller
 * picture never appears where a console or logo belongs, a screenshot never
 * stands in for box art, and so on. Every view declares the slot it shows,
 * and a missing slot falls back to a plain text tile, not another slot.
 *
 * Taco Launcher ships no game or system art. Everything here is art the user
 * scraped for their own library or picked themselves, stored per slot:
 *   artwork/<slot>/<system>.png            system slots (logo, controller)
 *   artwork/<slot>/<system>/<game>.jpg     game slots (boxart, title, snap)
 * Console pictures the user added live in art/<system>/ (the CONSOLE slot,
 * managed by [Custom] because it supports several pictures and a slideshow).
 */
enum class ArtSlot(val label: String, val folder: String, val systemSlot: Boolean) {
    SYSTEM_LOGO("System logo", "system_logo", true),
    CONSOLE("Console picture", "console", true),
    CONTROLLER("Controller picture", "controller", true),
    BOXART("Box art", "boxart", false),
    TITLE("Title screen", "title", false),
    SNAP("Screenshot", "snap", false);

    /** The libretro-thumbnails folder for this slot, or null when it is never scraped. */
    val libretroFolder: String?
        get() = when (this) {
            BOXART -> "Named_Boxarts"
            TITLE -> "Named_Titles"
            SNAP -> "Named_Snaps"
            else -> null
        }

    companion object {
        /** Slots the scraper can fetch. */
        val scrapable = listOf(BOXART, TITLE, SNAP)
    }
}

object Artwork {
    private lateinit var root: File
    private val memory = mutableMapOf<String, ImageBitmap?>()

    /** Bumped when art arrives or changes, so lists redraw. */
    val version = mutableIntStateOf(0)

    fun init(context: Context) {
        if (::root.isInitialized) return
        root = File(context.filesDir, "artwork")
        migrateLegacyBoxArt(context)
    }

    val ready get() = ::root.isInitialized

    fun changed() {
        synchronized(memory) { memory.clear() }
        version.intValue++
    }

    /** Old builds kept covers in boxart/<system>/; move them into the BOXART slot once. */
    private fun migrateLegacyBoxArt(context: Context) {
        runCatching {
            val old = File(context.filesDir, "boxart")
            if (!old.isDirectory) return
            val dest = File(root, ArtSlot.BOXART.folder)
            old.walkTopDown().filter { it.isFile }.forEach { f ->
                val rel = f.relativeTo(old)
                val target = File(dest, rel.path)
                if (!target.exists()) {
                    target.parentFile?.mkdirs()
                    if (!f.renameTo(target)) { f.copyTo(target, overwrite = false); f.delete() }
                }
            }
            old.deleteRecursively()
        }
    }

    fun systemFile(slot: ArtSlot, systemId: String) = File(root, "${slot.folder}/$systemId.png")

    fun gameKey(game: Game) = game.file.substringBeforeLast('.').replace('/', '_')

    fun gameFile(slot: ArtSlot, game: Game) =
        File(root, "${slot.folder}/${game.system.id}/${gameKey(game)}.jpg")

    fun gamePngFile(slot: ArtSlot, game: Game) =
        File(root, "${slot.folder}/${game.system.id}/${gameKey(game)}.png")

    fun missFile(slot: ArtSlot, game: Game) =
        File(root, "${slot.folder}/${game.system.id}/${gameKey(game)}.none")

    /** The stored picture for a game slot, whichever encoding it was saved in. */
    fun existingGameFile(slot: ArtSlot, game: Game): File? =
        gamePngFile(slot, game).takeIf { it.exists() } ?: gameFile(slot, game).takeIf { it.exists() }

    fun hasSystemArt(slot: ArtSlot, systemId: String) = ready && systemFile(slot, systemId).exists()

    /** A system slot picture if the user has one on the phone. Never another slot. */
    fun systemImage(slot: ArtSlot, systemId: String): ImageBitmap? {
        if (!ready) return null
        version.intValue
        return decode(systemFile(slot, systemId))
    }

    /** A game slot picture if it is on the phone. Never downloads, never another slot. */
    fun gameImage(slot: ArtSlot, game: Game): ImageBitmap? {
        if (!ready) return null
        version.intValue
        val f = existingGameFile(slot, game) ?: return null
        return decode(f)
    }

    private fun decode(file: File): ImageBitmap? = synchronized(memory) {
        memory.getOrPut(file.path) {
            if (!file.exists()) null
            else runCatching {
                BitmapFactory.decodeFile(file.path)?.let { trimSeeThroughEdges(it) }?.asImageBitmap()
            }.getOrNull()
        }
    }

    fun forget(file: File) { synchronized(memory) { memory.remove(file.path) } }

    /** How many pictures are stored for one slot and system (for the art manager). */
    fun countFor(slot: ArtSlot, systemId: String): Int {
        if (!ready) return 0
        return if (slot.systemSlot) {
            if (systemFile(slot, systemId).exists()) 1 else 0
        } else {
            File(root, "${slot.folder}/$systemId").listFiles()
                ?.count { it.isFile && (it.name.endsWith(".jpg") || it.name.endsWith(".png")) } ?: 0
        }
    }

    /** Deletes every scraped or picked game picture and miss marker, all slots. */
    fun clearGameArt() {
        if (!ready) return
        for (slot in ArtSlot.scrapable) File(root, slot.folder).deleteRecursively()
        changed()
    }

    /** Deletes user system art for one slot (logo or controller), every system. */
    fun clearSystemArt(slot: ArtSlot) {
        if (!ready) return
        File(root, slot.folder).deleteRecursively()
        changed()
    }

    /** Removes every miss marker so missing art can be retried. Returns how many. */
    fun clearMissMarkers(): Int {
        if (!ready) return 0
        var n = 0
        for (slot in ArtSlot.scrapable) {
            File(root, slot.folder).walkTopDown()
                .filter { it.isFile && it.name.endsWith(".none") }
                .forEach { if (it.delete()) n++ }
        }
        if (n > 0) changed()
        return n
    }

    /** A miss is retried after this many days instead of being remembered forever. */
    const val MISS_TTL_DAYS = 30L

    /**
     * True when a miss marker is old enough to retry. Markers hold the time of
     * the miss as text; old empty markers fall back to the file time.
     */
    fun missExpired(markerText: String?, fileModifiedMillis: Long, nowMillis: Long): Boolean {
        val markedAt = markerText?.trim()?.toLongOrNull()?.takeIf { it > 0 } ?: fileModifiedMillis
        if (markedAt <= 0) return true
        return nowMillis - markedAt >= MISS_TTL_DAYS * 24 * 3600 * 1000
    }

    fun isFreshMiss(slot: ArtSlot, game: Game): Boolean {
        val f = missFile(slot, game)
        if (!f.exists()) return false
        val text = runCatching { f.readText() }.getOrNull()
        return !missExpired(text, f.lastModified(), System.currentTimeMillis())
    }

    fun markMiss(slot: ArtSlot, game: Game) {
        val f = missFile(slot, game)
        f.parentFile?.mkdirs()
        runCatching { f.writeText(System.currentTimeMillis().toString()) }
    }

    /**
     * The size to draw a picture of [width] by [height] inside a fixed box so
     * every picture takes up a similar visual area: aspect is kept, the box
     * is never exceeded, and a tall narrow picture is not shrunk to a sliver
     * beside a wide one. Pure maths, unit tested.
     */
    fun visualAreaSize(width: Float, height: Float, boxWidth: Float, boxHeight: Float): Pair<Float, Float> {
        if (width <= 0f || height <= 0f || boxWidth <= 0f || boxHeight <= 0f) return boxWidth to boxHeight
        val fit = min(boxWidth / width, boxHeight / height)
        val area = sqrt((boxWidth * boxHeight) / (width * height))
        val scale = min(fit, area)
        return width * scale to height * scale
    }

    /** Real box shape per system (width over height), for consistent cover tiles. */
    fun boxAspect(systemId: String): Float = BOX_ASPECTS[systemId] ?: DEFAULT_BOX_ASPECT

    const val DEFAULT_BOX_ASPECT = 0.72f

    private val BOX_ASPECTS = mapOf(
        "gb" to 1.0f, "gbc" to 1.0f, "gba" to 1.0f, "gg" to 1.0f, "ngp" to 1.0f,
        "ws" to 1.0f, "wsc" to 1.0f, "pokemini" to 1.0f, "virtualboy" to 1.0f,
        "nes" to 0.72f, "snes" to 0.72f, "genesis" to 0.72f, "sms" to 0.72f,
        "n64" to 0.72f, "atari2600" to 0.72f, "atari5200" to 0.72f, "atari7800" to 0.72f,
        "colecovision" to 0.72f, "intellivision" to 0.72f, "lynx" to 0.72f, "jaguar" to 0.72f,
        "pce" to 0.72f, "fds" to 0.72f, "sg1000" to 0.72f, "sega32x" to 0.72f, "c64" to 0.72f,
        "psx" to 1.0f, "saturn" to 1.0f, "segacd" to 1.0f, "dreamcast" to 1.0f,
        "pcecd" to 1.0f, "3do" to 1.0f, "neogeo" to 0.72f, "arcade" to 0.72f,
        "ps2" to 0.72f, "gc" to 0.72f, "wii" to 0.72f, "wiiu" to 0.72f, "xbox" to 0.72f,
        "x360" to 0.72f, "ps3" to 0.72f, "switch" to 0.62f, "switch2" to 0.62f,
        "nds" to 0.72f, "3ds" to 0.72f, "psp" to 0.72f, "vita" to 0.62f, "msx" to 0.72f,
        "gw" to 1.0f,
    )
}

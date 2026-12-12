package com.pockettaco.salsa

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

/** What happened to one game and slot during a scrape. */
enum class ScrapeOutcome { FOUND, MISSING, SKIPPED, UNSUPPORTED }

/** Plain counts at the end of a scrape, shown to the user as they are. */
data class ScrapeReport(
    val found: Int = 0,
    val missing: Int = 0,
    val skipped: Int = 0,
    val unsupported: Int = 0,
    val cancelled: Boolean = false,
) {
    operator fun plus(outcome: ScrapeOutcome): ScrapeReport = when (outcome) {
        ScrapeOutcome.FOUND -> copy(found = found + 1)
        ScrapeOutcome.MISSING -> copy(missing = missing + 1)
        ScrapeOutcome.SKIPPED -> copy(skipped = skipped + 1)
        ScrapeOutcome.UNSUPPORTED -> copy(unsupported = unsupported + 1)
    }
}

/**
 * Game pictures from the free libretro-thumbnails collection, into typed
 * slots (box art, title screen, screenshot are separate and never stand in
 * for each other).
 *
 * Scraping is opt-in only: nothing downloads because a game scrolled past.
 * The user runs "Scrape my library" in Settings, or refreshes one game from
 * its menu. Only games in the user's own library are ever fetched.
 */
object BoxArt {
    /**
     * Taco Launcher's console ids to the collection's names. Neo Geo and
     * arcade (MAME) are included; arcade files named by full title match,
     * and common short codes are resolved by [ARCADE_ALIASES]. There is no
     * Switch or Switch 2 collection in libretro-thumbnails, so those stay
     * unsupported and their games show the plain text tile.
     */
    private val COLLECTION = mapOf(
        "gba" to "Nintendo - Game Boy Advance", "gbc" to "Nintendo - Game Boy Color", "gb" to "Nintendo - Game Boy",
        "nes" to "Nintendo - Nintendo Entertainment System", "snes" to "Nintendo - Super Nintendo Entertainment System",
        "genesis" to "Sega - Mega Drive - Genesis", "sms" to "Sega - Master System - Mark III", "gg" to "Sega - Game Gear",
        "pce" to "NEC - PC Engine - TurboGrafx 16", "ngp" to "SNK - Neo Geo Pocket Color", "nds" to "Nintendo - Nintendo DS",
        "n64" to "Nintendo - Nintendo 64", "psx" to "Sony - PlayStation", "psp" to "Sony - PlayStation Portable",
        "dreamcast" to "Sega - Dreamcast", "saturn" to "Sega - Saturn", "segacd" to "Sega - Mega-CD - Sega CD",
        "sega32x" to "Sega - 32X", "sg1000" to "Sega - SG-1000", "ps2" to "Sony - PlayStation 2",
        "gc" to "Nintendo - GameCube", "wii" to "Nintendo - Wii", "3ds" to "Nintendo - Nintendo 3DS",
        "fds" to "Nintendo - Family Computer Disk System", "virtualboy" to "Nintendo - Virtual Boy",
        "pokemini" to "Nintendo - Pokemon Mini", "pcecd" to "NEC - PC Engine CD - TurboGrafx-CD",
        "ws" to "Bandai - WonderSwan", "wsc" to "Bandai - WonderSwan Color", "atari2600" to "Atari - 2600",
        "atari5200" to "Atari - 5200", "atari7800" to "Atari - 7800", "lynx" to "Atari - Lynx",
        "jaguar" to "Atari - Jaguar", "colecovision" to "Coleco - ColecoVision", "3do" to "The 3DO Company - 3DO",
        "gw" to "Handheld Electronic Game", "intellivision" to "Mattel - Intellivision",
        "msx" to "Microsoft - MSX", "c64" to "Commodore - 64",
        "ps3" to "Sony - PlayStation 3", "xbox" to "Microsoft - Xbox", "x360" to "Microsoft - Xbox 360",
        "wiiu" to "Nintendo - Wii U", "vita" to "Sony - PlayStation Vita",
        "neogeo" to "SNK - Neo Geo", "arcade" to "MAME",
    )

    /** Common arcade short codes to the full titles the MAME collection uses. */
    internal val ARCADE_ALIASES = mapOf(
        "pacman" to "Pac-Man", "mspacman" to "Ms. Pac-Man", "galaga" to "Galaga",
        "dkong" to "Donkey Kong", "frogger" to "Frogger", "digdug" to "Dig Dug",
        "centiped" to "Centipede", "asteroid" to "Asteroids", "defender" to "Defender",
        "joust" to "Joust", "robotron" to "Robotron", "qbert" to "Q-bert",
        "sf2" to "Street Fighter II", "sf2ce" to "Street Fighter II Champion Edition",
        "ssf2" to "Super Street Fighter II", "sfa3" to "Street Fighter Alpha 3",
        "mk" to "Mortal Kombat", "mk2" to "Mortal Kombat II", "mk3" to "Mortal Kombat 3",
        "mslug" to "Metal Slug", "mslug2" to "Metal Slug 2", "mslugx" to "Metal Slug X",
        "kof98" to "The King of Fighters '98", "kof2002" to "The King of Fighters 2002",
        "garou" to "Garou - Mark of the Wolves", "mvsc" to "Marvel vs. Capcom",
        "xmen" to "X-Men", "tmnt" to "Teenage Mutant Ninja Turtles",
        "simpsons" to "The Simpsons", "nbajam" to "NBA Jam", "outrun" to "Out Run",
        "hangon" to "Hang-On", "shinobi" to "Shinobi", "goldnaxe" to "Golden Axe",
        "ddragon" to "Double Dragon", "contra" to "Contra", "gradius" to "Gradius",
        "1942" to "1942", "1943" to "1943", "bublbobl" to "Bubble Bobble",
        "pang" to "Pang", "snowbros" to "Snow Bros.", "tetris" to "Tetris",
    )

    private val busy = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val gate = java.util.concurrent.Semaphore(3)
    private val hrefRegex = Regex("""href="([^"]+\.png)"""", RegexOption.IGNORE_CASE)

    fun init(context: Context) { Artwork.init(context) }

    fun supports(system: String) = system in COLLECTION

    /** The picture if it is on the phone already (never waits for the internet). */
    fun cached(game: Game, slot: ArtSlot = ArtSlot.BOXART): ImageBitmap? = Artwork.gameImage(slot, game)

    /**
     * Fetches one slot for one game, only ever called from an explicit user
     * action (scrape, or refresh this game). Already having the picture, or a
     * miss younger than 30 days, counts as skipped.
     */
    suspend fun fetchSlot(game: Game, slot: ArtSlot): ScrapeOutcome = withContext(Dispatchers.IO) {
        val folder = slot.libretroFolder ?: return@withContext ScrapeOutcome.UNSUPPORTED
        val system = game.system.id
        val collection = COLLECTION[system] ?: return@withContext ScrapeOutcome.UNSUPPORTED
        if (Artwork.existingGameFile(slot, game) != null) return@withContext ScrapeOutcome.SKIPPED
        if (Artwork.isFreshMiss(slot, game)) return@withContext ScrapeOutcome.SKIPPED
        val busyKey = "${slot.folder}/${game.system.id}/${Artwork.gameKey(game)}"
        if (!busy.add(busyKey)) return@withContext ScrapeOutcome.SKIPPED
        gate.acquire()
        try {
            val names = index(system, collection, folder)
                ?: return@withContext ScrapeOutcome.MISSING
            val baseName = game.file.substringBeforeLast('.')
            val searchName = if (system == "arcade" || system == "neogeo") {
                ARCADE_ALIASES[baseName.lowercase()] ?: baseName
            } else baseName
            val best = closest(searchName, names)
            if (best == null) {
                Artwork.markMiss(slot, game)
                return@withContext ScrapeOutcome.MISSING
            }
            val encodedFile = encodePathSegment("$best.png")
            val cdnUrl = "https://thumbnails.libretro.com/${encodePathSegment(collection)}/$folder/$encodedFile"
            val rawUrl = "https://raw.githubusercontent.com/libretro-thumbnails/${repo(collection)}/master/$folder/$encodedFile"
            val bytes = get(cdnUrl) ?: get(rawUrl)
            val bmp = bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            if (bmp == null) return@withContext ScrapeOutcome.MISSING
            saveScraped(slot, game, bmp)
            Artwork.missFile(slot, game).delete()
            withContext(Dispatchers.Main) { Artwork.changed() }
            ScrapeOutcome.FOUND
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ScrapeOutcome.MISSING
        } finally {
            gate.release(); busy.remove(busyKey)
        }
    }

    /** Trims see-through borders, shrinks, and saves keeping transparency when there is any. */
    private fun saveScraped(slot: ArtSlot, game: Game, source: Bitmap) {
        val trimmed = trimSeeThroughEdges(source)
        val scale = minOf(1f, 440f / maxOf(trimmed.width, trimmed.height))
        val small = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                trimmed,
                maxOf(1, (trimmed.width * scale).toInt()),
                maxOf(1, (trimmed.height * scale).toInt()),
                true,
            )
        } else trimmed
        val seeThrough = small.hasAlpha()
        val out = if (seeThrough) Artwork.gamePngFile(slot, game) else Artwork.gameFile(slot, game)
        out.parentFile?.mkdirs()
        out.outputStream().use {
            if (seeThrough) small.compress(Bitmap.CompressFormat.PNG, 100, it)
            else small.compress(Bitmap.CompressFormat.JPEG, 88, it)
        }
        Artwork.forget(out)
    }

    /** Clears one game's saved picture (or miss marker) in one slot so it can be fetched fresh. */
    fun clearOne(game: Game, slot: ArtSlot = ArtSlot.BOXART) {
        if (!Artwork.ready) return
        Artwork.gameFile(slot, game).delete()
        Artwork.gamePngFile(slot, game).delete()
        Artwork.missFile(slot, game).delete()
        Artwork.changed()
    }

    /** Saves a user-picked image as a game's box art. Returns an error message or null. */
    suspend fun setCustom(context: Context, game: Game, uri: Uri): String? = withContext(Dispatchers.IO) {
        if (!Artwork.ready) Artwork.init(context)
        val out = Artwork.gamePngFile(ArtSlot.BOXART, game)
        val err = savePicture(context, uri, out, maxSide = 600, square = false)
        if (err == null) {
            Artwork.gameFile(ArtSlot.BOXART, game).delete()
            Artwork.missFile(ArtSlot.BOXART, game).delete()
            withContext(Dispatchers.Main) { Artwork.changed() }
        }
        err
    }

    /**
     * Scrapes the chosen slots for exactly the games given (the user's own
     * library), reporting progress as (done, total) game-and-slot pairs.
     * Cancelling the calling coroutine stops the scrape between games.
     */
    suspend fun scrapeLibrary(
        games: List<Game>,
        slots: Set<ArtSlot>,
        onProgress: (done: Int, total: Int) -> Unit,
    ): ScrapeReport = withContext(Dispatchers.IO) {
        val wanted = slots.filter { it.libretroFolder != null }
        val total = games.size * wanted.size
        var report = ScrapeReport()
        var done = 0
        withContext(Dispatchers.Main) { onProgress(0, total) }
        try {
            for (game in games) {
                for (slot in wanted) {
                    currentCoroutineContext().ensureActive()
                    report += fetchSlot(game, slot)
                    done++
                    withContext(Dispatchers.Main) { onProgress(done, total) }
                }
            }
        } catch (_: CancellationException) {
            report = report.copy(cancelled = true)
        }
        report
    }

    /** Deletes every downloaded game picture in every slot. User system art is kept. */
    fun clear() = Artwork.clearGameArt()

    internal fun repo(collection: String) = collection.replace(' ', '_')
    internal fun encodePathSegment(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /** The names of every picture for one console folder, fetched once a month and kept. */
    private fun index(system: String, collection: String, folder: String): List<String>? {
        val root = Artwork.systemFile(ArtSlot.BOXART, system).parentFile?.parentFile ?: return null
        val file = File(root, "_index/${system}_$folder.txt")
        val month = 30L * 24 * 3600 * 1000
        if (file.exists() && System.currentTimeMillis() - file.lastModified() < month) {
            return file.readLines().filter { it.isNotBlank() }
        }

        // 1) Try thumbnails.libretro.com Nginx directory listing (fast, no GitHub API rate limit).
        val cdnNames = runCatching {
            val html = get("https://thumbnails.libretro.com/${encodePathSegment(collection)}/$folder/")?.decodeToString()
            if (html != null) {
                hrefRegex.findAll(html).mapNotNull { m ->
                    runCatching { URLDecoder.decode(m.groupValues[1], "UTF-8") }.getOrNull()
                        ?.substringAfterLast('/')
                        ?.takeIf { it.endsWith(".png", ignoreCase = true) }
                        ?.dropLast(4)
                }.distinct().toList()
            } else null
        }.getOrNull()?.takeIf { it.isNotEmpty() }

        val names = cdnNames ?: runCatching {
            // 2) Fallback to GitHub trees API.
            val json = get("https://api.github.com/repos/libretro-thumbnails/${repo(collection)}/git/trees/master:$folder")?.decodeToString()
                ?: return@runCatching null
            val tree = JSONObject(json).optJSONArray("tree") ?: return@runCatching null
            (0 until tree.length()).map { tree.getJSONObject(it).getString("path") }
                .filter { it.endsWith(".png") }.map { it.removeSuffix(".png") }
        }.getOrNull()

        if (names.isNullOrEmpty()) {
            if (file.exists()) return file.readLines().filter { it.isNotBlank() }
            return null
        }
        file.parentFile?.mkdirs()
        file.writeText(names.joinToString("\n"))
        return names
    }

    private val ROMAN = mapOf(
        "ii" to "2", "iii" to "3", "iv" to "4", "v" to "5", "vi" to "6", "vii" to "7",
        "viii" to "8", "ix" to "9", "x" to "10", "xi" to "11", "xii" to "12",
        "xiii" to "13", "xiv" to "14", "xv" to "15", "xvi" to "16",
    )

    /**
     * A name reduced for matching: brackets, disc numbers, a leading or
     * trailing "The", punctuation and roman numerals all normalised away.
     * "The Legend of Zelda (USA)" and "Legend of Zelda, The" both become
     * "legendofzelda"; "Final Fantasy VII (Disc 1)" becomes "finalfantasy7".
     */
    internal fun plain(s: String): String {
        var t = s.replace(Regex("""\([^)]*\)|\[[^\]]*\]"""), " ")
            .replace("&", " and ")
            .lowercase()
        t = t.replace(Regex("""\b(disc|disk|cd)\s*\d+\b"""), " ")
        val words = t.split(Regex("""[^a-z0-9]+""")).filter { it.isNotBlank() }.toMutableList()
        if (words.size > 1 && words.first() == "the") words.removeAt(0)
        if (words.size > 1 && words.last() == "the") words.removeAt(words.lastIndex)
        val mapped = words.mapIndexed { i, w ->
            if (words.size > 1 && i > 0) ROMAN[w] ?: w else w
        }
        return mapped.joinToString("")
    }

    /** The part before a subtitle separator, reduced the same way. */
    internal fun plainMainTitle(s: String): String {
        val noBrackets = s.replace(Regex("""\([^)]*\)|\[[^\]]*\]"""), " ")
        val main = noBrackets.split(Regex("""\s+-\s+|:\s+""")).firstOrNull() ?: noBrackets
        return plain(main)
    }

    internal fun closest(file: String, names: List<String>): String? {
        names.firstOrNull { it == file }?.let { return it }
        val want = plain(file)
        if (want.isEmpty()) return null
        fun rank(n: String) = when {
            "(USA" in n -> 0; "(World" in n -> 1; "(Europe" in n -> 2; else -> 3
        } * 10 + (if ("Rev" in n || "Beta" in n || "Proto" in n) 1 else 0)
        val same = names.filter { plain(it) == want }
        if (same.isNotEmpty()) return same.minByOrNull(::rank)
        // Subtitle differences: only when one candidate shares the main title,
        // so a sequel or spin-off can never be picked by mistake.
        val wantMain = plainMainTitle(file)
        if (wantMain.isNotEmpty() && wantMain != want) {
            val mainMatches = names.filter { plainMainTitle(it) == wantMain }
            val distinct = mainMatches.map { plain(it) }.distinct()
            if (distinct.size == 1) return mainMatches.minByOrNull(::rank)
        }
        return null
    }

    private fun get(url: String): ByteArray? {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 20000
        c.setRequestProperty("User-Agent", "TacoLauncher")
        return try {
            if (c.responseCode == 200) c.inputStream.use { it.readBytes() } else null
        } finally { c.disconnect() }
    }
}

/**
 * A game's picture in one declared slot: shown if it is on the phone, plain
 * text tile otherwise. Never downloads; scraping is the user's choice in
 * Settings. [slot] defaults to box art, the slot game lists declare.
 */
@Composable
fun rememberBoxArt(context: Context, game: Game, slot: ArtSlot = ArtSlot.BOXART): ImageBitmap? {
    val on = remember { Settings(context).boxArt }
    val cached = BoxArt.cached(game, slot)
    if (!on && cached == null) return null
    return cached
}

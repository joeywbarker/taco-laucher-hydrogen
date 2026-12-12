package com.pockettaco.salsa

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File

/** [title] is the file name without its extension; [file] is the whole file name. */
data class Game(val title: String, val uri: Uri, val system: GameSystem, val file: String = title) {
    /** The name to show, following the "Game names" choices in Settings. */
    val label: String get() = GameNames.label(file, title, system.id)
}

typealias Library = Map<GameSystem, List<Game>>

/**
 * Looks through the folder the user picked (and its subfolders) for game files
 * and sorts them by system. Runs off the main thread and calls [onProgress]
 * with the number of games found so far, so the screen can show a progress bar.
 *
 * Uses one database-style query per folder instead of asking about every file
 * one at a time, which is much faster with thousands of games.
 */
fun scanRoms(
    context: Context,
    folder: Uri,
    onlySystem: GameSystem? = null,
    onProgress: (Int) -> Unit = {},
): Library = organise(scanList(context, folder, onlySystem, onProgress))

/**
 * Scans the main games folder plus any per-system folders set in Settings.
 * A system with its own folder takes its games ONLY from that folder (the main
 * folder's copies of that system are left out, so nothing is listed twice).
 * In a per-system folder, every matching file (and every .zip/.7z) counts as that system,
 * except inside a subfolder named for a different console: those games keep their own
 * console (so a PS2 folder set one level too high doesn't swallow the 32X folder next to it).
 */
fun scanAll(context: Context, settings: Settings, onProgress: (Int) -> Unit = {}): Library {
    val all = mutableListOf<Game>()
    fun add(list: List<Game>) { all += list; onProgress(all.size) }
    val ownFolder = SYSTEMS.filter { s ->
        settings.folderFor(s.id)?.let { canStillRead(context, it) } == true
    }.toSet()
    settings.romFolder?.takeIf { canStillRead(context, it) }?.let { main ->
        add(scanList(context, main, null) { n -> onProgress(all.size + n) }.filter { it.system !in ownFolder })
    }
    for (system in ownFolder) {
        val folder = settings.folderFor(system.id) ?: continue
        // Games found in another console's subfolder only count if that console has no
        // folder of its own (otherwise they're already listed from there).
        add(scanList(context, folder, system) { n -> onProgress(all.size + n) }
            .filter { it.system == system || it.system !in ownFolder })
    }
    // The same file reached through two folders has two different addresses; match on the file itself.
    return organise(all.distinctBy { "${it.system.id}/" + fileKey(it.uri) })
}

/** "primary:ROMs/GBA/Game.gba"-style id of a file, the same however it was reached. */
fun fileKey(uri: Uri): String =
    runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: uri.toString()

/** A short, readable name for a picked folder, like "ROMs/GBA". */
fun folderLabel(folder: Uri?): String {
    if (folder == null) return "not set"
    val id = runCatching { DocumentsContract.getTreeDocumentId(folder) }.getOrNull() ?: return folder.toString()
    return id.substringAfter(':').ifEmpty { "Phone storage" }
}

private fun scanList(context: Context, folder: Uri, onlySystem: GameSystem?, onProgress: (Int) -> Unit): List<Game> {
    // Outside a console's folder, only a file ending that belongs to one console is a safe guess
    // (.gba, .nes...). Disc images like .iso, .cue, .chd and .bin are shared, so they need a folder.
    val shared = SYSTEMS.flatMap { it.inFolder }.toSet()
    val byExt = SYSTEMS.flatMap { s -> s.extensions.map { it to s } }.filter { it.first !in shared }
        .groupBy({ it.first }, { it.second }).filterValues { it.size == 1 }.mapValues { it.value.first() }
    val found = mutableListOf<Game>()
    val resolver = context.contentResolver
    val columns = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
    )

    /** [strict]: we're inside the per-system folder's own console, where every fitting file counts. */
    fun walk(docId: String, depth: Int, folderSystem: GameSystem?, strict: Boolean) {
        if (depth > 5) return
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, docId)
        val subfolders = mutableListOf<Pair<String, String>>()
        val here = mutableListOf<Game>()
        runCatching {
            resolver.query(children, columns, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    if (c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) {
                        subfolders += id to name
                        continue
                    }
                    // Hidden files: "._Game.gdi" is a leftover a Mac copies next to every file. It
                    // isn't a game, shows up as a second copy, and fails to start.
                    if (name.startsWith(".")) continue
                    val ext = name.substringAfterLast('.', "").lowercase()
                    val base = name.substringBeforeLast('.')
                    // .zip/.7z could be any console: use a tag in the name ("# NDS")
                    // or the folder it sits in ("nds", "Nintendo DS").
                    val fromArchive = if (ext in ARCHIVES) (systemFromTag(base) ?: folderSystem) else null
                    // Inside a folder named for a system (gamegear, dreamcast, "Sega - Saturn"...),
                    // that system wins for any of its file types, including shared ones like .iso.
                    val tagged = systemFromTag(base)
                    // Each console has its own folder, so inside one the folder decides: its games
                    // stay with it, and files that don't fit that console are left out.
                    val sys = if (folderSystem != null) {
                        if (fits(folderSystem, ext)) folderSystem else continue
                    } else byExt[ext] ?: tagged?.takeIf { fits(it, ext) } ?: fromArchive ?: continue
                    here += Game(base, DocumentsContract.buildDocumentUriUsingTree(folder, id), sys, name)
                }
            }
        }
        found += oneEntryPerGame(here) { uri -> readSmallText(context, uri) }
        onProgress(found.size)
        for ((id, name) in subfolders) {
            val named = systemFromText(name)
            // A subfolder named for a different console holds that console's games.
            if (named != null && named != folderSystem) walk(id, depth + 1, named, strict = false)
            else walk(id, depth + 1, named ?: folderSystem, strict)
        }
    }
    walk(DocumentsContract.getTreeDocumentId(folder), 0, onlySystem, strict = onlySystem != null)
    onProgress(found.size)
    return found
}

/** Files that list a disc's tracks or a game's discs. The game is started from these. */
private val PLAYLISTS = listOf("m3u", "gdi", "cue", "ccd", "toc", "mds")
/** Which file to keep when one game comes in several forms in the same folder, best first. */
private val PREFERRED = listOf("m3u", "chd", "pbp", "gdi", "cdi", "cue", "ccd", "mds", "toc", "iso", "cso", "rvz")
/** Files that can be one track of a disc. */
private val TRACK_FILES = setOf("bin", "img", "raw", "sub", "iso", "wav", "ape", "flac", "ogg", "mp3")
private val GDI_LINE = Regex("""^\d+\s+\d+\s+\d+\s+\d+\s+(\S+)""")
private val TRACK = Regex("""(?i)(\(\s*track\s*\d+\s*\)|^track\s*\d+$)""")
private val QUOTED = Regex("\"([^\"]+)\"")

/** A game file reduced to plain text, so the one-entry-per-game rules can be unit tested. */
internal data class RomEntry(val title: String, val file: String, val systemId: String)

/**
 * One folder's games, with each game listed once. A disc game is often a .cue or .gdi plus a
 * file per track ("Tomb Raider (Track 1).bin", "track03.raw"); only the .cue/.gdi starts it, so
 * the track files are left out. Discs named in an .m3u are left out for the .m3u. And the same
 * game in two forms ("Game.gdi" and "Game.cdi") is listed once, using the better one.
 */
private fun oneEntryPerGame(games: List<Game>, read: (Uri) -> String?): List<Game> {
    if (games.size < 2) return games
    val byEntry = games.associateBy { RomEntry(it.title, it.file, it.system.id) }
    val kept = dedupeRomEntries(byEntry.keys.toList()) { entry ->
        byEntry[entry]?.let { read(it.uri) }
    }
    return kept.mapNotNull { byEntry[it] }
}

/** The pure rules behind [oneEntryPerGame]. [read] gives a playlist file's text, or null. */
internal fun dedupeRomEntries(entries: List<RomEntry>, read: (RomEntry) -> String?): List<RomEntry> {
    if (entries.size < 2) return entries
    fun ext(g: RomEntry) = g.file.substringAfterLast('.', "").lowercase()
    val lists = entries.filter { ext(it) in PLAYLISTS }
    var keep = entries
    if (lists.isNotEmpty()) {
        // Track files: "(Track 2)" or "track02", or named after a .cue/.gdi in this folder
        // ("Game (USA).cue" with "Game (USA) (Track 01).bin").
        fun afterList(g: RomEntry) = lists.any { l ->
            g.title == l.title || g.title.startsWith(l.title + " (") || g.title.startsWith(l.title + " [")
        }
        keep = keep.filter { g -> g in lists || ext(g) !in TRACK_FILES || !(TRACK.containsMatchIn(g.title) || afterList(g)) }
        // Anything still named inside a playlist. Only read them when there's something to check.
        if (keep.size > lists.size || lists.any { ext(it) == "m3u" }) {
            val tracksLeft = keep.any { it !in lists && ext(it) in TRACK_FILES }
            val named = lists.filter { ext(it) == "m3u" || tracksLeft }
                .flatMap { l -> filesNamedIn(read(l) ?: "") }.toSet()
            keep = keep.filter { it in lists && ext(it) == "m3u" || it.file.lowercase() !in named }
        }
    }
    // Same game, same console, different file type: keep the best one.
    fun rank(g: RomEntry) = PREFERRED.indexOf(ext(g)).let { if (it < 0) PREFERRED.size else it }
    return keep.groupBy { it.systemId + "/" + normalise(it.title) }.values.map { same -> same.minBy { rank(it) } }
}

/** File names listed in a .cue ("FILE "x.bin" BINARY"), .gdi ("1 0 4 2352 track01.bin 0") or .m3u. */
internal fun filesNamedIn(text: String): List<String> = text.lineSequence().mapNotNull { raw ->
    val line = raw.trim()
    if (line.isEmpty() || line.startsWith("#")) return@mapNotNull null
    val name = QUOTED.find(line)?.groupValues?.get(1)
        ?: if (line.startsWith("FILE ", ignoreCase = true)) line.substring(5).substringBeforeLast(' ')
        else GDI_LINE.find(line)?.groupValues?.get(1)
            ?: if (line.uppercase().startsWith("TRACK ") || line.uppercase().startsWith("INDEX ")) null else line
    name?.substringAfterLast('/')?.substringAfterLast('\\')?.lowercase()
}.toList()

/** The first 64 KB of a small text file such as a .cue, or null if it can't be read. */
private fun readSmallText(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.openInputStream(uri)?.use { s ->
        val buf = ByteArray(65536); val n = s.read(buf); if (n <= 0) "" else String(buf, 0, n, Charsets.ISO_8859_1)
    }
}.getOrNull()

private fun organise(games: List<Game>): Library {
    val entries = games.map { RomEntry(it.title, it.file, it.system.id) }
    val byEntry = games.associateBy { RomEntry(it.title, it.file, it.system.id) }
    val systems = SYSTEMS.associateBy { it.id }
    return organiseEntries(entries).entries.associate { (id, list) ->
        systems.getValue(id) to list.mapNotNull { byEntry[it] }
    }
}

/** Groups plain entries by system id, systems in screen order, games in title order. */
internal fun organiseEntries(entries: List<RomEntry>): Map<String, List<RomEntry>> =
    entries.groupBy { it.systemId }
        .mapValues { (_, list) -> list.sortedBy { GameNames.sortKey(it.title) } }
        .toSortedMap(compareBy { id -> SYSTEMS.indexOfFirst { it.id == id } })

/** True if Android still lets us read the folder the user picked before. */
fun canStillRead(context: Context, folder: Uri): Boolean =
    context.contentResolver.persistedUriPermissions.any { it.uri == folder && it.isReadPermission }

/* ---------- Saved game list, so it appears instantly next time ---------- */

private fun cacheFile(context: Context) = File(context.filesDir, "library.tsv")

fun saveLibrary(context: Context, library: Library) = runCatching {
    cacheFile(context).bufferedWriter().use { w ->
        library.values.flatten().forEach { w.write("${it.system.id}\t${it.uri}\t${it.title}\t${it.file}\n") }
    }
}

fun loadLibrary(context: Context): Library {
    val file = cacheFile(context)
    if (!file.exists()) return emptyMap()
    val systems = SYSTEMS.associateBy { it.id }
    val games = runCatching {
        file.readLines().mapNotNull { line ->
            val parts = line.split('\t', limit = 4)
            if (parts.size < 3) return@mapNotNull null
            val sys = systems[parts[0]] ?: return@mapNotNull null
            Game(parts[2], Uri.parse(parts[1]), sys, parts.getOrElse(3) { parts[2] })
        }
    }.getOrDefault(emptyList())
    return organise(games)
}

private val ARCHIVES = setOf("zip", "7z")

/** True if a file with ending [ext] can be a game for [s] when it sits in that system's folder. */
internal fun fits(s: GameSystem, ext: String) = ext in s.extensions || ext in s.inFolder || ext in ARCHIVES

/** Folder names people commonly use for each system (compared without spaces or punctuation). */
internal val FOLDER_NAMES = mapOf(
    "gb" to listOf("gb", "gameboy"),
    "gbc" to listOf("gbc", "gameboycolor"),
    "gba" to listOf("gba", "gameboyadvance"),
    "nes" to listOf("nes", "famicom", "nintendoentertainmentsystem"),
    "snes" to listOf("snes", "supernintendo", "superfamicom", "sfc", "supernintendoentertainmentsystem", "snesna"),
    "n64" to listOf("n64", "nintendo64"),
    "sms" to listOf("sms", "mastersystem", "segamastersystem"),
    "gg" to listOf("gg", "gamegear", "segagamegear"),
    "pce" to listOf("pce", "pcengine", "tg16", "turbografx", "turbografx16", "supergrafx"),
    "ngp" to listOf("ngp", "ngpc", "neogeopocket", "neogeopocketcolor"),
    "nds" to listOf("nds", "ds", "nintendods"),
    "genesis" to listOf("genesis", "megadrive", "md", "segagenesis", "segamegadrive"),
    "psx" to listOf("psx", "ps1", "playstation", "playstation1", "sonyplaystation"),
    "psp" to listOf("psp", "playstationportable"),
    "dreamcast" to listOf("dreamcast", "dc", "segadreamcast"),
    "saturn" to listOf("saturn", "segasaturn"),
    "segacd" to listOf("segacd", "megacd", "segamegacd"),
    "sega32x" to listOf("sega32x", "32x", "megadrive32x", "genesis32x"),
    "sg1000" to listOf("sg1000", "segasg1000"),
    "ps2" to listOf("ps2", "playstation2", "sonyplaystation2"),
    "gc" to listOf("gc", "gamecube", "nintendogamecube"),
    "wii" to listOf("wii", "nintendowii"),
    "3ds" to listOf("3ds", "n3ds", "nintendo3ds"),
    "ps3" to listOf("ps3", "playstation3", "sonyplaystation3"),
    "xbox" to listOf("xbox", "microsoftxbox", "xboxoriginal"),
    "x360" to listOf("x360", "xbox360", "microsoftxbox360"),
    "wiiu" to listOf("wiiu", "nintendowiiu"),
    "switch" to listOf("switch", "nsw", "nintendoswitch"),
    "switch2" to listOf("switch2", "nsw2", "nintendoswitch2"),
    "vita" to listOf("vita", "psvita", "playstationvita", "sonyplaystationvita"),
    "fds" to listOf("fds", "famicomdisksystem"),
    "virtualboy" to listOf("virtualboy", "vb"),
    "pokemini" to listOf("pokemini", "pokemonmini"),
    "pcecd" to listOf("pcecd", "pcenginecd", "tgcd", "turbografxcd", "turbografx16cd"),
    "ws" to listOf("ws", "wonderswan"),
    "wsc" to listOf("wsc", "wonderswancolor"),
    "neogeo" to listOf("neogeo", "neogeoaes", "neogeomvs"),
    "arcade" to listOf("arcade", "mame", "fbneo", "fba", "finalburnneo", "cps1", "cps2", "cps3", "mame2003", "mame2003plus"),
    "atari2600" to listOf("atari2600", "2600", "a2600"),
    "atari5200" to listOf("atari5200", "5200"),
    "atari7800" to listOf("atari7800", "7800"),
    "lynx" to listOf("lynx", "atarilynx"),
    "jaguar" to listOf("jaguar", "atarijaguar"),
    "colecovision" to listOf("colecovision", "coleco"),
    "intellivision" to listOf("intellivision", "intv"),
    "msx" to listOf("msx", "msx1", "msx2"),
    "c64" to listOf("c64", "commodore64"),
    "3do" to listOf("3do", "panasonic3do", "3dointeractive", "3dointeractivemultiplayer"),
    "gw" to listOf("gw", "gameandwatch", "gamewatch", "gamenwatch", "nintendogameandwatch", "nintendogamewatch"),
)

/** "Sega - Game Gear", "game_gear", "GameGear" all become "segagamegear"/"gamegear". */
internal fun normalise(text: String) = text.lowercase().filter { it.isLetterOrDigit() }

private val MAKERS = listOf("nintendo", "sega", "sony", "nec", "snk", "atari", "bandai", "microsoft", "commodore", "panasonic")

/** Words people add to folder names ("SNES ROMs", "PS2 Games", "Roms - GBA") that don't name a console. */
private val FILLER_WORDS = listOf("roms", "rom", "games", "game", "isos", "iso", "collection", "files", "library")

internal fun systemFromText(text: String): GameSystem? {
    matchSystem(normalise(text))?.let { return it }
    // Leave out notes in brackets, so "Sega CD (USA)" or "PS2 [ISOs]" still match.
    val plain = text.replace(Regex("""\([^)]*\)|\[[^\]]*\]"""), " ")
    // Try again without filler words, so "Sega 32X ROMs" still means the 32X.
    var t = normalise(plain)
    for (w in FILLER_WORDS) {
        if (t.endsWith(w) && t.length > w.length) t = t.removeSuffix(w)
        if (t.startsWith(w) && t.length > w.length) t = t.removePrefix(w)
    }
    return matchSystem(t)
}

private fun matchSystem(t: String): GameSystem? {
    if (t.isEmpty()) return null
    val bare = MAKERS.firstOrNull { t.startsWith(it) && t.length > it.length }?.let { t.removePrefix(it) }
    val id = FOLDER_NAMES.entries.firstOrNull { (_, names) -> t in names || (bare != null && bare in names) }?.key
    return SYSTEMS.firstOrNull { it.id == id }
}

/** Reads tags like "Contra 4 # NDS" or "Contra 4 (NDS)" or "[GBA]". */
internal fun systemFromTag(name: String): GameSystem? {
    val tag = Regex("""(?:#\s*|[(\[])\s*([A-Za-z0-9 ]+?)\s*[)\]]?\s*$""").find(name)
        ?.groupValues?.get(1) ?: return null
    return systemFromText(tag)
}


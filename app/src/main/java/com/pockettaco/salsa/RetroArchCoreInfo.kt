package com.pockettaco.salsa

/**
 * Extra facts about RetroArch cores that the RetroArch check and game launch use:
 * which cores a system can pick from, which BIOS files a core wants, and which core
 * options Taco Launcher sets for a system before starting a game.
 */

/** The cores to offer for a system: its list, plus the [current] core if it isn't in the list. */
fun coreChoicesFor(system: String, current: String): List<Pair<String, String>> {
    val list = CORE_OPTIONS[system].orEmpty()
    return if (list.any { it.first == current }) list else listOf(current to current) + list
}

/**
 * A BIOS note. [required] false means most games play without it. Files go in RetroArch's
 * "system" folder ([folder] is a folder inside it, if any). [anyOne] true means any one of
 * the files is enough.
 */
data class BiosNote(val files: List<String>, val required: Boolean, val folder: String = "", val anyOne: Boolean = false,
    val extra: String? = null)

/** BIOS notes by system, then core. Source: docs.libretro.com core pages. */
private val BIOS_NOTES: Map<String, Map<String, BiosNote>> = mapOf(
    "colecovision" to mapOf(
        "gearcoleco" to BiosNote(listOf("colecovision.rom"), required = true,
            extra = "coleco.rom also works (same file, other name)."),
        "jollycv" to BiosNote(listOf("coleco.rom"), required = true,
            extra = "colecovision.rom is the same file under another name: copy it as coleco.rom."),
        "bluemsx" to BiosNote(listOf("Machines", "Databases"), required = true,
            extra = "These are folders, not files. RetroArch's Online Updater → Core System Files Downloader → blueMSX.zip puts them there."),
    ),
    "msx" to mapOf("bluemsx" to BiosNote(listOf("Machines", "Databases"), required = true,
        extra = "These are folders, not files. RetroArch's Online Updater → Core System Files Downloader → blueMSX.zip puts them there.")),
    "sg1000" to mapOf("bluemsx" to BiosNote(listOf("Machines", "Databases"), required = true,
        extra = "These are folders, not files. RetroArch's Online Updater → Core System Files Downloader → blueMSX.zip puts them there.")),
    "segacd" to mapOf(
        "genesis_plus_gx" to BiosNote(listOf("bios_CD_U.bin", "bios_CD_E.bin", "bios_CD_J.bin"), required = true,
            extra = "One per region: U for US games, E for Europe, J for Japan."),
        "picodrive" to BiosNote(listOf("bios_CD_U.bin", "bios_CD_E.bin", "bios_CD_J.bin"), required = true,
            extra = "One per region: U for US games, E for Europe, J for Japan."),
    ),
    "pcecd" to mapOf(
        "mednafen_pce_fast" to BiosNote(listOf("syscard3.pce"), required = true),
        "mednafen_pce" to BiosNote(listOf("syscard3.pce"), required = true),
    ),
    "fds" to mapOf("fceumm" to BiosNote(listOf("disksys.rom"), required = true)),
    "intellivision" to mapOf("freeintv" to BiosNote(listOf("exec.bin", "grom.bin"), required = true)),
    "lynx" to mapOf("handy" to BiosNote(listOf("lynxboot.img"), required = true)),
    "3do" to mapOf("opera" to BiosNote(listOf("panafz10.bin", "panafz1.bin", "goldstar.bin"), required = true, anyOne = true)),
    "psx" to mapOf(
        "swanstation" to BiosNote(listOf("scph5501.bin", "scph5500.bin", "scph5502.bin"), required = true,
            extra = "One per region: 5501 for US games, 5500 for Japan, 5502 for Europe."),
        "mednafen_psx" to BiosNote(listOf("scph5501.bin", "scph5500.bin", "scph5502.bin"), required = true,
            extra = "One per region: 5501 for US games, 5500 for Japan, 5502 for Europe."),
        "pcsx_rearmed" to BiosNote(listOf("scph1001.bin"), required = false),
    ),
    "ps2" to mapOf("pcsx2" to BiosNote(listOf("a PlayStation 2 BIOS (.bin)"), required = true, folder = "pcsx2/bios")),
    "dreamcast" to mapOf("flycast" to BiosNote(listOf("dc_boot.bin", "dc_flash.bin"), required = false, folder = "dc",
        extra = "Use the .gdi, .cdi or .chd file, and keep a .gdi's track files in the same folder as it.")),
    "saturn" to mapOf("yabasanshiro" to BiosNote(listOf("saturn_bios.bin"), required = false)),
    "atari7800" to mapOf("prosystem" to BiosNote(listOf("7800 BIOS (U).rom"), required = false)),
    "atari5200" to mapOf("a5200" to BiosNote(listOf("5200.rom"), required = false,
        extra = "If games don't start, this is the first thing to add.")),
    "nds" to mapOf(
        "melonds" to BiosNote(listOf("bios7.bin", "bios9.bin", "firmware.bin"), required = false),
        "melondsds" to BiosNote(listOf("bios7.bin", "bios9.bin", "firmware.bin"), required = false),
    ),
    "pokemini" to mapOf("pokemini" to BiosNote(listOf("bios.min"), required = false)),
)

fun biosNote(system: String, core: String): BiosNote? = BIOS_NOTES[system]?.get(core)

/** Plain text for a BIOS note, for the RetroArch check. */
fun biosText(note: BiosNote): String = buildString {
    val where = if (note.folder.isEmpty()) "RetroArch's \"system\" folder" else "the \"${note.folder}\" folder inside RetroArch's \"system\" folder"
    val list = note.files.joinToString(if (note.anyOne) " or " else ", ")
    if (note.required) append("Needs BIOS: $list, in $where. Without it, games usually won't start. You can still test.")
    else append("BIOS optional: $list, in $where. Most games play without it; add it if one doesn't.")
    note.extra?.let { append(" ").append(it) }
}

/**
 * Core options Taco Launcher sets for a system before starting a game, so a core that plays
 * several consoles runs the right one instead of guessing ("Auto"). Keys and values as
 * RetroArch saves them in a core options file.
 */
private val FORCED_CORE_OPTIONS: Map<String, Map<String, Map<String, String>>> = mapOf(
    "genesis_plus_gx" to mapOf(
        "genesis" to mapOf("genesis_plus_gx_system_hw" to "mega drive / genesis"),
        "sms" to mapOf("genesis_plus_gx_system_hw" to "master system"),
        "gg" to mapOf("genesis_plus_gx_system_hw" to "game gear"),
    ),
    "bluemsx" to mapOf(
        "colecovision" to mapOf("bluemsx_msxtype" to "ColecoVision"),
        "sg1000" to mapOf("bluemsx_msxtype" to "SEGA - SG-1000"),
    ),
)

fun forcedCoreOptions(core: String, system: String): Map<String, String> =
    FORCED_CORE_OPTIONS[core]?.get(system).orEmpty()

/** The core id in a RetroArch LIBRETRO path, e.g. ".../cores/genesis_plus_gx_libretro_android.so". */
fun coreIdFromPath(path: String?): String? =
    path?.substringAfterLast('/')?.removeSuffix("_libretro_android.so")?.takeIf { it.isNotEmpty() }

/** Sets [options] in a core options file's text, keeping every other line as it was. */
fun mergeCoreOptions(existing: String, options: Map<String, String>): String {
    val lines = existing.lines().filter { it.isNotBlank() }.toMutableList()
    options.forEach { (key, value) ->
        val line = "$key = \"$value\""
        val i = lines.indexOfFirst { it.substringBefore('=').trim() == key }
        if (i >= 0) lines[i] = line else lines += line
    }
    return lines.joinToString("\n", postfix = "\n")
}

package com.pockettaco.salsa

/** Who made each console, for "Sort by maker". */
val SYSTEM_MAKER: Map<String, String> = mapOf(
    "gb" to "Nintendo", "gbc" to "Nintendo", "gba" to "Nintendo", "nes" to "Nintendo", "snes" to "Nintendo",
    "n64" to "Nintendo", "nds" to "Nintendo", "gc" to "Nintendo", "wii" to "Nintendo", "3ds" to "Nintendo",
    "wiiu" to "Nintendo", "switch" to "Nintendo", "switch2" to "Nintendo", "fds" to "Nintendo",
    "virtualboy" to "Nintendo", "pokemini" to "Nintendo", "gw" to "Nintendo",
    "genesis" to "Sega", "sms" to "Sega", "gg" to "Sega", "dreamcast" to "Sega", "saturn" to "Sega",
    "segacd" to "Sega", "sega32x" to "Sega", "sg1000" to "Sega",
    "psx" to "Sony", "ps2" to "Sony", "ps3" to "Sony", "psp" to "Sony", "vita" to "Sony",
    "xbox" to "Microsoft", "x360" to "Microsoft",
    "pce" to "NEC", "pcecd" to "NEC",
    "ngp" to "SNK", "neogeo" to "SNK",
    "ws" to "Bandai", "wsc" to "Bandai",
    "atari2600" to "Atari", "atari5200" to "Atari", "atari7800" to "Atari", "lynx" to "Atari", "jaguar" to "Atari",
    "colecovision" to "Coleco", "intellivision" to "Mattel", "3do" to "3DO",
    "msx" to "Computers", "c64" to "Computers", "arcade" to "Arcade",
)

/** Which console generation each one belongs to, for "Sort by generation" (arcade and computers last). */
val SYSTEM_GENERATION: Map<String, Int> = mapOf(
    "atari2600" to 2, "atari5200" to 2, "colecovision" to 2, "intellivision" to 2, "gw" to 2,
    "nes" to 3, "fds" to 3, "sms" to 3, "sg1000" to 3, "atari7800" to 3,
    "snes" to 4, "genesis" to 4, "pce" to 4, "pcecd" to 4, "segacd" to 4, "sega32x" to 4, "neogeo" to 4,
    "gb" to 4, "gg" to 4, "lynx" to 4,
    "psx" to 5, "n64" to 5, "saturn" to 5, "3do" to 5, "jaguar" to 5, "virtualboy" to 5, "gbc" to 5,
    "ngp" to 5, "ws" to 5, "wsc" to 5, "pokemini" to 5,
    "ps2" to 6, "gc" to 6, "dreamcast" to 6, "xbox" to 6, "gba" to 6,
    "wii" to 7, "ps3" to 7, "x360" to 7, "nds" to 7, "psp" to 7,
    "3ds" to 8, "wiiu" to 8, "vita" to 8, "switch" to 8,
    "switch2" to 9,
)

private val MAKER_ORDER = listOf("Nintendo", "Sega", "Sony", "Microsoft", "NEC", "SNK", "Atari", "Bandai",
    "Coleco", "Mattel", "3DO", "Arcade", "Computers")

fun makerOf(id: String) = SYSTEM_MAKER[id] ?: "Other"
fun generationOf(id: String) = SYSTEM_GENERATION[id] ?: 99

/** Consoles grouped by who made them, oldest first within each maker. */
fun sortByMaker(ids: List<String>): List<String> = ids.sortedWith(
    compareBy<String>({ MAKER_ORDER.indexOf(makerOf(it)).let { i -> if (i < 0) 99 else i } }, { generationOf(it) }))

/** Consoles from the oldest generation to the newest; within one, grouped by maker. */
fun sortByGeneration(ids: List<String>): List<String> = ids.sortedWith(
    compareBy<String>({ generationOf(it) }, { MAKER_ORDER.indexOf(makerOf(it)).let { i -> if (i < 0) 99 else i } }))

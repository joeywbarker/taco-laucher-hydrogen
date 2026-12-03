package com.pockettaco.salsa.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pockettaco.salsa.*

private fun isRetroArchPkg(e: Emulator) = e.pkg.startsWith("com.retroarch") || "retroarch" in e.name.lowercase()

/** The name RetroArch's Core Downloader shows in brackets, e.g. "mGBA". */
fun coreDisplayName(system: String, core: String): String =
    CORE_OPTIONS[system]?.firstOrNull { it.first == core }?.second ?: core

/**
 * Whether a system has worked with a core on this phone. Android doesn't let one app look inside
 * another app's private files, so Taco Launcher can't see RetroArch's cores; a test game tells us.
 * Kept per RetroArch app, system and core: a core that works for Genesis says nothing about
 * Game Gear, and reinstalling RetroArch loses its cores.
 */
enum class TestResult { NONE, WORKING, MISPLACED, NOT_WORKING }
private fun resultKey(pkg: String, system: String, core: String) = "sysTest_${pkg}_${system}_$core"
fun testResult(context: Context, pkg: String, system: String, core: String): TestResult =
    context.getSharedPreferences("taco", Context.MODE_PRIVATE).getString(resultKey(pkg, system, core), null)
        ?.let { v -> TestResult.entries.firstOrNull { it.name == v } } ?: TestResult.NONE
private fun setTestResult(context: Context, pkg: String, system: String, core: String, r: TestResult) =
    context.getSharedPreferences("taco", Context.MODE_PRIVATE).edit().putString(resultKey(pkg, system, core), r.name).apply()

/**
 * RetroArch and cores check: is RetroArch installed, and for each system that has games, which
 * core it uses and whether it works. Each system is one row; tapping it opens its Test button,
 * core and test game choices, BIOS note and fix steps. When you come back from a test, it asks
 * whether it worked.
 */
@Composable
fun RetroArchCheckSection(
    activity: MainActivity, library: Library, first: FocusRequester? = null,
    /** Opens the Game picture screen, for "it works, but the picture is in the wrong place". */
    onFixPicture: (() -> Unit)? = null,
) {
    var tick by remember { mutableIntStateOf(0) }
    // Re-check every couple of seconds, so installing RetroArch ticks it off by itself.
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(2000); tick++ } }
    val installed = remember(tick) { installedEmulators(activity) }
    val retroArch = installed.firstOrNull { isRetroArchPkg(it) }
    // The system being tested, waiting for "did it work?", and the game it started.
    var testing by remember { mutableStateOf<GameSystem?>(null) }
    var testingGame by remember { mutableStateOf<Game?>(null) }
    // The game picked for each system's test (system id to game); the first game if none.
    var testGames by remember { mutableStateOf(mapOf<String, Game>()) }
    // The open row (system id), and which list is open in it: "core" or "game".
    var open by remember { mutableStateOf<String?>(null) }
    var picker by remember { mutableStateOf<String?>(null) }
    // When the last test started: a second tap in the same moment doesn't start it twice.
    var lastStart by remember { mutableLongStateOf(0L) }
    // The answers only work once you're back from the game (and a moment after), so taps made
    // while the game was starting can't answer for you.
    var answersFrom by remember { mutableLongStateOf(Long.MAX_VALUE) }
    var answersReady by remember { mutableStateOf(false) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME && answersFrom != Long.MAX_VALUE)
                answersFrom = System.currentTimeMillis() + 1200
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(answersFrom) {
        answersReady = false
        if (answersFrom == Long.MAX_VALUE) return@LaunchedEffect
        kotlinx.coroutines.delay((answersFrom - System.currentTimeMillis()).coerceAtLeast(0))
        answersReady = true
    }
    var firstUsed = false
    fun focusFirst(): FocusRequester? = if (!firstUsed && first != null) { firstUsed = true; first } else null
    val grey = Color(0xFFAAAAAA)
    val yellow = Color(0xFFFFD25A)

    if (retroArch == null) {
        GameCard("⚠ RetroArch isn't installed: Get RetroArch (free)",
            "RetroArch is the free app that plays GB, GBC, GBA, NES, SNES, Genesis and almost every other system here. " +
                "Taco Launcher's screen looks and hotkeys are made for it. This ticks off by itself once it's installed.",
            SETTINGS_LOOK, tile = "!", focusRequester = focusFirst()) { openStorePage(activity, "com.retroarch") }
    } else {
        Text("✓ ${retroArch.name} is installed", color = Color.White, modifier = Modifier.padding(horizontal = 16.dp))
    }

    val systems = library.filter { it.value.isNotEmpty() }.entries.sortedByDescending { it.value.size }
    if (systems.isEmpty()) {
        Text("No games found yet, so there's nothing to test. Pick your games folder first and this fills in.",
            color = grey, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
        return
    }

    fun startTest(sys: GameSystem, game: Game, plain: Boolean) {
        val now = System.currentTimeMillis()
        if (now - lastStart < 1500) return
        lastStart = now
        testing = sys; testingGame = game
        answersFrom = now + 5000
        // "plain": RetroArch's own settings, without Taco Launcher's picture/hotkey file.
        RetroArchPlacement.skipNext = plain
        playGameNow(activity, game)
    }

    val pending = testing
    if (pending != null) {
        val game = testingGame ?: library[pending]?.firstOrNull()
        val emu = currentEmulator(activity, pending, installed)
        val core = coreFor(activity, pending.id, game?.file)
        Text("How did \"${game?.label ?: pending.name}\" go?", color = yellow, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp))
        val wait = if (answersReady) null else "One moment…"
        fun answer(r: TestResult) {
            if (!answersReady) return
            if (emu != null) setTestResult(activity, emu.pkg, pending.id, core, r)
            open = pending.id; testing = null; testingGame = null; answersFrom = Long.MAX_VALUE; tick++
        }
        GameCard("Working, and it looks right", wait ?: "${pending.name} is ready", SETTINGS_LOOK, tile = "✓",
            focusRequester = focusFirst()) { answer(TestResult.WORKING) }
        GameCard("Working, but the picture is in the wrong place", wait ?: "Too low, too high, or the wrong size: shows how to fix it",
            SETTINGS_LOOK, tile = "↕") { answer(TestResult.MISPLACED) }
        GameCard("Not working", wait ?: "Shows how to fix it", SETTINGS_LOOK, tile = "✗") { answer(TestResult.NOT_WORKING) }
        GameCard("Not sure yet", wait ?: "Back to the list without saving an answer", SETTINGS_LOOK, tile = "?") {
            if (answersReady) { open = pending.id; testing = null; testingGame = null; answersFrom = Long.MAX_VALUE }
        }
        return
    }

    Text("Tap a system to test it, change its core, or see what it needs.", color = grey,
        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))

    systems.forEach { (sys, games) ->
        val emu = currentEmulator(activity, sys, installed)
        if (emu == null) {
            GameCard("⚠ ${sys.name}: nothing can play it yet",
                "${games.size} game${if (games.size == 1) "" else "s"} found. Get RetroArch to play them.",
                SETTINGS_LOOK, tile = "!", focusRequester = focusFirst()) { openStorePage(activity, "com.retroarch") }
            return@forEach
        }
        if (!isRetroArchPkg(emu)) {
            GameCard("✓ ${sys.name}", "Plays in ${emu.name}. No RetroArch core needed.", SETTINGS_LOOK, tile = "✓",
                focusRequester = focusFirst()) {}
            return@forEach
        }
        val testGame = testGames[sys.id]?.takeIf { it in games } ?: games.first()
        val core = coreFor(activity, sys.id, testGame.file)
        val coreName = coreDisplayName(sys.id, core)
        val result = remember(tick, emu.pkg, sys.id, core) { testResult(activity, emu.pkg, sys.id, core) }
        val bios = biosNote(sys.id, core)
        val isOpen = open == sys.id
        val status = when (result) {
            TestResult.WORKING -> "✓ Working"
            TestResult.MISPLACED -> "✓ Working, picture needs fixing"
            TestResult.NOT_WORKING -> "✗ Not working"
            TestResult.NONE -> "Not tested"
        }
        val tile = when (result) {
            TestResult.WORKING -> "✓"; TestResult.MISPLACED -> "↕"; TestResult.NOT_WORKING -> "✗"; TestResult.NONE -> "?"
        }
        val biosFlag = if (bios?.required == true) " · needs BIOS" else ""
        GameCard("${if (isOpen) "▾" else "▸"} ${sys.name}: $status",
            "$coreName core · ${games.size} game${if (games.size == 1) "" else "s"}$biosFlag",
            SETTINGS_LOOK, tile = tile, highlight = isOpen, focusRequester = focusFirst()) {
            open = if (isOpen) null else sys.id; picker = null
        }
        if (!isOpen) return@forEach

        Column(Modifier.padding(start = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (bios != null) Text(biosText(bios), color = if (bios.required) yellow else grey,
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
            GameCard(if (result == TestResult.NONE) "Test ${sys.name}" else "Test ${sys.name} again",
                "Starts \"${testGame.label}\" with $coreName. Press Home to come back here.",
                SETTINGS_LOOK, tile = "▶") { startTest(sys, testGame, plain = false) }

            if (result == TestResult.NOT_WORKING) {
                Text(buildString {
                    append("${sys.name} isn't working with $coreName. Try these in order: ")
                    append("1) Force stop RetroArch (one left running shows a black screen for the next game). ")
                    append("2) Test with RetroArch's own settings. ")
                    if (bios?.required == true) append("3) Add the BIOS above. 4) ") else append("3) ")
                    append("Check RetroArch has the core: Main Menu → Online Updater → Core Downloader, the one ending in ($coreName). ")
                    append("Or pick another core below.")
                }, color = yellow, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
                GameCard("Force stop ${emu.name}", "Opens App info: tap Force stop, then come back",
                    SETTINGS_LOOK, tile = "■") { openAppInfo(activity, emu.pkg) }
                GameCard("Test with RetroArch's own settings", "Same game and core, without Taco Launcher's picture settings",
                    SETTINGS_LOOK, tile = "▶") { startTest(sys, testGame, plain = true) }
                GameCard("Open RetroArch", "Full screen, to download the core or add BIOS files", SETTINGS_LOOK, tile = "⤴") {
                    openAppFullScreen(activity, emu.pkg)
                }
            }
            if (result == TestResult.MISPLACED) {
                Text("If the picture was too low or too high, first check your Taco Line sits right on the Taco's " +
                    "top edge. Then set where games go in Game picture: drag the green line, or use Anchor to " +
                    "Bottom so the game ends exactly at the Taco Line.",
                    color = yellow, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
                if (onFixPicture != null) GameCard("Open Game picture", "Height, Anchor to Top or Bottom, and fill",
                    SETTINGS_LOOK, tile = "🎮") { onFixPicture() }
            }

            val coreChoices = coreChoicesFor(sys.id, core)
            GameCard("Core: $coreName",
                if (coreChoices.size > 1) "Change which RetroArch core plays ${sys.name}" else "The only core Taco Launcher knows for ${sys.name}",
                SETTINGS_LOOK, tile = "⚙") { picker = if (picker == "core") null else "core" }
            if (picker == "core") coreChoices.forEach { (id, name) ->
                val r = testResult(activity, emu.pkg, sys.id, id)
                val mark = when (r) { TestResult.WORKING, TestResult.MISPLACED -> " · working"; TestResult.NOT_WORKING -> " · not working"; else -> "" }
                val needs = biosNote(sys.id, id)?.takeIf { it.required }?.let { " · needs BIOS" }.orEmpty()
                GameCard(if (id == core) "✓ $name" else name,
                    "In RetroArch's Core Downloader it ends in ($name)$mark$needs", SETTINGS_LOOK, tile = "•",
                    highlight = id == core) {
                    activity.settings.setCoreFor(sys.id, id)
                    picker = null; tick++
                }
            }
            if (games.size > 1) {
                GameCard("Test game: ${testGame.label}", "Pick which ${sys.name} game the test starts",
                    SETTINGS_LOOK, tile = "🎮") { picker = if (picker == "game") null else "game" }
                if (picker == "game") {
                    val sorted = games.sortedBy { it.label.lowercase() }
                    sorted.take(60).forEach { g ->
                        GameCard(if (g == testGame) "✓ ${g.label}" else g.label, null, SETTINGS_LOOK,
                            tile = "•", highlight = g == testGame) {
                            testGames = testGames + (sys.id to g); picker = null
                        }
                    }
                    if (sorted.size > 60) Text("Showing the first 60 of ${sorted.size}.",
                        color = grey, style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp))
                }
            }
        }
    }
}

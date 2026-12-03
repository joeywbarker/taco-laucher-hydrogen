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
 * Whether a RetroArch core has played a game on this phone. Android doesn't let one app look inside
 * another app's private files, so Taco Launcher can't see RetroArch's cores; a test game tells us.
 * Kept per RetroArch app, since reinstalling RetroArch loses its cores.
 */
private fun coreKey(pkg: String, core: String) = "coreWorks_${pkg}_$core"
fun coreKnownWorking(context: Context, pkg: String, core: String) =
    context.getSharedPreferences("taco", Context.MODE_PRIVATE).getBoolean(coreKey(pkg, core), false)
private fun setCoreWorking(context: Context, pkg: String, core: String, works: Boolean) =
    context.getSharedPreferences("taco", Context.MODE_PRIVATE).edit().putBoolean(coreKey(pkg, core), works).apply()

/**
 * RetroArch and cores check: is RetroArch installed, and for each system that has games, which
 * core it uses and whether it has played a game yet. A Test button starts a game; when you come
 * back, it asks whether it played, and shows the exact steps to download the core if not.
 */
@Composable
fun RetroArchCheckSection(
    activity: MainActivity, library: Library, first: FocusRequester? = null,
    /** Opens the Game picture screen, for "it played, but the picture is in the wrong place". */
    onFixPicture: (() -> Unit)? = null,
) {
    var tick by remember { mutableIntStateOf(0) }
    // Re-check every couple of seconds, so installing RetroArch ticks it off by itself.
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(2000); tick++ } }
    val installed = remember(tick) { installedEmulators(activity) }
    val retroArch = installed.firstOrNull { isRetroArchPkg(it) }
    // The system being tested, waiting for "did it play?", and the game it started.
    var testing by remember { mutableStateOf<GameSystem?>(null) }
    var testingGame by remember { mutableStateOf<Game?>(null) }
    // The game picked for each system's test (system id to game); the first game if none.
    var testGames by remember { mutableStateOf(mapOf<String, Game>()) }
    // Which list is open: system id to "core" or "game".
    var picker by remember { mutableStateOf<Pair<String, String>?>(null) }
    // Systems that didn't play: show the download steps.
    var failed by remember { mutableStateOf(setOf<String>()) }
    // Systems that played but whose picture was in the wrong place: offer the Game picture screen.
    var misplaced by remember { mutableStateOf(setOf<String>()) }
    // A Test button pressed once asks for a second press (so a quick double tap can't start a
    // game by accident); the system it's waiting on, and when.
    var armed by remember { mutableStateOf<String?>(null) }
    var armedAt by remember { mutableLongStateOf(0L) }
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
            color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
        return
    }

    fun startTest(sys: GameSystem, game: Game, plain: Boolean) {
        testing = sys; testingGame = game
        answersFrom = System.currentTimeMillis() + 5000
        // "plain": RetroArch's own settings, without Taco Launcher's picture/hotkey file.
        RetroArchPlacement.skipNext = plain
        playGameNow(activity, game)
    }

    val pending = testing
    if (pending != null) {
        val game = testingGame ?: library[pending]?.firstOrNull()
        val emu = currentEmulator(activity, pending, installed)
        val core = coreFor(activity, pending.id, game?.file)
        Text("How did \"${game?.label ?: pending.name}\" go?", color = Color(0xFFFFD25A), fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp))
        val wait = if (answersReady) null else "One moment…"
        fun answer(block: () -> Unit) { if (answersReady) { block(); testing = null; testingGame = null; answersFrom = Long.MAX_VALUE } }
        GameCard("Played and looks right", wait ?: "${pending.name} is ready", SETTINGS_LOOK, tile = "✓",
            focusRequester = focusFirst()) {
            answer {
                if (emu != null) setCoreWorking(activity, emu.pkg, core, true)
                failed = failed - pending.id; misplaced = misplaced - pending.id
            }
        }
        GameCard("Played, but the picture was in the wrong place", wait ?: "Too low, too high, or the wrong size: shows how to fix it",
            SETTINGS_LOOK, tile = "↕") {
            answer {
                if (emu != null) setCoreWorking(activity, emu.pkg, core, true)
                failed = failed - pending.id; misplaced = misplaced + pending.id
            }
        }
        GameCard("Didn't play", wait ?: "Shows how to fix it", SETTINGS_LOOK, tile = "✗") {
            answer {
                if (emu != null) setCoreWorking(activity, emu.pkg, core, false)
                failed = failed + pending.id; misplaced = misplaced - pending.id
            }
        }
        return
    }

    systems.forEach { (sys, games) ->
        val emu = currentEmulator(activity, sys, installed)
        if (emu == null) GameCard("⚠ Nothing can play ${sys.name} yet: Get RetroArch",
                "${games.size} ${sys.name} game${if (games.size == 1) "" else "s"} found, but no installed app plays them.",
                SETTINGS_LOOK, tile = "!", focusRequester = focusFirst()) { openStorePage(activity, "com.retroarch") }
        else if (!isRetroArchPkg(emu)) Column(Modifier.padding(horizontal = 16.dp)) {
                Text("✓ ${sys.name}: plays in ${emu.name}", color = Color.White)
                Text("No RetroArch core needed.", color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
            }
        else {
                val testGame = testGames[sys.id]?.takeIf { it in games } ?: games.first()
                val core = coreFor(activity, sys.id, testGame.file)
                val coreName = coreDisplayName(sys.id, core)
                val coreChoices = CORE_OPTIONS[sys.id].orEmpty()
                // Core and game pickers, shown for every RetroArch system (working or not).
                @Composable fun Pickers() {
                    if (coreChoices.size > 1) {
                        GameCard("Core: $coreName", "Change which RetroArch core plays ${sys.name}",
                            SETTINGS_LOOK, tile = "⚙") {
                            picker = if (picker == sys.id to "core") null else sys.id to "core"
                        }
                        if (picker == sys.id to "core") coreChoices.forEach { (id, name) ->
                            GameCard(if (id == core) "✓ $name" else name,
                                "In RetroArch's Core Downloader it ends in ($name)", SETTINGS_LOOK, tile = "•",
                                highlight = id == core) {
                                activity.settings.setCoreFor(sys.id, id)
                                failed = failed - sys.id
                                picker = null; tick++
                            }
                        }
                    }
                    if (games.size > 1) {
                        GameCard("Test game: ${testGame.label}", "Pick which ${sys.name} game the test starts",
                            SETTINGS_LOOK, tile = "🎮") {
                            picker = if (picker == sys.id to "game") null else sys.id to "game"
                        }
                        if (picker == sys.id to "game") {
                            val sorted = games.sortedBy { it.label.lowercase() }
                            sorted.take(60).forEach { g ->
                                GameCard(if (g == testGame) "✓ ${g.label}" else g.label, null, SETTINGS_LOOK,
                                    tile = "•", highlight = g == testGame) {
                                    testGames = testGames + (sys.id to g); picker = null
                                }
                            }
                            if (sorted.size > 60) Text("Showing the first 60 of ${sorted.size}.",
                                color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }
                val works = remember(tick, emu.pkg, core) { coreKnownWorking(activity, emu.pkg, core) }
                if (works && sys.id !in failed) Column(Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("✓ ${sys.name}: the $coreName core works", color = Color.White)
                    Pickers()
                    if (sys.id in misplaced) {
                        Text("If the picture was too low or too high, first check your Taco Line sits right on the Taco's " +
                            "top edge. Then set where games go in Game picture: drag the green line, or use Anchor to " +
                            "Bottom so the game ends exactly at the Taco Line.",
                            color = Color(0xFFFFD25A), style = MaterialTheme.typography.bodySmall)
                        if (onFixPicture != null) GameCard("Open Game picture", "Height, Anchor to Top or Bottom, and fill",
                            SETTINGS_LOOK, tile = "🎮", focusRequester = focusFirst()) { onFixPicture() }
                    }
                } else {
                    // Taco Launcher can't see inside RetroArch, so "missing core" is only one possible cause.
                    if (sys.id in failed) Text(
                        "${sys.name} didn't play with the $coreName core. Try these in order: 1) Force stop RetroArch " +
                            "(a RetroArch left running shows a black screen for the next game). 2) Test again with " +
                            "RetroArch's own settings. 3) Check RetroArch has the core: Main Menu → Online Updater → " +
                            "Core Downloader, the one ending in ($coreName), or pick another core here.",
                        color = Color(0xFFFFD25A), style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp))
                    val isArmed = armed == sys.id && System.currentTimeMillis() - armedAt < 5000
                    GameCard(if (isArmed) "Press again to start the ${sys.name} test" else "Test ${sys.name} (uses the $coreName core)",
                        if (isArmed) "Starts \"${testGame.label}\". Press Home to come back here afterwards."
                        else "Starts one of your games, after you press a second time",
                        SETTINGS_LOOK, tile = "▶", highlight = isArmed, focusRequester = focusFirst()) {
                        val now = System.currentTimeMillis()
                        if (armed != sys.id || now - armedAt > 5000) { armed = sys.id; armedAt = now }
                        // A second press, not part of the same quick burst of taps.
                        else if (now - armedAt >= 700) {
                            armed = null
                            startTest(sys, testGame, plain = false)
                        }
                    }
                    if (sys.id in failed) {
                        GameCard("Force stop ${emu.name}", "Opens App info: tap Force stop, then come back",
                            SETTINGS_LOOK, tile = "■") { openAppInfo(activity, emu.pkg) }
                        GameCard("Test with RetroArch's own settings", "Same game and core, without Taco Launcher's picture settings",
                            SETTINGS_LOOK, tile = "▶") { startTest(sys, testGame, plain = true) }
                        GameCard("Open RetroArch", "Full screen, to download the $coreName core", SETTINGS_LOOK, tile = "⤴") {
                            openAppFullScreen(activity, emu.pkg)
                        }
                    }
                    Pickers()
                }
        }
    }
}

package com.pockettaco.salsa.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pockettaco.salsa.*

private sealed interface Screen {
    data object Home : Screen
    /** A system's games; [favorites] shows only its ★ favorites. */
    data class Games(val system: GameSystem, val favorites: Boolean = false, val recent: Boolean = false) : Screen
    /** Favorites from every system. */
    data object Favorites : Screen
    /** The last 10 different games you played. */
    data object Recent : Screen
    data object Apps : Screen
    data object GetEmulators : Screen
    data class Search(val system: GameSystem? = null) : Screen
}

/**
 * Which screen was open and which game was selected in each list, kept while Taco Launcher is
 * running. The menus are rebuilt after a game window or Settings closes; this puts you back
 * on the same list, on the same game.
 */
private object BrowserMemory {
    var screen: Screen = Screen.Home
    var lastSystem: GameSystem? = null
    val picked = HashMap<String, Game>()
}

/**
 * Console-style browser: glowing bubbles for each system, then a list of
 * game cards. D-pad moves, A picks, B goes back one level.
 */
@Composable
fun GameBrowser(
    activity: MainActivity,
    library: Library,
    scan: ScanState,
    onPickFolder: () -> Unit,
    onOpenSettings: () -> Unit,
    onRescan: () -> Unit = {},
) {
    var screen by remember { mutableStateOf(BrowserMemory.screen) }
    var showThemes by remember { mutableStateOf(false) }
    var lastSystem by remember { mutableStateOf(BrowserMemory.lastSystem) }
    SideEffect { BrowserMemory.screen = screen; BrowserMemory.lastSystem = lastSystem }
    var accent by remember { mutableStateOf(Color(0xFF4B2FD6)) }
    // Checked again whenever you come back to the launcher (say, after installing one).
    val emulators = remember(FocusKick.count.intValue) { installedEmulators(activity) }
    // A phone with no emulators: offer downloads first (once per visit).
    var offeredDownloads by remember { mutableStateOf(false) }
    LaunchedEffect(emulators.isEmpty()) {
        if (emulators.isEmpty() && !offeredDownloads) { offeredDownloads = true; screen = Screen.GetEmulators }
    }
    val tacoName by activity.watcher.deviceName.collectAsStateWithLifecycle()

    // "Always open this game list": when Taco Launcher opens, go straight into that console's
    // games (once per opening; B goes to the home screen). Waits for the games to be found.
    LaunchedEffect(library, scan.scanning) {
        if (Custom.startListHandled) return@LaunchedEffect
        val spot = Custom.startSpot
        if (!Custom.startInList || spot == null || !spot.startsWith("sys:")) { Custom.startListHandled = true; return@LaunchedEffect }
        val system = library.keys.firstOrNull { it.id == spot.removePrefix("sys:") }
        if (system == null || library[system].isNullOrEmpty()) {
            if (!scan.scanning && library.isNotEmpty()) Custom.startListHandled = true
            return@LaunchedEffect
        }
        Custom.startListHandled = true
        lastSystem = system
        screen = Screen.Games(system)
    }

    // Play a game with its system's emulator; ask about RetroArch setup first if needed.
    var askSetup by remember { mutableStateOf<Game?>(null) }
    // A game's menu opened from the home screen (Start, or press and hold).
    var homeMenuFor by remember { mutableStateOf<Game?>(null) }
    val play: (Game) -> Unit = { game ->
        val emu = emulatorForGame(activity, game, emulators)
        if (emu != null && isRetroArch(emu) && !activity.settings.retroArchPadReady) {
            askSetup = game
        } else {
            launchGame(activity, game.system, emu, emulatorChoices(activity, game.system, emulators), game)
        }
    }
    val playRandom: (List<Game>) -> Unit = { list ->
        if (list.isEmpty()) Toast.makeText(activity, "No games here yet", Toast.LENGTH_SHORT).show()
        else {
            val game = list.random()
            Toast.makeText(activity, "🎲 ${game.label}", Toast.LENGTH_SHORT).show()
            play(game)
        }
    }
    // Worked out once per change, not on every redraw (thousands of games make this slow).
    val customVersion = Custom.version.intValue
    var hiddenTick by remember { mutableIntStateOf(0) }
    val shown = remember(library, customVersion) { arrange(library.entries.map { it.key to it.value }) }
    val allGames = remember(shown, hiddenTick) {
        shown.flatMap { it.second }.filterNot { activity.settings.isGameHidden(it) }
    }
    val allFavorites = remember(allGames, customVersion) { Custom.favoritesIn(allGames) }
    val recent = remember(library, customVersion, hiddenTick) {
        Custom.recentIn(library).filterNot { activity.settings.isGameHidden(it) }
    }

    DisposableEffect(screen) {
        val handler: () -> Boolean = {
            val s = screen
            when {
                s is Screen.Games && (s.favorites || s.recent) -> { screen = Screen.Games(s.system); true }
                s != Screen.Home -> { screen = Screen.Home; true }
                // B on home lands on the action toolbar, first button.
                else -> HomeToolbarFocus.first?.let { runCatching { it.requestFocus() }; true } ?: false
            }
        }
        activity.onBackRequest = handler
        onDispose { if (activity.onBackRequest === handler) activity.onBackRequest = null }
    }

    ConsoleBackground(accent, Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // The new Black & Gold home has no top strip: every bit of room above the Taco goes to games.
            if (!(screen == Screen.Home && Custom.homeView == HomeView.GOLD)) StatusBar(activity, tacoName)
            if (scan.scanning) {
                Text("Looking for games… ${scan.count} found", color = TextDim, fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 20.dp))
                LinearProgressIndicator(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                    color = accent, trackColor = Color.White.copy(alpha = 0.1f),
                )
            }
            val setupFor = askSetup
            if (setupFor != null) Box(Modifier.weight(1f)) {
                val emu = emulatorForGame(activity, setupFor, emulators)
                val choices = emulatorChoices(activity, setupFor.system, emulators)
                RetroArchSetupPrompt(
                    activity,
                    onSetUp = { emu?.let { openAppFitted(activity, it.pkg) }; askSetup = null },
                    onPlay = { askSetup = null; launchGame(activity, setupFor.system, emu, choices, setupFor) },
                    onDone = {
                        activity.settings.retroArchPadReady = true
                        askSetup = null
                        launchGame(activity, setupFor.system, emu, choices, setupFor)
                    },
                    onCancel = { askSetup = null },
                )
            } else Box(Modifier.weight(1f)) {
            AnimatedContent(
                targetState = screen,
                transitionSpec = {
                    val forward = targetState != Screen.Home
                    (slideInHorizontally { if (forward) it / 4 else -it / 4 } + fadeIn()) togetherWith
                        (slideOutHorizontally { if (forward) -it / 4 else it / 4 } + fadeOut())
                },
                modifier = Modifier.fillMaxSize(),
                label = "screen",
            ) { s ->
                when (s) {
                    Screen.Home -> if (homeMenuFor != null) {
                        val g = homeMenuFor!!
                        GameMenu(activity, g, onPlay = { homeMenuFor = null; play(g) },
                            onHiddenChanged = { hiddenTick++ }) { homeMenuFor = null }
                    } else HomeScreen(
                        activity, library, emulators.size, scan, lastSystem,
                        onFocusSystem = { id ->
                            accent = lookFor(id).bottom
                            // Remember the console you're on, so coming back selects it again.
                            library.keys.firstOrNull { it.id == id }?.let { lastSystem = it }
                        },
                        onOpenSystem = { lastSystem = it; screen = Screen.Games(it) },
                        favoriteCount = allFavorites.size,
                        onOpenFavorites = { screen = Screen.Favorites },
                        onRandom = { playRandom(allGames) },
                        lastPlayed = recent.firstOrNull(),
                        onLastPlayed = {
                            val last = recent.firstOrNull()
                            if (last != null) play(last)
                            else Toast.makeText(activity, "Play any game once, then Quick Start jumps right back into it.", Toast.LENGTH_LONG).show()
                        },
                        recentCount = recent.size,
                        onOpenRecent = { screen = Screen.Recent },
                        onOpenApps = { screen = Screen.Apps },
                        onOpenSettings = onOpenSettings,
                        onPickFolder = onPickFolder,
                        onRescan = onRescan,
                        onPlayGame = { play(it) },
                        onSearch = { screen = Screen.Search() },
                        onGameMenu = { homeMenuFor = it },
                        onOpenThemes = { showThemes = true },
                    )
                    is Screen.Games -> GamesList(activity, s.system, library[s.system].orEmpty(), emulators,
                        favoritesOnly = s.favorites, recentOnly = s.recent, onPlay = play, onRandom = playRandom,
                        onOpenFavorites = { screen = Screen.Games(s.system, favorites = true) },
                        onOpenRecent = { screen = Screen.Games(s.system, recent = true) },
                        onOpenSearch = { screen = Screen.Search(s.system) },
                        onHiddenChanged = { hiddenTick++ },
                        onRescan = onRescan, onGetEmulators = { screen = Screen.GetEmulators }) {
                        screen = if (s.favorites || s.recent) Screen.Games(s.system) else Screen.Home
                    }
                    Screen.Favorites -> AllGamesList(activity, "★ Favorites", "${allFavorites.size} games from every system",
                        allFavorites, "Random favorite", null, onPlay = play, onRandom = playRandom,
                        onHiddenChanged = { hiddenTick++ }) {
                        screen = Screen.Home
                    }
                    Screen.Recent -> AllGamesList(activity, "🕘 Recently played", "Your last ${recent.size} different games",
                        recent, "Random recent", "Nothing played yet. Games you start show up here, newest first.",
                        onPlay = play, onRandom = playRandom, onHiddenChanged = { hiddenTick++ }) {
                        screen = Screen.Home
                    }
                    Screen.Apps -> EmulatorList(activity, emulators,
                        onGetMore = { screen = Screen.GetEmulators }) { screen = Screen.Home }
                    Screen.GetEmulators -> GetEmulatorsList(activity, emulators) { screen = Screen.Home }
                    is Screen.Search -> {
                        var searchMenuFor by remember { mutableStateOf<Game?>(null) }
                        if (searchMenuFor != null) {
                            val g = searchMenuFor!!
                            GameMenu(activity, g, onPlay = { searchMenuFor = null; play(g) },
                                onHiddenChanged = { hiddenTick++ }) { searchMenuFor = null }
                        } else {
                            GameSearchScreen(
                                activity = activity,
                                allGames = shown.flatMap { it.second },
                                systemFilter = s.system,
                                onPlay = play,
                                onMenu = { searchMenuFor = it },
                                onBack = { screen = s.system?.let { sys -> Screen.Games(sys) } ?: Screen.Home },
                            )
                        }
                    }
                }
            }
            if (showThemes) ThemePickerPanel { showThemes = false }
            }
            if (setupFor == null) HintBar(activity, browserHints(activity, screen))
        }
    }
}

/**
 * The hints along the bottom. With a controller they name its buttons; after you touch the
 * screen they become touch tips. Either way each button hint can be tapped.
 */
private fun browserHints(activity: MainActivity, screen: Screen): List<Hint> {
    val touch = TouchControls.touchTips()
    val hold = TouchControls.hold.value
    val back = Hint("B", "Back", TacoButton.B)
    return if (screen == Screen.Home) {
        val panel = TouchControls.homePanelOpen.value
        if (touch) listOfNotNull(
            if (panel) Hint("B", "Close", TacoButton.B) else Hint("", "👆 Tap to open" + if (hold) " · hold for menu" else ""),
            if (!panel) Hint("≡", "Start: menu", TacoButton.START) else null,
            if (!panel) Hint("◫", "Select: view", TacoButton.SELECT) else null,
        ) else listOfNotNull(
            Hint("A", "Open", TacoButton.A),
            if (panel) Hint("B", "Close", TacoButton.B) else null,
            if (!panel) Hint("≡", "Start: menu", TacoButton.START) else null,
            if (!panel) Hint("◫", "Select: view", TacoButton.SELECT) else null,
        )
    } else {
        val lists = screen is Screen.Games || screen == Screen.Favorites || screen == Screen.Recent
        val fav = activity.settings.favoriteButton?.takeIf { it != TacoButton.A && it != TacoButton.B }
        if (touch) listOfNotNull(
            if (lists) Hint("", "👆 Tap to play" + if (hold) " · hold for menu" else "") else null,
            back,
            if (screen is Screen.Games) Hint("◫", "Select: view", TacoButton.SELECT) else null,
        ) else listOfNotNull(
            Hint("A", if (lists) "Play" else "Open", TacoButton.A),
            back,
            if (lists && fav != null) Hint(fav.label, "Favorite", fav) else null,
            if (lists) Hint("≡", "Start: menu", TacoButton.START) else null,
        )
    }
}

@Composable
private fun GamesList(
    activity: MainActivity,
    system: GameSystem,
    games: List<Game>,
    emulators: List<Emulator>,
    favoritesOnly: Boolean,
    recentOnly: Boolean,
    onPlay: (Game) -> Unit,
    onRandom: (List<Game>) -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenRecent: () -> Unit,
    onOpenSearch: () -> Unit,
    onHiddenChanged: () -> Unit,
    onRescan: () -> Unit,
    onGetEmulators: () -> Unit,
    onBack: () -> Unit,
) {
    val look = lookFor(system.id)
    var systemFolder by remember { mutableStateOf(activity.settings.folderFor(system.id)) }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                com.pockettaco.salsa.keepFolderAccess(activity, uri)
            }
            activity.settings.setFolderFor(system.id, uri)
            systemFolder = uri
            onRescan()
        }
    }
    var hiddenVersion by remember { mutableIntStateOf(0) }
    val visibleGames = remember(games, hiddenVersion, activity.settings.hiddenGames) {
        games.filterNot { activity.settings.isGameHidden(it) }
    }
    val hiddenCount = games.size - visibleGames.size
    var sortMode by remember { mutableStateOf(activity.settings.gameSort) }
    val favorites = Custom.favoritesIn(visibleGames)
    val recentGames = Custom.recentFor(visibleGames)
    val inFolder = favoritesOnly || recentOnly
    val list = remember(visibleGames, favorites, recentGames, favoritesOnly, recentOnly, sortMode) {
        when {
            favoritesOnly -> favorites
            recentOnly -> recentGames
            else -> when (sortMode) {
                "recent" -> visibleGames.sortedWith(
                    compareByDescending<Game> { PlayTime.lastPlayed(activity, it) }
                        .thenBy { GameNames.sortKey(it.title) },
                )
                "playtime" -> visibleGames.sortedWith(
                    compareByDescending<Game> { PlayTime.seconds(activity, it) }
                        .thenBy { GameNames.sortKey(it.title) },
                )
                "favorites" -> visibleGames.sortedWith(
                    compareByDescending<Game> { it in favorites }
                        .thenBy { GameNames.sortKey(it.title) },
                )
                else -> visibleGames
            }
        }
    }
    val choices = remember(emulators) { emulatorChoices(activity, system, emulators) }
    var current by remember(choices) { mutableStateOf(currentEmulator(activity, system, emulators)) }
    var menuFor by remember { mutableStateOf<Game?>(null) }
    val spotKey = "games:${system.id}:" + if (favoritesOnly) "fav" else if (recentOnly) "recent" else "all"
    var focused by remember(spotKey) { mutableStateOf(BrowserMemory.picked[spotKey]) }
    SideEffect { focused?.let { BrowserMemory.picked[spotKey] = it } }
    val gridState = rememberGridSpot(spotKey)

    GameButtons(activity, menuOpen = menuFor != null, focused = { focused?.takeIf { it in visibleGames } },
        onMenu = { menuFor = it }, onSelect = { Custom.nextGameView(system.id) })

    menuFor?.let { game ->
        GameMenu(activity, game, onPlay = { menuFor = null; onPlay(game) },
            onHiddenChanged = { hiddenVersion++; onHiddenChanged() }) { menuFor = null }
        return
    }

    // L / R jump to the previous / next letter, with a big letter shown for a moment.
    var jumpLetter by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val headerRows = (if (!inFolder && Custom.lastIn(visibleGames) != null) 1 else 0) + (if (!inFolder) 2 else 0)
    val latestList by rememberUpdatedState(list)
    val menuOpen by rememberUpdatedState(menuFor != null)
    DisposableEffect(Unit) {
        val hook: (Int) -> Unit = hook@{ dir ->
            if (menuOpen) return@hook
            val all = latestList
            if (all.isEmpty()) return@hook
            // Same key the list is sorted by, so "The Adventures of…" counts as A.
            fun letter(g: Game) = GameNames.sortKey(g.title).firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.let { if (it.isDigit()) '#' else it } ?: '#'
            val from = focused?.let { all.indexOf(it) }?.takeIf { it >= 0 } ?: 0
            val here = letter(all[from])
            val to = if (dir > 0) {
                (from + 1 until all.size).firstOrNull { letter(all[it]) != here } ?: (all.size - 1)
            } else {
                // Start of this letter, or if already there, start of the previous letter.
                var i = from
                while (i > 0 && letter(all[i - 1]) == here) i--
                if (i == from && i > 0) { val prev = letter(all[i - 1]); i--; while (i > 0 && letter(all[i - 1]) == prev) i-- }
                i
            }
            focused = all[to]
            jumpLetter = letter(all[to]).toString()
            scope.launch {
                gridState.scrollToItem(to + headerRows)
                FocusKick.kick()
                kotlinx.coroutines.delay(700)
                jumpLetter = null
            }
        }
        activity.onShoulder = hook
        onDispose { if (activity.onShoulder === hook) activity.onShoulder = null }
    }

    // Focus the game you were on (or the first one), also after a menu closes.
    val target = focused?.takeIf { it in list } ?: list.firstOrNull()
    val toolbarFocus = remember { FocusRequester() }
    val gameFocus = remember { FocusRequester() }
    // Coming back to this list: if the game you were on isn't on screen, scroll to it first.
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(FocusKick.count.intValue, list.isEmpty()) {
        withFrameNanos { }
        if (!placed && target != null) {
            placed = true
            val row = list.indexOf(target) + headerRows
            if (gridState.layoutInfo.visibleItemsInfo.none { it.index == row }) {
                runCatching { gridState.scrollToItem(row) }
                withFrameNanos { }
            }
        }
        runCatching { if (target != null) gameFocus.requestFocus() else toolbarFocus.requestFocus() }
    }

    jumpLetter?.let { l ->
        androidx.compose.ui.window.Popup(alignment = Alignment.Center) {
            Box(Modifier.size(110.dp).background(Color.Black.copy(alpha = 0.75f),
                androidx.compose.foundation.shape.RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
                Text(l, color = Color(0xFFFFD25A), fontSize = 64.sp, fontWeight = FontWeight.Black)
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text(if (favoritesOnly) "★ Favorites" else if (recentOnly) "🕘 Recently played" else systemName(system),
                    color = if (goldLook) Gold.Main else TextBright, fontSize = 26.sp, fontWeight = FontWeight.Bold,
                    fontFamily = if (goldLook) Gold.Heading else androidx.compose.ui.text.font.FontFamily.Default, maxLines = 1)
                Text(
                    if (favoritesOnly) "${systemName(system)} · ${list.size} favorites"
                    else if (recentOnly) "${systemName(system)} · last ${list.size} games, newest first"
                    else "${visibleGames.size} games · ${current?.name ?: "no emulator yet"}" +
                        (if (hiddenCount > 0) " · $hiddenCount hidden" else "") +
                        if (visibleGames.size > 12 && (sortMode == "az" || sortMode == "favorites")) " · L / R: jump A–Z" else "",
                    color = if (goldLook) Gold.Dim else TextDim, fontSize = 13.sp, maxLines = 1,
                )
            }
        }
        val view = Custom.gameView(system.id)
        val sortModes = listOf("az" to "A–Z", "favorites" to "★ First", "recent" to "Recent", "playtime" to "Most played")
        val sortLabel = sortModes.firstOrNull { it.first == sortMode }?.second ?: "A–Z"
        // One slim row of small buttons instead of big cards, so the games get the screen.
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ToolbarButton("←", "Back", SETTINGS_LOOK, toolbarFocus, onBack)
            if (!inFolder && visibleGames.isNotEmpty()) {
                ToolbarButton("🔍", "Search", SEARCH_LOOK, onClick = onOpenSearch)
                ToolbarButton("↕", sortLabel, SETTINGS_LOOK) {
                    val idx = sortModes.indexOfFirst { it.first == sortMode }
                    val next = sortModes[(idx + 1) % sortModes.size].first
                    sortMode = next
                    activity.settings.gameSort = next
                }
            }
            ToolbarButton("🎲", "Random", RANDOM_LOOK) { onRandom(list) }
            if (choices.isEmpty()) ToolbarButton("↓", "Get an emulator", EMULATORS_LOOK, onClick = onGetEmulators)
            else ToolbarButton("▶", "Open ${current?.name ?: "emulator"}", EMULATORS_LOOK) {
                current?.let { openAppFitted(activity, it.pkg) }
            }
            if (choices.size > 1) ToolbarButton("⇄", "Switch emulator", EMULATORS_LOOK) {
                val next = choices[(choices.indexOf(current) + 1) % choices.size]
                current = next
                activity.settings.setEmulatorFor(system.id, next.pkg)
            }
            ToolbarButton("◫", view.label, SETTINGS_LOOK) { Custom.nextGameView(system.id) }
            if (!inFolder) ToolbarButton("📁", if (systemFolder == null) "Add folder" else folderLabel(systemFolder), SETTINGS_LOOK) {
                folderPicker.launchFolderPicker()
            }
            if (!inFolder && hiddenCount > 0) ToolbarButton("👁", "Unhide ($hiddenCount)", SETTINGS_LOOK) {
                activity.settings.unhideAllGames()
                hiddenVersion++
                onHiddenChanged()
            }
        }
        if (recentOnly && list.isEmpty()) {
            Text("Nothing played on ${systemName(system)} yet. Games you start show up here, newest first.",
                color = TextDim, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
            return@Column
        }
        if (favoritesOnly && list.isEmpty()) {
            NoFavoritesYet(activity)
            return@Column
        }
        val cropCovers = remember { activity.settings.boxArtCrop }
        LazyVerticalGrid(
            GridCells.Fixed(if (view == GameView.GRID) 3 else 1),
            Modifier.fillMaxSize().padding(horizontal = if (view == GameView.GRID) 10.dp else 0.dp),
            state = gridState,
            contentPadding = PaddingValues(vertical = 6.dp),
        ) {
            // Jump back into this system's last game.
            val last = if (inFolder) null else Custom.lastIn(visibleGames)
            if (last != null) item("continue", span = { GridItemSpan(maxLineSpan) }) {
                GameRow("▶  Continue: ${last.label}", look, onLongClick = { menuFor = last }) { onPlay(last) }
            }
            // This system's own favorites folder, at the top of its list.
            if (!inFolder) item("recent", span = { GridItemSpan(maxLineSpan) }) {
                GameRow("🕘  Recently played (${recentGames.size})", RECENT_LOOK, onClick = onOpenRecent)
            }
            if (!inFolder) item("favorites", span = { GridItemSpan(maxLineSpan) }) {
                GameRow("★  Favorites (${favorites.size})", FAVORITES_LOOK, onClick = onOpenFavorites)
            }
            items(list, key = { it.uri.toString() }) { game ->
                val focus = if (game == target) gameFocus else null
                val title = if (!favoritesOnly && game in favorites) "★ ${game.label}" else game.label
                val onFocused = { focused = game }
                val onHold = { menuFor = game }
                val art = if (view == GameView.COMPACT) null else com.pockettaco.salsa.rememberBoxArt(activity, game)
                val subtitle = if (view == GameView.LIST) gameSubtitle(activity, game) else null
                when (view) {
                    GameView.LIST -> GameCard(title, subtitle, look = look, focusRequester = focus, image = art,
                        onFocused = onFocused, onLongClick = onHold) { onPlay(game) }
                    GameView.GRID -> GameTile(title, look, focus, onFocused, onHold, image = art, cropCover = cropCovers) { onPlay(game) }
                    GameView.COMPACT -> GameRow(title, look, focus, onFocused, onHold) { onPlay(game) }
                }
            }
        }
    }
}

private fun gameSubtitle(activity: MainActivity, game: Game): String? {
    val parts = GameNames.parse(game.title)
    val meta = buildList {
        if (parts.regions.isNotEmpty() && !GameNames.showRegion && !GameNames.showFullName) add(parts.regions.joinToString("/"))
        parts.year?.takeIf { !GameNames.showYear && !GameNames.showFullName }?.let { add(it) }
    }.joinToString(" · ")
    val play = PlayTime.summary(activity, game)
    return when {
        play != null && meta.isNotEmpty() -> "$meta · $play"
        play != null -> play
        meta.isNotEmpty() -> meta
        else -> null
    }
}

/** Games from every system in one list: Favorites or Recently played, on the home screen. */
@Composable
private fun AllGamesList(
    activity: MainActivity,
    title: String,
    subtitle: String,
    favorites: List<Game>,
    randomLabel: String,
    emptyText: String?,
    onPlay: (Game) -> Unit,
    onRandom: (List<Game>) -> Unit,
    onHiddenChanged: () -> Unit = {},
    onBack: () -> Unit,
) {
    var menuFor by remember { mutableStateOf<Game?>(null) }
    val spotKey = "all:$title"
    var focused by remember(spotKey) { mutableStateOf(BrowserMemory.picked[spotKey]) }
    SideEffect { focused?.let { BrowserMemory.picked[spotKey] = it } }
    val listState = rememberListSpot(spotKey)
    GameButtons(activity, menuOpen = menuFor != null, focused = { focused?.takeIf { it in favorites } },
        onMenu = { menuFor = it }, onSelect = null)
    menuFor?.let { game ->
        GameMenu(activity, game, onPlay = { menuFor = null; onPlay(game) },
            onHiddenChanged = onHiddenChanged) { menuFor = null }
        return
    }
    val target = focused?.takeIf { it in favorites } ?: favorites.firstOrNull()
    val toolbarFocus = remember { FocusRequester() }
    val gameFocus = remember { FocusRequester() }
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(FocusKick.count.intValue, favorites.isEmpty()) {
        withFrameNanos { }
        if (!placed && target != null) {
            placed = true
            val row = favorites.indexOf(target)
            if (listState.layoutInfo.visibleItemsInfo.none { it.index == row }) {
                runCatching { listState.scrollToItem(row) }
                withFrameNanos { }
            }
        }
        runCatching { if (target != null) gameFocus.requestFocus() else toolbarFocus.requestFocus() }
    }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
            Text(title, color = if (goldLook) Gold.Main else TextBright, fontSize = 26.sp, fontWeight = FontWeight.Bold,
                fontFamily = if (goldLook) Gold.Heading else androidx.compose.ui.text.font.FontFamily.Default, maxLines = 1)
            Text(subtitle, color = if (goldLook) Gold.Dim else TextDim, fontSize = 13.sp, maxLines = 1)
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ToolbarButton("←", "Back", SETTINGS_LOOK, toolbarFocus, onBack)
            ToolbarButton("🎲", randomLabel, RANDOM_LOOK) { onRandom(favorites) }
        }
        if (favorites.isEmpty()) {
            if (emptyText == null) NoFavoritesYet(activity)
            else Text(emptyText, color = TextDim, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(vertical = 6.dp)) {
            items(favorites, key = { it.uri.toString() }) { game ->
                val look = lookFor(game.system.id)
                val star = if (emptyText != null && Custom.isFavorite(game)) "★ " else ""
                val art = rememberBoxArt(activity, game)
                val play = PlayTime.summary(activity, game)
                val sub = if (play != null) "${systemName(game.system)} · $play" else systemName(game.system)
                GameCard(star + game.label, sub, look, tile = look.short,
                    focusRequester = if (game == target) gameFocus else null,
                    image = art,
                    onFocused = { focused = game }, onLongClick = { menuFor = game }) { onPlay(game) }
            }
        }
    }
}

@Composable
private fun NoFavoritesYet(activity: MainActivity) {
    val button = activity.settings.favoriteButton?.label ?: "the favorite button"
    Text(
        "No favorites yet. On any game, press $button, or hold A (or press Start) and pick Add to favorites.",
        color = TextDim, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
    )
}

/**
 * Controller buttons in a game list: the favorite button (Y unless changed) stars the
 * selected game, Start opens its menu, Select switches the view.
 */
@Composable
private fun GameButtons(
    activity: MainActivity,
    menuOpen: Boolean,
    focused: () -> Game?,
    onMenu: (Game) -> Unit,
    onSelect: (() -> Unit)?,
) {
    val open by rememberUpdatedState(menuOpen)
    val current by rememberUpdatedState(focused)
    val menu by rememberUpdatedState(onMenu)
    val select by rememberUpdatedState(onSelect)
    DisposableEffect(Unit) {
        val fav: () -> Boolean = {
            if (!open) current()?.let { game ->
                val now = Custom.toggleFavorite(game)
                Toast.makeText(activity, if (now) "★ Added to favorites" else "Removed from favorites",
                    Toast.LENGTH_SHORT).show()
            }
            true
        }
        val start: () -> Boolean = { if (!open) current()?.let { menu(it) }; true }
        val sel: () -> Boolean = { if (!open) select?.invoke(); true }
        activity.onFavoriteButton = fav
        activity.onStartButton = start
        activity.onSelectButton = sel
        onDispose {
            if (activity.onFavoriteButton === fav) activity.onFavoriteButton = null
            if (activity.onStartButton === start) activity.onStartButton = null
            if (activity.onSelectButton === sel) activity.onSelectButton = null
        }
    }
}

/** Hold A on a game (or press Start) for this. */
@Composable
private fun GameMenu(
    activity: MainActivity,
    game: Game,
    onPlay: () -> Unit,
    onHiddenChanged: () -> Unit = {},
    onClose: () -> Unit,
) {
    val first = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val err = BoxArt.setCustom(activity, game, uri)
                Toast.makeText(activity, err ?: "✓ Cover picture updated", Toast.LENGTH_SHORT).show()
            }
        }
    }
    LaunchedEffect(FocusKick.count.intValue) { withFrameNanos { }; runCatching { first.requestFocus() } }
    DisposableEffect(Unit) {
        val previous = activity.onBackRequest
        val handler: () -> Boolean = { onClose(); true }
        activity.onBackRequest = handler
        onDispose { if (activity.onBackRequest === handler) activity.onBackRequest = previous }
    }
    val fav = Custom.isFavorite(game)
    val look = lookFor(game.system.id)
    var picking by remember { mutableStateOf(false) }
    var pickingCore by remember { mutableStateOf(false) }
    var pickingLayout by remember { mutableStateOf(false) }
    var version by remember { mutableIntStateOf(0) }
    val installed = remember { installedEmulators(activity) }
    val own = remember(version) { activity.settings.emulatorForGame(game) }
    val systemEmu = remember(version) { currentEmulator(activity, game.system, installed) }
    val gameEmu = remember(version) { emulatorForGame(activity, game, installed) }
    if (pickingLayout) {
        val current = RetroArchPlacement.Layout.of(activity.settings.layoutForGame(game.system.id, game.file))
        val layoutFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) { withFrameNanos { }; runCatching { layoutFocus.requestFocus() } }
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                Text("Screen layout for this game", color = TextBright, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Used the next time you start ${game.label}", color = TextDim, fontSize = 13.sp, maxLines = 1)
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 6.dp)) {
                RetroArchPlacement.Layout.entries.forEachIndexed { i, layout ->
                    item(layout.key) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp)) {
                            LayoutPreview(activity, game.system, layout)
                            Box(Modifier.weight(1f)) {
                                GameCard(layout.label + if (layout == current) "  ✓" else "", layout.about,
                                    EMULATORS_LOOK, tile = "▭", focusRequester = if (i == 0) layoutFocus else null) {
                                    activity.settings.setLayoutForGame(game.system.id, game.file,
                                        if (layout == RetroArchPlacement.Layout.AUTO) null else layout.key)
                                    version++; pickingLayout = false
                                }
                            }
                        }
                    }
                }
                item("back") { GameCard("Back", null, SETTINGS_LOOK, tile = "←") { pickingLayout = false } }
            }
        }
        return
    }
    if (pickingCore) {
        // Which RetroArch core plays just this game (some arcade games only run on one).
        val options = CORE_OPTIONS[game.system.id].orEmpty()
        val ownCore = activity.settings.coreForGame(game)
        val systemCore = coreFor(activity, game.system.id)
        val coreFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) { withFrameNanos { }; runCatching { coreFocus.requestFocus() } }
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                Text("RetroArch core for this game", color = TextBright, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("The core must be downloaded in RetroArch (Online Updater → Core Downloader)",
                    color = TextDim, fontSize = 13.sp)
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 6.dp)) {
                item("system") {
                    GameCard("Same as ${systemName(game.system)}" + if (ownCore == null) "  ✓" else "",
                        options.firstOrNull { it.first == systemCore }?.second ?: systemCore,
                        SETTINGS_LOOK, tile = "↺", focusRequester = coreFocus) {
                        activity.settings.setCoreForGame(game, null); version++; pickingCore = false
                    }
                }
                items(options, key = { it.first }) { (core, name) ->
                    GameCard(name + if (ownCore == core) "  ✓" else "", null, EMULATORS_LOOK, tile = "▶") {
                        activity.settings.setCoreForGame(game, core); version++; pickingCore = false
                    }
                }
                item("back") { GameCard("Back", null, SETTINGS_LOOK, tile = "←") { pickingCore = false } }
            }
        }
        return
    }
    if (picking) {
        // Which app opens just this game.
        val choices = emulatorChoices(activity, game.system, installed)
        val pickFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) { withFrameNanos { }; runCatching { pickFocus.requestFocus() } }
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                Text("Emulator for this game", color = TextBright, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(game.label, color = TextDim, fontSize = 13.sp, maxLines = 1)
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 6.dp)) {
                item("system") {
                    GameCard("Same as ${systemName(game.system)}" + if (own == null) "  ✓" else "",
                        systemEmu?.name ?: "No emulator installed", SETTINGS_LOOK, tile = "↺", focusRequester = pickFocus) {
                        activity.settings.setEmulatorForGame(game, null); version++; picking = false
                    }
                }
                items(choices, key = { it.pkg }) { emu ->
                    GameCard(emu.name + if (own == emu.pkg) "  ✓" else "", null, EMULATORS_LOOK, tile = "▶") {
                        activity.settings.setEmulatorForGame(game, emu.pkg); version++; picking = false
                    }
                }
                item("back") { GameCard("Back", null, SETTINGS_LOOK, tile = "←") { picking = false } }
            }
        }
        return
    }
    // Coming back from the emulator list: put focus back on the menu.
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { first.requestFocus() } }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
            Text(game.label, color = TextBright, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2)
            Text("${systemName(game.system)} · B to close", color = TextDim, fontSize = 13.sp)
            PlayTime.summary(activity, game)?.let { Text("⏱ $it", color = TextDim, fontSize = 13.sp) }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 6.dp)) {
            item("play") { GameCard("Play", null, look, tile = "▶", focusRequester = first, onClick = onPlay) }
            item("fav") {
                GameCard(if (fav) "Remove from favorites" else "Add to favorites",
                    if (fav) null else "Shows up in ★ Favorites here and on the home screen",
                    FAVORITES_LOOK, tile = if (fav) "☆" else "★") {
                    Custom.toggleFavorite(game); onClose()
                }
            }
            item("emu") {
                GameCard("Emulator for this game", (gameEmu?.name ?: "None installed") +
                    if (own == null) " (same as ${systemName(game.system)})" else " (just this game)",
                    EMULATORS_LOOK, tile = "⇄") { picking = true }
            }
            if (gameEmu != null && isRetroArch(gameEmu) && CORE_OPTIONS.containsKey(game.system.id)) item("core") {
                val core = remember(version) { coreFor(activity, game.system.id, game.file) }
                val own = remember(version) { activity.settings.coreForGame(game) }
                GameCard("RetroArch core for this game",
                    (CORE_OPTIONS[game.system.id]?.firstOrNull { it.first == core }?.second ?: core) +
                        if (own == null) " (same as ${systemName(game.system)})" else " (just this game)",
                    EMULATORS_LOOK, tile = "⚙") { pickingCore = true }
            }
            if (gameEmu != null && isRetroArch(gameEmu) && activity.settings.retroArchFullScreen &&
                !ScreenMode.full.value) item("layout") {
                val layout = remember(version) {
                    RetroArchPlacement.Layout.of(activity.settings.layoutForGame(game.system.id, game.file))
                }
                GameCard("Screen layout", layout.label + " · where the picture sits in RetroArch",
                    EMULATORS_LOOK, tile = "▭") { pickingLayout = true }
            }
            if (BoxArt.supports(game.system.id)) item("refresh_art") {
                GameCard("Refresh cover picture", "Clears this game's saved cover and fetches it again",
                    SETTINGS_LOOK, tile = "↺") {
                    BoxArt.clearOne(game)
                    scope.launch { BoxArt.fetchSlot(game, com.pockettaco.salsa.ArtSlot.BOXART) }
                    onClose()
                }
            }
            item("custom_art") {
                GameCard("Pick custom cover picture", "Choose any image from your phone for this game",
                    SETTINGS_LOOK, tile = "🖼") {
                    coverPicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            }
            item("hide_game") {
                GameCard("Hide game from list", "Keeps the file on your phone. Unhide in toolbar or Settings.",
                    SETTINGS_LOOK, tile = "👁") {
                    activity.settings.hideGame(game)
                    onHiddenChanged()
                    Toast.makeText(activity, "Hidden ${game.label}", Toast.LENGTH_SHORT).show()
                    onClose()
                }
            }
            item("cancel") { GameCard("Cancel", null, SETTINGS_LOOK, tile = "✕", onClick = onClose) }
        }
    }
}

/** A tiny phone: the Taco's part at the bottom, and where the game picture would go. */
@Composable
fun LayoutPreview(activity: MainActivity, system: GameSystem, layout: RetroArchPlacement.Layout) {
    val screen = remember { activity.windowManager.currentWindowMetrics.bounds }
    val covered = activity.settings.coveredFraction
    val shape = SCREEN_SHAPES[system.id] ?: 4f / 3f
    val spot = remember { gameWindowRect(activity.settings, screen.width(), screen.height(), shape) }
    val r = RetroArchPlacement.pictureRect(layout, screen.width().toFloat(), screen.height().toFloat(),
        covered, spot.exactCenterY(), shape)
    val look = lookFor(system.id)
    androidx.compose.foundation.Canvas(Modifier.size(width = 40.dp, height = 86.dp)) {
        val cr = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx())
        drawRoundRect(Color(0xFF15182A), cornerRadius = cr)
        // The Taco's part of the screen.
        drawRect(Color(0xFF6B4A1E), topLeft = androidx.compose.ui.geometry.Offset(0f, size.height * (1f - covered)),
            size = androidx.compose.ui.geometry.Size(size.width, size.height * covered))
        drawRect(look.top, topLeft = androidx.compose.ui.geometry.Offset(r.left * size.width, r.top * size.height),
            size = androidx.compose.ui.geometry.Size(r.width() * size.width, r.height() * size.height))
        drawRoundRect(Color.White.copy(alpha = 0.4f), cornerRadius = cr,
            style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
    }
}

private fun isRetroArch(e: Emulator) = e.pkg.startsWith("com.retroarch") || "retroarch" in e.name.lowercase()

private var warnedHotkeysOff = false

/** Starts [game] the usual way (its own emulator, else its system's). Used by the setup check's Test buttons. */
fun playGameNow(activity: MainActivity, game: Game) {
    val installed = installedEmulators(activity)
    launchGame(activity, game.system, emulatorForGame(activity, game, installed),
        emulatorChoices(activity, game.system, installed), game)
}

private fun launchGame(activity: MainActivity, system: GameSystem, emu: Emulator?, choices: List<Emulator>, game: Game) {
    // Hotkeys (Select + Start, Select + B...) need the button helper switched on in Android's
    // Accessibility settings. Android can switch it off by itself, so say so once.
    if (!warnedHotkeysOff && !isMapperOn(activity)) {
        warnedHotkeysOff = true
        Toast.makeText(activity, "Hotkeys are off: Android switched off Taco Launcher's button helper. " +
            "Turn it back on in Settings → Pocket Taco & Screen Layout (or phone Settings → Accessibility).", Toast.LENGTH_LONG).show()
    }
    if (emu == null) {
        runCatching { activity.startActivity(openWithAnyApp(game.uri)) }
        Custom.addRecent(game)
        return
    }
    // Only one RetroArch game at a time: if you left a different one with Home, ask first.
    val previous = ButtonMapperState.lastGame
    if (isRetroArch(emu) && activity.settings.raAskBeforeSwitch && previous != null &&
        previous.uri != game.uri) {
        askStillPlaying(activity, previous, game,
            resume = { startGame(activity, system, emu, choices, previous) },
            switch = { startGame(activity, system, emu, choices, game) })
        return
    }
    startGame(activity, system, emu, choices, game)
}

/**
 * Android puts pop-ups at the bottom on some phones (Samsung), right under the Taco. Pin it near
 * the top instead, and keep it within the part of the screen the Taco leaves visible (its list
 * scrolls if it doesn't all fit).
 */
private fun fitAboveTaco(activity: MainActivity, dialog: android.app.Dialog) {
    val window = dialog.window ?: return
    val screen = activity.windowManager.currentWindowMetrics.bounds
    val taco = activity.watcher.connected.value
    val covered = if (taco) ScreenMode.covered(activity.settings) else 0f
    val visible = (screen.height() * (1f - covered)).toInt()
    val top = (screen.height() * 0.06f).toInt()
    window.setGravity(android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL)
    window.attributes = window.attributes.apply { y = top }
    // Measure the dialog and shrink it if it would run past the Taco's edge.
    window.decorView.post {
        val maxH = visible - top - (screen.height() * 0.02f).toInt()
        if (window.decorView.height > maxH) window.setLayout(window.attributes.width, maxH)
    }
}

/** "Are you still playing?" with big, controller-friendly choices. Back or B just cancels. */
private fun askStillPlaying(activity: MainActivity, old: Game, new: Game, resume: () -> Unit, switch: () -> Unit) {
    val dialog = android.app.AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
        .setTitle("Still playing ${old.label}?")
        .setItems(
            if (activity.settings.raKeepsSpot) arrayOf(
                "▶  Go back to ${old.label}",
                "💾  Quit it, keep my spot, and start ${new.label}",
                "✕  Quit it, don't keep my spot, and start ${new.label}",
                "Cancel",
            ) else arrayOf(
                "▶  Go back to ${old.label}",
                "✕  Quit it and start ${new.label}",
                "Cancel",
            ),
        ) { d, which ->
            d.dismiss()
            val keeps = activity.settings.raKeepsSpot
            when {
                which == 0 -> resume()
                which == 1 -> switch()
                keeps && which == 2 -> {
                    // RetroArch already saved when it closed; skip that save next time instead.
                    activity.settings.setFreshStart(old.system.id, old.file, true)
                    switch()
                }
            }
        }
        .setCancelable(true)
        .create()
    // A picks the highlighted choice, B cancels (Android's lists only know the D-pad's centre).
    // Only act on a press that started here, not the release of the A that opened this.
    var aDown = false
    dialog.setOnKeyListener { d, _, ev ->
        val list = dialog.listView
        // The buttons taught in Settings (the Taco's A may not send "A").
        val pressed = activity.settings.buttonFor(ev)
        when {
            pressed == com.pockettaco.salsa.TacoButton.A -> {
                if (ev.action == android.view.KeyEvent.ACTION_DOWN) aDown = true
                if (ev.action == android.view.KeyEvent.ACTION_UP && aDown && list != null) {
                    val pos = list.selectedItemPosition.takeIf { it >= 0 } ?: 0
                    list.performItemClick(list.getChildAt(pos - list.firstVisiblePosition), pos, pos.toLong())
                }
                true
            }
            pressed == com.pockettaco.salsa.TacoButton.B -> { if (ev.action == android.view.KeyEvent.ACTION_UP) d.cancel(); true }
            else -> false
        }
    }
    dialog.setOnShowListener {
        fitAboveTaco(activity, dialog)
        dialog.listView?.apply { requestFocus(); setSelection(0) }
    }
    dialog.show()
}

private fun startGame(activity: MainActivity, system: GameSystem, emu: Emulator, choices: List<Emulator>, game: Game) {
    val sys = if (game.system.id == system.id) system else game.system
    // Use the emulator you picked. If it's RetroArch, another RetroArch build may step in;
    // never quietly swap to a different emulator.
    val tries = listOf(emu) + if (isRetroArch(emu)) choices.filter { it != emu && isRetroArch(it) } else emptyList()
    val worked = tries.firstOrNull { e ->
        val intent = launchIntent(activity, e, sys, game.uri, game.file)
        val accepts = intent.component != null ||
            activity.packageManager.queryIntentActivities(intent, 0).isNotEmpty()
        accepts && runCatching { startFitted(activity, intent, sys) }.isSuccess
    }
    if (worked != null) {
        if (isRetroArch(worked)) ButtonMapperState.lastGame = game
        PlayTime.start(activity, game)
        Custom.addRecent(game)
        if (worked != emu) Toast.makeText(activity, "Opened with ${worked.name}", Toast.LENGTH_SHORT).show()
        return
    }
    // Some emulators (Lemuroid is one) won't let other apps hand them a game.
    Toast.makeText(activity,
        "${emu.name} doesn't let other apps start a game, so it's opening for you to pick " +
            "\"${game.label}\" there. To play straight from Taco Launcher, use ⇄ Switch emulator.",
        Toast.LENGTH_LONG).show()
    openAppFitted(activity, emu.pkg)
}

/**
 * Shown over the game list before a RetroArch game when the Taco hasn't been set up in
 * RetroArch yet. Taco Launcher can't look inside RetroArch's files, so it asks.
 */
@Composable
private fun RetroArchSetupPrompt(
    activity: MainActivity,
    onSetUp: () -> Unit,
    onPlay: () -> Unit,
    onDone: () -> Unit,
    onCancel: () -> Unit,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(FocusKick.count.intValue) { runCatching { first.requestFocus() } }
    // B closes the prompt; give back whatever B did before.
    DisposableEffect(Unit) {
        val previous = activity.onBackRequest
        val handler: () -> Boolean = { onCancel(); true }
        activity.onBackRequest = handler
        onDispose { if (activity.onBackRequest === handler) activity.onBackRequest = previous }
    }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f))) {
        Column(Modifier.fillMaxSize().padding(vertical = 8.dp)) {
            Text("Set up your Taco in RetroArch?", color = TextBright, fontSize = 22.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp))
            Text(
                "RetroArch doesn't know the Pocket Taco's buttons yet. In RetroArch: Settings → Input → " +
                    "Port 1 Controls → Set All Controls, then Save Controller Profile. You only do this once.\n" +
                    "In a game: Select + Start opens RetroArch's menu, Home comes back here.",
                color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 6.dp)) {
                item { GameCard("Set up now", "Opens RetroArch's menu", EMULATORS_LOOK, tile = "⚙",
                    focusRequester = first, onClick = onSetUp) }
                item { GameCard("Play anyway", "Ask again next time", SETTINGS_LOOK, tile = "▶", onClick = onPlay) }
                item { GameCard("Already set up, don't ask again", null, SETTINGS_LOOK, tile = "✓", onClick = onDone) }
                if (TouchControls.closeItems.value) item { GameCard("Cancel", null, SETTINGS_LOOK, tile = "✕", onClick = onCancel) }
            }
        }
    }
}

@Composable
private fun EmulatorList(activity: MainActivity, emulators: List<Emulator>, onGetMore: () -> Unit, onBack: () -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(FocusKick.count.intValue) { runCatching { first.requestFocus() } }
    // Every other app on the phone (browser, music, settings...), after the emulators.
    val emuPkgs = remember(emulators) { emulators.map { it.pkg }.toSet() }
    // Read in the background: with lots of apps this takes seconds and used to freeze the screen.
    val allApps by produceState(com.pockettaco.salsa.AppCache.apps, activity) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { com.pockettaco.salsa.AppCache.refresh(activity) }.getOrNull()
        } ?: value ?: emptyList()
    }
    val loadingApps = allApps == null
    val otherApps = remember(emuPkgs, allApps) { allApps.orEmpty().filter { it.pkg !in emuPkgs } }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
            Text("Apps", color = TextBright, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(if (loadingApps) "${emulators.size} emulators. Loading your other apps…"
                else "${emulators.size} emulators · ${otherApps.size} other apps. Apps open above the Taco Line.",
                color = TextDim, fontSize = 13.sp)
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 6.dp)) {
            item("back") { GameCard("Back", "or press B", SETTINGS_LOOK, tile = "←", onClick = onBack) }
            if (!canUsePopupWindows(activity)) item("popup") {
                GameCard("⚠ Apps may open full screen on this phone", POPUP_WINDOWS_HOWTO, SETTINGS_LOOK, tile = "!",
                    subtitleLines = 6) { openPopupWindowsSetting(activity) }
            }
            if (emulators.isEmpty()) item("get") {
                GameCard("Get emulators", "Games need an emulator app. Start with RetroArch.", EMULATORS_LOOK, tile = "↓",
                    focusRequester = first, onClick = onGetMore)
            }
            items(emulators, key = { it.pkg }) { emu ->
                // Which systems use this emulator right now.
                val usedFor = SYSTEMS.filter { currentEmulator(activity, it, emulators)?.pkg == emu.pkg }
                GameCard(emu.name,
                    if (usedFor.isEmpty()) "Not used for any system yet" else "Plays: " + usedFor.joinToString(" · ") { lookFor(it.id).short },
                    EMULATORS_LOOK,
                    focusRequester = if (emu == emulators.first()) first else null) {
                    openAppFitted(activity, emu.pkg)
                }
            }
            if (emulators.isNotEmpty()) item("more") {
                GameCard("Get more emulators", "Free downloads", EMULATORS_LOOK, tile = "↓", onClick = onGetMore)
            }
            if (loadingApps) item("loading") {
                Text("Loading your apps…", color = TextDim, fontSize = 15.sp,
                    modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp))
            }
            if (otherApps.isNotEmpty()) item("allHeader") {
                Text("All apps", color = TextBright, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp))
            }
            items(otherApps, key = { "app:" + it.pkg }) { app ->
                val icon = remember(app.pkg) {
                    runCatching { app.icon.toBitmap(96, 96).asImageBitmap() }.getOrNull()
                }
                GameCard(app.label, null, SETTINGS_LOOK, image = icon) {
                    openAppAboveTaco(activity, app.pkg)
                }
            }
        }
    }
}

/** Download suggestions, RetroArch first. Shown on its own when the phone has no emulators. */
@Composable
private fun GetEmulatorsList(activity: MainActivity, emulators: List<Emulator>, onBack: () -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(FocusKick.count.intValue) { runCatching { first.requestFocus() } }
    val have = emulators.map { it.pkg }.toSet()
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
            Text(if (emulators.isEmpty()) "No emulators yet" else "Get emulators",
                color = TextBright, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("Games need an emulator app. Start with RetroArch.", color = TextDim, fontSize = 13.sp)
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 6.dp)) {
            SUGGESTED_EMULATORS.forEachIndexed { i, s ->
                item(s.pkg) {
                    GameCard(s.name, if (s.pkg in have) "Installed" else s.why, EMULATORS_LOOK,
                        tile = if (s.pkg in have) "✓" else "↓",
                        focusRequester = if (i == 0) first else null) { openStorePage(activity, s.pkg) }
                }
            }
            item("back") { GameCard("Back", "or press B", SETTINGS_LOOK, tile = "←", onClick = onBack) }
        }
    }
}

/**
 * The theme picker, reachable from every theme set's toolbar. Pick a set,
 * then a view inside it. Drawn inside the layout, so it never goes under
 * the Taco Line, and painted in the current set's colours.
 */
@Composable
private fun ThemePickerPanel(onClose: () -> Unit) {
    val activity = androidx.compose.ui.platform.LocalContext.current as? MainActivity
    val first = remember { FocusRequester() }
    LaunchedEffect(FocusKick.count.intValue) { withFrameNanos { }; runCatching { first.requestFocus() } }
    if (activity != null) DisposableEffect(activity) {
        val previous = activity.onBackRequest
        val handler: () -> Boolean = { onClose(); true }
        activity.onBackRequest = handler
        onDispose { if (activity.onBackRequest === handler) activity.onBackRequest = previous }
    }
    val pal = paletteFor(Custom.theme)
    Column(
        Modifier.fillMaxSize().background(pal.bg.copy(alpha = 0.97f)).padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text("Themes", color = pal.main, fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = pal.heading)
        Text("Pick a theme set. Select cycles the three views inside it.",
            color = pal.dim, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 4.dp)) {
            items(Theme.entries.toList(), key = { it.name }) { theme ->
                val current = Custom.theme == theme
                GameCard(theme.label + if (current) "  ✓" else "", theme.about, THEMES_LOOK, tile = "◐",
                    focusRequester = if (current) first else null, subtitleLines = 2) {
                    Custom.theme = theme
                }
                if (current) {
                    theme.views.forEach { view ->
                        val on = Custom.homeView == view
                        Row(Modifier.fillMaxWidth().padding(start = 28.dp)) {
                            Box(Modifier.weight(1f)) {
                                GameCard(view.label + if (on) "  ✓" else "", null, SETTINGS_LOOK, tile = "▦") {
                                    Custom.homeView = view
                                }
                            }
                        }
                    }
                }
            }
            item("close") { GameCard("Close", null, SETTINGS_LOOK, tile = "✕", onClick = onClose) }
        }
    }
}

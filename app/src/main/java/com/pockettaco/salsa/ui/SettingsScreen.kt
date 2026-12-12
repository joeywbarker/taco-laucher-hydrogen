package com.pockettaco.salsa.ui

import androidx.compose.foundation.layout.*
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.launch
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import com.pockettaco.salsa.AppIcon
import com.pockettaco.salsa.buttonName
import com.pockettaco.salsa.TacoButton
import com.pockettaco.salsa.loadMappings
import com.pockettaco.salsa.saveMappings
import com.pockettaco.salsa.FocusKick
import com.pockettaco.salsa.GameNames
import com.pockettaco.salsa.MainActivity
import com.pockettaco.salsa.loadLibrary
import com.pockettaco.salsa.currentAppIcon
import com.pockettaco.salsa.setAppIcon
import com.pockettaco.salsa.canAppearOnTop
import com.pockettaco.salsa.hasBluetoothPermission

/**
 * One tab in Settings: its key, title, the layer it changes (shown under the title, so it's
 * always clear whether a setting is for the Taco, this app, or emulators), and its tile.
 */
private data class SettingsPage(val key: String, val title: String, val scope: String, val tile: String)

/** The main Settings list: four tabs, split by what they change. Every setting lives in exactly one. */
private val SETTINGS_PAGES = listOf(
    SettingsPage("taco", "Pocket Taco & Screen Layout",
        "Controller setup, opening when the Taco connects, shortcut buttons, and how the screen splits around the Taco", "🌮"),
    SettingsPage("app", "Launcher Look & Controls",
        "How Taco Launcher looks, what it opens on, and how it responds to touch", "🎨"),
    SettingsPage("games", "Games & Emulators",
        "Your games folder, which emulator runs each system, and RetroArch options", "🎮"),
    SettingsPage("help", "Setup & Backup",
        "Run setup again, check what's missing, and back up your settings", "✓"),
)

/** Pages opened from a button inside a tab: title, what they change, and the page Back returns to. */
private data class SettingsSubpage(val title: String, val scope: String, val parent: String)
private val SETTINGS_SUBPAGES = mapOf(
    "retroarch" to SettingsSubpage("RetroArch Integration", "Only changes games played in RetroArch", "games"),
    "handhelds" to SettingsSubpage("Real console screen looks", "Only changes games played in RetroArch", "retroarch"),
    "pictures" to SettingsSubpage("Console pictures", "The pictures on Taco Launcher's home screen", "app"),
)

/** One searchable setting: what it's called, its one-line description, and the page it lives on. */
private data class SettingsSearchEntry(val title: String, val about: String, val page: String, val section: String)

/** Everything the Settings search can find. Keep in step with the pages below. */
private val SETTINGS_SEARCH = listOf(
    // Pocket Taco & Screen Layout
    SettingsSearchEntry("Open Taco Launcher when Taco connects", "Opens this app the moment you clip on your Pocket Taco.", "taco", "Connection & Setup"),
    SettingsSearchEntry("Treat any controller like a Pocket Taco", "Turns on the Taco layout for other Bluetooth or USB gamepads too.", "taco", "Connection & Setup"),
    SettingsSearchEntry("Connected controllers & Taco status", "Shows whether your Pocket Taco is found, and other gamepads your phone sees.", "taco", "Connection & Setup"),
    SettingsSearchEntry("Screen mode", "Taco mode or full screen: keep everything above the controller, or use the whole screen.", "taco", "Screen Split & Taco Line"),
    SettingsSearchEntry("Which way full screen faces", "Sideways, turns with phone, or upright, when Taco mode is off.", "taco", "Screen Split & Taco Line"),
    SettingsSearchEntry("Turn the phone sideways for full screen", "Switches to full screen whenever you turn your phone sideways.", "taco", "Screen Split & Taco Line"),
    SettingsSearchEntry("Adjust the Taco Line", "Drag the line to the top edge of your Pocket Taco.", "taco", "Screen Split & Taco Line"),
    SettingsSearchEntry("Always use the Taco layout", "Keeps everything above the Taco Line even when no controller is connected.", "taco", "Screen Split & Taco Line"),
    SettingsSearchEntry("Size window to fit each console's screen shape", "Sizes the game window to match each console's original shape.", "taco", "Screen Split & Taco Line"),
    SettingsSearchEntry("Window height", "A custom height for the game window when auto-fit is off.", "taco", "Screen Split & Taco Line"),
    SettingsSearchEntry("Window position", "Slides the game window between the top of the phone and just above the Taco.", "taco", "Screen Split & Taco Line"),
    SettingsSearchEntry("Keep other emulators above the Taco", "Stops emulators other than RetroArch from going behind your Pocket Taco.", "taco", "Screen Split & Taco Line"),
    SettingsSearchEntry("Teach buttons", "Press each button so Taco Launcher knows which is which.", "taco", "Buttons & Global Shortcuts"),
    SettingsSearchEntry("Swap A and B", "Swaps confirm and back in Taco Launcher's menus only. Game controls don't change.", "taco", "Buttons & Global Shortcuts"),
    SettingsSearchEntry("Shortcut buttons", "Button combos that work in any game or app: leave game, emulator menu, Home, Back, screenshot, volume and more.", "taco", "Buttons & Global Shortcuts"),
    SettingsSearchEntry("Reset shortcuts to defaults", "Puts all shortcut buttons back to how they started.", "taco", "Buttons & Global Shortcuts"),
    // Launcher Look & Controls
    SettingsSearchEntry("Show the bottom bar", "The strip along the bottom that shows what A, B, Select and Start do. Hints, legend, button guide.", "app", "Bottom bar"),
    SettingsSearchEntry("What the bar shows", "Automatic, controller buttons, or touch screen.", "app", "Bottom bar"),
    SettingsSearchEntry("Tap the bar to press buttons", "Tap B Back on the bar and it works just like pressing B.", "app", "Bottom bar"),
    SettingsSearchEntry("Bigger bottom bar", "Bigger text and buttons on the bottom bar.", "app", "Bottom bar"),
    SettingsSearchEntry("Touch controls", "Tap and swipe through Taco Launcher's menus.", "app", "Touch"),
    SettingsSearchEntry("Touch gestures", "Swipe between consoles, hold for a menu, and hold and drag to move consoles.", "app", "Touch"),
    SettingsSearchEntry("Close and Cancel buttons in menus", "Adds on-screen Close and Cancel buttons to Taco Launcher's pop-up menus.", "app", "Touch"),
    SettingsSearchEntry("Theme", "Black & Gold, Neon Arcade, Video Store, Saturday Comics or Classic: the colours, background and home screen layouts.", "app", "Themes"),
    SettingsSearchEntry("View", "How consoles are shown on the home screen: side list, big, small, carousel and more.", "app", "Home Screen & Consoles"),
    SettingsSearchEntry("Lock the view", "Stops Select from switching the home screen view by accident.", "app", "Home Screen & Consoles"),
    SettingsSearchEntry("Icon grid", "How many console icons fit across and down in the Big and Small views.", "app", "Home Screen & Consoles"),
    SettingsSearchEntry("Background", "A built-in colour or your own picture behind Taco Launcher's menus.", "app", "Home Screen & Consoles"),
    SettingsSearchEntry("Console pictures", "Pictures, their order, and the slideshow for each console on the home screen.", "app", "Home Screen & Consoles"),
    SettingsSearchEntry("Console logos on small icons", "Shows each console's logo on the small icons instead of its picture.", "app", "Home Screen & Consoles"),
    SettingsSearchEntry("Show hidden consoles / Reset the home screen look", "Brings back hidden consoles, or puts the home screen back to how it started.", "app", "Home Screen & Consoles"),
    SettingsSearchEntry("Show box art", "Shows each game's cover picture in your game lists.", "app", "Game Lists & Box Art"),
    SettingsSearchEntry("Download all box art again (clears saved pictures)", "Clears saved cover pictures so they download fresh.", "app", "Game Lists & Box Art"),
    SettingsSearchEntry("Game names", "Which extra details from the file name show next to game titles.", "app", "Game Lists & Box Art"),
    SettingsSearchEntry("Favorite button", "Which button adds or removes a game from your favorites.", "app", "Game Lists & Box Art"),
    SettingsSearchEntry("Starts on", "Which console or screen is picked when Taco Launcher opens.", "app", "App Startup & Behavior"),
    SettingsSearchEntry("Open straight into its game list", "Skips the home screen and opens that console's games.", "app", "App Startup & Behavior"),
    SettingsSearchEntry("Skip the intro", "Skips the startup animation so Taco Launcher opens faster.", "app", "App Startup & Behavior"),
    SettingsSearchEntry("Keep running in the background", "Keeps Taco Launcher where you left it when you switch apps.", "app", "App Startup & Behavior"),
    SettingsSearchEntry("App icon", "The Taco Launcher icon on your phone's home screen and app list.", "app", "App Startup & Behavior"),
    SettingsSearchEntry("UI navigation sounds", "Subtle retro clicks and chimes when moving through menus.", "app", "Sound & Haptics"),
    SettingsSearchEntry("UI sound pack", "Classic Taco, 8-Bit Pulse, Handheld Chime, or Soft Cartridge navigation sounds.", "app", "Sound & Haptics"),
    SettingsSearchEntry("Tactile haptic feedback", "Gentle vibration ticks when navigating and selecting items.", "app", "Sound & Haptics"),
    SettingsSearchEntry("Use screenshot when cover is missing", "Falls back to a gameplay screenshot if no box cover exists.", "app", "Game Lists & Box Art"),
    SettingsSearchEntry("Fill grid tiles with cover art", "Crops game covers to fill square grid tiles edge-to-edge.", "app", "Game Lists & Box Art"),
    SettingsSearchEntry("Download missing box art", "Scrapes missing cover art across your entire game library.", "app", "Game Lists & Box Art"),
    // Games & Emulators
    SettingsSearchEntry("Games folder", "The main folder Taco Launcher looks in for your games. Look for new games.", "games", "Game Library & Systems"),
    SettingsSearchEntry("Show hidden games again", "Restores any individual games you hid from lists.", "games", "Game Library & Systems"),
    SettingsSearchEntry("Systems", "Which emulator runs each console, and a games folder just for one system.", "games", "Game Library & Systems"),
    SettingsSearchEntry("Your own RetroArch changes", "Whether your saved RetroArch controls and settings are used or left out.", "retroarch", "RetroArch Integration"),
    SettingsSearchEntry("Let Taco Launcher handle the menu and quitting", "Select + Start opens RetroArch's menu; leaving a game closes RetroArch cleanly.", "retroarch", "RetroArch Integration"),
    SettingsSearchEntry("Start button alone also opens the menu", "Opens RetroArch's menu with a single press of Start.", "retroarch", "RetroArch Integration"),
    SettingsSearchEntry("Keep RetroArch's menu above the Taco", "Keeps RetroArch's menu inside the game picture, clear of the Taco.", "retroarch", "RetroArch Integration"),
    SettingsSearchEntry("Game picture", "A live preview to adjust the game's size and position in RetroArch.", "retroarch", "RetroArch Integration"),
    SettingsSearchEntry("Real console screen looks", "Real handheld screens, old TV looks, and pixel-sharp sizing.", "handhelds", "RetroArch Integration"),
    SettingsSearchEntry("Full screen (no window frame)", "RetroArch games fill the screen with no pop-up window frame.", "retroarch", "RetroArch Integration"),
    SettingsSearchEntry("Picture position", "Puts the RetroArch picture near the top, or stretches it taller.", "retroarch", "RetroArch Integration"),
    SettingsSearchEntry("Smooth picture", "Softens sharp pixel edges in RetroArch.", "retroarch", "RetroArch Integration"),
    SettingsSearchEntry("Show frames per second", "A live speed counter in the corner while playing in RetroArch.", "retroarch", "RetroArch Integration"),
    SettingsSearchEntry("Resume where you left off", "Saves your place when you leave, and picks up there next time.", "retroarch", "RetroArch Integration"),
    SettingsSearchEntry("Ask \"Still playing?\" before switching games", "Asks before closing the game you left to start another.", "retroarch", "RetroArch Integration"),
    SettingsSearchEntry("Pause the game while the menu is open", "Freezes the game while RetroArch's menu is showing.", "retroarch", "RetroArch Integration"),
    SettingsSearchEntry("RetroAchievements", "Turns on RetroAchievements in RetroArch for trophies while you play.", "retroarch", "RetroArch Integration"),
    SettingsSearchEntry("Save state and shader hotkeys", "Quick-save, quick-load and flip through picture filters in RetroArch.", "retroarch", "RetroArch Integration"),
    SettingsSearchEntry("Reset RetroArch options to defaults", "Puts all Taco Launcher RetroArch overrides back to defaults.", "retroarch", "RetroArch Integration"),
    // Setup & Backup
    SettingsSearchEntry("Run the setup again", "Walks you through buttons, the Taco Line, your games folder and the RetroArch check.", "help", "Setup & Backup"),
    SettingsSearchEntry("My controls & hotkeys", "A quick cheat-sheet of all your current menu and in-game shortcuts.", "help", "Setup & Backup"),
    SettingsSearchEntry("Checklist", "Home app, shortcut buttons, games folder, emulator installed, and permissions.", "help", "Setup & Backup"),
    SettingsSearchEntry("RetroArch and cores", "Test each console to check RetroArch has the core it needs.", "help", "Setup & Backup"),
    SettingsSearchEntry("Backup & restore", "Save your settings to a file, or load them back.", "help", "Setup & Backup"),
    SettingsSearchEntry("Taco Pro", "Optional one-time upgrade for extra animated backdrops, retro UI sound packs, and Pro badge.", "help", "About"),
    SettingsSearchEntry("Check for updates", "Check Google Play for a newer version of Taco Launcher.", "help", "About"),
    SettingsSearchEntry("About", "Version, updates, Taco Pro upgrade, and credits.", "help", "Setup & Backup"),
)

/** "Tab > Section" for a search result. */
private fun SettingsSearchEntry.breadcrumb(): String {
    val tab = SETTINGS_PAGES.firstOrNull { it.key == page }?.title
        ?: SETTINGS_SUBPAGES[page]?.let { sub ->
            var p = sub.parent
            while (p in SETTINGS_SUBPAGES) p = SETTINGS_SUBPAGES.getValue(p).parent
            SETTINGS_PAGES.firstOrNull { it.key == p }?.title
        } ?: ""
    return if (section == tab) tab else "$tab > $section"
}

@Composable
fun SettingsScreen(
    activity: MainActivity,
    covered: Float,
    onCoveredChange: (Float) -> Unit,
    onPickFolder: () -> Unit,
    onRescan: () -> Unit,
    onClose: () -> Unit,
    onAdjustLine: () -> Unit = {},
    onAdjustPicture: () -> Unit = {},
) {
    var anyPad by remember { mutableStateOf(activity.settings.anyGamepadCounts) }
    var openOnConnect by remember { mutableStateOf(activity.settings.openOnConnect) }
    var btOk by remember { mutableStateOf(hasBluetoothPermission(activity)) }
    var topOk by remember { mutableStateOf(canAppearOnTop(activity)) }
    val askBt = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { btOk = it }
    // Re-check "Appear on top" when coming back from Android's settings page.
    LaunchedEffect(Unit) {
        while (true) { topOk = canAppearOnTop(activity); kotlinx.coroutines.delay(1000) }
    }
    var fit by remember { mutableStateOf(activity.settings.fitEmulators) }
    var force by remember { mutableStateOf(activity.settings.forceTacoMode) }
    // Settings is split into pages; null = the list of pages.
    var page by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var showProDialog by remember { mutableStateOf(false) }
    // Back from a page inside another page goes to that page, otherwise to the list.
    val goBack: () -> Unit = {
        val p = page
        when {
            p == null && query.isNotEmpty() -> query = ""
            p == null -> onClose()
            p in SETTINGS_SUBPAGES -> page = SETTINGS_SUBPAGES.getValue(p).parent
            else -> page = null
        }
    }
    DisposableEffect(Unit) {
        val handler: () -> Boolean = { goBack(); true }
        activity.onBackRequest = handler
        onDispose { if (activity.onBackRequest === handler) activity.onBackRequest = null }
    }
    val main = SETTINGS_PAGES.firstOrNull { it.key == page }
    val sub = page?.let { SETTINGS_SUBPAGES[it] }
    val title = main?.title ?: sub?.title ?: "Settings"
    val scope = main?.scope ?: sub?.scope
    // Each page starts at its top.
    val scroll = remember(page) { ScrollState(0) }
    Box(Modifier.fillMaxSize().systemBarsPadding()) {
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val backFocus = remember { androidx.compose.ui.focus.FocusRequester() }
            // Opening Settings (or a page) slides the screen in; focus asked for mid-slide can be
            // lost, which left the buttons doing nothing. Ask again once it has settled.
            LaunchedEffect(FocusKick.count.intValue, page) {
                androidx.compose.runtime.withFrameNanos { }
                runCatching { backFocus.requestFocus() }
                kotlinx.coroutines.delay(400)
                runCatching { backFocus.requestFocus() }
            }
            OutlinedButton(onClick = goBack,
                modifier = androidx.compose.ui.Modifier.focusRequester(backFocus)) { Text("← Back") }
            Spacer(Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.headlineSmall, color = Color.White)
        }
        if (scope != null) Text(scope, color = Color(0xFF8FD3FF), style = MaterialTheme.typography.bodySmall)
        when (page) {
            null -> {
                // The search box only starts typing when you pick it (tap, or A on the controller).
                // Moving with the D-pad passes over it like any button. Typing uses Taco Launcher's
                // own keyboard right below the box, above the Taco Line (the phone's keyboard would
                // open under the Taco).
                var typing by remember { mutableStateOf(false) }
                val boxFocus = remember { androidx.compose.ui.focus.FocusRequester() }
                var boxFocused by remember { mutableStateOf(false) }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        .border(if (boxFocused || typing) 2.dp else 1.dp,
                            if (boxFocused || typing) Color.White else Color(0xFF777777), RoundedCornerShape(4.dp))
                        .focusRequester(boxFocus)
                        .onFocusChanged { boxFocused = it.isFocused }
                        .clickable { typing = !typing }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (query.isEmpty()) "🔍  Search settings" else "🔍  $query" + if (typing) "▏" else "",
                        color = if (query.isEmpty()) Color(0xFFAAAAAA) else Color.White, modifier = Modifier.weight(1f))
                    if (query.isNotEmpty()) TextButton(onClick = { query = "" }) { Text("✕") }
                }
                if (typing) TacoKeyboard(query, { query = it }, onDone = {
                    typing = false
                    runCatching { boxFocus.requestFocus() }
                })
                val words = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
                if (words.isEmpty()) SETTINGS_PAGES.forEach { p ->
                    GameCard(p.title, p.scope, SETTINGS_LOOK, tile = p.tile, subtitleLines = 3) { page = p.key }
                } else {
                    val hits = SETTINGS_SEARCH.filter { e ->
                        val text = (e.title + " " + e.about + " " + e.section).lowercase()
                        words.all { it in text }
                    }
                    if (hits.isEmpty()) Text("No settings match \"${query.trim()}\".", color = Color(0xFFAAAAAA))
                    hits.forEach { e ->
                        GameCard(e.title, "${e.breadcrumb()}\n${e.about}", SETTINGS_LOOK, tile = "→",
                            subtitleLines = 3) { query = ""; page = e.page }
                    }
                }
            }

            // ---- Pocket Taco & Screen Layout ----
            "taco" -> {
            SettingsGroup("Connection & Setup") {
                SettingSwitch("Open Taco Launcher when Taco connects",
                    "Opens this app the moment you clip on your Pocket Taco. If it's already open, nothing changes.",
                    openOnConnect) { openOnConnect = it; activity.settings.openOnConnect = it }
                if (openOnConnect && (!btOk || !topOk)) {
                    Text("For this to work, Android needs two permissions. Tap each one to allow it:", color = Color(0xFFFFC107),
                        style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!btOk && Build.VERSION.SDK_INT >= 31) OutlinedButton(onClick = {
                            askBt.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        }) { Text("Nearby devices") }
                        if (!topOk) OutlinedButton(onClick = {
                            activity.startActivity(
                                Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${activity.packageName}"))
                            )
                        }) { Text("Appear on top") }
                    }
                }
                SettingSwitch("Treat any controller like a Pocket Taco",
                    "Turns on the Taco layout for other Bluetooth or USB gamepads too, not just the Pocket Taco.",
                    anyPad) { anyPad = it; activity.settings.anyGamepadCounts = it; activity.watcher.refresh() }
                val taco by activity.watcher.deviceName.collectAsState()
                val devices by activity.watcher.allDevices.collectAsState()
                var showDevices by remember { mutableStateOf(false) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Pocket Taco: ${if (taco != null) "✓ connected" else "not found"}", color = Color.White)
                        Text("Shows whether your Pocket Taco is found.", color = Color(0xFFAAAAAA),
                            style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { showDevices = !showDevices }) { Text(if (showDevices) "Hide details" else "Details") }
                }
                if (showDevices) Text("Pocket Taco: ${taco ?: "not found"}\nOther gamepads your phone sees: " +
                    devices.joinToString().ifEmpty { "none" },
                    color = Color(0xFF888888), style = MaterialTheme.typography.bodySmall)
            }

            SettingsGroup("Screen Split & Taco Line") {
                ScreenModeSection(activity)
                SettingsDivider()
                GameCard("Adjust the Taco Line", "Drag the line to the top edge of your Pocket Taco. Right now the bottom " +
                    "${(covered * 100).toInt()}% of the screen is kept for the Taco.", SETTINGS_LOOK, tile = "📏",
                    subtitleLines = 2) { onAdjustLine() }
                SettingSwitch("Always use the Taco layout",
                    "Keeps everything above the Taco Line even when no controller is connected.",
                    force) { force = it; activity.settings.forceTacoMode = it; activity.watcher.refresh() }
                SettingsDivider()
                GameWindowSection(activity, covered)
                SettingSwitch("Keep other emulators above the Taco",
                    "Stops emulators other than RetroArch from going behind your Pocket Taco, by opening them in a " +
                        "window that fits above the Taco Line.",
                    fit, Applies.NEXT_GAME) { fit = it; activity.settings.fitEmulators = it }
            }

            SettingsGroup("Buttons & Global Shortcuts") {
                MenuButtonsSection(activity)
                SettingsDivider()
                ButtonMappingSection(activity)
            }
            }

            // ---- Launcher Look & Controls ----
            "app" -> {
                SettingsGroup("Themes",
                    "The overall look of Taco Launcher. Changes right away, no restart needed.") {
                    ThemesSection()
                }
                SettingsGroup("Bottom bar",
                    "The strip along the bottom of the home screen and game lists: A Open, B Back, Select View, Start Menu.") {
                    ButtonGuideSettings(activity)
                }
                SettingsGroup("Home Screen & Consoles") {
                    HomeLookSection(activity) { showProDialog = true }
                    val picSummary = if (com.pockettaco.salsa.Custom.slideshow) {
                        "Slideshow on (${com.pockettaco.salsa.Custom.slideMillis / 1000.0}s) · logos, controllers, console pictures"
                    } else {
                        "Slideshow off · logos, controllers, console pictures"
                    }
                    GameCard("Artwork for each console", picSummary, SETTINGS_LOOK, tile = "🖼", subtitleLines = 2) { page = "pictures" }
                }
                SettingsGroup("Artwork") {
                    BoxArtSection(activity)
                    SettingsDivider()
                    GameNamesSection(activity)
                    SettingsDivider()
                    FavoriteButtonSection(activity)
                }
                SettingsGroup("Sound & Haptics") {
                    val soundView = androidx.compose.ui.platform.LocalView.current
                    var uiSounds by remember { mutableStateOf(activity.settings.uiSounds) }
                    var uiHaptics by remember { mutableStateOf(activity.settings.uiHaptics) }
                    var soundPack by remember { mutableStateOf(activity.settings.soundPack) }
                    val proActive = com.pockettaco.salsa.ProBilling.isPro
                    SettingSwitch("UI navigation sounds",
                        "Subtle synthesized console clicks and chimes when moving or selecting in menus.",
                        uiSounds) { uiSounds = it; activity.settings.uiSounds = it }
                    if (uiSounds) {
                        Text("UI sound pack", color = Color.White)
                        Text(
                            if (proActive) "Pick the audio style used for menu navigation and selections."
                            else "Classic is included free. 8-Bit, Chime, and Soft Cartridge come with Taco Pro.",
                            color = Color(0xFFAAAAAA),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        val packs = listOf(
                            Triple("classic", "Classic", false),
                            Triple("8bit", "8-Bit Pulse", true),
                            Triple("chime", "Chime", true),
                            Triple("soft", "Soft", true),
                        )
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            packs.forEach { (id, label, isProPack) ->
                                val locked = isProPack && !proActive
                                val picked = soundPack == id && !locked
                                OutlinedButton(
                                    onClick = {
                                        if (locked) {
                                            com.pockettaco.salsa.Feedback.tick(soundView)
                                            showProDialog = true
                                        } else {
                                            soundPack = id
                                            activity.settings.soundPack = id
                                            com.pockettaco.salsa.Feedback.confirm(soundView)
                                        }
                                    },
                                    border = androidx.compose.foundation.BorderStroke(
                                        if (picked) 2.dp else 1.dp,
                                        if (picked) Color(0xFFFFD25A) else Color(0xFF555568),
                                    ),
                                ) {
                                    Text(
                                        (if (picked) "✓ " else "") + label,
                                        color = if (picked) Color(0xFFFFD25A) else Color.White,
                                    )
                                    if (locked) {
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            "PRO",
                                            color = Color(0xFF1A1200),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier
                                                .background(Color(0xFFFFD25A), RoundedCornerShape(4.dp))
                                                .padding(horizontal = 4.dp, vertical = 1.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    SettingSwitch("Tactile haptic feedback",
                        "Gentle vibration ticks on controller and touch navigation.",
                        uiHaptics) { uiHaptics = it; activity.settings.uiHaptics = it }
                }
                SettingsGroup("Touch") {
                    TouchControlsSection(activity)
                }
                SettingsGroup("App Startup & Behavior") {
                    StartSpotSettings()
                    SettingsDivider()
                    var skipSplash by remember { mutableStateOf(!activity.settings.showSplash) }
                    SettingSwitch("Skip the intro",
                        "Skips the startup animation so Taco Launcher opens faster.",
                        skipSplash, Applies.RESTART) { skipSplash = it; activity.settings.showSplash = !it }
                    var keepRunning by remember { mutableStateOf(activity.settings.keepRunning) }
                    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                        com.pockettaco.salsa.KeepAliveService.update(activity)
                    }
                    SettingSwitch("Keep running in the background",
                        "Keeps Taco Launcher where you left it when you switch to another app, instead of Android closing it. " +
                            "Shows a small note in your notifications.",
                        keepRunning) {
                        keepRunning = it
                        activity.settings.keepRunning = it
                        if (it && Build.VERSION.SDK_INT >= 33 &&
                            activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                            askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            com.pockettaco.salsa.KeepAliveService.update(activity)
                        }
                    }
                    SettingsDivider()
                    Text("App icon", color = Color.White)
                    Text("The Taco Launcher icon on your phone's home screen and app list.",
                        color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
                    var icon by remember { mutableStateOf(currentAppIcon(activity)) }
                    // Four to a row, so each picture stays big enough to see.
                    AppIcon.entries.chunked(4).forEach { rowIcons ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        rowIcons.forEach { option ->
                            val picked = option == icon
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                                    .border(if (picked) 3.dp else 1.dp,
                                        if (picked) Color.White else Color(0xFF444444), RoundedCornerShape(16.dp))
                                    .clickable {
                                        if (!picked) { setAppIcon(activity, option); icon = option }
                                    }
                                    .padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Image(painterResource(option.preview), contentDescription = option.label,
                                    modifier = Modifier.size(72.dp).clip(RoundedCornerShape(18.dp))
                                        .background(Color(0xFF1B1550)))
                                Text(option.label, color = if (picked) Color.White else Color(0xFFAAAAAA),
                                    style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                            }
                        }
                        // Keep the last row's icons the same size as the others.
                        repeat(4 - rowIcons.size) { Spacer(Modifier.weight(1f)) }
                    }
                    }
                    Text("Your phone can take a few seconds to show the new icon.",
                        color = Color(0xFF777777), style = MaterialTheme.typography.bodySmall)
                }
            }
            "pictures" -> ConsolePicturesPage(activity)

            // ---- Games & Emulators ----
            "games" -> {
            SettingsGroup("Game Library & Systems") {
                Text("Games folder", color = Color.White)
                Text("The main folder Taco Launcher looks in for your games. Now: " +
                    com.pockettaco.salsa.folderLabel(activity.settings.romFolder),
                    color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onPickFolder) { Text("Choose games folder") }
                    OutlinedButton(onClick = onRescan) { Text("Look for new games") }
                }
                var hiddenCount by remember { mutableIntStateOf(activity.settings.hiddenGames.size) }
                if (hiddenCount > 0) {
                    OutlinedButton(onClick = {
                        activity.settings.unhideAllGames()
                        hiddenCount = 0
                    }) { Text("Show $hiddenCount hidden game(s) again") }
                }
                SettingsDivider()
                SystemsSection(activity, onRescan)
            }
            SettingsGroup("RetroArch Integration", "Taco Launcher works with any emulator. RetroArch gets extra " +
                "options because Taco Launcher can set it up for you.") {
                val st = activity.settings
                val raSummary = listOf(
                    if (st.retroArchFullScreen) "Full screen" else "Pop-up window",
                    when (st.raExtras) { "all" -> "All overrides"; "none" -> "Clean start"; else -> "Remaps kept" },
                    if (st.raStateHotkeys) "Hotkeys on" else "Hotkeys off",
                ).joinToString(" · ")
                GameCard("Open RetroArch options", raSummary,
                    SETTINGS_LOOK, tile = "▶", subtitleLines = 2) { page = "retroarch" }
            }
            }
            "retroarch" -> RetroArchGamesSection(activity, onAdjustPicture) { page = "handhelds" }
            "handhelds" -> HandheldScreensSection(activity)

            // ---- Setup & Backup ----
            "help" -> {
                SettingsGroup("Setup") {
                    GameCard("Run the setup again", "Walks you through buttons, the Taco Line, your games folder and the " +
                        "RetroArch check. Your other settings are kept. Taco Launcher restarts.", SETTINGS_LOOK, tile = "🧭",
                        subtitleLines = 3) {
                        activity.settings.setupDone = false; activity.recreate()
                    }
                }
                SettingsGroup("My controls & hotkeys", "Your active button bindings and in-game shortcuts right now.") {
                    ControlsCheatSheet(activity)
                }
                SettingsGroup("Checklist", "A quick check of the permissions, folders and emulators Taco Launcher needs. " +
                    "Each item shows a tick, or a button that takes you straight to the fix.") {
                    SetupCheckSection(activity, onPickFolder)
                }
                SettingsGroup("RetroArch and cores", "Test each console to check RetroArch has the core it needs. " +
                    "If one is missing, it shows how to get it inside RetroArch.") {
                    val library = remember { loadLibrary(activity) }
                    RetroArchCheckSection(activity, library, onFixPicture = onAdjustPicture)
                }
                SettingsGroup("Backup & restore") { BackupSection(activity) }
                SettingsGroup("About") { AboutSection(activity) }
            }
        }
    }
    ScrollHints(scroll)
    }
    if (showProDialog) {
        TacoProDialog(activity = activity, askOnceInvite = false) { showProDialog = false }
    }
}


/**
 * Everything about how RetroArch games look and behave. Taco Launcher applies these itself each
 * time it starts a game (through its own RetroArch settings file), so nothing needs changing
 * inside RetroArch, and your own RetroArch settings are never overwritten.
 */
@Composable
private fun RetroArchGamesSection(activity: MainActivity, onAdjustPicture: () -> Unit, onOpenLooks: () -> Unit) {
    val st = activity.settings
    var full by remember { mutableStateOf(st.retroArchFullScreen) }
    var picture by remember { mutableStateOf(st.raPictureDefault) }
    var commands by remember { mutableStateOf(st.raCommands) }
    var startMenu by remember { mutableStateOf(st.raStartOpensMenu) }
    var ask by remember { mutableStateOf(st.raAskBeforeSwitch) }
    var extras by remember { mutableStateOf(st.raExtras) }
    var menuAbove by remember { mutableStateOf(st.raMenuAboveTaco) }
    Text("Taco Launcher works with any emulator. RetroArch gets these extra options because Taco Launcher can set " +
        "it up for you each time it starts a game. Nothing changes when you open RetroArch by itself.",
        color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)

    // Shown first, so you see straight away whether your own RetroArch setup or Taco Launcher's wins.
    SettingsGroup("Your own RetroArch setup") {
    SettingChoice("Your own RetroArch changes",
        "Controls whether Taco Launcher uses the controls and settings you saved inside RetroArch, or leaves them out.",
        listOf(
            Triple("remaps", "Controls",
                "Your saved controls are used. Saved settings (overrides) are skipped, because EmuDeck's add borders " +
                    "and stretch the picture behind the Taco. Handheld games with the real console look always keep " +
                    "what you save. Core options and saved shaders are always used."),
            Triple("all", "Everything",
                "Everything you saved in RetroArch is used, including EmuDeck's. Careful: it can add borders, stretch " +
                    "the picture behind the Taco, or change the hotkeys."),
            Triple("none", "Nothing",
                "Every game starts with only Taco Launcher's settings and your normal RetroArch setup. Your saved " +
                    "files are ignored, not deleted."),
        ), extras, Applies.NEXT_GAME) { extras = it; st.raExtras = it }

    }
    SettingsGroup("Menu and quitting") {
    SettingSwitch("Let Taco Launcher handle the menu and quitting",
        "Select + Start opens RetroArch's menu, and leaving a game closes RetroArch fully so the next game starts " +
            "cleanly. Needs shortcut buttons turned on. Turn off only if you set up RetroArch's buttons yourself.",
        commands, Applies.NEXT_GAME) { commands = it; st.raCommands = it }
    if (commands) SettingSwitch("Start button alone also opens the menu",
        "Opens RetroArch's menu with a single press of Start, instead of only Select + Start.",
        startMenu, Applies.NEXT_GAME) { startMenu = it; st.raStartOpensMenu = it }
    SettingSwitch("Keep RetroArch's menu above the Taco",
        "Shows RetroArch's menu in a simple style inside the game picture, so the Taco never hides any of it.",
        menuAbove, Applies.NEXT_GAME) { menuAbove = it; st.raMenuAboveTaco = it }

    }
    SettingsGroup("Picture") {
    GameCard("Game picture", "Opens a live preview to adjust the game's size and position in RetroArch.",
        SETTINGS_LOOK, tile = "🖼", subtitleLines = 2) { onAdjustPicture() }
    GameCard("Real console screen looks", "Real handheld screens at true size, old TV looks for home consoles, " +
        "and pixel-sharp sizing for RetroArch games.", SETTINGS_LOOK, tile = "🕹", subtitleLines = 2) { onOpenLooks() }
    SettingSwitch("Full screen (no window frame)",
        "Games fill the screen with no pop-up window frame, and the picture stays above the Taco. Off: games open " +
            "in a pop-up window and the picture options below don't apply.",
        full, Applies.NEXT_GAME) { full = it; st.retroArchFullScreen = it }
    if (full) {
        val sample = remember { com.pockettaco.salsa.SYSTEMS.first { it.id == "snes" } }
        SettingChoice("Picture position",
            "Places the RetroArch game picture near the top, or stretches it taller. To change one game, hold A on it → Screen layout.",
            listOf(
                Triple("auto", "Auto", "Keeps the game's shape, in the game window set under Pocket Taco & Screen Layout."),
                Triple("top", "Top", "Keeps the game's shape, starting at the very top of the screen."),
                Triple("tall", "Tall", "Fills from the top of the screen down to the Taco Line. Best for upright arcade games like 1941."),
            ), picture, Applies.NEXT_GAME,
            preview = { LayoutPreview(activity, sample, com.pockettaco.salsa.RetroArchPlacement.Layout.of(it)) },
        ) { picture = it; st.raPictureDefault = it }
        RaChoice(activity, "smooth", "Smooth picture",
            "Softens sharp pixel edges in RetroArch. Off keeps crisp, blocky pixels.")
        RaChoice(activity, "fps", "Show frames per second",
            "Shows a live speed counter in the corner while playing in RetroArch.")
    }

    }
    SettingsGroup("Playing and saving") {
    RaChoice(activity, "resume", "Resume where you left off",
        "Automatically saves your place when you leave a game, and picks up there the next time you start it.")
    SettingSwitch("Ask \"Still playing?\" before switching games",
        "Only one RetroArch game runs at a time. Asks before closing the game you left to start a different one, " +
            "and whether to keep your place in it. Using the Exit game shortcut never asks.",
        ask, Applies.NOW) { ask = it; st.raAskBeforeSwitch = it }
    RaChoice(activity, "pauseMenu", "Pause the game while the menu is open",
        "Freezes the game whenever RetroArch's menu is showing.")
    var cheevos by remember { mutableStateOf(st.raAchievements) }
    SettingSwitch("RetroAchievements",
        "Turns on RetroAchievements in RetroArch so games track trophies (sign in once inside RetroArch → Settings → Achievements).",
        cheevos, Applies.NEXT_GAME) { cheevos = it; st.raAchievements = it }
    SaveStateSettings(activity)
    SettingsDivider()
    var confirmRaReset by remember { mutableStateOf(false) }
    if (!confirmRaReset) {
        TextButton(onClick = { confirmRaReset = true }) { Text("Reset RetroArch options to defaults") }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                st.resetRetroArchDefaults()
                full = st.retroArchFullScreen
                picture = st.raPictureDefault
                commands = st.raCommands
                startMenu = st.raStartOpensMenu
                ask = st.raAskBeforeSwitch
                extras = st.raExtras
                menuAbove = st.raMenuAboveTaco
                cheevos = st.raAchievements
                confirmRaReset = false
                android.widget.Toast.makeText(activity, "RetroArch options reset to defaults.", android.widget.Toast.LENGTH_SHORT).show()
            }) { Text("Yes, reset RetroArch options") }
            TextButton(onClick = { confirmRaReset = false }) { Text("Cancel") }
        }
    }
    }
}

/** A three-way RetroArch option: leave it to RetroArch, or force on or off. */
@Composable
private fun RaChoice(activity: MainActivity, key: String, title: String, about: String) {
    var v by remember { mutableStateOf(activity.settings.raChoice(key)) }
    SettingChoice(title, about,
        listOf(
            Triple(0, "Use RetroArch's", "Whatever RetroArch itself is set to."),
            Triple(1, "On", "Always on for games started from Taco Launcher."),
            Triple(2, "Off", "Always off for games started from Taco Launcher."),
        ), v, Applies.NEXT_GAME) { v = it; activity.settings.setRaChoice(key, it) }
}

/**
 * Pick the theme. Each theme brings its own colours and its own set of home screen layouts
 * (what Select steps through), and remembers which layout you were on.
 */
@Composable
private fun ThemesSection() {
    val custom = com.pockettaco.salsa.Custom
    val current = custom.theme
    com.pockettaco.salsa.Theme.entries.forEach { t ->
        val on = t == current
        val pal = paletteFor(t)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .border(if (on) 2.dp else 1.dp, if (on) Color.White else Color(0xFF444444), RoundedCornerShape(12.dp))
                .focusRing(RoundedCornerShape(12.dp))
                .clickable { if (!on) custom.theme = t }
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // A small swatch: the theme's own background with its two main colours.
            Box(Modifier.size(width = 64.dp, height = 44.dp).clip(RoundedCornerShape(8.dp))) {
                if (t == com.pockettaco.salsa.Theme.CLASSIC) Box(Modifier.matchParentSize().background(
                    androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color(0xFF2B6BFF), Color(0xFF0B1030)))))
                else ThemeBackdrop(t, Modifier.matchParentSize())
                Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    val (a, b) = if (t == com.pockettaco.salsa.Theme.CLASSIC) Color(0xFF8E7CFF) to Color(0xFFFF6B6B)
                        else pal.main to pal.bright
                    Box(Modifier.size(14.dp).background(a, RoundedCornerShape(4.dp)))
                    Box(Modifier.size(14.dp).background(b, RoundedCornerShape(4.dp)))
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text((if (on) "✓ " else "") + t.label + if (t == com.pockettaco.salsa.Theme.GOLD) " (default)" else "",
                    color = Color.White, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                Text(t.about, color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)

            }
        }
    }
    Text("Tip: on the home screen, Select steps through every theme and layout, one press at a time.",
        color = Color(0xFFCCCCCC), style = MaterialTheme.typography.bodySmall)
    Text("The app icon on your phone is separate. There's a matching Black & Gold icon in App Startup & Behavior.",
        color = Color(0xFF777777), style = MaterialTheme.typography.bodySmall)
}

/** View, background, hidden systems and a reset for the home screen's look. */
@Composable
private fun HomeLookSection(activity: MainActivity, onNeedPro: () -> Unit) {
    val custom = com.pockettaco.salsa.Custom
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val error = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.pockettaco.salsa.savePicture(activity, uri, custom.backgroundFile(), maxSide = 1600, square = false)
            }
            if (error != null) android.widget.Toast.makeText(activity, error, android.widget.Toast.LENGTH_LONG).show()
            else custom.background = -1
        }
    }
    var confirmReset by remember { mutableStateOf(false) }

    if (custom.theme.views.size > 1) {
    Text("View", color = Color.White)
    Text("How consoles are shown on the home screen with the ${custom.theme.label} theme. " +
        "Tip: on the home screen, Select switches the view.",
        color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        custom.theme.views.forEach { v ->
            if (custom.homeView == v) Button(onClick = { custom.homeView = v }) { Text(v.label) }
            else OutlinedButton(onClick = { custom.homeView = v }) { Text(v.label) }
        }
    }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Lock the view", color = Color.White)
            Text("Stops Select from switching the view by accident on the home screen or in game lists. You can still change it here.",
                color = Color(0xFF999999), style = MaterialTheme.typography.bodySmall)
        }
        Switch(custom.viewLocked, { custom.viewLocked = it })
    }
    val view = custom.homeView
    if (view == com.pockettaco.salsa.HomeView.BIG || view == com.pockettaco.salsa.HomeView.SMALL) {
        Text("Icon grid for ${view.label.lowercase()}: how many icons fit across and down. Icons resize to fit.",
            color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
        @Composable
        fun stepper(label: String, value: Int, range: IntRange, set: (Int) -> Unit) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(label, color = Color.White, modifier = Modifier.width(70.dp))
                OutlinedButton(onClick = { set(value - 1) }, enabled = value > range.first) { Text("−") }
                Text("$value", color = Color.White, fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(28.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                OutlinedButton(onClick = { set(value + 1) }, enabled = value < range.last) { Text("+") }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                stepper("Columns", custom.gridColumns(view), custom.GRID_COLS) { custom.setGridColumns(view, it) }
                stepper("Rows", custom.gridRows(view), custom.GRID_ROWS) { custom.setGridRows(view, it) }
            }
            GridPreview(custom.gridColumns(view), custom.gridRows(view), activity.settings.coveredFraction)
        }
    }
    Text("Background", color = Color.White)
    if (goldLook) Text("The ${custom.theme.label} theme draws its own background. Switch to the Classic theme above " +
        "to pick a colour or your own picture.", color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
    else {
    Text("A built-in colour or your own picture behind Taco Launcher's menus.",
        color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val proActive = com.pockettaco.salsa.ProBilling.isPro
        com.pockettaco.salsa.BACKDROPS.forEachIndexed { i, b ->
            val locked = b.pro && !proActive
            val picked = custom.background == i && !locked
            Column(
                Modifier.clip(RoundedCornerShape(12.dp))
                    .border(if (picked) 3.dp else 1.dp, if (picked) Color.White else Color(0xFF444444), RoundedCornerShape(12.dp))
                    .clickable {
                        if (locked) onNeedPro() else custom.background = i
                    }
                    .padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp))
                    .background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(b.glow, b.top, b.bottom)))) {
                    if (locked) {
                        Text(
                            "PRO",
                            color = Color(0xFF1A1200),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(3.dp)
                                .background(Color(0xFFFFD25A), RoundedCornerShape(4.dp))
                                .padding(horizontal = 3.dp),
                        )
                    }
                }
                Text(b.name, color = Color.White, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = {
            picker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }) { Text("Use a picture") }
        if (custom.background == -1) TextButton(onClick = { custom.backgroundFile().delete(); custom.background = 0 }) {
            Text("Remove picture")
        }
    }
    Text("Any picture up to 30 MB works. It's resized to fit.", color = Color(0xFF777777),
        style = MaterialTheme.typography.bodySmall)
    }
    if (custom.hidden.isNotEmpty()) OutlinedButton(onClick = { custom.hidden = emptySet() }) {
        Text("Show ${custom.hidden.size} hidden console(s) again")
    }
    if (!confirmReset) TextButton(onClick = { confirmReset = true }) { Text("Reset the home screen look (names, colors, pictures and order)") }
    else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { custom.resetAll(); confirmReset = false }) { Text("Yes, reset the look") }
        TextButton(onClick = { confirmReset = false }) { Text("Cancel") }
    }
}

/**
 * Artwork: nothing ships with the app and nothing downloads on its own.
 * Scraping is opt-in here, for the user's own library only, into separate
 * box art, title screen and screenshot slots.
 */
@Composable
private fun BoxArtSection(activity: MainActivity) {
    val st = activity.settings
    val scope = rememberCoroutineScope()
    var on by remember { mutableStateOf(st.boxArt) }
    var crop by remember { mutableStateOf(st.boxArtCrop) }
    var wantBox by remember { mutableStateOf(true) }
    var wantTitle by remember { mutableStateOf(false) }
    var wantSnap by remember { mutableStateOf(false) }
    var library by remember { mutableStateOf<List<com.pockettaco.salsa.Game>?>(null) }
    var checking by remember { mutableStateOf(false) }
    var scraping by remember { mutableStateOf(false) }
    var scrapeJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var report by remember { mutableStateOf<com.pockettaco.salsa.ScrapeReport?>(null) }
    var note by remember { mutableStateOf<String?>(null) }

    SettingSwitch("Show game artwork",
        "Shows box art you have scraped or picked in your game lists. Nothing downloads by itself: " +
            "artwork only arrives when you scrape below or pick a cover for a game.",
        on, Applies.NOW) { on = it; st.boxArt = it }
    if (on) {
        SettingSwitch("Fill grid tiles with cover art",
            "Crops game covers to fill square Grid view tiles edge-to-edge instead of fitting inside with borders.",
            crop, Applies.NOW) { crop = it; st.boxArtCrop = it }
        Text("Scrape my library", color = TextBright, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text("Downloads from libretro-thumbnails, only for games in your library. Box art, title screens " +
            "and screenshots are separate slots and never stand in for each other.",
            color = TextDim, fontSize = 12.sp)
        SettingSwitch("Box art", "The game cover", wantBox, Applies.NOW) { wantBox = it }
        SettingSwitch("Title screens", "The picture at the start of the game", wantTitle, Applies.NOW) { wantTitle = it }
        SettingSwitch("Screenshots", "A picture of the game being played", wantSnap, Applies.NOW) { wantSnap = it }
        val slots = buildSet {
            if (wantBox) add(com.pockettaco.salsa.ArtSlot.BOXART)
            if (wantTitle) add(com.pockettaco.salsa.ArtSlot.TITLE)
            if (wantSnap) add(com.pockettaco.salsa.ArtSlot.SNAP)
        }
        val games = library
        if (games == null) {
            OutlinedButton(enabled = !checking, onClick = {
                checking = true
                scope.launch {
                    library = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        loadLibrary(activity).values.flatten()
                    }
                    checking = false
                }
            }) { Text(if (checking) "Checking your library…" else "Check my library") }
        } else {
            val systems = games.map { it.system.id }.distinct()
            val supported = games.count { com.pockettaco.salsa.BoxArt.supports(it.system.id) }
            Text("${games.size} games on ${systems.size} systems. $supported can be scraped" +
                (if (supported < games.size) "; the rest have no libretro-thumbnails collection." else "."),
                color = TextDim, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = !scraping && slots.isNotEmpty(), onClick = {
                    scraping = true; report = null; note = null; progress = null
                    scrapeJob = scope.launch {
                        report = com.pockettaco.salsa.BoxArt.scrapeLibrary(games, slots) { done, total ->
                            progress = done to total
                        }
                        scraping = false
                    }
                }) {
                    Text(progress?.let { (d, t) -> if (scraping) "Scraping $d / $t…" else "Scrape again" }
                        ?: "Scrape ${games.size * slots.size} pictures")
                }
                if (scraping) OutlinedButton(onClick = { scrapeJob?.cancel() }) { Text("Cancel") }
            }
            if (scraping) progress?.let { (d, t) ->
                if (t > 0) LinearProgressIndicator(
                    progress = { (d.toFloat() / t).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                )
            }
            report?.let { r ->
                Text((if (r.cancelled) "Scrape cancelled. " else "Scrape finished. ") +
                    "Found ${r.found}, missing ${r.missing}, skipped ${r.skipped}" +
                    (if (r.unsupported > 0) ", no collection for ${r.unsupported}" else "") + ".",
                    color = Color(0xFF8FD3FF), fontSize = 13.sp)
            }
            // Per-system slot status for the systems actually in the library.
            Text("Artwork by system", color = TextBright, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            for (id in systems.sorted()) {
                val name = com.pockettaco.salsa.SYSTEMS.firstOrNull { it.id == id }
                    ?.let { com.pockettaco.salsa.systemName(it) } ?: id
                val counts = com.pockettaco.salsa.ArtSlot.scrapable.joinToString(" · ") { slot ->
                    "${slot.label} ${com.pockettaco.salsa.Artwork.countFor(slot, id)}"
                }
                val logo = if (com.pockettaco.salsa.Custom.hasSystemArt(com.pockettaco.salsa.ArtSlot.SYSTEM_LOGO, id)) "logo ✓" else "no logo"
                val pad = if (com.pockettaco.salsa.Custom.hasSystemArt(com.pockettaco.salsa.ArtSlot.CONTROLLER, id)) "controller ✓" else "no controller"
                Text("$name: $counts · $logo · $pad", color = TextDim, fontSize = 12.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = !scraping, onClick = {
                val n = com.pockettaco.salsa.Artwork.clearMissMarkers()
                note = if (n == 0) "No missing pictures were being remembered."
                    else "Forgot $n missing pictures. Scrape again to retry them."
            }) { Text("Retry missing") }
            OutlinedButton(enabled = !scraping, onClick = {
                com.pockettaco.salsa.BoxArt.clear(); report = null; progress = null
                note = "All scraped game artwork cleared. Logos and pictures you picked are kept."
            }) { Text("Clear all game art") }
        }
        if (note != null) Text(note!!, color = Color(0xFF8FD3FF), fontSize = 13.sp)
    }
}

/** Save everything to one file, or put it back (for reinstalling or a new phone). */
@Composable
private fun BackupSection(activity: MainActivity) {
    var note by remember { mutableStateOf<String?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) note = com.pockettaco.salsa.Backup.write(activity, uri).fold(
            { "✓ Saved. Keep this file somewhere safe (it's in the folder you picked)." },
            { "Couldn't save: ${it.message}" })
    }
    var confirm by remember { mutableStateOf(false) }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) com.pockettaco.salsa.Backup.restore(activity, uri).fold(
            { com.pockettaco.salsa.Backup.restartApp(activity) },
            { note = "Nothing was changed: ${it.message}" })
    }
    Text("Saves all your settings, buttons, per-game choices, pictures and home screen look in one file. " +
        "Make one before reinstalling or moving to a new phone.",
        color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
    GameCard("Back up my settings", "Saves a .zip file wherever you choose. Downloads is a good place.",
        SETTINGS_LOOK, tile = "💾") {
        val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        save.launch("taco-launcher-backup-$day.zip")
    }
    GameCard(if (confirm) "Press again to restore" else "Restore from a backup",
        if (confirm) "This replaces all your current settings with the ones in the backup" else
            "Taco Launcher restarts afterwards and asks you to pick your games folder again (Android requires this)",
        SETTINGS_LOOK, tile = "↺") {
        if (!confirm) confirm = true else { confirm = false; load.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }
    }
    note?.let { Text(it, color = Color(0xFFFFD25A), style = MaterialTheme.typography.bodySmall) }
}

@Composable
private fun AboutSection(activity: MainActivity) {
    val version = runCatching {
        activity.packageManager.getPackageInfo(activity.packageName, 0).versionName
    }.getOrNull()
    val pro = com.pockettaco.salsa.ProBilling.isPro
    val price = com.pockettaco.salsa.ProBilling.priceLabel
    val busy = com.pockettaco.salsa.ProBilling.busy
    val status = com.pockettaco.salsa.ProBilling.statusMessage
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color(0x18FFD25A), RoundedCornerShape(14.dp))
            .border(1.dp, Color(0x55FFD25A), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                if (pro) "★ Taco Pro (Active)" else "★ Upgrade to Taco Pro",
                color = Color(0xFFFFD25A),
                fontWeight = FontWeight.Black,
                style = MaterialTheme.typography.titleSmall,
            )
            if (!pro && price != null) {
                Text(
                    "$price · One-time",
                    color = Color(0xFF1A1200),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(Color(0xFFFFD25A), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        if (pro) {
            Text(
                "Thank you for supporting Taco Launcher! All Pro backdrops, retro UI sound packs, and the status bar badge are unlocked.",
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
            )
            var showBadge by remember { mutableStateOf(activity.settings.proBadge) }
            SettingSwitch(
                "Show PRO badge in status bar",
                "Displays a subtle gold PRO pill next to TACO LAUNCHER at the top of the screen.",
                showBadge,
            ) { showBadge = it; activity.settings.proBadge = it }
            OutlinedButton(
                onClick = { com.pockettaco.salsa.ProBilling.restorePurchases() },
                enabled = !busy,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Check Google Play purchase")
            }
        } else {
            Text(
                "One-time optional upgrade (no subscriptions, no ads ever). Includes 4 animated backdrops (Famicom, " +
                    "CRT Neon, Atomic, Emerald), 3 retro UI sound packs, and the gold PRO status badge.",
                color = Color(0xFFE6E6F2),
                style = MaterialTheme.typography.bodySmall,
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { com.pockettaco.salsa.ProBilling.launchUpgrade(activity) },
                    enabled = !busy,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("about_taco_pro_upgrade_button"),
                ) {
                    Text(
                        when {
                            busy -> "Connecting…"
                            price != null -> "Upgrade ($price)"
                            else -> "Upgrade to Taco Pro"
                        },
                        maxLines = 1,
                    )
                }
                OutlinedButton(
                    onClick = { com.pockettaco.salsa.ProBilling.restorePurchases() },
                    enabled = !busy,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("about_taco_pro_restore_button"),
                ) {
                    Text("Restore", maxLines = 1)
                }
            }
        }
        if (status != null) {
            Text(
                status,
                color = if (pro) Color(0xFF4CFF9A) else Color(0xFFFFC107),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
    Text("🌮 Taco Launcher ${version ?: ""}", color = Color(0xFFFFD25A), fontWeight = FontWeight.Bold)
    val updateChecking = com.pockettaco.salsa.PlayUpdater.checking
    val updateAvailable = com.pockettaco.salsa.PlayUpdater.updateAvailable
    val updateDownloading = com.pockettaco.salsa.PlayUpdater.downloading
    val updateProgress = com.pockettaco.salsa.PlayUpdater.downloadProgress
    val updateReady = com.pockettaco.salsa.PlayUpdater.readyToInstall
    val updateStatus = com.pockettaco.salsa.PlayUpdater.statusMessage
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color(0x14FFFFFF), RoundedCornerShape(12.dp))
            .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("App updates", color = Color.White, fontWeight = FontWeight.SemiBold)
        Text(
            "Updates are delivered automatically by Google Play. You can also check right now.",
            color = Color(0xFFAAAAAA),
            style = MaterialTheme.typography.bodySmall,
        )
        if (updateDownloading) {
            if (updateProgress != null) {
                LinearProgressIndicator(
                    progress = { updateProgress },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        OutlinedButton(
            onClick = {
                when {
                    updateReady -> com.pockettaco.salsa.PlayUpdater.completeUpdate()
                    updateAvailable -> com.pockettaco.salsa.PlayUpdater.startUpdate()
                    else -> com.pockettaco.salsa.PlayUpdater.checkForUpdates(userTriggered = true)
                }
            },
            enabled = !updateChecking && !updateDownloading,
            modifier = Modifier.heightIn(min = 48.dp).testTag("check_for_updates_button"),
        ) {
            Text(
                when {
                    updateReady -> "Restart to install update"
                    updateDownloading -> "Downloading update…"
                    updateChecking -> "Checking Google Play…"
                    updateAvailable -> "Update now via Google Play"
                    else -> "Check for updates"
                }
            )
        }
        if (updateStatus != null) {
            Text(
                updateStatus,
                color = if (updateReady || updateStatus.startsWith("✓")) Color(0xFF4CFF9A) else Color(0xFFFFD25A),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
    Text("Designed by: Joey Wayne Erickson (2026)", color = Color.White)
    Text("Source code & community:", color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = {
            runCatching {
                activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/joeywbarker/taco-launcher"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }) { Text("github.com/joeywbarker/taco-launcher") }
        TextButton(onClick = {
            runCatching {
                activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/joeywbarker/taco-launcher/blob/main/PRIVACY.md"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }) { Text("Privacy Policy") }
    }
    Text("Taco Launcher is an independent, fan-made app. It is not affiliated with, endorsed by, or sponsored by GameSir, the makers of the Pocket Taco, RetroArch / Libretro, or any other company. All product names and trademarks belong to their respective owners and are used only to describe compatibility.", color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
    Text("Artwork: Taco Launcher ships none. Box art, title screens and screenshots come from libretro-thumbnails when you scrape your own library; logos and console and controller pictures are ones you pick.",
        color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
    Text("Screen look shaders & borders: unchanged from libretro/slang-shaders & glsl-shaders, Game Boy borders & shaders by Harlequin (GPL v3+); LCD Grid by cgwg (GPL); CRT-Geom by cgwg, Themaister & DOLLS (GPL); NTSC-Adaptive by Themaister & hunterk (GPL); GBC/GBA color by Pokefan531 & hunterk (public domain).",
        color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
    Text("No games are included. Only play games you own.", color = Color(0xFFAAAAAA),
        style = MaterialTheme.typography.bodySmall)
}

/** Quick dynamic cheat-sheet of the user's current controller & hotkey bindings. */
@Composable
private fun ControlsCheatSheet(activity: MainActivity) {
    val st = activity.settings
    val fav = st.favoriteButton?.label ?: "Off"
    val sel = buttonName(st.selectKey)
    val back = buttonName(st.backKey)
    val hold = st.raHotkeyButton.label
    val lines = listOf(
        "Menus: Select / Open" to sel,
        "Menus: Back / Close" to back,
        "Game list: Star favorite" to fav,
        "Game list: A–Z jump" to "L / R",
        "Game list: Switch view" to "Select",
        "Home / Game: Menu" to "Start",
        "In RetroArch: Menu" to if (st.raCommands) "Select + Start" else "RetroArch setting",
        "In RetroArch: Quick save / load" to if (st.raStateHotkeys) "$hold + ${st.raSaveButton.label} / $hold + ${st.raLoadButton.label}" else "Off",
        "In RetroArch: Cycle shaders" to if (st.raStateHotkeys && st.raShaderHotkeys) "$hold + L2 / R2" else "Off",
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        lines.forEach { (action, combo) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(action, color = Color(0xFFCCCCCC), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Text(combo, color = Color(0xFFFFD25A), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * Teach the launcher which Taco button is Select (A) and which is Back (B), so it works
 * whatever codes the controller sends.
 */
@Composable
private fun MenuButtonsSection(activity: MainActivity) {
    val st = activity.settings
    var version by remember { mutableIntStateOf(0) }   // bump to redraw after saving
    /** Index into TacoButton.entries we're waiting for, or -1 when not teaching. */
    var step by remember { mutableIntStateOf(-1) }
    val taught = remember { mutableStateMapOf<TacoButton, Pair<Int, Int>>() }
    var note by remember { mutableStateOf<String?>(null) }
    val buttons = TacoButton.entries

    fun stop() { step = -1; activity.onKeyCapture = null }
    fun save() {
        // Keep the controller's own button number only where two buttons send the same code.
        taught.forEach { (b, sig) ->
            val shared = taught.any { (o, s2) -> o != b && s2.first == sig.first }
            st.setSignal(b, sig.first, if (shared) sig.second else 0)
        }
        // The Home button leaves games: follow it if the Taco's Home sends something unusual.
        taught[TacoButton.HOME]?.first?.let { home ->
            val list = loadMappings(activity)
            if (home != android.view.KeyEvent.KEYCODE_BUTTON_MODE && list.any { it.keys == listOf(android.view.KeyEvent.KEYCODE_BUTTON_MODE) }) {
                saveMappings(activity, list.map { m ->
                    if (m.keys == listOf(android.view.KeyEvent.KEYCODE_BUTTON_MODE)) m.copy(keys = listOf(home)) else m
                })
            }
        }
        version++
    }
    fun next() {
        if (step + 1 >= buttons.size) { save(); note = "Saved all your buttons."; stop() } else step++
    }
    fun start() {
        taught.clear(); note = null; step = 0
        activity.onKeyCapture = { e ->
            if (e.action == android.view.KeyEvent.ACTION_UP && step >= 0) {
                activity.lastButton.value = "${buttonName(e.keyCode)} (code ${e.keyCode}, scan ${e.scanCode})"
                val same = taught.entries.firstOrNull { it.value == (e.keyCode to e.scanCode) }
                if (same != null) {
                    note = "That button is already ${same.key.label}. Press ${buttons[step].label}, or tap Skip."
                } else {
                    taught[buttons[step]] = e.keyCode to e.scanCode
                    note = null
                    next()
                }
            }
        }
    }
    LaunchedEffect(step) { if (step >= 0) { kotlinx.coroutines.delay(30000); if (step >= 0) { save(); stop() } } }
    DisposableEffect(Unit) { onDispose { stop() } }

    Text("Teach buttons", color = Color.White)
    Text("Press each button on your controller when asked, so Taco Launcher knows which is which.",
        color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
    Text(
        if (step >= 0) "Press ${buttons[step].label} on your controller…  (${step + 1} of ${buttons.size})" +
            (note?.let { "\n$it" } ?: "")
        else {
            version   // read so the list redraws after saving
            buttons.joinToString("   ") { b ->
                val (code, _) = st.signalFor(b)
                "${b.label} = ${buttonName(code)}"
            } + "\nLast button pressed: ${activity.lastButton.value ?: "none yet"}" + (note?.let { "\n$it" } ?: "")
        },
        color = if (step >= 0) Color(0xFF4CFF9A) else Color(0xFFAAAAAA),
        style = MaterialTheme.typography.bodySmall,
    )
    Text("Swap A and B swaps confirm and back in Taco Launcher's menus only. Game controls don't change.",
        color = Color(0xFF999999), style = MaterialTheme.typography.bodySmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { if (step < 0) start() else { save(); stop() } }) {
            Text(if (step < 0) "Teach buttons" else "Done")
        }
        if (step >= 0) TextButton(onClick = { note = null; next() }) { Text("Skip ${buttons[step].label}") }
        if (step < 0) TextButton(onClick = {
            val a = st.signalFor(TacoButton.A); val b = st.signalFor(TacoButton.B)
            st.setSignal(TacoButton.A, b.first, b.second); st.setSignal(TacoButton.B, a.first, a.second)
            version++
        }) { Text("Swap A and B") }
    }
}

/**
 * Save state hotkeys for RetroArch games: on/off, which buttons, and how slots are used.
 * Shown on the RetroArch page.
 */
@Composable
private fun SaveStateSettings(activity: MainActivity) {
    val st = activity.settings
    var on by remember { mutableStateOf(st.raStateHotkeys) }
    var hold by remember { mutableStateOf(st.raHotkeyButton) }
    var save by remember { mutableStateOf(st.raSaveButton) }
    var load by remember { mutableStateOf(st.raLoadButton) }
    var slots by remember { mutableStateOf(st.raSaveSlots) }
    var shaders by remember { mutableStateOf(st.raShaderHotkeys) }
    SettingSwitch("Save state hotkeys",
        "On: ${hold.label} + ${save.label} saves your exact place in the game, and ${hold.label} + ${load.label} loads it " +
            "back. Off: those buttons only do their normal job in the game.",
        on, Applies.NEXT_GAME) { on = it; st.raStateHotkeys = it }
    if (!on) return
    // Each button can only have one job; picking skips buttons the other two already use.
    // Home and Start are left out: Home leaves the game and Select + Start opens the menu.
    val holdChoices = listOf(TacoButton.SELECT, TacoButton.L, TacoButton.R, TacoButton.X, TacoButton.Y)
    val pressChoices = listOf(TacoButton.R, TacoButton.L, TacoButton.X, TacoButton.Y, TacoButton.A, TacoButton.B)
    fun next(list: List<TacoButton>, current: TacoButton, taken: Set<TacoButton>): TacoButton {
        val i = list.indexOf(current)
        for (step in 1..list.size) {
            val c = list[((if (i < 0) 0 else i) + step) % list.size]
            if (c !in taken) return c
        }
        return current
    }
    HotkeyButtonRow("Hold button", "Hold this, then press the save or load button.", hold) {
        hold = next(holdChoices, hold, setOf(save, load)); st.raHotkeyButton = hold
    }
    HotkeyButtonRow("Save button", "Press with the hold button to save.", save) {
        save = next(pressChoices, save, setOf(hold, load)); st.raSaveButton = save
    }
    HotkeyButtonRow("Load button", "Press with the hold button to load.", load) {
        load = next(pressChoices, load, setOf(hold, save)); st.raLoadButton = load
    }
    if (hold != TacoButton.SELECT || save != TacoButton.R || load != TacoButton.L) TextButton(onClick = {
        hold = TacoButton.SELECT; save = TacoButton.R; load = TacoButton.L
        st.raHotkeyButton = hold; st.raSaveButton = save; st.raLoadButton = load
    }) { Text("Reset to Select + R / Select + L") }
    SettingChoice("Save slots",
        null,
        listOf(
            Triple("next", "New slot each time",
                "Each save goes in a new slot, so older saves are kept. Loading always brings back your newest " +
                    "save, even after closing the game."),
            Triple("same", "Always one slot",
                "Each save replaces the last one, so there's only ever one. Loading brings it back."),
        ), slots, Applies.NEXT_GAME) { slots = it; st.raSaveSlots = it }
    SettingSwitch("Shader hotkeys",
        "On: ${hold.label} + L2 and ${hold.label} + R2 flip through shaders (picture filters) while you play, so you " +
            "can see which looks best. To keep one for a whole system: RetroArch menu → Shaders → Save → Save Core Preset.",
        shaders, Applies.NEXT_GAME) { shaders = it; st.raShaderHotkeys = it }
}

@Composable
private fun HotkeyButtonRow(title: String, about: String, current: TacoButton, onChange: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("$title: ${current.label}", color = Color.White)
            Text(about, color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
        }
        OutlinedButton(onClick = onChange) { Text("Change") }
    }
}

/** Which button adds a game to favorites in a game list (Y unless you change it). */
@Composable
private fun FavoriteButtonSection(activity: MainActivity) {
    val options = listOf(TacoButton.Y, TacoButton.X, TacoButton.L, TacoButton.R, null)
    var current by remember { mutableStateOf(activity.settings.favoriteButton) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Favorite button: ${current?.label ?: "Off"}", color = Color.White)
            Text("Which button adds or removes a game from your favorites. Holding A on a game (or Start) also works.",
                color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
        }
        OutlinedButton(onClick = {
            val next = options[(options.indexOf(current) + 1) % options.size]
            activity.settings.favoriteButton = next; current = next
        }) { Text("Change") }
    }
}

/**
 * One row per system: which emulator it opens with (change to any installed app)
 * and an optional extra folder just for that system.
 */
@Composable
private fun SystemsSection(activity: MainActivity, onRescan: () -> Unit) {
    val installed = remember { com.pockettaco.salsa.installedEmulators(activity) }
    var version by remember { mutableIntStateOf(0) }   // bump to redraw after a change
    var openFor by remember { mutableStateOf<String?>(null) }  // system whose app list is open
    var showAllApps by remember { mutableStateOf(false) }
    var folderFor by remember { mutableStateOf<String?>(null) }
    val allApps = remember(showAllApps) { if (showAllApps) com.pockettaco.salsa.loadApps(activity) else emptyList() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val id = folderFor
        if (uri != null && id != null) {
            runCatching {
                com.pockettaco.salsa.keepFolderAccess(activity, uri)
            }
            activity.settings.setFolderFor(id, uri)
            version++
            onRescan()
        }
    }

    Text("Systems", color = Color.White)
    Text("Which emulator runs each console. You can also give a system its own games folder; it then uses only " +
        "that folder instead of the main one.", color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
    key(version) {
        com.pockettaco.salsa.SYSTEMS.forEach { system ->
            val chosen = activity.settings.emulatorFor(system.id)
            val current = com.pockettaco.salsa.currentEmulator(activity, system, installed)
            val folder = activity.settings.folderFor(system.id)
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(system.name, color = Color.White)
                Text(
                    "Plays with: ${current?.name ?: "nothing installed"}${if (chosen == null && current != null) " (automatic)" else ""}" +
                        "   ·   Own folder: ${if (folder == null) "none" else com.pockettaco.salsa.folderLabel(folder)}",
                    color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { openFor = if (openFor == system.id) null else system.id; showAllApps = false }) {
                        Text(if (openFor == system.id) "Close" else "Change app")
                    }
                    OutlinedButton(onClick = { folderFor = system.id; picker.launchFolderPicker() }) { Text("Own folder") }
                    if (folder != null) TextButton(onClick = {
                        activity.settings.setFolderFor(system.id, null); version++; onRescan()
                    }) { Text("Remove folder") }
                }
                if (openFor == system.id) {
                    fun pick(pkg: String?) {
                        activity.settings.setEmulatorFor(system.id, pkg); openFor = null; version++
                    }
                    TextButton(onClick = { pick(null) }) { Text("Automatic (best app you have installed)") }
                    installed.filter { system.id in it.systems }.forEach { emu ->
                        TextButton(onClick = { pick(emu.pkg) }) {
                            Text(emu.name + if (emu.pkg == current?.pkg) "  ✓" else "")
                        }
                    }
                    if (!showAllApps) TextButton(onClick = { showAllApps = true }) { Text("Show all apps…") }
                    else allApps.forEach { app ->
                        TextButton(onClick = { pick(app.pkg) }) {
                            Text(app.label + if (app.pkg == current?.pkg) "  ✓" else "")
                        }
                    }
                }
            }
        }
    }
}

/** How game names look: tidy title by default, with switches to add details back. */
@Composable
private fun GameNamesSection(activity: MainActivity) {
    val st = activity.settings
    Text("Game names", color = Color.White)
    Text("Which extra details from the file name show next to game titles. Names are tidied up by default.",
        color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
    val example = "Tetris (NINTENDO) 1989 USA V1.1 (Proto).gb"
    Text("Example: $example  →  ${GameNames.label(example, example.substringBeforeLast('.'))}",
        color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
    // Six switches, linked: "entire file name" means all five details are on. Turning it on
    // turns them all on; turning any detail off turns it off (and all five on turns it on).
    val details = listOf(
        "nameRegion" to "Show country / region (US, EU, JP…)",
        "nameYear" to "Show year",
        "namePublisher" to "Show developer or publisher",
        "nameExtension" to "Show file extension (.gba, .zip…)",
        "nameTags" to "Show extra tags (Prototype, Beta, version numbers)",
    )
    fun get(key: String): Boolean = when (key) {
        "nameFull" -> GameNames.showFullName
        "nameRegion" -> GameNames.showRegion
        "nameYear" -> GameNames.showYear
        "namePublisher" -> GameNames.showPublisher
        "nameExtension" -> GameNames.showExtension
        else -> GameNames.showTags
    }
    fun put(key: String, on: Boolean) {
        when (key) {
            "nameFull" -> GameNames.showFullName = on
            "nameRegion" -> GameNames.showRegion = on
            "nameYear" -> GameNames.showYear = on
            "namePublisher" -> GameNames.showPublisher = on
            "nameExtension" -> GameNames.showExtension = on
            else -> GameNames.showTags = on
        }
        st.setNameFlag(key, on)
    }
    fun toggle(key: String, on: Boolean) {
        put(key, on)
        if (key == "nameFull") {
            if (on) details.forEach { put(it.first, true) }
        } else if (!on) put("nameFull", false)
        else if (details.all { get(it.first) }) put("nameFull", true)
    }
    @Composable
    fun option(key: String, label: String) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Color.White, modifier = Modifier.weight(1f))
            Switch(get(key), { toggle(key, it) })
        }
    }
    Text("These apply to every system. To change them for one system, press Start on it on the home screen, then choose Game names.",
        color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
    option("nameFull", "Show the full file name")
    details.forEach { (key, label) -> option(key, label) }
}

/**
 * A little phone showing what the home screen grid will look like: the icon area on top,
 * the black strip where the Taco sits, and circles sized the same way the real screen sizes them.
 */
@Composable
private fun GridPreview(cols: Int, rows: Int, covered: Float) {
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val screenW = config.screenWidthDp.toFloat().coerceAtLeast(1f)
    val screenH = config.screenHeightDp.toFloat().coerceAtLeast(1f)
    val previewW = 86.dp
    val previewH = previewW * (screenH / screenW)
    val colors = listOf(Color(0xFF7B5CFF), Color(0xFF34C3FF), Color(0xFFFF5C8A), Color(0xFF4CFF9A),
        Color(0xFFFFC34C), Color(0xFFB45CFF))
    androidx.compose.foundation.Canvas(
        Modifier.width(previewW).height(previewH)
            .clip(RoundedCornerShape(10.dp)).background(Color(0xFF15122E))
            .border(2.dp, Color(0xFF666666), RoundedCornerShape(10.dp))
    ) {
        val scale = size.width / screenW          // pixels per real dp
        val topH = size.height * (1f - covered)
        // Same sizing as the home screen: header ~150dp, 8dp side padding, ~50dp label room.
        val header = 150f + 76f   // logo + title, then the shortcut strip
        // The strip of six small shortcut icons above the grid.
        for (k in 0 until 6) {
            drawCircle(Color(0x99FFFFFF), radius = 20f * scale,
                center = androidx.compose.ui.geometry.Offset((8f + (screenW - 16f) / 6 * (k + 0.5f)) * scale, (150f + 30f) * scale))
        }
        val gridW = screenW - 16f
        val gridH = (screenH * (1f - covered) - header).coerceAtLeast(60f)
        val cellW = gridW / cols
        val cellH = gridH / rows
        val icon = minOf(cellW - 14f, cellH - 50f).coerceIn(28f, 170f)
        val rowH = icon + 8f + 20f + 22f   // icon + ring + padding + label, like the real one
        var i = 0
        var y = header + 10f
        while (y * scale < topH) {
            for (c in 0 until cols) {
                val cx = (8f + cellW * c + cellW / 2) * scale
                val cy = (y + icon / 2) * scale
                drawCircle(colors[i++ % colors.size], radius = icon / 2 * scale,
                    center = androidx.compose.ui.geometry.Offset(cx, cy))
                drawRect(Color(0x66FFFFFF), topLeft = androidx.compose.ui.geometry.Offset(cx - icon / 3 * scale, cy + (icon / 2 + 10f) * scale),
                    size = androidx.compose.ui.geometry.Size(icon * 2 / 3 * scale, 4f * scale))
            }
            y += rowH
        }
        // The Taco strip, drawn last so icons that would scroll off are hidden under it.
        drawRect(Color.Black, topLeft = androidx.compose.ui.geometry.Offset(0f, topH),
            size = androidx.compose.ui.geometry.Size(size.width, size.height - topH))
        // Header bar (logo + title), so the preview reads like the real screen.
        drawRect(Color(0x33FFFFFF), topLeft = androidx.compose.ui.geometry.Offset(20f * scale, 50f * scale),
            size = androidx.compose.ui.geometry.Size(size.width * 0.5f, 10f * scale))
    }
}


/**
 * Taco mode or full screen ("Taco off"). The Taco still works as a Bluetooth controller when it's
 * unclipped, and so does any other controller, so full screen lets games use the whole screen and
 * turn sideways. Taco mode stays the default.
 */
@Composable
private fun ScreenModeSection(activity: MainActivity) {
    val st = activity.settings
    var mode by remember { mutableStateOf(st.screenMode) }
    var rotation by remember { mutableStateOf(st.fullRotation) }
    var auto by remember { mutableStateOf(st.autoFullSideways) }
    SettingChoice("Screen mode", "Keep everything above the controller, or use your whole screen.",
        listOf(
            Triple("taco", "🌮 Taco mode", "Menus and games stay above the Taco Line, with the phone upright. " +
                "This is the normal setting."),
            Triple("full", "▭ Full screen (Taco off)", "Menus and games use the whole screen and can turn sideways. For playing with the Taco unclipped " +
                "as a Bluetooth controller, or with another controller. Your Taco settings are kept for when you switch back."),
        ), mode, Applies.NOW,
    ) { mode = it; st.screenMode = it; activity.updateScreenMode() }
    SettingChoice("Which way full screen faces",
        "Which way the screen turns when Taco mode is off. Emulators decide for themselves, usually by following your phone's auto-rotate.",
        listOf(
            Triple("sideways", "Sideways", "Always on its side (either way round)."),
            Triple("turn", "Turns with phone", "Follows how you hold the phone, even if auto-rotate is off."),
            Triple("upright", "Upright", "Always upright, using the whole screen."),
        ), rotation, Applies.NOW,
    ) { rotation = it; st.fullRotation = it; activity.updateScreenMode() }
    SettingSwitch("Turn the phone sideways for full screen",
        "Switches to full screen whenever you hold your phone sideways, and back to Taco mode when you stand it " +
            "upright. A game that's already running keeps its layout until you start the next one." +
            if (mode == "full") " Does nothing right now, because Screen mode is already full screen." else "",
        auto, Applies.NOW,
    ) { auto = it; st.autoFullSideways = it; activity.updateScreenMode() }
}

@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.pockettaco.salsa.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import com.pockettaco.salsa.*

/** One theme's colours (and heading font) for the side list and the backgrounds behind every layout. */
data class Palette(
    val bg: Color, val panel: Color, val line: Color, val main: Color, val bright: Color,
    val text: Color, val dim: Color, val lit: Color, val card: Color, val onMain: Color,
    val heading: FontFamily = FontFamily.Default,
)

/** The colours for each theme. Classic only uses these on the side list, which it doesn't offer. */
fun paletteFor(theme: Theme): Palette = when (theme) {
    Theme.GOLD, Theme.CLASSIC -> Palette(
        bg = Color(0xFF0A0A0A), panel = Color(0xFF121212), line = Color(0xFF2A251C), main = Color(0xFFD4AF6A),
        bright = Color(0xFFF0D28E), text = Color(0xFFEDE6D8), dim = Color(0xFF9C958A), lit = Color(0xFF231E14),
        card = Color(0xFF1A1712), onMain = Color(0xFF0A0A0A), heading = FontFamily.Serif)
    // Hot pink and cyan glowing on black.
    Theme.NEON -> Palette(
        bg = Color(0xFF05040A), panel = Color(0xFF0D0A18), line = Color(0xFF3A1E4D), main = Color(0xFFFF4FB8),
        bright = Color(0xFF5CF2FF), text = Color(0xFFF2ECFF), dim = Color(0xFF9A8FB8), lit = Color(0xFF1E0F2C),
        card = Color(0xFF160B24), onMain = Color(0xFF05040A), heading = FontFamily.SansSerif)
    // Teal shelves, ticket yellow and magenta, like a 90s video rental shop.
    Theme.VIDEO_STORE -> Palette(
        bg = Color(0xFF0D4F55), panel = Color(0xFF2A1A5E), line = Color(0xFF4B3A8C), main = Color(0xFFFFD42A),
        bright = Color(0xFFFF4FA3), text = Color(0xFFFFFFFF), dim = Color(0xFFB9E4E2), lit = Color(0xFF3B2580),
        card = Color(0xFF341F73), onMain = Color(0xFF1A1033), heading = FontFamily.SansSerif)
    // Comic book purple and teal with yellow and pink pops.
    Theme.COMIC -> Palette(
        bg = Color(0xFF241046), panel = Color(0xFF14313A), line = Color(0xFF3E2A6E), main = Color(0xFFFFCC1A),
        bright = Color(0xFFFF3D9E), text = Color(0xFFFFFFFF), dim = Color(0xFFB7C7D9), lit = Color(0xFF3A1F6B),
        card = Color(0xFF1B4550), onMain = Color(0xFF1A0E2E), heading = FontFamily.SansSerif)
}

/** The current theme's colours. (Named Gold because Black & Gold came first.) */
object Gold {
    private val p get() = paletteFor(Custom.theme)
    val Bg get() = p.bg
    val Panel get() = p.panel
    val Line get() = p.line
    val Main get() = p.main
    val Bright get() = p.bright
    val Text get() = p.text
    val Dim get() = p.dim
    val Lit get() = p.lit
    val Card get() = p.card
    val OnMain get() = p.onMain
    val Heading get() = p.heading
}

/** True while a theme with its own colours is on (every theme but Classic). The whole app takes its colours then. */
val goldLook: Boolean get() = Custom.theme != Theme.CLASSIC

// ============================================================================================
// Black & Gold home screen (Dec 2026 redesign, from the approved browser mock-up).
//  - Left: Quick Start, then every console (its photo, name and game count). Wraps around.
//  - Right: the console's logo, a Last Played card, two rows of buttons (All games, Never played,
//    Random / Recent, Favorites, Stats) and a game list with "more" arrows instead of cut-off rows.
//  - Bottom: icon bar (Search, Apps, Quick settings, Themes, Settings); the name pops up above the
//    selected one. Quick settings and Themes open see-through panels so changes show live.
// The cursor is drawn by this screen itself (one focus target), so the D-pad always goes exactly
// where the mock-up says. Touch: tap to select, tap again to open, drag to scroll, hold for menu.
// ============================================================================================

private enum class Zone { SIDE, CARD, CHIPS, LIST, BAR, PANEL }

private enum class Filter(val label: String, val icon: String) {
    ALL("All games", "☰"), NEVER("Never played", "☆"), RANDOM("Random", "⚄"),
    RECENT("Recent", "◷"), FAV("Favorites", "★"), STATS("Stats", "▥"),
}
private val CHIP_ROWS = listOf(listOf(Filter.ALL, Filter.NEVER, Filter.RANDOM), listOf(Filter.RECENT, Filter.FAV, Filter.STATS))
private val CHIPS = CHIP_ROWS.flatten()

private sealed interface Entry {
    data class G(val game: Game, val showTime: Boolean) : Entry
    data class Stat(val label: String, val value: String) : Entry
}

/** Where you were, kept while the app runs (so coming back from a game list lands in the same spot). */
private object GoldMemory {
    var started = false
    var sideId: String? = null
}

private const val QUICK = "quick"

/** One line in the Quick settings or Themes panel. */
private class PanelItem(
    val label: String, val about: String? = null,
    val options: List<String>? = null, val value: () -> Int = { 0 },
    val open: (() -> Unit)? = null, val set: (Int) -> Unit = {},
)

private val GAME_SORTS = listOf("A to Z", "Z to A", "Most played", "Least played")
private val CURSOR_COLORS = listOf(Color(0xFFFFD25A), Color(0xFFD4AF6A), Color(0xFFFFFFFF))

private fun playedText(secs: Long): String = when {
    secs <= 0L -> "new"
    secs < 3600 -> "${(secs / 60).coerceAtLeast(1)} min"
    else -> "${secs / 3600} h"
}

/** Tap and press-and-hold, always calling the newest code. */
@Composable
private fun Modifier.taps(onTap: () -> Unit, onHold: (() -> Unit)? = null): Modifier {
    val tap by rememberUpdatedState(onTap)
    val hold by rememberUpdatedState(onHold)
    return this.pointerInput(Unit) {
        detectTapGestures(onTap = { tap() }, onLongPress = { hold?.invoke() ?: tap() })
    }
}

/** Dragging up and down steps through a list, one item every [step]. */
@Composable
private fun Modifier.dragSteps(step: Dp, onStep: (Int) -> Unit): Modifier {
    val cb by rememberUpdatedState(onStep)
    val density = LocalDensity.current
    val px = with(density) { step.toPx() }
    return this.pointerInput(px) {
        var acc = 0f
        detectVerticalDragGestures(onDragStart = { acc = 0f }) { change, dy ->
            change.consume()
            acc += dy
            while (kotlin.math.abs(acc) >= px) {
                val d = if (acc > 0) 1 else -1
                acc -= d * px
                cb(-d)   // dragging down shows what's above
            }
        }
    }
}

@Composable
fun GoldHome(
    systems: List<Pair<GameSystem, List<Game>>>,
    focusedId: String?,
    first: FocusRequester,
    onFocused: (id: String?, title: String, subtitle: String) -> Unit,
    onOpenSystem: (GameSystem) -> Unit,
    onPlayGame: (Game) -> Unit,
    onMenu: (String?) -> Unit,
    lastPlayed: Game?,
    onLastPlayed: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenRecent: () -> Unit,
    onRandom: () -> Unit,
    onOpenApps: () -> Unit,
    onOpenSettings: () -> Unit,
    onPickFolder: () -> Unit,
    onSearch: () -> Unit = {},
    onGameMenu: (Game) -> Unit = {},
) {
    val context = LocalContext.current
    val activity = context as? MainActivity
    val ver = Custom.version.intValue

    // ---- Choices from Quick settings and Themes ----
    val optStart = Custom.homeOpt("start")          // 0 Quick Start, 1 last console used
    val optGameSort = Custom.homeOpt("gsort")
    val optPics = Custom.homeOpt("pics")            // 0 console photo, 1 logo
    val optArt = Custom.homeOpt("art")              // 0 box art, 1 text only
    val showNames = Custom.homeOpt("names") == 0
    val showCounts = Custom.homeOpt("counts") == 0
    val showLastCard = Custom.homeOpt("lastc") == 0
    val showStars = Custom.homeOpt("stars") == 0
    val barNamesAlways = Custom.homeOpt("blabels") == 1
    val artBackground = Custom.homeOpt("bg") == 1
    val hi = CURSOR_COLORS[Custom.homeOpt("cursor").coerceIn(0, CURSOR_COLORS.lastIndex)]

    // ---- What's in the library ----
    val hiddenGame: (Game) -> Boolean = { g -> activity?.settings?.isGameHidden(g) == true }
    val sideIds = remember(systems) { listOf(QUICK) + systems.map { it.first.id } }
    val gamesById = remember(systems, ver) {
        systems.associate { (s, g) -> s.id to g.filterNot(hiddenGame) }
    }
    val allGames = remember(gamesById) { gamesById.values.flatten() }
    val recentAll = remember(systems, ver) {
        Custom.recentIn(systems.toMap()).filterNot(hiddenGame)
    }

    // ---- Where the cursor is ----
    var sideIdx by remember {
        val startId = when {
            !GoldMemory.started -> if (optStart == 1) focusedId else QUICK
            else -> GoldMemory.sideId ?: focusedId
        }
        GoldMemory.started = true
        mutableIntStateOf(sideIds.indexOf(startId).coerceAtLeast(0))
    }
    if (sideIdx > sideIds.lastIndex) sideIdx = 0
    var zone by remember { mutableStateOf(Zone.SIDE) }
    var from by remember { mutableStateOf(Zone.SIDE) }
    var filter by remember { mutableStateOf(if (sideIdx == 0) Filter.RECENT else Filter.ALL) }
    var chip by remember { mutableIntStateOf(0) }
    var listIdx by remember { mutableIntStateOf(0) }
    var barIdx by remember { mutableIntStateOf(0) }
    var panel by remember { mutableStateOf<String?>(null) }   // "quick" or "themes"
    var panelIdx by remember { mutableIntStateOf(0) }

    val sideId = sideIds[sideIdx]
    val isQuick = sideId == QUICK
    val system = systems.firstOrNull { it.first.id == sideId }?.first
    val games = if (isQuick) allGames else gamesById[sideId].orEmpty()

    // Last Played: the newest game for this console (or your first favorite here), or the newest anywhere.
    val last: Game? = remember(sideId, games, ver) {
        if (isQuick) recentAll.firstOrNull() ?: lastPlayed
        else Custom.lastIn(games) ?: Custom.recentFor(games).firstOrNull() ?: Custom.favoritesIn(games).firstOrNull()
    }
    val secs: (Game) -> Long = { g -> PlayTime.seconds(context, g) }
    val never: (Game) -> Boolean = { g -> PlayTime.lastPlayed(context, g) == 0L && PlayTime.seconds(context, g) == 0L }
    fun sorted(list: List<Game>): List<Game> = when (optGameSort) {
        1 -> list.sortedByDescending { it.label.lowercase() }
        2 -> list.sortedByDescending(secs)
        3 -> list.sortedBy(secs)
        else -> list.sortedBy { it.label.lowercase() }
    }
    val timeCol = optGameSort >= 2
    val entries: List<Entry> = remember(sideId, games, filter, optGameSort, ver, last) {
        when (filter) {
            Filter.ALL -> sorted(if (isQuick) games else games.filter { it != last }).map { Entry.G(it, timeCol) }
            Filter.NEVER -> sorted(games.filter(never)).map { Entry.G(it, timeCol) }
            Filter.RECENT -> (if (isQuick) recentAll.drop(1) else Custom.recentFor(games).filter { it != last })
                .map { Entry.G(it, false) }
            Filter.FAV -> sorted(Custom.favoritesIn(games)).map { Entry.G(it, timeCol) }
            Filter.STATS -> {
                if (games.isEmpty()) emptyList() else {
                    val top = games.map { it to secs(it) }.sortedByDescending { it.second }
                    val total = top.sumOf { it.second }
                    buildList {
                        add(Entry.Stat("Most played game", top.first().takeIf { it.second > 0 }?.first?.label ?: "None yet"))
                        if (isQuick) {
                            val bySys = top.groupBy { it.first.system }.mapValues { (_, v) -> v.sumOf { it.second } }
                            val best = bySys.maxByOrNull { it.value }
                            add(Entry.Stat("Most played console", best?.takeIf { it.value > 0 }?.key?.let { systemName(it) } ?: "None yet"))
                        }
                        add(Entry.Stat("Total time played", if (total < 3600) "${total / 60} minutes" else "${total / 3600} hours"))
                        add(Entry.Stat("Never played", "${games.count(never)} of ${games.size} games"))
                        top.filter { it.second > 0 }.take(5).forEach { add(Entry.G(it.first, true)) }
                    }
                }
            }
            Filter.RANDOM -> emptyList()
        }
    }
    if (listIdx > entries.lastIndex) listIdx = entries.lastIndex.coerceAtLeast(0)

    fun setSide(i: Int) {
        val n = sideIds.size
        sideIdx = ((i % n) + n) % n
        filter = if (sideIdx == 0) Filter.RECENT else Filter.ALL
        listIdx = 0
        GoldMemory.sideId = sideIds[sideIdx]
        val s = systems.firstOrNull { it.first.id == sideIds[sideIdx] }
        if (s != null) onFocused(s.first.id, systemName(s.first), "${s.second.size} games")
        else onFocused(null, "▶ Quick Start", "Last played, recent and favorites from every console")
    }
    LaunchedEffect(Unit) { GoldMemory.sideId = sideIds[sideIdx]; if (sideIdx > 0) setSide(sideIdx) }

    fun play(g: Game?) { if (g != null) onPlayGame(g) else Toast.makeText(context, "Play any game once, then it shows up here.", Toast.LENGTH_SHORT).show() }
    fun randomGame() {
        val pool = games
        if (pool.isEmpty()) Toast.makeText(context, "No games here yet", Toast.LENGTH_SHORT).show()
        else { val g = pool.random(); Toast.makeText(context, "🎲 ${g.label}", Toast.LENGTH_SHORT).show(); onPlayGame(g) }
    }
    fun chipRow(i: Int) = if (i < 3) 0 else 1
    fun toChipsFromSide(dirRight: Boolean) { zone = Zone.CHIPS; chip = if (dirRight) 0 else 2 }
    fun pressChip() {
        val f = CHIPS[chip]
        if (f == Filter.RANDOM) randomGame() else { filter = f; listIdx = 0 }
    }
    fun openBar(i: Int) {
        when (i) {
            0 -> onSearch()
            1 -> onOpenApps()
            2 -> { panel = "quick"; panelIdx = 0; zone = Zone.PANEL }
            3 -> { panel = "themes"; panelIdx = 0; zone = Zone.PANEL }
            else -> onOpenSettings()
        }
    }
    fun menuHere() {
        when (zone) {
            Zone.SIDE -> if (!isQuick) onMenu(sideId)
            Zone.CARD -> last?.let(onGameMenu)
            Zone.LIST -> (entries.getOrNull(listIdx) as? Entry.G)?.let { onGameMenu(it.game) }
            else -> {}
        }
    }

    // ---- Panels ----
    val ids = systems.map { it.first.id }
    val quickItems = listOf(
        PanelItem("Sort consoles", "Changes the order down the left side",
            listOf("By maker", "By generation", "A to Z"), { Custom.homeOpt("csort") }) { v ->
            Custom.setHomeOpt("csort", v)
            Custom.order = when (v) {
                0 -> sortByMaker(ids)
                1 -> sortByGeneration(ids)
                else -> systems.sortedBy { systemName(it.first).lowercase() }.map { it.first.id }
            }
        },
        PanelItem("Sort games", null, GAME_SORTS, { Custom.homeOpt("gsort") }) { Custom.setHomeOpt("gsort", it) },
        PanelItem("Cursor starts on", "When Taco Launcher opens",
            listOf("Quick Start", "Last console used"), { Custom.homeOpt("start") }) { Custom.setHomeOpt("start", it) },
        PanelItem("Controller and Taco Line", "Pair a controller, move the Taco Line", open = onOpenSettings),
        PanelItem("All settings", null, open = onOpenSettings),
    )
    fun showHide(label: String, key: String, about: String? = null) =
        PanelItem(label, about, listOf("Show", "Hide"), { Custom.homeOpt(key) }) { Custom.setHomeOpt(key, it) }
    val themeItems = listOf(
        PanelItem("Theme", "Each theme has its own home screen",
            Theme.entries.map { it.label }, { Custom.theme.ordinal }) { Custom.theme = Theme.entries[it] },
        PanelItem("Cursor color", null, listOf("Yellow", "Gold", "White"), { Custom.homeOpt("cursor") }) { Custom.setHomeOpt("cursor", it) },
        PanelItem("Console pictures", null, listOf("Console photo", "Logo"), { Custom.homeOpt("pics") }) { Custom.setHomeOpt("pics", it) },
        PanelItem("Game pictures", "Box art, or just the names", listOf("Box art", "Text only"), { Custom.homeOpt("art") }) { Custom.setHomeOpt("art", it) },
        showHide("Console names", "names"),
        showHide("Game counts", "counts"),
        showHide("Last Played card", "lastc"),
        showHide("Favorite stars", "stars"),
        PanelItem("Bottom bar names", "Only on the selected icon, or always",
            listOf("When selected", "Always"), { Custom.homeOpt("blabels") }) { Custom.setHomeOpt("blabels", it) },
        PanelItem("Background", null, listOf("Plain black", "Console art"), { Custom.homeOpt("bg") }) { Custom.setHomeOpt("bg", it) },
    )
    val panelItems = if (panel == "themes") themeItems else quickItems
    if (panelIdx > panelItems.lastIndex) panelIdx = 0
    fun change(item: PanelItem, d: Int) {
        val o = item.options ?: return
        item.set(((item.value() + d) % o.size + o.size) % o.size)
    }

    // ---- The controller ----
    fun press(k: String) {
        val n = entries.size
        when (zone) {
            Zone.SIDE -> when (k) {
                "up" -> setSide(sideIdx - 1)
                "down" -> setSide(sideIdx + 1)
                "a" -> {
                    if (systems.isEmpty()) onPickFolder()
                    else if (showLastCard) zone = Zone.CARD
                    else { chip = 0; zone = Zone.CHIPS }
                }
                "left" -> { from = Zone.SIDE; zone = Zone.BAR; barIdx = 0 }
                "right" -> { from = Zone.SIDE; zone = Zone.BAR; barIdx = 4 }
            }
            Zone.CARD -> when (k) {
                "left", "right" -> toChipsFromSide(k == "right")
                "down" -> { zone = Zone.CHIPS; val fi = CHIPS.indexOf(filter); chip = if (fi in 0..2) fi else 0 }
                "up" -> { if (n > 0) { zone = Zone.LIST; listIdx = n - 1 } else { zone = Zone.CHIPS; chip = 3 } }
                "a" -> play(last)
            }
            Zone.CHIPS -> {
                val r = chipRow(chip); val p = chip - r * 3
                when (k) {
                    "left" -> chip = r * 3 + (p + 2) % 3
                    "right" -> chip = r * 3 + (p + 1) % 3
                    "up" -> {
                        if (r == 1) chip = p
                        else if (showLastCard) zone = Zone.CARD
                        else if (n > 0) { zone = Zone.LIST; listIdx = n - 1 }
                    }
                    "down" -> {
                        if (r == 0) chip = 3 + p
                        else if (n > 0) { zone = Zone.LIST; listIdx = 0 }
                        else if (showLastCard) zone = Zone.CARD
                        else chip = p
                    }
                    "a" -> pressChip()
                }
            }
            Zone.LIST -> when (k) {
                "up" -> {
                    if (listIdx == 0) { zone = Zone.CHIPS; if (chipRow(chip) != 1) chip = 3 } else listIdx--
                }
                "down" -> {
                    if (listIdx < n - 1) listIdx++
                    else if (showLastCard) zone = Zone.CARD
                    else { zone = Zone.CHIPS; chip = 0 }
                }
                "left", "right" -> toChipsFromSide(k == "right")
                "a" -> (entries.getOrNull(listIdx) as? Entry.G)?.let { onPlayGame(it.game) }
            }
            Zone.BAR -> when (k) {
                "left" -> barIdx = (barIdx + 4) % 5
                "right" -> barIdx = (barIdx + 1) % 5
                "up" -> zone = from
                "a" -> openBar(barIdx)
            }
            Zone.PANEL -> when (k) {
                "up" -> panelIdx = (panelIdx - 1 + panelItems.size) % panelItems.size
                "down" -> panelIdx = (panelIdx + 1) % panelItems.size
                "left" -> change(panelItems[panelIdx], -1)
                "right" -> change(panelItems[panelIdx], 1)
                "a" -> {
                    val item = panelItems[panelIdx]
                    val go = item.open
                    if (go != null) { zone = Zone.BAR; panel = null; go() } else change(item, 1)
                }
            }
        }
    }
    fun back(): Boolean {
        when (zone) {
            Zone.PANEL -> { panel = null; zone = Zone.BAR }
            Zone.BAR -> zone = from
            // B on home lands on the icon bar, first button.
            else -> { from = zone; zone = Zone.BAR; barIdx = 0 }
        }
        return true
    }

    // B and Start come in through the activity, not as key presses.
    if (activity != null) {
        val backFn by rememberUpdatedState(::back)
        val menuFn by rememberUpdatedState(::menuHere)
        DisposableEffect(activity) {
            val prevBack = activity.onBackRequest
            val prevStart = activity.onStartButton
            val backHandler: () -> Boolean = { backFn() || (prevBack?.invoke() ?: false) }
            val startHandler: () -> Boolean = { menuFn(); true }
            activity.onBackRequest = backHandler
            activity.onStartButton = startHandler
            onDispose {
                if (activity.onBackRequest === backHandler) activity.onBackRequest = prevBack
                if (activity.onStartButton === startHandler) activity.onStartButton = prevStart
            }
        }
    }
    SideEffect { TouchControls.homePanelOpen.value = zone == Zone.PANEL }
    // This screen draws its own cursor, so real focus must stay on its root:
    // after a touch (say on a hint pill) A and the D-pad would otherwise go
    // to whatever was tapped and the bar buttons would look dead.
    LaunchedEffect(zone, barIdx, panel) { runCatching { first.requestFocus() } }

    val tapSide: (Int) -> Unit = { i ->
        if (zone == Zone.SIDE && sideIdx == i) press("a") else { if (sideIdx != i) setSide(i); zone = Zone.SIDE; panel = null }
    }

    Box(
        Modifier.fillMaxSize().background(Gold.Bg)
            .focusRequester(first)
            .onPreviewKeyEvent { e ->
                val k = when (e.key) {
                    Key.DirectionUp -> "up"; Key.DirectionDown -> "down"
                    Key.DirectionLeft -> "left"; Key.DirectionRight -> "right"
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.ButtonA -> "a"
                    else -> null
                } ?: return@onPreviewKeyEvent false
                if (e.type == KeyEventType.KeyDown) press(k)
                true
            }
            .focusable(),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().weight(1f)) {
                // ---- Consoles, down the left ----
                val away = zone != Zone.SIDE && !(zone == Zone.BAR && from == Zone.SIDE) && zone != Zone.PANEL
                BoxWithConstraints(
                    Modifier.width(96.dp).fillMaxHeight().background(Gold.Panel)
                        .dragSteps(60.dp) { d -> zone = Zone.SIDE; setSide(sideIdx + d) },
                ) {
                    val tileH = 82.dp
                    val vis = ((maxHeight - 28.dp) / tileH).toInt().coerceAtLeast(1)
                    val top = windowTop("side", sideIdx, vis, sideIds.size)
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                        MoreArrow(up = true, count = top)
                        for (i in top until minOf(sideIds.size, top + vis)) {
                            val id = sideIds[i]
                            val sys = systems.firstOrNull { it.first.id == id }
                            ConsoleTile(
                                id = id, name = sys?.first?.let { systemName(it) } ?: "Quick Start",
                                count = if (sys == null) "All consoles" else "${gamesById[id]?.size ?: 0} games",
                                selected = i == sideIdx, focused = zone == Zone.SIDE && i == sideIdx,
                                dim = away && i != sideIdx, logo = optPics == 1,
                                showName = showNames, showCount = showCounts, hi = hi,
                                modifier = Modifier.padding(horizontal = 5.dp).taps(
                                    onTap = { tapSide(i) },
                                    onHold = { if (id != QUICK) onMenu(id) else tapSide(i) }),
                            )
                        }
                        MoreArrow(up = false, count = sideIds.size - (top + vis))
                    }
                }
                Box(Modifier.width(1.dp).fillMaxHeight().background(Gold.Line))

                // ---- The selected console ----
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    if (artBackground) {
                        val artId = if (isQuick) last?.system?.id else sideId
                        val art = artId?.let { Custom.icon(it) }
                        if (art != null) Image(art, null, contentScale = ContentScale.Fit, alpha = 0.16f,
                            modifier = Modifier.fillMaxWidth(0.7f).align(Alignment.CenterEnd).padding(end = 10.dp))
                    }
                    Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 10.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        if (systems.isEmpty()) {
                            Text("Pick your games folder to begin", color = Gold.Dim, fontSize = 14.sp)
                            Text("Press A on Quick Start", color = Gold.Dim, fontSize = 12.sp)
                            return@Column
                        }
                        // Header: the console's logo (or name) and how many games.
                        Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
                            val logo = system?.let { Custom.logo(it.id) }
                            Box(Modifier.weight(1f)) {
                                if (logo != null) Image(logo, system?.let { systemName(it) }, contentScale = ContentScale.Fit,
                                    alignment = Alignment.CenterStart, modifier = Modifier.height(30.dp).widthIn(max = 170.dp))
                                else Text(if (isQuick) "Quick Start" else system?.let { systemName(it) } ?: "",
                                    color = Gold.Main, fontFamily = Gold.Heading, fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp, maxLines = 1, softWrap = false)
                            }
                            if (showCounts) Text(if (isQuick) "from every console" else "${games.size} games",
                                color = Gold.Dim, fontSize = 11.sp, maxLines = 1)
                        }
                        if (showLastCard) LastCard(last, isQuick, zone == Zone.CARD, optArt == 0, hi,
                            Modifier.taps(onTap = { if (zone == Zone.CARD) play(last) else zone = Zone.CARD },
                                onHold = { last?.let(onGameMenu) }))
                        // Two staggered rows of buttons.
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            CHIP_ROWS.forEachIndexed { r, row ->
                                Row(Modifier.fillMaxWidth().padding(start = if (r == 1) 28.dp else 0.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    row.forEachIndexed { j, f ->
                                        val i = r * 3 + j
                                        Chip(f, on = filter == f, focused = zone == Zone.CHIPS && chip == i, hi = hi,
                                            modifier = Modifier.weight(1f).taps(onTap = { zone = Zone.CHIPS; chip = i; pressChip() }))
                                    }
                                }
                            }
                        }
                        // The list's heading.
                        Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                            val title = when (filter) {
                                Filter.STATS -> "YOUR STATS"
                                Filter.NEVER -> "NEVER PLAYED"
                                Filter.FAV -> "FAVORITES"
                                Filter.RECENT -> "RECENTLY PLAYED"
                                else -> if (isQuick) "ALL GAMES" else "MORE GAMES"
                            }
                            Text(title, color = Gold.Main, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp, modifier = Modifier.weight(1f))
                            if (filter != Filter.RECENT && filter != Filter.STATS)
                                Text(GAME_SORTS[optGameSort.coerceIn(0, 3)], color = Gold.Dim, fontSize = 10.sp)
                        }
                        // The games.
                        BoxWithConstraints(
                            Modifier.fillMaxWidth().weight(1f)
                                .dragSteps(34.dp) { d ->
                                    if (entries.isNotEmpty()) { zone = Zone.LIST; listIdx = (listIdx + d).coerceIn(0, entries.lastIndex) }
                                },
                        ) {
                            val rowH = 42.dp
                            val vis = ((maxHeight - 28.dp) / rowH).toInt().coerceAtLeast(1)
                            val top = windowTop("list", listIdx, vis, entries.size)
                            Column(Modifier.fillMaxSize()) {
                                MoreArrow(up = true, count = top)
                                if (entries.isEmpty()) Text(
                                    if (filter == Filter.RECENT) "Nothing played here yet." else "Nothing here yet for this console.",
                                    color = Gold.Dim, fontSize = 12.sp, modifier = Modifier.padding(6.dp))
                                for (i in top until minOf(entries.size, top + vis)) {
                                    val focusedRow = zone == Zone.LIST && listIdx == i
                                    val rowMod = Modifier.taps(
                                        onTap = { if (focusedRow) press("a") else { zone = Zone.LIST; listIdx = i } },
                                        onHold = { (entries.getOrNull(i) as? Entry.G)?.let { onGameMenu(it.game) } })
                                    when (val e = entries[i]) {
                                        is Entry.Stat -> StatRow(e, focusedRow, hi, rowMod)
                                        is Entry.G -> GameRow(e.game, showSystem = isQuick, time = if (e.showTime) playedText(secs(e.game)) else null,
                                            star = showStars && Custom.isFavorite(e.game), art = optArt == 0,
                                            focused = focusedRow, hi = hi, modifier = rowMod)
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                MoreArrow(up = false, count = entries.size - (top + vis))
                            }
                        }
                    }
                }
            }
            // ---- Icon bar along the bottom ----
            Row(
                Modifier.fillMaxWidth().height(54.dp).background(Gold.Panel).drawBehind {
                    drawLine(Gold.Line, androidx.compose.ui.geometry.Offset(0f, 0f),
                        androidx.compose.ui.geometry.Offset(size.width, 0f), 1f)
                },
                horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf("⌕" to "Search", "▦" to "Apps", "☷" to "Quick", "◐" to "Themes", "⚙" to "Settings")
                    .forEachIndexed { i, (icon, label) ->
                        val focused = zone == Zone.BAR && barIdx == i
                        val showTip = !barNamesAlways && (focused || (zone == Zone.PANEL && barIdx == i))
                        BarButton(icon, label, focused, showTip, barNamesAlways, hi,
                            Modifier.taps(onTap = {
                                runCatching { first.requestFocus() }
                                if (zone != Zone.BAR && zone != Zone.PANEL) from = zone
                                if (zone == Zone.PANEL && barIdx == i) { panel = null; zone = Zone.BAR }
                                else { barIdx = i; zone = Zone.BAR; panel = null; openBar(i) }
                            }))
                    }
            }
        }

        // ---- Quick settings / Themes, see-through so changes show live ----
        if (zone == Zone.PANEL && panel != null) {
            Box(Modifier.fillMaxSize().taps(onTap = { panel = null; zone = Zone.BAR }))
            SettingsPanel(
                title = if (panel == "themes") "Themes" else "Quick settings",
                about = if (panel == "themes") "Changes show live as you go." else "Things you change often. Left and right change a setting right away.",
                items = panelItems, selected = panelIdx, hi = hi,
                onTap = { i, d ->
                    panelIdx = i
                    if (d != 0) change(panelItems[i], d) else press("a")
                },
                onStep = { d -> panelIdx = (panelIdx + d + panelItems.size) % panelItems.size },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 54.dp),
            )
        }
    }
}

/** Keeps the selected row in view, scrolling the window only when it has to. */
private val windowTops = HashMap<String, Int>()
private fun windowTop(key: String, sel: Int, vis: Int, size: Int): Int {
    var top = windowTops[key] ?: 0
    if (sel < top) top = sel
    if (sel >= top + vis) top = sel - vis + 1
    top = top.coerceIn(0, (size - vis).coerceAtLeast(0))
    windowTops[key] = top
    return top
}

@Composable
private fun MoreArrow(up: Boolean, count: Int) {
    Box(Modifier.fillMaxWidth().height(14.dp), contentAlignment = Alignment.Center) {
        if (count > 0) Text((if (up) "▲ " else "▼ ") + "$count more", color = Gold.Main, fontSize = 9.sp, maxLines = 1)
    }
}

private fun Modifier.cursor(focused: Boolean, hi: Color, shape: RoundedCornerShape, idle: Color = Color.Transparent): Modifier =
    this.clip(shape).background(if (focused) Gold.Lit else idle)
        .border(2.dp, if (focused) hi else Color.Transparent, shape)

/** Shrinks long names so they fit on two lines instead of being cut off. */
private fun fitSize(text: String, normal: Float, long: Int, longer: Int): Float = when {
    text.length <= long -> normal
    text.length <= longer -> normal - 1.5f
    else -> normal - 3f
}

@Composable
private fun ConsoleTile(
    id: String, name: String, count: String, selected: Boolean, focused: Boolean, dim: Boolean,
    logo: Boolean, showName: Boolean, showCount: Boolean, hi: Color, modifier: Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier.fillMaxWidth().height(78.dp).padding(bottom = 4.dp)
            .alpha(if (dim) 0.45f else 1f)
            .cursor(focused, hi, shape, if (selected) Gold.Lit else Color(0xFF171512))
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (id == QUICK) {
            Box(Modifier.size(30.dp).clip(CircleShape).border(2.dp, Gold.Main, CircleShape), contentAlignment = Alignment.Center) {
                Text("▶", color = Gold.Main, fontSize = 13.sp)
            }
        } else {
            val pic = if (logo) Custom.logo(id) else Custom.icon(id)
            val h = if (!showName) 52.dp else if (logo) 30.dp else 40.dp
            if (pic != null) Image(pic, null, contentScale = ContentScale.Fit, modifier = Modifier.height(h).fillMaxWidth())
            else Text(lookFor(id).short, color = if (selected) Gold.Bright else Gold.Main, fontSize = 16.sp,
                fontWeight = FontWeight.Bold, maxLines = 1)
        }
        if (showName || id == QUICK) Text(name, color = if (selected) Gold.Bright else Gold.Dim,
            fontSize = fitSize(name, 10f, 12, 18).sp, lineHeight = 11.sp, fontWeight = FontWeight.Medium,
            maxLines = 2, textAlign = TextAlign.Center)
        if (showCount) Text(count, color = Color(0xFF7D776D), fontSize = 9.sp, maxLines = 1)
    }
}

@Composable
private fun LastCard(game: Game?, isQuick: Boolean, focused: Boolean, art: Boolean, hi: Color, modifier: Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(Gold.Card)
            .border(2.dp, if (focused) hi else Gold.Line, shape).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (game != null && art) {
            Cover(game, 56.dp, 64.dp)
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Text("LAST PLAYED", color = Gold.Main, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
            val title = game?.label ?: "Nothing played yet"
            Text(title, color = Gold.Text, fontFamily = Gold.Heading, fontWeight = FontWeight.Bold,
                fontSize = fitSize(title, 16f, 16, 28).sp, lineHeight = 18.sp, maxLines = 2)
            if (game != null && isQuick) Text(systemName(game.system), color = Gold.Dim, fontSize = 10.sp, maxLines = 1)
            if (game == null) Text("Pick a game below", color = Gold.Dim, fontSize = 10.sp)
        }
        Box(Modifier.size(40.dp).clip(CircleShape).background(if (focused) Gold.Bright else Gold.Main),
            contentAlignment = Alignment.Center) { Text("▶", color = Gold.OnMain, fontSize = 16.sp) }
    }
}

@Composable
private fun Cover(game: Game, w: Dp, h: Dp) {
    val image = rememberBoxArt(LocalContext.current, game)
    Box(
        Modifier.size(w, h).clip(RoundedCornerShape(4.dp)).background(Gold.Card).border(1.dp, Gold.Line, RoundedCornerShape(4.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) Image(image, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Text(game.label.take(1).uppercase(), color = Gold.Main, fontFamily = Gold.Heading,
            fontWeight = FontWeight.Bold, fontSize = (w.value * 0.4f).sp)
    }
}

@Composable
private fun Chip(f: Filter, on: Boolean, focused: Boolean, hi: Color, modifier: Modifier) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier.height(29.dp).clip(shape).background(if (focused) Gold.Lit else Gold.Panel)
            .border(2.dp, if (focused) hi else if (on) Color(0xFF5A4A28) else Gold.Line, shape)
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(f.icon, color = if (on || focused) Gold.Bright else Gold.Main, fontSize = 11.sp)
        Spacer(Modifier.width(3.dp))
        Text(f.label, color = if (on || focused) Gold.Bright else Gold.Dim, fontSize = 10.sp,
            fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun GameRow(
    game: Game, showSystem: Boolean, time: String?, star: Boolean, art: Boolean,
    focused: Boolean, hi: Color, modifier: Modifier,
) {
    Row(
        modifier.fillMaxWidth().height(42.dp).cursor(focused, hi, RoundedCornerShape(10.dp))
            .padding(horizontal = if (art) 6.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (art) { Cover(game, 30.dp, 36.dp); Spacer(Modifier.width(10.dp)) }
        Column(Modifier.weight(1f)) {
            Text(game.label, color = if (focused) Gold.Bright else Gold.Text,
                fontSize = fitSize(game.label, 12.5f, 24, 40).sp, lineHeight = 14.sp,
                fontWeight = FontWeight.Medium, maxLines = 2)
            if (showSystem) Text(systemName(game.system), color = Gold.Dim, fontSize = 10.sp, maxLines = 1)
        }
        if (time != null) Text(time, color = Gold.Dim, fontSize = 10.sp, modifier = Modifier.padding(start = 6.dp))
        if (star) Text("★", color = Gold.Main, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
    }
}

@Composable
private fun StatRow(e: Entry.Stat, focused: Boolean, hi: Color, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth().height(42.dp).cursor(focused, hi, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(e.label, color = Gold.Dim, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(e.value, color = Gold.Bright, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End, maxLines = 2, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun BarButton(icon: String, label: String, focused: Boolean, tip: Boolean, always: Boolean, hi: Color, modifier: Modifier) {
    Box(modifier.width(54.dp).height(46.dp)) {
        Column(
            Modifier.fillMaxSize().cursor(focused, hi, RoundedCornerShape(12.dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(icon, color = Gold.Main, fontSize = 20.sp, lineHeight = 22.sp)
            if (always) Text(label, color = if (focused) Gold.Bright else Gold.Dim, fontSize = 9.sp, maxLines = 1, softWrap = false)
        }
        // The name pops up above the selected icon.
        if (tip) Box(
            Modifier.align(Alignment.TopCenter).offset(y = (-22).dp).wrapContentWidth(unbounded = true)
                .clip(RoundedCornerShape(6.dp)).background(Gold.Main).padding(horizontal = 7.dp, vertical = 2.dp),
        ) { Text(label, color = Gold.OnMain, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
    }
}

@Composable
private fun SettingsPanel(
    title: String, about: String, items: List<PanelItem>, selected: Int, hi: Color,
    onTap: (index: Int, dir: Int) -> Unit, onStep: (Int) -> Unit, modifier: Modifier,
) {
    val shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
    Column(
        modifier.fillMaxWidth().height(236.dp).clip(shape).background(Color(0xC70A0A0A))
            .border(1.dp, Gold.Main, shape)
            .taps(onTap = {})   // taps on the panel itself don't close it
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(title, color = Gold.Bright, fontFamily = Gold.Heading, fontWeight = FontWeight.Bold, fontSize = 18.sp,
                modifier = Modifier.weight(1f))
            Text("B or tap outside closes", color = Gold.Dim, fontSize = 10.sp)
        }
        Text(about, color = Gold.Dim, fontSize = 11.sp, lineHeight = 13.sp)
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).dragSteps(40.dp, onStep)) {
            val rowH = 45.dp
            val vis = ((maxHeight - 28.dp) / rowH).toInt().coerceAtLeast(1)
            val top = windowTop("panel$title", selected, vis, items.size)
            Column(Modifier.fillMaxSize()) {
                MoreArrow(up = true, count = top)
                for (i in top until minOf(items.size, top + vis)) {
                    val item = items[i]
                    val focused = i == selected
                    Row(
                        Modifier.fillMaxWidth().height(41.dp).padding(bottom = 4.dp)
                            .cursor(focused, hi, RoundedCornerShape(10.dp), Color(0xB8121212))
                            .taps(onTap = { onTap(i, 0) })
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(item.label, color = Gold.Text, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                            item.about?.let { a -> Text(a, color = Gold.Dim, fontSize = 10.sp, lineHeight = 11.sp, maxLines = 1) }
                        }
                        val o = item.options
                        if (o != null) {
                            Text("◀", color = Gold.Main, fontSize = 11.sp,
                                modifier = Modifier.taps(onTap = { onTap(i, -1) }).padding(horizontal = 6.dp, vertical = 8.dp))
                            Text(o[item.value().coerceIn(0, o.lastIndex)], color = Gold.Bright, fontSize = 11.5.sp, maxLines = 1)
                            Text("▶", color = Gold.Main, fontSize = 11.sp,
                                modifier = Modifier.taps(onTap = { onTap(i, 1) }).padding(horizontal = 6.dp, vertical = 8.dp))
                        } else Text("A opens ›", color = Gold.Main, fontSize = 10.sp)
                    }
                }
                Spacer(Modifier.weight(1f))
                MoreArrow(up = false, count = items.size - (top + vis))
            }
        }
    }
}

// ============================================================================================
// Black & Gold, views two and three. Same palette, serif headings and hairline gold as the side
// list: a gold grid of consoles, and a vault showcase with one big gold-ringed emblem.
// ============================================================================================

/** Focus + click with a gentle grow, handing the focused flag to the content. */
@Composable
private fun GoldPressable(
    modifier: Modifier = Modifier,
    wrapUp: FocusRequester? = null,
    wrapDown: FocusRequester? = null,
    wrapLeft: FocusRequester? = null,
    wrapRight: FocusRequester? = null,
    onFocus: () -> Unit = {},
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.04f else 1f, tween(140), label = "goldPress")
    Box(
        modifier
            .focusWrap(up = wrapUp, down = wrapDown, left = wrapLeft, right = wrapRight)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocus() }
            .combinedClickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null, onLongClick = onLongClick, onClick = onClick),
    ) { content(focused) }
}

@Composable
private fun GoldHeader(subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 6.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("TACO", color = Gold.Main, fontFamily = Gold.Heading, fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Spacer(Modifier.width(8.dp))
            Text("LAUNCHER", color = Gold.Text, fontFamily = Gold.Heading, fontSize = 20.sp, letterSpacing = 3.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
            Box(Modifier.width(34.dp).height(1.dp).background(Gold.Main))
            Spacer(Modifier.width(8.dp))
            Text(subtitle.uppercase(), color = Gold.Dim, fontSize = 9.sp, letterSpacing = 2.5.sp)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f).height(1.dp).background(Gold.Line))
        }
    }
}

@Composable
private fun GoldActions(a: HomeActions, toolbar: List<FocusRequester>? = null, up: FocusRequester? = a.first) {
    val count = 6
    val own = rememberFocusRequesters(count)
    val reqs = toolbar ?: own
    SideEffect { HomeToolbarFocus.first = reqs.firstOrNull() }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        var idx = 0
        fun mod(): Modifier {
            val i = idx++
            return Modifier.weight(1f).focusWrap(reqs[i], up = up,
                left = reqs[wrapFocusIndex(i, count, -1)], right = reqs[wrapFocusIndex(i, count, 1)])
        }
        GoldAction("⌕", "Search", mod(), { a.onFocused(null, "🔍 Search", "") }, a.onSearch)
        GoldAction("★", "Favorites", mod(), { a.onFocused(null, "★ Favorites", "") }, a.onOpenFavorites)
        GoldAction("⚄", "Random", mod(), { a.onFocused(null, "🎲 Random", "") }, a.onRandom)
        GoldAction("▦", "Apps", mod(), { a.onFocused(null, "Apps", "") }, a.onOpenApps)
        GoldAction("◐", "Themes", mod(), { a.onFocused(null, "Themes", "Pick a theme set") }, a.onOpenThemes)
        GoldAction("⚙", "Settings", mod(), { a.onFocused(null, "Settings", "") }, a.onOpenSettings)
    }
}

@Composable
private fun GoldAction(icon: String, label: String, modifier: Modifier, onFocus: () -> Unit, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    GoldPressable(modifier, onFocus = onFocus, onClick = onClick) { f ->
        Column(Modifier.fillMaxWidth().clip(shape).background(if (f) Gold.Lit else Gold.Panel)
            .border(if (f) 1.5.dp else 1.dp, if (f) Gold.Bright else Gold.Line, shape).padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(icon, color = if (f) Gold.Bright else Gold.Main, fontSize = 16.sp)
            Text(label, color = if (f) Gold.Text else Gold.Dim, fontSize = 9.sp, letterSpacing = 1.sp, maxLines = 1)
        }
    }
}

/** The console's own picture or logo, or its short name in gold serif. Never another slot. */
@Composable
private fun GoldEmblem(id: String, size: Dp, logo: Boolean = false) {
    val img = if (logo) Custom.smallIcon(id) else Custom.icon(id) ?: Custom.smallIcon(id)
    if (img != null) Image(img, null, contentScale = ContentScale.Fit, modifier = Modifier.size(size))
    else Text(lookFor(id).short, color = Gold.Bright, fontFamily = Gold.Heading, fontWeight = FontWeight.Bold,
        fontSize = with(LocalDensity.current) { fitFont(lookFor(id).short, size * 0.86f, size.value * 0.34f, 8f).dp.toSp() },
        maxLines = 1, softWrap = false, textAlign = TextAlign.Center)
}

/** Gold grid: black tiles, gold hairlines, serif short names, quiet counts. */
@Composable
fun GoldGridHome(a: HomeActions) {
    val toolbar = rememberFocusRequesters(6)
    var selectedId by remember {
        mutableStateOf(a.focusedId?.takeIf { id -> a.systems.any { it.first.id == id } } ?: a.systems.firstOrNull()?.first?.id)
    }
    Column(Modifier.fillMaxSize().background(Gold.Bg)) {
        GoldHeader("Choose a console")
        LazyVerticalGrid(GridCells.Fixed(3), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().weight(1f)) {
            if (a.systems.isEmpty()) item {
                GoldPressable(Modifier.focusRequester(a.first).aspectRatio(0.92f), onClick = a.onPickFolder) { f ->
                    GoldTile(f) {
                        Text("+", color = Gold.Bright, fontFamily = Gold.Heading, fontSize = 30.sp)
                        Text("Add your games", color = Gold.Text, fontSize = 11.sp, textAlign = TextAlign.Center)
                    }
                }
            }
            gridItemsIndexed(a.systems, key = { _, s -> s.first.id }) { i, (system, games) ->
                GoldPressable(
                    (if (system.id == selectedId) Modifier.focusRequester(a.first) else Modifier).aspectRatio(0.92f),
                    wrapUp = if (i < 3) toolbar[i % toolbar.size] else null,
                    wrapDown = if (i >= a.systems.size - 3) toolbar[i % 3] else null,
                    wrapLeft = if (i == 0) toolbar.first() else null,
                    wrapRight = if (i == a.systems.lastIndex) toolbar.last() else null,
                    onFocus = { selectedId = system.id; a.onFocused(system.id, systemName(system), "${games.size} games") },
                    onLongClick = { a.onMenu(system.id) }, onClick = { a.onOpenSystem(system) },
                ) { f ->
                    GoldTile(f) {
                        GoldEmblem(system.id, 46.dp)
                        Spacer(Modifier.height(6.dp))
                        Text(systemName(system), color = if (f) Gold.Text else Gold.Dim, fontSize = 11.sp,
                            fontWeight = if (f) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 6.dp))
                        Text("${games.size} games", color = Gold.Main, fontSize = 9.sp, letterSpacing = 1.sp)
                    }
                }
            }
        }
        GoldActions(a, toolbar)
    }
}

@Composable
private fun GoldTile(lit: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxSize().clip(shape)
        .background(Brush.verticalGradient(listOf(if (lit) Gold.Lit else Gold.Card, Gold.Panel)))
        .border(if (lit) 1.5.dp else 1.dp, if (lit) Gold.Bright else Gold.Line, shape)
        .padding(6.dp).border(0.5.dp, Gold.Main.copy(alpha = if (lit) 0.55f else 0.22f), RoundedCornerShape(10.dp))
        .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { content() }
}

/** Vault showcase: one console held in a double gold ring, elegant centred type, quiet selectors. */
@Composable
fun GoldVaultHome(a: HomeActions) {
    val toolbar = rememberFocusRequesters(6)
    var selectedId by remember {
        mutableStateOf(a.focusedId?.takeIf { id -> a.systems.any { it.first.id == id } } ?: a.systems.firstOrNull()?.first?.id)
    }
    val selected = a.systems.firstOrNull { it.first.id == selectedId } ?: a.systems.firstOrNull()
    Column(Modifier.fillMaxSize().background(Gold.Bg).drawBehind {
        // A soft pool of gold light behind the emblem, nothing more.
        drawCircle(Brush.radialGradient(listOf(Gold.Main.copy(alpha = 0.16f), Color.Transparent),
            center = androidx.compose.ui.geometry.Offset(size.width / 2, size.height * 0.38f), radius = size.width * 0.62f),
            size.width * 0.62f, androidx.compose.ui.geometry.Offset(size.width / 2, size.height * 0.38f))
    }) {
        GoldHeader("The vault")
        // Quiet selector chips: move to choose, A opens the console in the ring.
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            if (a.systems.isEmpty()) item {
                GoldPressable(Modifier.focusRequester(a.first), onClick = a.onPickFolder) { f ->
                    Text("+ Add games", color = if (f) Gold.Bg else Gold.Bright, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (f) Gold.Bright else Gold.Panel)
                            .border(1.dp, Gold.Main, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 6.dp))
                }
            }
            itemsIndexed(a.systems, key = { _, s -> s.first.id }) { i, (system, games) ->
                val isSel = system.id == selected?.first?.id
                GoldPressable(
                    if (isSel) Modifier.focusRequester(a.first) else Modifier,
                    wrapLeft = if (i == 0) toolbar.first() else null,
                    wrapRight = if (i == a.systems.lastIndex) toolbar.last() else null,
                    onFocus = { selectedId = system.id; a.onFocused(system.id, systemName(system), "${games.size} games") },
                    onLongClick = { a.onMenu(system.id) }, onClick = { a.onOpenSystem(system) },
                ) { f ->
                    Text(lookFor(system.id).short, color = if (f || isSel) Gold.Bg else Gold.Dim,
                        fontFamily = Gold.Heading, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, softWrap = false,
                        modifier = Modifier.clip(RoundedCornerShape(50))
                            .background(if (f) Gold.Bright else if (isSel) Gold.Main else Gold.Panel)
                            .border(1.dp, if (f || isSel) Gold.Bright else Gold.Line, RoundedCornerShape(50))
                            .padding(horizontal = 14.dp, vertical = 6.dp))
                }
            }
        }
        if (selected != null) {
            Column(Modifier.fillMaxWidth().weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                GoldPressable(
                    onFocus = { a.onFocused(selected.first.id, systemName(selected.first), "${selected.second.size} games") },
                    onLongClick = { a.onMenu(selected.first.id) }, onClick = { a.onOpenSystem(selected.first) },
                ) { f ->
                    Box(Modifier.size(196.dp).clip(CircleShape)
                        .background(Brush.radialGradient(listOf(Gold.Lit, Gold.Panel)))
                        .border(if (f) 3.dp else 2.dp, if (f) Gold.Bright else Gold.Main, CircleShape)
                        .padding(9.dp).border(1.dp, Gold.Main.copy(alpha = 0.5f), CircleShape),
                        contentAlignment = Alignment.Center) {
                        GoldEmblem(selected.first.id, 128.dp)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(systemName(selected.first), color = Gold.Text, fontFamily = Gold.Heading,
                    fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 20.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Box(Modifier.width(40.dp).height(1.dp).background(Gold.Main))
                    Spacer(Modifier.width(10.dp))
                    Text("${selected.second.size} GAMES", color = Gold.Main, fontSize = 11.sp, letterSpacing = 3.sp)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.width(40.dp).height(1.dp).background(Gold.Main))
                }
                val last = remember(selected, Custom.version.intValue) {
                    Custom.lastIn(selected.second) ?: Custom.recentFor(selected.second).firstOrNull()
                }
                if (last != null) {
                    Spacer(Modifier.height(12.dp))
                    GoldPressable(
                        onFocus = { a.onFocused(null, "▶ Quick Start", last.label) },
                        onClick = { a.onPlayGame(last) },
                    ) { f ->
                        Text("▶  Continue  ·  ${last.label}", color = if (f) Gold.Bg else Gold.Bright,
                            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clip(RoundedCornerShape(50))
                                .background(if (f) Gold.Bright else Gold.Panel)
                                .border(1.dp, Gold.Main, RoundedCornerShape(50))
                                .padding(horizontal = 16.dp, vertical = 7.dp))
                    }
                }
            }
        } else Spacer(Modifier.weight(1f))
        GoldActions(a, toolbar)
    }
}

@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.pockettaco.salsa.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import com.pockettaco.salsa.*

/** The black-and-gold home screen colours. */
object Gold {
    val Bg = Color(0xFF0A0A0A)
    val Panel = Color(0xFF121212)
    val Line = Color(0xFF2A251C)
    val Main = Color(0xFFD4AF6A)
    val Bright = Color(0xFFF0D28E)
    val Text = Color(0xFFEDE6D8)
    val Dim = Color(0xFF9C958A)
}

/** True while the black-and-gold home screen is the chosen view (the whole app goes black then). */
val goldLook: Boolean get() = Custom.homeView == HomeView.GOLD

/**
 * "Black & Gold": consoles down the left, the selected console's featured game and more games
 * on the right, and the usual shortcuts along the bottom. Minimal and calm, gold on black.
 */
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
) {
    var selectedId by remember { mutableStateOf(focusedId ?: systems.firstOrNull()?.first?.id) }
    val selected = systems.firstOrNull { it.first.id == selectedId } ?: systems.firstOrNull()
    Column(Modifier.fillMaxSize().background(Gold.Bg)) {
        Row(Modifier.fillMaxWidth().weight(1f)) {
            // ---- Consoles, down the left ----
            val listState = rememberLazyListState(
                initialFirstVisibleItemIndex = systems.indexOfFirst { it.first.id == selectedId }.coerceAtLeast(0))
            // Up on the first console jumps to the last one, and Down on the last back to the first.
            val scope = rememberCoroutineScope()
            var wrapTo by remember { mutableStateOf<String?>(null) }
            fun wrap(index: Int) {
                val target = systems.getOrNull(index) ?: return
                scope.launch { listState.scrollToItem(index); wrapTo = target.first.id }
            }
            LazyColumn(
                Modifier.width(84.dp).fillMaxHeight().background(Gold.Panel),
                state = listState,
                contentPadding = PaddingValues(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (systems.isEmpty()) item {
                    GoldButton("+", "ADD GAMES", Modifier.focusRequester(first), onClick = onPickFolder)
                }
                itemsIndexed(systems, key = { _, s -> s.first.id }) { index, (system, games) ->
                    val name = systemName(system)
                    val isSel = system.id == selected?.first?.id
                    val own = remember { FocusRequester() }
                    LaunchedEffect(wrapTo) {
                        if (wrapTo == system.id) { runCatching { own.requestFocus() }; wrapTo = null }
                    }
                    SidebarSystem(
                        system.id, name, isSel,
                        modifier = (if (system.id == selected?.first?.id) Modifier.focusRequester(first) else Modifier)
                            .focusRequester(own)
                            .onPreviewKeyEvent { e ->
                                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when {
                                    e.key == Key.DirectionUp && index == 0 && systems.size > 1 -> { wrap(systems.lastIndex); true }
                                    e.key == Key.DirectionDown && index == systems.lastIndex && systems.size > 1 -> { wrap(0); true }
                                    else -> false
                                }
                            },
                        onFocus = {
                            selectedId = system.id
                            onFocused(system.id, name, "${games.size} games")
                        },
                        onLongClick = { onMenu(system.id) },
                        onClick = { onOpenSystem(system) },
                    )
                }
            }
            Box(Modifier.width(1.dp).fillMaxHeight().background(Gold.Line))
            // ---- The selected console ----
            if (selected != null) SystemPane(selected.first, selected.second, onOpenSystem, onPlayGame)
            else Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                Text("Pick your games folder to begin", color = Gold.Dim, fontSize = 14.sp)
            }
        }
        // ---- Shortcuts along the bottom ----
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(18.dp)).background(Gold.Panel)
                .border(1.dp, Gold.Line, RoundedCornerShape(18.dp)).padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            if (lastPlayed != null) BottomButton("▶", "QUICK START", onLastPlayed)
            BottomButton("⌕", "SEARCH", onSearch)
            BottomButton("☆", "FAVORITES", onOpenFavorites)
            BottomButton("◷", "RECENT", onOpenRecent)
            BottomButton("⚄", "RANDOM", onRandom)
            BottomButton("▦", "APPS", onOpenApps)
            BottomButton("⚙", "SETTINGS", onOpenSettings)
        }
    }
}

@Composable
private fun SidebarSystem(
    id: String, name: String, selected: Boolean, modifier: Modifier,
    onFocus: () -> Unit, onLongClick: () -> Unit, onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val icon = Custom.icon(id)
    val lit = focused || selected
    Column(
        modifier.fillMaxWidth().padding(horizontal = 6.dp).clip(RoundedCornerShape(12.dp))
            .background(if (lit) Color(0xFF231E14) else Color.Transparent)
            .border(1.dp, if (focused) Gold.Main else if (selected) Gold.Line else Color.Transparent, RoundedCornerShape(12.dp))
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocus() }
            .combinedClickable(onLongClick = onLongClick, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) Image(icon, contentDescription = null, contentScale = ContentScale.Fit,
            modifier = Modifier.size(34.dp))
        else Text(lookFor(id).short, color = if (lit) Gold.Bright else Gold.Main, fontSize = 16.sp,
            fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Text(name.uppercase(), color = if (lit) Gold.Bright else Gold.Dim, fontSize = 9.sp,
            letterSpacing = 0.8.sp, maxLines = 2, lineHeight = 11.sp, overflow = TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun RowScope.SystemPane(
    system: GameSystem, games: List<Game>, onOpenSystem: (GameSystem) -> Unit, onPlayGame: (Game) -> Unit,
) {
    // The game you played last on this console (or, if none yet, your first favorite).
    // Nothing is shown until you've played or starred something here.
    val lastHere = remember(system.id, games, Custom.version.intValue) {
        Custom.recentIn(mapOf(system to games)).firstOrNull()
    }
    val featured = lastHere ?: remember(system.id, games, Custom.version.intValue) {
        games.firstOrNull { Custom.isFavorite(it) }
    }
    val more = remember(featured, games) { games.filter { it != featured }.take(30) }
    Column(Modifier.weight(1f).fillMaxHeight().padding(start = 14.dp, end = 12.dp, top = 4.dp)) {
        Text("SYSTEM", color = Gold.Main, fontSize = 11.sp, letterSpacing = 2.sp)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val name = systemName(system).uppercase()
            val size = fitFont(name, maxWidth, 34f, 14f)
            val density = androidx.compose.ui.platform.LocalDensity.current
            Text(name, color = Gold.Main, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                fontSize = with(density) { size.dp.toSp() }, maxLines = 1, softWrap = false)
        }
        // A thin gold rule with a small diamond in the middle.
        Row(Modifier.fillMaxWidth(0.75f).padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(1.dp).background(Gold.Main.copy(alpha = 0.6f)))
            Text(" ◇ ", color = Gold.Main, fontSize = 9.sp)
            Box(Modifier.weight(1f).height(1.dp).background(Gold.Main.copy(alpha = 0.6f)))
        }
        Text("${games.size} GAMES", color = Gold.Dim, fontSize = 11.sp, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(8.dp))
        if (featured != null) FeaturedCard(featured, if (lastHere != null) "LAST PLAYED" else "★ FAVORITE") { onPlayGame(featured) }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("MORE GAMES", color = Gold.Main, fontSize = 11.sp, letterSpacing = 1.5.sp, modifier = Modifier.weight(1f))
            var f by remember { mutableStateOf(false) }
            Text("VIEW ALL ›", color = if (f) Gold.Bright else Gold.Dim, fontSize = 11.sp, letterSpacing = 1.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp))
                    .border(1.dp, if (f) Gold.Main else Color.Transparent, RoundedCornerShape(8.dp))
                    .onFocusChanged { f = it.isFocused }
                    .combinedClickable(onClick = { onOpenSystem(system) })
                    .padding(horizontal = 6.dp, vertical = 3.dp))
        }
        // Only as many games as fit, no scrolling: D-pad down from the last one goes straight to
        // the bar along the bottom. "View all" has the rest.
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val fit = (maxHeight.value / 50f).toInt().coerceAtLeast(1)
            Column(Modifier.fillMaxWidth()) {
                more.take(fit).forEach { game -> GoldGameRow(game) { onPlayGame(game) } }
            }
        }
    }
}

@Composable
private fun FeaturedCard(game: Game, heading: String, onPlay: () -> Unit) {
    val context = LocalContext.current
    val cover = rememberBoxArt(context, game)
    var focused by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFF1A1712), Gold.Panel)))
            .border(1.dp, if (focused) Gold.Main else Gold.Line, RoundedCornerShape(14.dp))
            .onFocusChanged { focused = it.isFocused }
            .combinedClickable(onClick = onPlay)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumb(cover ?: Custom.icon(game.system.id), game, 64.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(heading, color = Gold.Main, fontSize = 10.sp,
                letterSpacing = 1.5.sp)
            Text(game.label, color = Gold.Text, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                fontSize = 17.sp, maxLines = 2, lineHeight = 20.sp, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(if (focused) Gold.Bright else Gold.Main),
            contentAlignment = Alignment.Center,
        ) { Text("▶", color = Gold.Bg, fontSize = 16.sp) }
    }
}

@Composable
private fun GoldGameRow(game: Game, onPlay: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val cover = remember(game.uri, Custom.version.intValue) { BoxArt.cached(game) }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(10.dp))
            .background(if (focused) Color(0xFF1C1810) else Color.Transparent)
            .border(1.dp, if (focused) Gold.Main else Color.Transparent, RoundedCornerShape(10.dp))
            .onFocusChanged { focused = it.isFocused }
            .combinedClickable(onClick = onPlay)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumb(cover ?: Custom.icon(game.system.id), game, 36.dp)
        Spacer(Modifier.width(10.dp))
        Text(game.label.uppercase(), color = if (focused) Gold.Bright else Gold.Text, fontSize = 13.sp,
            letterSpacing = 0.6.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (Custom.isFavorite(game)) Text("★", color = Gold.Main, fontSize = 16.sp)
    }
}

@Composable
private fun Thumb(image: ImageBitmap?, game: Game, size: Dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1E1B16))
            .border(1.dp, Gold.Line, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) Image(image, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize())
        else Text(game.label.take(1).uppercase(), color = Gold.Main, fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold, fontSize = (size.value * 0.45f).sp)
    }
}

@Composable
private fun RowScope.BottomButton(icon: String, label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
            .background(if (focused) Color(0xFF231E14) else Color.Transparent)
            .onFocusChanged { focused = it.isFocused }
            .combinedClickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(icon, color = if (focused) Gold.Bright else Gold.Main, fontSize = 18.sp)
        Text(label, color = if (focused) Gold.Bright else Gold.Dim, fontSize = 8.sp, letterSpacing = 0.8.sp,
            maxLines = 1, softWrap = false)
    }
}

@Composable
private fun GoldButton(icon: String, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.fillMaxWidth().padding(6.dp).clip(RoundedCornerShape(12.dp))
            .border(1.dp, Gold.Main, RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(icon, color = Gold.Main, fontSize = 18.sp)
        Text(label, color = Gold.Dim, fontSize = 9.sp, maxLines = 2)
    }
}

@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.pockettaco.salsa.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockettaco.salsa.*

/*
 * Three theme sets, each with three home views in its own design language (not just colours):
 *  - Neon Arcade: glowing rings, a cabinet grid and a marquee list over a grid floor.
 *  - Video Store: rental shelf, a VHS box grid and a counter pick with a now playing counter.
 *  - Saturday Comics: comic page, a panel grid and a splash panel, all halftone and ink.
 * Select cycles the three views inside the set; the set itself is chosen in Settings, Themes.
 * They share what they do (open, play, menus) with the other home screens; only the look differs.
 */

/** Everything a themed home screen needs from the home screen around it. */
class HomeActions(
    val systems: List<Pair<GameSystem, List<Game>>>,
    val focusedId: String?,
    val first: FocusRequester,
    val onFocused: (id: String?, title: String, subtitle: String) -> Unit,
    val onOpenSystem: (GameSystem) -> Unit,
    val onPlayGame: (Game) -> Unit,
    val onMenu: (String?) -> Unit,
    val lastPlayed: Game?,
    val onLastPlayed: () -> Unit,
    val onOpenFavorites: () -> Unit,
    val onOpenRecent: () -> Unit,
    val onRandom: () -> Unit,
    val onOpenApps: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onPickFolder: () -> Unit,
    val onSearch: () -> Unit,
    val onOpenThemes: () -> Unit = {},
)

// ---------------------------------------------------------------- shared bits

/** Soft light around a shape, drawn as a few fading outlines (works on every Android version). */
private fun Modifier.glow(color: Color, shape: Shape, strength: Float = 1f): Modifier = drawBehind {
    val outline = shape.createOutline(size, layoutDirection, this)
    for (i in 4 downTo 1) {
        drawOutline(outline, color.copy(alpha = 0.10f * strength * (5 - i) / 4f), style = Stroke(width = i * 6.dp.toPx() * strength))
    }
}

/** Glowing text, like a neon tube. */
private fun neonText(color: Color, size: TextUnit, italic: Boolean = false, weight: FontWeight = FontWeight.Black) = TextStyle(
    color = color, fontSize = size, fontWeight = weight, fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
    shadow = Shadow(color.copy(alpha = 0.9f), Offset.Zero, 18f),
)

/** Chunky cartoon text with a hard dark drop shadow. */
private fun punchText(color: Color, size: TextUnit, shadow: Color = Color(0xFF1A0E2E), italic: Boolean = true) = TextStyle(
    color = color, fontSize = size, fontWeight = FontWeight.Black, fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
    shadow = Shadow(shadow, Offset(4f, 4f), 0f),
)

/** Selected console's games: the ones you played last first, then the rest. */
private fun gamesFor(system: GameSystem?, games: List<Game>, limit: Int): List<Game> {
    if (system == null) return emptyList()
    val recent = runCatching { Custom.recentIn(mapOf(system to games)) }.getOrDefault(emptyList())
    return (recent + games).distinct().take(limit)
}

/** Focus + click in one, with a remembered "is it focused" flag handed to [content]. */
@Composable
private fun Pressable(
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
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, tween(140), label = "press")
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
private fun Cover(game: Game, modifier: Modifier, letterColor: Color) {
    val art = rememberBoxArt(LocalContext.current, game)
    val image: ImageBitmap? = art
    Box(modifier, contentAlignment = Alignment.Center) {
        if (image != null) Image(image, null, contentScale = if (art != null) ContentScale.Crop else ContentScale.Fit,
            modifier = Modifier.fillMaxSize().padding(if (art != null) 0.dp else 10.dp))
        else Text(game.label.take(1).uppercase(), color = letterColor, fontSize = 30.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun ConsolePic(id: String, size: Dp, fallback: Color, logo: Boolean = false) {
    // Small spots (tickets, comic buttons) use the console's logo when there is one.
    val icon = if (logo) Custom.smallIcon(id) else Custom.icon(id)
    if (icon != null) Image(icon, null, contentScale = ContentScale.Fit, modifier = Modifier.size(size))
    else Text(lookFor(id).short, color = fallback, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false,
        fontSize = with(LocalDensity.current) { fitFont(lookFor(id).short, size * 0.92f, size.value * 0.36f, 7f).dp.toSp() })
}

/** Keeps the selected console in view and in sync with the home screen's "selected" state. */
@Composable
private fun rememberSelected(a: HomeActions): MutableState<String?> =
    remember { mutableStateOf(a.focusedId?.takeIf { id -> a.systems.any { it.first.id == id } } ?: a.systems.firstOrNull()?.first?.id) }

// ================================================================ NEON ARCADE

private object Neon {
    val Bg = Color(0xFF04030A)
    val Pink = Color(0xFFFF3EA5)
    val Cyan = Color(0xFF2EF2FF)
    val Purple = Color(0xFFB04DFF)
    val Text = Color(0xFFF4EEFF)
    val Dim = Color(0xFF8B80A8)
    val ring = listOf(Purple, Cyan, Pink, Purple, Cyan)
}

@Composable
fun NeonHome(a: HomeActions) {
    var selectedId by rememberSelected(a)
    val toolbar = rememberFocusRequesters(6 + if (a.lastPlayed != null) 1 else 0)
    val selected = a.systems.firstOrNull { it.first.id == selectedId } ?: a.systems.firstOrNull()
    Column(Modifier.fillMaxSize().background(Neon.Bg).drawBehind {
        // Pink haze up top, cyan haze low down, and a perspective grid floor.
        drawCircle(Brush.radialGradient(listOf(Neon.Pink.copy(alpha = 0.20f), Color.Transparent),
            Offset(size.width * 0.5f, 0f), size.width * 0.7f), size.width * 0.7f, Offset(size.width * 0.5f, 0f))
        drawCircle(Brush.radialGradient(listOf(Neon.Cyan.copy(alpha = 0.12f), Color.Transparent),
            Offset(size.width * 0.5f, size.height), size.width * 0.8f), size.width * 0.8f, Offset(size.width * 0.5f, size.height))
        val horizon = size.height * 0.62f
        for (i in -10..10) {
            drawLine(Neon.Purple.copy(alpha = 0.10f), Offset(size.width / 2 + i * size.width * 0.04f, horizon),
                Offset(size.width / 2 + i * size.width * 0.22f, size.height), 1.5f)
        }
        var y = horizon; var gap = 6f
        while (y < size.height) { drawLine(Neon.Purple.copy(alpha = 0.10f), Offset(0f, y), Offset(size.width, y), 1.5f); gap *= 1.35f; y += gap }
    }) {
        // ---- Title ----
        Column(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("TACO", style = neonText(Neon.Pink, 30.sp, italic = true))
                Spacer(Modifier.width(8.dp))
                Text("LAUNCHER", style = neonText(Neon.Cyan, 22.sp, italic = true))
            }
            Text("RETRO GAMES. INSTANT NOSTALGIA.", color = Neon.Pink.copy(alpha = 0.85f), fontSize = 8.sp, letterSpacing = 3.sp)
        }
        NeonLabel("» SELECT SYSTEM", "‹ SWIPE ›", Neon.Cyan)
        // ---- Rings ----
        val ringState = rememberLazyListState(a.systems.indexOfFirst { it.first.id == selectedId }.coerceAtLeast(0))
        LazyRow(state = ringState, contentPadding = PaddingValues(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().height(112.dp)) {
            if (a.systems.isEmpty()) item {
                Pressable(Modifier.focusRequester(a.first), onClick = a.onPickFolder) { f ->
                    NeonRing(Neon.Pink, f, 92.dp) { Text("+\nADD GAMES", style = neonText(Neon.Text, 11.sp), textAlign = TextAlign.Center) }
                }
            }
            itemsIndexed(a.systems, key = { _, s -> s.first.id }) { i, (system, games) ->
                val isSel = system.id == selected?.first?.id
                val color = Neon.ring[i % Neon.ring.size]
                Pressable(
                    (if (isSel) Modifier.focusRequester(a.first) else Modifier),
                    wrapLeft = if (i == 0) toolbar.first() else null,
                    wrapRight = if (i == a.systems.lastIndex) toolbar.last() else null,
                    onFocus = { selectedId = system.id; a.onFocused(system.id, systemName(system), "${games.size} games") },
                    onLongClick = { a.onMenu(system.id) }, onClick = { a.onOpenSystem(system) },
                ) { f ->
                    NeonRing(color, f || isSel, if (isSel) 104.dp else 84.dp) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(systemName(system).uppercase(), maxLines = 1, softWrap = false,
                                style = neonText(if (f) Color.White else color,
                                    with(LocalDensity.current) {
                                        fitFont(systemName(system), (if (isSel) 104.dp else 84.dp) * 0.74f, 8f, 5f).dp.toSp()
                                    }),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 6.dp))
                            ConsolePic(system.id, if (isSel) 42.dp else 32.dp, color)
                            Text("${games.size}", color = Neon.Dim, fontSize = 8.sp)
                        }
                    }
                }
            }
        }
        // ---- Library ----
        val shown = remember(selected, Custom.version.intValue) { gamesFor(selected?.first, selected?.second.orEmpty(), 30) }
        NeonLabel("▶ LIBRARY", selected?.let { "${it.second.size} GAMES  ›" } ?: "", Neon.Pink,
            onRight = selected?.let { { a.onOpenSystem(it.first) } })
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().weight(1f)) {
            itemsIndexed(shown, key = { _, g -> g.uri.toString() }) { i, game ->
                val color = listOf(Neon.Cyan, Neon.Pink, Neon.Purple)[i % 3]
                Pressable(Modifier.fillMaxHeight().aspectRatio(0.74f).padding(vertical = 6.dp),
                    onFocus = { a.onFocused(game.system.id, game.label, systemName(game.system)) },
                    onClick = { a.onPlayGame(game) }) { f ->
                    val shape = RoundedCornerShape(12.dp)
                    Box(Modifier.fillMaxSize().glow(color, shape, if (f) 1.2f else 0.5f).clip(shape).background(Color(0xFF0E0A1C))
                        .border(if (f) 3.dp else 2.dp, if (f) Color.White else color, shape)) {
                        Cover(game, Modifier.fillMaxSize(), color)
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color(0xEE04030A))))
                        Text(game.label.uppercase(), style = neonText(Neon.Text, 9.sp), maxLines = 2, overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.BottomCenter).padding(start = 6.dp, end = 6.dp, bottom = 22.dp))
                        Text(lookFor(game.system.id).short, color = color, fontSize = 8.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp)
                                .border(1.5.dp, color, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 1.dp))
                    }
                }
            }
        }
        NeonActions(a, toolbar)
    }
}

@Composable
private fun NeonLabel(left: String, right: String, color: Color, onRight: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(left, style = neonText(color, 11.sp, weight = FontWeight.Bold), letterSpacing = 2.sp)
        Box(Modifier.weight(1f).padding(horizontal = 8.dp).height(1.dp).background(Brush.horizontalGradient(listOf(color, Color.Transparent))))
        if (onRight != null) Pressable(Modifier.padding(end = 3.dp), onClick = onRight) { f ->
            Text(right, color = if (f) Color.White else Neon.Dim, fontSize = 10.sp, letterSpacing = 1.sp,
                maxLines = 1, softWrap = false,
                modifier = Modifier.border(1.dp, if (f) color else Color.Transparent, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp))
        } else Text(right, color = Neon.Dim, fontSize = 10.sp, letterSpacing = 1.sp, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun NeonRing(color: Color, lit: Boolean, size: Dp, content: @Composable () -> Unit) {
    Box(Modifier.size(size).glow(color, CircleShape, if (lit) 1.3f else 0.45f).clip(CircleShape)
        .background(Brush.radialGradient(listOf(color.copy(alpha = if (lit) 0.28f else 0.12f), Color(0xFF07050F))))
        .border(if (lit) 3.dp else 2.dp, if (lit) color else color.copy(alpha = 0.7f), CircleShape)
        .padding(4.dp).border(1.dp, color.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun NeonButton(icon: String, title: String, sub: String, color: Color, modifier: Modifier, onFocus: () -> Unit, onClick: () -> Unit) {
    val shape = CutCornerShape(8.dp)
    Pressable(modifier, onFocus = onFocus, onClick = onClick) { f ->
        Column(Modifier.fillMaxWidth().glow(color, shape, if (f) 1.1f else 0.3f).clip(shape)
            .background(if (f) color.copy(alpha = 0.22f) else Color(0xCC0A0716))
            .border(if (f) 2.dp else 1.5.dp, color, shape).padding(vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(icon, style = neonText(color, 16.sp))
            Text(title, style = neonText(if (f) Color.White else color, 8.sp), maxLines = 1)
            Text(sub, color = Neon.Dim, fontSize = 6.sp, maxLines = 1, letterSpacing = 0.5.sp)
        }
    }
}

// ================================================================ VIDEO STORE

private object Store {
    val Teal = Color(0xFF138C8C)
    val TealDark = Color(0xFF0B5E63)
    val Purple = Color(0xFF3B1D86)
    val PurpleDeep = Color(0xFF241056)
    val Yellow = Color(0xFFFFD21F)
    val Pink = Color(0xFFFF2E93)
    val Lime = Color(0xFF9BE22D)
    val Sky = Color(0xFF27C5F0)
    val Ink = Color(0xFF14082E)
    val tickets = listOf(Yellow, Color(0xFF8B5CF6), Lime, Sky, Pink)
}

@Composable
fun StoreHome(a: HomeActions) {
    var selectedId by rememberSelected(a)
    val toolbar = rememberFocusRequesters(6)
    val selected = a.systems.firstOrNull { it.first.id == selectedId } ?: a.systems.firstOrNull()
    Column(Modifier.fillMaxSize().background(Store.Teal).drawBehind {
        // Carpet stripes.
        val gap = size.width / 9f
        var x = -size.height
        while (x < size.width) {
            drawLine(Color.Black.copy(alpha = 0.10f), Offset(x, size.height), Offset(x + size.height, 0f), gap * 0.4f); x += gap
        }
    }) {
        // ---- Sign ----
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("TACO", style = punchText(Store.Yellow, 28.sp, Store.Ink, italic = false))
                    Spacer(Modifier.width(6.dp))
                    Text("LAUNCHER", style = punchText(Store.Pink, 22.sp, Store.Ink))
                }
                Text("• RETRO GAMING. REAL FUN. •", color = Store.Lime, fontSize = 8.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp,
                    modifier = Modifier.background(Store.Ink, RoundedCornerShape(50)).border(1.5.dp, Store.Lime, RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 1.dp))
            }
            Column(Modifier.background(Store.Purple, RoundedCornerShape(10.dp)).border(2.dp, Color(0xFF8B5CF6), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("OPEN", style = punchText(Store.Yellow, 14.sp, Store.Ink, italic = false))
                Text("${a.systems.sumOf { it.second.size }} TAPES", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
        }
        // ---- Ticket tabs ----
        val tabState = rememberLazyListState(a.systems.indexOfFirst { it.first.id == selectedId }.coerceAtLeast(0))
        LazyRow(state = tabState, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            if (a.systems.isEmpty()) item {
                Pressable(Modifier.focusRequester(a.first), onClick = a.onPickFolder) { _ -> Ticket(Store.Yellow, true) {
                    Text("+ ADD GAMES", style = punchText(Store.Ink, 12.sp, Color.White.copy(alpha = 0.5f), false)) } }
            }
            itemsIndexed(a.systems, key = { _, s -> s.first.id }) { i, (system, games) ->
                val isSel = system.id == selected?.first?.id
                Pressable(
                    (if (isSel) Modifier.focusRequester(a.first) else Modifier),
                    wrapLeft = if (i == 0) toolbar.first() else null,
                    wrapRight = if (i == a.systems.lastIndex) toolbar.last() else null,
                    onFocus = { selectedId = system.id; a.onFocused(system.id, systemName(system), "${games.size} games") },
                    onLongClick = { a.onMenu(system.id) }, onClick = { a.onOpenSystem(system) },
                ) { f ->
                    Ticket(Store.tickets[i % Store.tickets.size], f || isSel) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(78.dp)) {
                            ConsolePic(system.id, 30.dp, Store.Ink, logo = true)
                            Text(systemName(system).uppercase(), style = punchText(Color.White, 9.sp, Store.Ink, italic = false),
                                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
        // ---- Rental shelf ----
        Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 8.dp).clip(RoundedCornerShape(14.dp))
            .background(Brush.verticalGradient(listOf(Store.TealDark, Color(0xFF07434A)))).border(2.dp, Color(0x33FFFFFF), RoundedCornerShape(14.dp))) {
            Row(Modifier.padding(start = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("★ ${selected?.let { systemName(it.first).uppercase() } ?: "RENTALS"} ★", style = punchText(Store.Yellow, 12.sp, Color.Black, false),
                    modifier = Modifier.background(Color.Black, RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 1.dp))
                Spacer(Modifier.weight(1f))
                if (selected != null) Pressable(Modifier.padding(end = 8.dp), onClick = { a.onOpenSystem(selected.first) }) { f ->
                    Text("ALL ${selected.second.size} ›", color = if (f) Store.Yellow else Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black,
                        modifier = Modifier.border(1.5.dp, if (f) Store.Yellow else Color.Transparent, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp))
                }
            }
            val shown = remember(selected, Custom.version.intValue) { gamesFor(selected?.first, selected?.second.orEmpty(), 30) }
            LazyRow(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().weight(1f)) {
                itemsIndexed(shown, key = { _, g -> g.uri.toString() }) { i, game ->
                    val band = Store.tickets[(i + 1) % Store.tickets.size]
                    Pressable(Modifier.fillMaxHeight().aspectRatio(0.68f),
                        onFocus = { a.onFocused(game.system.id, game.label, systemName(game.system)) },
                        onClick = { a.onPlayGame(game) }) { f ->
                        val shape = RoundedCornerShape(6.dp)
                        Column(Modifier.fillMaxSize().clip(shape).background(Store.Ink)
                            .border(if (f) 3.dp else 2.dp, if (f) Color.White else band, shape)) {
                            Text(lookFor(game.system.id).short, color = Store.Ink, fontSize = 9.sp, fontWeight = FontWeight.Black,
                                textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.fillMaxWidth().background(band).padding(vertical = 1.dp))
                            Cover(game, Modifier.fillMaxWidth().weight(1f).background(Store.Purple), Store.Yellow)
                            Text(game.label.uppercase(), color = Store.Ink, fontSize = 8.sp, fontWeight = FontWeight.Black,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().background(Store.Yellow).padding(horizontal = 3.dp, vertical = 2.dp))
                        }
                    }
                }
            }
        }
        StoreActions(a, toolbar)
        // ---- Now playing counter ----
        val last = a.lastPlayed
        if (last != null) Pressable(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 4.dp),
            onFocus = { a.onFocused(null, "▶ Quick Start", last.label) }, onClick = a.onLastPlayed) { f ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Store.PurpleDeep)
                .border(2.dp, if (f) Store.Yellow else Color(0xFF4B2FA0), RoundedCornerShape(10.dp)).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).background(Color(0xFF1E3A12), RoundedCornerShape(6.dp)).border(2.dp, Color(0xFF0C1A06), RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center) { Text("OK", color = Store.Lime, fontSize = 13.sp, fontWeight = FontWeight.Black) }
                Spacer(Modifier.width(8.dp))
                Cover(last, Modifier.size(34.dp).clip(RoundedCornerShape(4.dp)).background(Store.Purple), Store.Yellow)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("• NOW PLAYING @ TACO VIDEO •", color = Store.Lime, fontSize = 7.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text(last.label.uppercase(), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("PLAY ▶", color = Store.Ink, fontSize = 10.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.background(if (f) Store.Yellow else Store.Pink, RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 3.dp))
            }
        }
    }
}

/** A ticket-stub tab: bright card with punched holes down both edges. */
@Composable
private fun Ticket(color: Color, lit: Boolean, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(Modifier.offset(y = if (lit) (-3).dp else 0.dp)
        .drawBehind { // hard shadow under the ticket
            drawRoundRect(Store.Ink, topLeft = Offset(0f, 4.dp.toPx()), size = size,
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()))
        }
        .clip(shape).background(Brush.verticalGradient(listOf(color, color.copy(red = color.red * 0.85f, green = color.green * 0.85f, blue = color.blue * 0.85f))))
        .border(if (lit) 3.dp else 0.dp, if (lit) Color.White else Color.Transparent, shape)
        .drawBehind {
            val r = 2.dp.toPx(); var y = 6.dp.toPx()
            while (y < size.height - 4.dp.toPx()) {
                drawCircle(Store.Ink.copy(alpha = 0.55f), r, Offset(5.dp.toPx(), y))
                drawCircle(Store.Ink.copy(alpha = 0.55f), r, Offset(size.width - 5.dp.toPx(), y)); y += 8.dp.toPx()
            }
        }
        .padding(horizontal = 12.dp, vertical = 5.dp), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun StoreTile(emoji: String, title: String, sub: String, color: Color, modifier: Modifier, onFocus: () -> Unit, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Pressable(modifier, onFocus = onFocus, onClick = onClick) { f ->
        Column(Modifier.fillMaxWidth()
            .drawBehind { drawRoundRect(Store.Ink, topLeft = Offset(0f, 4.dp.toPx()), size = size,
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx())) }
            .clip(shape).background(color).border(if (f) 3.dp else 0.dp, Color.White, shape).padding(vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(emoji, fontSize = 18.sp)
            Text(title, style = punchText(Store.Ink, 9.sp, Color.White.copy(alpha = 0.4f), false), maxLines = 1)
            Text(sub, color = Store.Ink.copy(alpha = 0.8f), fontSize = 6.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

// ================================================================ SATURDAY COMICS

private object Comic {
    val Purple = Color(0xFF3A1670)
    val PurpleDeep = Color(0xFF1E0B3C)
    val Teal = Color(0xFF16A3A6)
    val Magenta = Color(0xFFF0329B)
    val Yellow = Color(0xFFFFCB1F)
    val Violet = Color(0xFF7B2FF7)
    val Ink = Color(0xFF15082A)
    val Steel = Color(0xFFB9BFCB)
    val pills = listOf(Teal, Magenta, Yellow, Violet)
}

/** Comic-page halftone dots and a few bold triangles. */
private fun Modifier.comicPage(base: Color, dots: Color): Modifier = background(base).drawBehind {
    val gap = 14.dp.toPx()
    var row = 0; var y = 0f
    while (y < size.height) {
        var x = if (row % 2 == 0) 0f else gap / 2
        while (x < size.width) {
            val fade = (1f - (x / size.width + y / size.height) / 2f)
            if (fade > 0.2f) drawCircle(dots, gap * 0.22f * fade, Offset(x, y)); x += gap
        }
        y += gap; row++
    }
}

@Composable
fun ComicHome(a: HomeActions) {
    var selectedId by rememberSelected(a)
    val toolbar = rememberFocusRequesters(7 + if (a.lastPlayed != null) 1 else 0)
    val selected = a.systems.firstOrNull { it.first.id == selectedId } ?: a.systems.firstOrNull()
    Column(Modifier.fillMaxSize().comicPage(Comic.PurpleDeep, Comic.Violet.copy(alpha = 0.25f))) {
        // ---- Banner ----
        val bannerShape = CutCornerShape(10.dp)
        Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp).clip(bannerShape)
            .background(Comic.Steel).padding(3.dp).clip(bannerShape)
            .comicPage(Comic.Teal, Comic.Purple.copy(alpha = 0.35f))
            .drawBehind {
                // Bold triangles and a yellow zigzag, like a 90s cartoon title card.
                val p = androidx.compose.ui.graphics.Path().apply {
                    moveTo(size.width * 0.55f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height); lineTo(size.width * 0.75f, size.height); close()
                }
                drawPath(p, Comic.Violet.copy(alpha = 0.8f))
                val z = androidx.compose.ui.graphics.Path(); var x = size.width * 0.35f; z.moveTo(x, 6.dp.toPx())
                var up = false
                while (x < size.width * 0.65f) { x += 6.dp.toPx(); z.lineTo(x, if (up) 2.dp.toPx() else 8.dp.toPx()); up = !up }
                drawPath(z, Comic.Yellow, style = Stroke(2.5.dp.toPx()))
            }
            .padding(horizontal = 10.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("TACO", style = punchText(Comic.Yellow, 30.sp, Comic.Ink))
                Spacer(Modifier.width(6.dp))
                Text("LAUNCHER", style = punchText(Comic.Magenta, 26.sp, Comic.Ink))
                Spacer(Modifier.weight(1f))
                Text("🌮", fontSize = 26.sp)
            }
        }
        Text("» SELECT SYSTEM", style = punchText(Color.White, 12.sp, Comic.Ink, false), letterSpacing = 1.sp,
            modifier = Modifier.padding(start = 12.dp, top = 2.dp))
        // ---- Chunky console buttons ----
        val pillState = rememberLazyListState(a.systems.indexOfFirst { it.first.id == selectedId }.coerceAtLeast(0))
        LazyRow(state = pillState, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            if (a.systems.isEmpty()) item {
                Pressable(Modifier.focusRequester(a.first), onClick = a.onPickFolder) { f -> ComicPill(Comic.Yellow, f, "+", "ADD GAMES") }
            }
            itemsIndexed(a.systems, key = { _, s -> s.first.id }) { i, (system, games) ->
                val isSel = system.id == selected?.first?.id
                Pressable(
                    (if (isSel) Modifier.focusRequester(a.first) else Modifier),
                    wrapLeft = if (i == 0) toolbar.first() else null,
                    wrapRight = if (i == a.systems.lastIndex) toolbar.last() else null,
                    onFocus = { selectedId = system.id; a.onFocused(system.id, systemName(system), "${games.size} games") },
                    onLongClick = { a.onMenu(system.id) }, onClick = { a.onOpenSystem(system) },
                ) { f -> ComicPill(Comic.pills[i % Comic.pills.size], f || isSel, system.id, systemName(system).uppercase()) }
            }
        }
        // ---- Games header ----
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("▶", color = Comic.Yellow, fontSize = 16.sp)
            Spacer(Modifier.width(4.dp))
            Text("${selected?.let { lookFor(it.first.id).short } ?: ""} GAMES", style = punchText(Color.White, 15.sp, Comic.Ink, false),
                modifier = Modifier.weight(1f), maxLines = 1)
            if (selected != null) Pressable(onClick = { a.onOpenSystem(selected.first) }) { f ->
                Text("SEE ALL ➜", color = Comic.Ink, fontSize = 10.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (f) Comic.Yellow else Comic.Steel)
                        .border(2.dp, Comic.Ink, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
            }
        }
        // ---- Cover grid ----
        val shown = remember(selected, Custom.version.intValue) { gamesFor(selected?.first, selected?.second.orEmpty(), 60) }
        LazyVerticalGrid(GridCells.Fixed(3), contentPadding = PaddingValues(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().weight(1f)
                .padding(horizontal = 6.dp).clip(RoundedCornerShape(6.dp)).comicPage(Color(0xFF0F4F57), Comic.Violet.copy(alpha = 0.3f))) {
            gridItemsIndexed(shown, key = { _, g -> g.uri.toString() }) { _, game ->
                Pressable(Modifier.aspectRatio(0.9f),
                    onFocus = { a.onFocused(game.system.id, game.label, systemName(game.system)) },
                    onClick = { a.onPlayGame(game) }) { f ->
                    val shape = RoundedCornerShape(6.dp)
                    Box(Modifier.fillMaxSize().clip(shape).background(Comic.Steel).padding(3.dp).clip(shape).background(Comic.Ink)
                        .border(if (f) 3.dp else 0.dp, Comic.Yellow, shape)) {
                        Cover(game, Modifier.fillMaxSize(), Comic.Yellow)
                        Text(game.label.uppercase(), color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Black, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                                .background(Comic.Ink.copy(alpha = 0.85f)).padding(start = 4.dp, end = 26.dp, top = 3.dp, bottom = 3.dp))
                        Box(Modifier.align(Alignment.BottomEnd).padding(2.dp).size(22.dp).clip(RoundedCornerShape(5.dp))
                            .background(if (f) Comic.Magenta else Comic.Violet).border(1.5.dp, Comic.Steel, RoundedCornerShape(5.dp)),
                            contentAlignment = Alignment.Center) { Text("▶", color = Color.White, fontSize = 11.sp) }
                    }
                }
            }
        }
        ComicTabs(a, toolbar)
    }
}

@Composable
private fun ComicPill(color: Color, lit: Boolean, idOrIcon: String, name: String) {
    val shape = RoundedCornerShape(14.dp)
    Row(Modifier.width(138.dp).height(48.dp)
        .drawBehind { drawRoundRect(Comic.Ink, topLeft = Offset(3.dp.toPx(), 5.dp.toPx()), size = size,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(14.dp.toPx())) }
        .clip(shape).background(Brush.verticalGradient(listOf(color, color.copy(red = color.red * 0.8f, green = color.green * 0.8f, blue = color.blue * 0.8f))))
        .border(if (lit) 3.dp else 2.dp, if (lit) Color.White else Comic.Ink, shape).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (idOrIcon == "+") Text("+", style = punchText(Color.White, 22.sp, Comic.Ink, false))
        else ConsolePic(idOrIcon, 30.dp, Color.White, logo = true)
        Spacer(Modifier.width(6.dp))
        Text(name, style = punchText(Color.White, 11.sp, Comic.Ink, false), maxLines = 2, lineHeight = 12.sp, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun RowScope.ComicTab(icon: String, label: String, color: Color, onFocus: () -> Unit, onClick: () -> Unit,
                              modifier: Modifier = Modifier) {
    Pressable(Modifier.weight(1f).then(modifier), onFocus = onFocus, onClick = onClick) { f ->
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(if (f) Color(0x33FFFFFF) else Color.Transparent)
            .padding(vertical = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(icon, style = punchText(color, 18.sp, Comic.Ink, false))
            Text(label, color = Color.White, fontSize = 6.5.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
        }
    }
}

// ================================================================ NEON: CABINET GRID + MARQUEE LIST

/** The Neon Arcade backdrop: pink and cyan haze over a perspective grid floor. */
private fun Modifier.neonBackdrop(): Modifier = background(Neon.Bg).drawBehind {
    drawCircle(Brush.radialGradient(listOf(Neon.Pink.copy(alpha = 0.20f), Color.Transparent),
        Offset(size.width * 0.5f, 0f), size.width * 0.7f), size.width * 0.7f, Offset(size.width * 0.5f, 0f))
    drawCircle(Brush.radialGradient(listOf(Neon.Cyan.copy(alpha = 0.12f), Color.Transparent),
        Offset(size.width * 0.5f, size.height), size.width * 0.8f), size.width * 0.8f, Offset(size.width * 0.5f, size.height))
    val horizon = size.height * 0.62f
    for (i in -10..10) {
        drawLine(Neon.Purple.copy(alpha = 0.10f), Offset(size.width / 2 + i * size.width * 0.04f, horizon),
            Offset(size.width / 2 + i * size.width * 0.22f, size.height), 1.5f)
    }
    var y = horizon; var gap = 6f
    while (y < size.height) { drawLine(Neon.Purple.copy(alpha = 0.10f), Offset(0f, y), Offset(size.width, y), 1.5f); gap *= 1.35f; y += gap }
}

@Composable
private fun NeonTitle() {
    Column(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("TACO", style = neonText(Neon.Pink, 30.sp, italic = true))
            Spacer(Modifier.width(8.dp))
            Text("LAUNCHER", style = neonText(Neon.Cyan, 22.sp, italic = true))
        }
        Text("RETRO GAMES. INSTANT NOSTALGIA.", color = Neon.Pink.copy(alpha = 0.85f), fontSize = 8.sp, letterSpacing = 3.sp)
    }
}

@Composable
private fun NeonActions(a: HomeActions, toolbar: List<FocusRequester>? = null, up: FocusRequester? = a.first) {
    val count = 6 + if (a.lastPlayed != null) 1 else 0
    val own = rememberFocusRequesters(count)
    val reqs = toolbar ?: own
    SideEffect { HomeToolbarFocus.first = reqs.firstOrNull() }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        var idx = 0
        fun mod(): Modifier {
            val i = idx++
            return Modifier.weight(1f).focusWrap(reqs[i], up = up,
                left = reqs[wrapFocusIndex(i, count, -1)], right = reqs[wrapFocusIndex(i, count, 1)])
        }
        if (a.lastPlayed != null) NeonButton("▶", "QUICK", "START", Neon.Cyan, mod(), { a.onFocused(null, "▶ Quick Start", a.lastPlayed?.label ?: "") }, a.onLastPlayed)
        NeonButton("⤨", "RANDOM", "SURPRISE ME", Neon.Pink, mod(), { a.onFocused(null, "🎲 Random", "") }, a.onRandom)
        NeonButton("♡", "FAVORITES", "TOP PICKS", Neon.Cyan, mod(), { a.onFocused(null, "★ Favorites", "") }, a.onOpenFavorites)
        NeonButton("⌕", "SEARCH", "FIND IT", Neon.Purple, mod(), { a.onFocused(null, "🔍 Search", "") }, a.onSearch)
        NeonButton("▦", "APPS", "LAUNCH", Neon.Pink, mod(), { a.onFocused(null, "Apps", "") }, a.onOpenApps)
        NeonButton("◐", "THEMES", "PICK A SET", Neon.Cyan, mod(), { a.onFocused(null, "Themes", "Pick a theme set") }, a.onOpenThemes)
        NeonButton("⚙", "SETUP", "CONFIGURE", Neon.Purple, mod(), { a.onFocused(null, "Settings", "") }, a.onOpenSettings)
    }
}

/** Cabinet grid: every console as a glowing arcade cabinet tile with its own marquee strip. */
@Composable
fun NeonGridHome(a: HomeActions) {
    var selectedId by rememberSelected(a)
    val toolbar = rememberFocusRequesters(6 + if (a.lastPlayed != null) 1 else 0)
    Column(Modifier.fillMaxSize().neonBackdrop()) {
        NeonTitle()
        NeonLabel("» SELECT SYSTEM", "${a.systems.size} SYSTEMS", Neon.Cyan)
        LazyVerticalGrid(GridCells.Fixed(3), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().weight(1f)) {
            if (a.systems.isEmpty()) item {
                Pressable(Modifier.focusRequester(a.first).aspectRatio(0.82f), onClick = a.onPickFolder) { f ->
                    val shape = CutCornerShape(10.dp)
                    Box(Modifier.fillMaxSize().glow(Neon.Pink, shape, if (f) 1.2f else 0.5f).clip(shape)
                        .background(Color(0xFF0E0A1C)).border(if (f) 3.dp else 2.dp, if (f) Color.White else Neon.Pink, shape),
                        contentAlignment = Alignment.Center) {
                        Text("+\nADD GAMES", style = neonText(Neon.Text, 12.sp), textAlign = TextAlign.Center)
                    }
                }
            }
            gridItemsIndexed(a.systems, key = { _, s -> s.first.id }) { i, (system, games) ->
                val color = Neon.ring[i % Neon.ring.size]
                val isSel = system.id == selectedId
                Pressable(
                    (if (isSel) Modifier.focusRequester(a.first) else Modifier).aspectRatio(0.82f),
                    wrapUp = if (i < 3) toolbar[i % toolbar.size] else null,
                    wrapDown = if (i >= a.systems.size - 3) toolbar[i % 3] else null,
                    wrapLeft = if (i == 0) toolbar.first() else null,
                    wrapRight = if (i == a.systems.lastIndex) toolbar.last() else null,
                    onFocus = { selectedId = system.id; a.onFocused(system.id, systemName(system), "${games.size} games") },
                    onLongClick = { a.onMenu(system.id) }, onClick = { a.onOpenSystem(system) },
                ) { f ->
                    val shape = CutCornerShape(10.dp)
                    Column(Modifier.fillMaxSize().glow(color, shape, if (f) 1.3f else 0.45f).clip(shape)
                        .background(Brush.verticalGradient(listOf(color.copy(alpha = if (f) 0.30f else 0.14f), Color(0xFF07050F))))
                        .border(if (f) 3.dp else 2.dp, if (f) Color.White else color, shape),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(lookFor(system.id).short, style = neonText(if (f) Color.White else color, 11.sp),
                            maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().background(color.copy(alpha = 0.20f))
                                .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(0.dp)).padding(vertical = 3.dp))
                        Spacer(Modifier.weight(1f))
                        ConsolePic(system.id, 44.dp, color)
                        Spacer(Modifier.weight(1f))
                        Text(systemName(system).uppercase(), style = neonText(Neon.Text, 9.sp), maxLines = 1,
                            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 6.dp))
                        Text("${games.size} GAMES", color = Neon.Dim, fontSize = 8.sp, letterSpacing = 1.sp,
                            modifier = Modifier.padding(bottom = 6.dp))
                    }
                }
            }
        }
        NeonActions(a, toolbar)
    }
}

/** Marquee list: glowing rows like cabinet marquees in a dark arcade aisle. */
@Composable
fun NeonListHome(a: HomeActions) {
    var selectedId by rememberSelected(a)
    val toolbar = rememberFocusRequesters(6 + if (a.lastPlayed != null) 1 else 0)
    Column(Modifier.fillMaxSize().neonBackdrop()) {
        NeonTitle()
        NeonLabel("» SELECT SYSTEM", "${a.systems.sumOf { it.second.size }} GAMES", Neon.Pink)
        LazyColumn(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().weight(1f)) {
            if (a.systems.isEmpty()) item {
                Pressable(Modifier.focusRequester(a.first), onClick = a.onPickFolder) { f ->
                    NeonMarqueeRow(Neon.Pink, f, "+", "ADD YOUR GAMES", "Pick your games folder once")
                }
            }
            itemsIndexed(a.systems, key = { _, s -> s.first.id }) { i, (system, games) ->
                val color = Neon.ring[i % Neon.ring.size]
                Pressable(
                    if (system.id == selectedId) Modifier.focusRequester(a.first) else Modifier,
                    wrapUp = if (i == 0) toolbar.first() else null,
                    wrapDown = if (i == a.systems.lastIndex) toolbar.first() else null,
                    wrapLeft = if (i == 0) toolbar.first() else null,
                    wrapRight = if (i == a.systems.lastIndex) toolbar.last() else null,
                    onFocus = { selectedId = system.id; a.onFocused(system.id, systemName(system), "${games.size} games") },
                    onLongClick = { a.onMenu(system.id) }, onClick = { a.onOpenSystem(system) },
                ) { f ->
                    NeonMarqueeRow(color, f, lookFor(system.id).short, systemName(system).uppercase(), "${games.size} games", system.id)
                }
            }
        }
        NeonActions(a, toolbar)
    }
}

@Composable
private fun NeonMarqueeRow(color: Color, lit: Boolean, short: String, name: String, sub: String, systemId: String? = null) {
    val shape = CutCornerShape(8.dp)
    Row(Modifier.fillMaxWidth().glow(color, shape, if (lit) 1.25f else 0.35f).clip(shape)
        .background(Brush.horizontalGradient(listOf(color.copy(alpha = if (lit) 0.32f else 0.12f), Color(0xE607050F))))
        .border(if (lit) 2.5.dp else 1.5.dp, if (lit) Color.White else color, shape)
        .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(64.dp), contentAlignment = Alignment.Center) {
            if (systemId != null) ConsolePic(systemId, 34.dp, color)
            else Text(short, style = neonText(color, 16.sp), maxLines = 1, softWrap = false)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = neonText(if (lit) Color.White else Neon.Text, 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub.uppercase(), color = color, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        }
        Text(short, color = color, fontSize = 9.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false,
            modifier = Modifier.border(1.5.dp, color, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp))
        Spacer(Modifier.width(8.dp))
        Text("›", style = neonText(color, 20.sp))
    }
}

// ================================================================ VIDEO STORE: RENTAL GRID + COUNTER PICK

/** The shop carpet: diagonal stripes over teal. */
private fun Modifier.storeCarpet(): Modifier = background(Store.Teal).drawBehind {
    val gap = size.width / 9f
    var x = -size.height
    while (x < size.width) {
        drawLine(Color.Black.copy(alpha = 0.10f), Offset(x, size.height), Offset(x + size.height, 0f), gap * 0.4f); x += gap
    }
}

@Composable
private fun StoreSign(a: HomeActions) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("TACO", style = punchText(Store.Yellow, 28.sp, Store.Ink, italic = false))
                Spacer(Modifier.width(6.dp))
                Text("LAUNCHER", style = punchText(Store.Pink, 22.sp, Store.Ink))
            }
            Text("• RETRO GAMING. REAL FUN. •", color = Store.Lime, fontSize = 8.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp,
                modifier = Modifier.background(Store.Ink, RoundedCornerShape(50)).border(1.5.dp, Store.Lime, RoundedCornerShape(50))
                    .padding(horizontal = 8.dp, vertical = 1.dp))
        }
        Column(Modifier.background(Store.Purple, RoundedCornerShape(10.dp)).border(2.dp, Color(0xFF8B5CF6), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("OPEN", style = punchText(Store.Yellow, 14.sp, Store.Ink, italic = false))
            Text("${a.systems.sumOf { it.second.size }} TAPES", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StoreActions(a: HomeActions, toolbar: List<FocusRequester>? = null, up: FocusRequester? = a.first) {
    val count = 6
    val own = rememberFocusRequesters(count)
    val reqs = toolbar ?: own
    SideEffect { HomeToolbarFocus.first = reqs.firstOrNull() }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        var idx = 0
        fun mod(): Modifier {
            val i = idx++
            return Modifier.weight(1f).focusWrap(reqs[i], up = up,
                left = reqs[wrapFocusIndex(i, count, -1)], right = reqs[wrapFocusIndex(i, count, 1)])
        }
        StoreTile("🎬", "RANDOM", "TONIGHT'S PICK", Store.Pink, mod(), { a.onFocused(null, "🎲 Random", "") }, a.onRandom)
        StoreTile("🔍", "SEARCH", "FIND TITLES", Store.Yellow, mod(), { a.onFocused(null, "🔍 Search", "") }, a.onSearch)
        StoreTile("⭐", "FAVES", "STAFF PICKS", Store.Sky, mod(), { a.onFocused(null, "★ Favorites", "") }, a.onOpenFavorites)
        StoreTile("📼", "APPS", "OTHER STUFF", Color(0xFF8B5CF6), mod(), { a.onFocused(null, "Apps", "") }, a.onOpenApps)
        StoreTile("◐", "THEMES", "NEW LOOK", Store.Sky, mod(), { a.onFocused(null, "Themes", "Pick a theme set") }, a.onOpenThemes)
        StoreTile("🛠", "SETTINGS", "BACK ROOM", Store.Lime, mod(), { a.onFocused(null, "Settings", "") }, a.onOpenSettings)
    }
}

/** One VHS box: coloured spine band, cover window, yellow title strip, rental sticker. */
@Composable
private fun VhsBox(system: GameSystem, games: Int, band: Color, lit: Boolean) {
    val shape = RoundedCornerShape(6.dp)
    Box(Modifier.fillMaxSize()
        .drawBehind { drawRoundRect(Store.Ink, topLeft = Offset(3.dp.toPx(), 4.dp.toPx()), size = size,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx())) }
        .clip(shape).background(Store.Ink).border(if (lit) 3.dp else 2.dp, if (lit) Color.White else band, shape)) {
        Column(Modifier.fillMaxSize()) {
            Text(lookFor(system.id).short, color = Store.Ink, fontSize = 10.sp, fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
                modifier = Modifier.fillMaxWidth().background(band).padding(vertical = 2.dp))
            Box(Modifier.fillMaxWidth().weight(1f).background(Store.Purple), contentAlignment = Alignment.Center) {
                ConsolePic(system.id, 52.dp, Store.Yellow)
            }
            Text(systemName(system).uppercase(), color = Store.Ink, fontSize = 9.sp, fontWeight = FontWeight.Black,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().background(Store.Yellow).padding(horizontal = 3.dp, vertical = 3.dp))
        }
        // Round rental sticker, stuck on at an angle like the real thing.
        Box(Modifier.align(Alignment.TopEnd).padding(top = 16.dp, end = 4.dp).size(34.dp)
            .graphicsLayer { rotationZ = 14f }.clip(CircleShape).background(Store.Pink)
            .border(2.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
            Text("$games", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
        }
    }
}

/** Rental grid: every console as a VHS box on the shop shelves. */
@Composable
fun StoreGridHome(a: HomeActions) {
    var selectedId by rememberSelected(a)
    val toolbar = rememberFocusRequesters(6)
    Column(Modifier.fillMaxSize().storeCarpet()) {
        StoreSign(a)
        Text("★ PICK A TAPE ★", style = punchText(Store.Yellow, 13.sp, Color.Black, false),
            modifier = Modifier.padding(start = 12.dp, top = 4.dp).background(Color.Black, RoundedCornerShape(4.dp))
                .padding(horizontal = 8.dp, vertical = 1.dp))
        LazyVerticalGrid(GridCells.Fixed(3), contentPadding = PaddingValues(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 4.dp).clip(RoundedCornerShape(14.dp))
                .background(Brush.verticalGradient(listOf(Store.TealDark, Color(0xFF07434A))))
                .border(2.dp, Color(0x33FFFFFF), RoundedCornerShape(14.dp))) {
            if (a.systems.isEmpty()) item {
                Pressable(Modifier.focusRequester(a.first).aspectRatio(0.68f), onClick = a.onPickFolder) { f ->
                    Ticket(Store.Yellow, f) { Text("+ ADD GAMES", style = punchText(Store.Ink, 12.sp, Color.White.copy(alpha = 0.5f), false)) }
                }
            }
            gridItemsIndexed(a.systems, key = { _, s -> s.first.id }) { i, (system, games) ->
                Pressable(
                    (if (system.id == selectedId) Modifier.focusRequester(a.first) else Modifier).aspectRatio(0.68f),
                    wrapUp = if (i < 3) toolbar[i % toolbar.size] else null,
                    wrapDown = if (i >= a.systems.size - 3) toolbar[i % 3] else null,
                    wrapLeft = if (i == 0) toolbar.first() else null,
                    wrapRight = if (i == a.systems.lastIndex) toolbar.last() else null,
                    onFocus = { selectedId = system.id; a.onFocused(system.id, systemName(system), "${games.size} games") },
                    onLongClick = { a.onMenu(system.id) }, onClick = { a.onOpenSystem(system) },
                ) { f -> VhsBox(system, games.size, Store.tickets[i % Store.tickets.size], f) }
            }
        }
        StoreActions(a, toolbar)
    }
}

/** Counter pick: one big staff-pick box at the counter, ticket tabs to change it, now playing below. */
@Composable
fun StoreCounterHome(a: HomeActions) {
    var selectedId by rememberSelected(a)
    val toolbar = rememberFocusRequesters(6)
    val selected = a.systems.firstOrNull { it.first.id == selectedId } ?: a.systems.firstOrNull()
    Column(Modifier.fillMaxSize().storeCarpet()) {
        StoreSign(a)
        val tabState = rememberLazyListState(a.systems.indexOfFirst { it.first.id == selectedId }.coerceAtLeast(0))
        LazyRow(state = tabState, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            if (a.systems.isEmpty()) item {
                Pressable(Modifier.focusRequester(a.first), onClick = a.onPickFolder) { _ -> Ticket(Store.Yellow, true) {
                    Text("+ ADD GAMES", style = punchText(Store.Ink, 12.sp, Color.White.copy(alpha = 0.5f), false)) } }
            }
            itemsIndexed(a.systems, key = { _, s -> s.first.id }) { i, (system, games) ->
                val isSel = system.id == selected?.first?.id
                Pressable(
                    (if (isSel) Modifier.focusRequester(a.first) else Modifier),
                    wrapLeft = if (i == 0) toolbar.first() else null,
                    wrapRight = if (i == a.systems.lastIndex) toolbar.last() else null,
                    onFocus = { selectedId = system.id; a.onFocused(system.id, systemName(system), "${games.size} games") },
                    onLongClick = { a.onMenu(system.id) }, onClick = { a.onOpenSystem(system) },
                ) { f ->
                    Ticket(Store.tickets[i % Store.tickets.size], f || isSel) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(78.dp)) {
                            ConsolePic(system.id, 30.dp, Store.Ink, logo = true)
                            Text(systemName(system).uppercase(), style = punchText(Color.White, 9.sp, Store.Ink, italic = false),
                                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
        // ---- The counter ----
        Row(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 10.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp)).background(Brush.verticalGradient(listOf(Store.TealDark, Color(0xFF07434A))))
            .border(2.dp, Color(0x33FFFFFF), RoundedCornerShape(14.dp)).padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (selected != null) {
                val idx = a.systems.indexOfFirst { it.first.id == selected.first.id }.coerceAtLeast(0)
                Box(Modifier.fillMaxHeight().aspectRatio(0.68f)) {
                    VhsBox(selected.first, selected.second.size, Store.tickets[idx % Store.tickets.size], true)
                    Text("STAFF PICK", color = Store.Ink, fontSize = 9.sp, fontWeight = FontWeight.Black, maxLines = 1,
                        modifier = Modifier.align(Alignment.BottomStart).padding(bottom = 34.dp)
                            .graphicsLayer { rotationZ = -8f }.background(Store.Lime, RoundedCornerShape(3.dp))
                            .border(1.5.dp, Store.Ink, RoundedCornerShape(3.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
                }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Text("★ ${systemName(selected.first).uppercase()} ★", style = punchText(Store.Yellow, 17.sp, Color.Black, false),
                        maxLines = 2, lineHeight = 19.sp,
                        modifier = Modifier.background(Color.Black, RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
                    Text("${selected.second.size} tapes on this shelf", color = Color.White, fontSize = 12.sp,
                        fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(8.dp))
                    val shown = remember(selected, Custom.version.intValue) { gamesFor(selected.first, selected.second, 4) }
                    shown.forEach { game ->
                        Pressable(Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            onFocus = { a.onFocused(game.system.id, game.label, systemName(game.system)) },
                            onClick = { a.onPlayGame(game) }) { f ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                .background(if (f) Store.Yellow else Store.PurpleDeep)
                                .border(2.dp, if (f) Color.White else Color(0xFF4B2FA0), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Cover(game, Modifier.size(30.dp).clip(RoundedCornerShape(4.dp)).background(Store.Purple), Store.Yellow)
                                Spacer(Modifier.width(8.dp))
                                Text(game.label.uppercase(), color = if (f) Store.Ink else Color.White, fontSize = 11.sp,
                                    fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f))
                                Text("▶", color = if (f) Store.Ink else Store.Pink, fontSize = 12.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Pressable(onClick = { a.onOpenSystem(selected.first) }) { f ->
                        Text("SEE THE WHOLE SHELF ➜", color = Store.Ink, fontSize = 11.sp, fontWeight = FontWeight.Black,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (f) Store.Yellow else Store.Pink)
                                .border(2.dp, if (f) Color.White else Store.Ink, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                }
            }
        }
        StoreActions(a, toolbar)
        val last = a.lastPlayed
        if (last != null) Pressable(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 4.dp),
            onFocus = { a.onFocused(null, "▶ Quick Start", last.label) }, onClick = a.onLastPlayed) { f ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Store.PurpleDeep)
                .border(2.dp, if (f) Store.Yellow else Color(0xFF4B2FA0), RoundedCornerShape(10.dp)).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).background(Color(0xFF1E3A12), RoundedCornerShape(6.dp)).border(2.dp, Color(0xFF0C1A06), RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center) { Text("OK", color = Store.Lime, fontSize = 13.sp, fontWeight = FontWeight.Black) }
                Spacer(Modifier.width(8.dp))
                Cover(last, Modifier.size(34.dp).clip(RoundedCornerShape(4.dp)).background(Store.Purple), Store.Yellow)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("• NOW PLAYING @ TACO VIDEO •", color = Store.Lime, fontSize = 7.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text(last.label.uppercase(), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("PLAY ▶", color = Store.Ink, fontSize = 10.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.background(if (f) Store.Yellow else Store.Pink, RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 3.dp))
            }
        }
    }
}

// ================================================================ SATURDAY COMICS: PANEL GRID + SPLASH PANEL

@Composable
private fun ComicBanner() {
    val bannerShape = CutCornerShape(10.dp)
    Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp).clip(bannerShape)
        .background(Comic.Steel).padding(3.dp).clip(bannerShape)
        .comicPage(Comic.Teal, Comic.Purple.copy(alpha = 0.35f))
        .drawBehind {
            val p = androidx.compose.ui.graphics.Path().apply {
                moveTo(size.width * 0.55f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height); lineTo(size.width * 0.75f, size.height); close()
            }
            drawPath(p, Comic.Violet.copy(alpha = 0.8f))
            val z = androidx.compose.ui.graphics.Path(); var x = size.width * 0.35f; z.moveTo(x, 6.dp.toPx())
            var up = false
            while (x < size.width * 0.65f) { x += 6.dp.toPx(); z.lineTo(x, if (up) 2.dp.toPx() else 8.dp.toPx()); up = !up }
            drawPath(z, Comic.Yellow, style = Stroke(2.5.dp.toPx()))
        }
        .padding(horizontal = 10.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("TACO", style = punchText(Comic.Yellow, 30.sp, Comic.Ink))
            Spacer(Modifier.width(6.dp))
            Text("LAUNCHER", style = punchText(Comic.Magenta, 26.sp, Comic.Ink))
            Spacer(Modifier.weight(1f))
            Text("🌮", fontSize = 26.sp)
        }
    }
}

@Composable
private fun ComicTabs(a: HomeActions, toolbar: List<FocusRequester>? = null, up: FocusRequester? = a.first) {
    val count = 7 + if (a.lastPlayed != null) 1 else 0
    val own = rememberFocusRequesters(count)
    val reqs = toolbar ?: own
    SideEffect { HomeToolbarFocus.first = reqs.firstOrNull() }
    val barShape = CutCornerShape(8.dp)
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp).clip(barShape)
        .background(Brush.verticalGradient(listOf(Color(0xFF5C6270), Color(0xFF2B2F38)))).border(2.dp, Comic.Steel, barShape)
        .padding(vertical = 2.dp)) {
        var idx = 0
        fun mod(): Modifier {
            val i = idx++
            return Modifier.focusWrap(reqs[i], up = up,
                left = reqs[wrapFocusIndex(i, count, -1)], right = reqs[wrapFocusIndex(i, count, 1)])
        }
        if (a.lastPlayed != null) ComicTab("▶", "PLAY", Comic.Yellow, { a.onFocused(null, "▶ Quick Start", a.lastPlayed?.label ?: "") }, a.onLastPlayed, mod())
        ComicTab("★", "FAVES", Comic.Teal, { a.onFocused(null, "★ Favorites", "") }, a.onOpenFavorites, mod())
        ComicTab("◷", "RECENT", Comic.Magenta, { a.onFocused(null, "🕘 Recent", "") }, a.onOpenRecent, mod())
        ComicTab("⚄", "RANDOM", Comic.Yellow, { a.onFocused(null, "🎲 Random", "") }, a.onRandom, mod())
        ComicTab("⌕", "SEARCH", Comic.Teal, { a.onFocused(null, "🔍 Search", "") }, a.onSearch, mod())
        ComicTab("▦", "TOOLS", Comic.Magenta, { a.onFocused(null, "Apps", "") }, a.onOpenApps, mod())
        ComicTab("◐", "THEMES", Comic.Yellow, { a.onFocused(null, "Themes", "Pick a theme set") }, a.onOpenThemes, mod())
        ComicTab("⚙", "SETTINGS", Comic.Violet, { a.onFocused(null, "Settings", "") }, a.onOpenSettings, mod())
    }
}

/** One comic panel: steel frame, halftone colour field, ink caption, speech-bubble count. */
@Composable
private fun ComicPanel(system: GameSystem, games: Int, color: Color, lit: Boolean) {
    val shape = RoundedCornerShape(6.dp)
    Box(Modifier.fillMaxSize()
        .drawBehind { drawRoundRect(Comic.Ink, topLeft = Offset(3.dp.toPx(), 4.dp.toPx()), size = size,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx())) }
        .clip(shape).background(Comic.Steel).padding(3.dp).clip(shape)
        .comicPage(color, Comic.Ink.copy(alpha = 0.22f))
        .border(if (lit) 3.dp else 2.dp, if (lit) Comic.Yellow else Comic.Ink, shape)) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(1f))
            ConsolePic(system.id, 46.dp, Color.White)
            Spacer(Modifier.weight(1f))
            Text(systemName(system).uppercase(), style = punchText(Color.White, 10.sp, Comic.Ink, false),
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().background(Comic.Ink.copy(alpha = 0.85f))
                    .padding(horizontal = 4.dp, vertical = 3.dp))
        }
        Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(30.dp).clip(CircleShape)
            .background(Color.White).border(2.dp, Comic.Ink, CircleShape), contentAlignment = Alignment.Center) {
            Text("$games", color = Comic.Ink, fontSize = 10.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
        }
    }
}

/** Panel grid: the whole library as a page of comic panels. */
@Composable
fun ComicGridHome(a: HomeActions) {
    var selectedId by rememberSelected(a)
    val toolbar = rememberFocusRequesters(7 + if (a.lastPlayed != null) 1 else 0)
    Column(Modifier.fillMaxSize().comicPage(Comic.PurpleDeep, Comic.Violet.copy(alpha = 0.25f))) {
        ComicBanner()
        Text("» PICK YOUR PANEL!", style = punchText(Color.White, 12.sp, Comic.Ink, false), letterSpacing = 1.sp,
            modifier = Modifier.padding(start = 12.dp, top = 2.dp))
        LazyVerticalGrid(GridCells.Fixed(3), contentPadding = PaddingValues(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().weight(1f)) {
            if (a.systems.isEmpty()) item {
                Pressable(Modifier.focusRequester(a.first).aspectRatio(0.9f), onClick = a.onPickFolder) { f ->
                    ComicPill(Comic.Yellow, f, "+", "ADD GAMES")
                }
            }
            gridItemsIndexed(a.systems, key = { _, s -> s.first.id }) { i, (system, games) ->
                Pressable(
                    (if (system.id == selectedId) Modifier.focusRequester(a.first) else Modifier).aspectRatio(0.9f),
                    wrapUp = if (i < 3) toolbar[i % toolbar.size] else null,
                    wrapDown = if (i >= a.systems.size - 3) toolbar[i % 3] else null,
                    wrapLeft = if (i == 0) toolbar.first() else null,
                    wrapRight = if (i == a.systems.lastIndex) toolbar.last() else null,
                    onFocus = { selectedId = system.id; a.onFocused(system.id, systemName(system), "${games.size} games") },
                    onLongClick = { a.onMenu(system.id) }, onClick = { a.onOpenSystem(system) },
                ) { f -> ComicPanel(system, games.size, Comic.pills[i % Comic.pills.size], f) }
            }
        }
        ComicTabs(a, toolbar)
    }
}

/** Splash panel: one huge first-page splash for the selected console, game strip underneath. */
@Composable
fun ComicSplashHome(a: HomeActions) {
    var selectedId by rememberSelected(a)
    val toolbar = rememberFocusRequesters(7 + if (a.lastPlayed != null) 1 else 0)
    val selected = a.systems.firstOrNull { it.first.id == selectedId } ?: a.systems.firstOrNull()
    Column(Modifier.fillMaxSize().comicPage(Comic.PurpleDeep, Comic.Violet.copy(alpha = 0.25f))) {
        ComicBanner()
        Text("» SELECT SYSTEM", style = punchText(Color.White, 12.sp, Comic.Ink, false), letterSpacing = 1.sp,
            modifier = Modifier.padding(start = 12.dp, top = 2.dp))
        val pillState = rememberLazyListState(a.systems.indexOfFirst { it.first.id == selectedId }.coerceAtLeast(0))
        LazyRow(state = pillState, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            if (a.systems.isEmpty()) item {
                Pressable(Modifier.focusRequester(a.first), onClick = a.onPickFolder) { f -> ComicPill(Comic.Yellow, f, "+", "ADD GAMES") }
            }
            itemsIndexed(a.systems, key = { _, s -> s.first.id }) { i, (system, games) ->
                val isSel = system.id == selected?.first?.id
                Pressable(
                    (if (isSel) Modifier.focusRequester(a.first) else Modifier),
                    wrapLeft = if (i == 0) toolbar.first() else null,
                    wrapRight = if (i == a.systems.lastIndex) toolbar.last() else null,
                    onFocus = { selectedId = system.id; a.onFocused(system.id, systemName(system), "${games.size} games") },
                    onLongClick = { a.onMenu(system.id) }, onClick = { a.onOpenSystem(system) },
                ) { f -> ComicPill(Comic.pills[i % Comic.pills.size], f || isSel, system.id, systemName(system).uppercase()) }
            }
        }
        if (selected != null) {
            val idx = a.systems.indexOfFirst { it.first.id == selected.first.id }.coerceAtLeast(0)
            val color = Comic.pills[idx % Comic.pills.size]
            val shape = RoundedCornerShape(8.dp)
            // The splash: a full-width panel with the console huge, a POW badge and an ink caption.
            Pressable(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 10.dp, vertical = 4.dp),
                onFocus = { a.onFocused(selected.first.id, systemName(selected.first), "${selected.second.size} games") },
                onLongClick = { a.onMenu(selected.first.id) }, onClick = { a.onOpenSystem(selected.first) }) { f ->
                Box(Modifier.fillMaxSize()
                    .drawBehind { drawRoundRect(Comic.Ink, topLeft = Offset(4.dp.toPx(), 5.dp.toPx()), size = size,
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx())) }
                    .clip(shape).background(Comic.Steel).padding(4.dp).clip(shape)
                    .comicPage(color, Comic.Ink.copy(alpha = 0.20f))
                    .border(if (f) 3.dp else 2.dp, if (f) Comic.Yellow else Comic.Ink, shape)) {
                    // Sunburst rays behind the hero, like a cover splash.
                    Box(Modifier.fillMaxSize().drawBehind {
                        val cx = size.width / 2; val cy = size.height * 0.42f
                        for (k in 0 until 12) {
                            val ang = k * Math.PI / 6
                            drawLine(Color.White.copy(alpha = 0.14f), Offset(cx, cy),
                                Offset(cx + (kotlin.math.cos(ang) * size.width).toFloat(),
                                    cy + (kotlin.math.sin(ang) * size.width).toFloat()), 10.dp.toPx())
                        }
                    })
                    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.weight(1f))
                        ConsolePic(selected.first.id, 110.dp, Color.White)
                        Spacer(Modifier.height(6.dp))
                        Text(systemName(selected.first).uppercase(), style = punchText(Color.White, 26.sp, Comic.Ink),
                            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp))
                        Spacer(Modifier.weight(1f))
                        Text("▶ ${lookFor(selected.first.id).short} GAMES INSIDE!", color = Color.White, fontSize = 11.sp,
                            fontWeight = FontWeight.Black, letterSpacing = 1.sp,
                            modifier = Modifier.fillMaxWidth().background(Comic.Ink.copy(alpha = 0.88f))
                                .padding(vertical = 5.dp), textAlign = TextAlign.Center)
                    }
                    Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(64.dp)
                        .graphicsLayer { rotationZ = 12f }.clip(CircleShape).background(Comic.Yellow)
                        .border(3.dp, Comic.Ink, CircleShape), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("POW!", style = punchText(Comic.Magenta, 13.sp, Comic.Ink, false))
                            Text("${selected.second.size}", color = Comic.Ink, fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1)
                        }
                    }
                }
            }
            val shown = remember(selected, Custom.version.intValue) { gamesFor(selected.first, selected.second, 30) }
            LazyRow(contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().height(84.dp)) {
                itemsIndexed(shown, key = { _, g -> g.uri.toString() }) { _, game ->
                    Pressable(Modifier.fillMaxHeight().aspectRatio(0.9f),
                        onFocus = { a.onFocused(game.system.id, game.label, systemName(game.system)) },
                        onClick = { a.onPlayGame(game) }) { f ->
                        val s2 = RoundedCornerShape(6.dp)
                        Box(Modifier.fillMaxSize().clip(s2).background(Comic.Steel).padding(3.dp).clip(s2).background(Comic.Ink)
                            .border(if (f) 3.dp else 0.dp, Comic.Yellow, s2)) {
                            Cover(game, Modifier.fillMaxSize(), Comic.Yellow)
                            Text(game.label.uppercase(), color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Black, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                                    .background(Comic.Ink.copy(alpha = 0.85f)).padding(start = 4.dp, end = 26.dp, top = 3.dp, bottom = 3.dp))
                            Box(Modifier.align(Alignment.BottomEnd).padding(2.dp).size(22.dp).clip(RoundedCornerShape(5.dp))
                                .background(if (f) Comic.Magenta else Comic.Violet).border(1.5.dp, Comic.Steel, RoundedCornerShape(5.dp)),
                                contentAlignment = Alignment.Center) { Text("▶", color = Color.White, fontSize = 11.sp) }
                        }
                    }
                }
            }
        }
        ComicTabs(a, toolbar)
    }
}

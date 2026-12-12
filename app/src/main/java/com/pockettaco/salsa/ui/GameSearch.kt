package com.pockettaco.salsa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockettaco.salsa.*

/**
 * Controller-friendly game search above the Taco Line using TacoKeyboard.
 * Searches across all visible games, or just [systemFilter] when opened inside a console.
 */
@Composable
fun GameSearchScreen(
    activity: MainActivity,
    allGames: List<Game>,
    systemFilter: GameSystem? = null,
    onPlay: (Game) -> Unit,
    onMenu: (Game) -> Unit,
    onBack: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var typing by remember { mutableStateOf(true) }
    val boxFocus = remember { FocusRequester() }
    val firstResultFocus = remember { FocusRequester() }
    var boxFocused by remember { mutableStateOf(false) }

    val pool = remember(allGames, systemFilter, activity.settings.hiddenGames) {
        allGames.filter {
            (systemFilter == null || it.system.id == systemFilter.id) &&
                !activity.settings.isGameHidden(it)
        }
    }

    val words = remember(query) {
        query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
    }
    val hits = remember(pool, words) {
        if (words.isEmpty()) pool.take(40)
        else pool.filter { g ->
            val hay = (g.label + " " + g.title + " " + systemName(g.system)).lowercase()
            words.all { it in hay }
        }.take(80)
    }

    DisposableEffect(typing) {
        val prev = activity.onBackRequest
        val handler: () -> Boolean = {
            if (typing) {
                typing = false
                runCatching { firstResultFocus.requestFocus() }
                true
            } else {
                onBack()
                true
            }
        }
        activity.onBackRequest = handler
        onDispose { if (activity.onBackRequest === handler) activity.onBackRequest = prev }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ToolbarButton("←", "Back", SETTINGS_LOOK, onClick = onBack)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (systemFilter == null) "Search all games" else "Search ${systemName(systemFilter)}",
                    color = if (goldLook) Gold.Main else TextBright, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    fontFamily = if (goldLook) Gold.Heading else androidx.compose.ui.text.font.FontFamily.Default,
                )
                Text(
                    if (words.isEmpty()) "${pool.size} games · type or browse below"
                    else "${hits.size} match${if (hits.size == 1) "" else "es"}",
                    color = if (goldLook) Gold.Dim else TextDim, fontSize = 12.sp,
                )
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .border(
                    if (boxFocused || typing) 2.dp else 1.dp,
                    if (boxFocused || typing) (if (goldLook) Gold.Bright else Color(0xFFFFD25A)) else Color.White.copy(alpha = 0.2f),
                    RoundedCornerShape(12.dp),
                )
                .focusRequester(boxFocus)
                .onFocusChanged { boxFocused = it.isFocused }
                .clickable { typing = !typing }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (query.isEmpty()) "🔍  Tap or press A to type…" else "🔍  $query" + if (typing) "▏" else "",
                color = if (query.isEmpty()) TextDim else TextBright,
                fontSize = 15.sp,
                modifier = Modifier.weight(1f),
            )
            if (query.isNotEmpty()) {
                TextButton(onClick = { query = "" }) { Text("Clear") }
            }
        }

        if (typing) {
            Box(Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
                TacoKeyboard(
                    text = query,
                    onText = { query = it },
                    onDone = {
                        typing = false
                        runCatching {
                            if (hits.isNotEmpty()) firstResultFocus.requestFocus() else boxFocus.requestFocus()
                        }
                    },
                )
            }
        }

        if (hits.isEmpty()) {
            Text(
                "No games match \"${query.trim()}\".",
                color = TextDim, fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 6.dp),
            ) {
                items(hits, key = { "${it.system.id}|${it.uri}" }) { game ->
                    val look = lookFor(game.system.id)
                    val art = rememberBoxArt(activity, game)
                    val fav = if (Custom.isFavorite(game)) "★ " else ""
                    val play = PlayTime.summary(activity, game)
                    val sub = buildString {
                        if (systemFilter == null) append(systemName(game.system))
                        if (play != null) {
                            if (isNotEmpty()) append(" · ")
                            append(play)
                        }
                    }.ifEmpty { null }
                    GameCard(
                        title = fav + game.label,
                        subtitle = sub,
                        look = look,
                        tile = look.short,
                        focusRequester = if (game == hits.firstOrNull() && !typing) firstResultFocus else null,
                        image = art,
                        onLongClick = { onMenu(game) },
                    ) { onPlay(game) }
                }
            }
        }
    }
}

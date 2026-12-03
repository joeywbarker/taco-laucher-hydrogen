package com.pockettaco.salsa.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow

/**
 * Where each list was scrolled to, kept while Taco Launcher is running. Opening a console or a
 * game and coming back puts the list right where you left it instead of back at the top.
 */
internal object ListMemory {
    private val spots = HashMap<String, Pair<Int, Int>>()

    fun spot(key: String): Pair<Int, Int> = spots[key] ?: (0 to 0)
    fun keep(key: String, spot: Pair<Int, Int>) { spots[key] = spot }
}

/** A list scroll position that comes back the next time a list with the same [key] is shown. */
@Composable
internal fun rememberListSpot(key: String): LazyListState {
    val state = remember(key) { ListMemory.spot(key).let { (i, o) -> LazyListState(i, o) } }
    LaunchedEffect(state) {
        snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
            .collect { ListMemory.keep(key, it) }
    }
    return state
}

/** Same as [rememberListSpot], for grids. */
@Composable
internal fun rememberGridSpot(key: String): LazyGridState {
    val state = remember(key) { ListMemory.spot(key).let { (i, o) -> LazyGridState(i, o) } }
    LaunchedEffect(state) {
        snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
            .collect { ListMemory.keep(key, it) }
    }
    return state
}

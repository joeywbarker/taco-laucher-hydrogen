package com.pockettaco.salsa.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester

/**
 * Where B on the home screen sends focus: the first button of the current
 * theme set's action toolbar. Each home view registers its own first button
 * as it draws, so B always lands on the toolbar you can see.
 */
object HomeToolbarFocus {
    var first: FocusRequester? = null
}

/** One focus requester per toolbar button or tile, kept across redraws. */
@Composable
fun rememberFocusRequesters(count: Int): List<FocusRequester> =
    remember(count) { List(count) { FocusRequester() } }

/**
 * Explicit D-pad neighbours for one focusable element. Only the directions
 * given are overridden, the rest keep Compose's spatial search. This is how
 * focus wraps with no dead ends: Left on the first tile goes to the toolbar,
 * the toolbar wraps end to end, and Up from the toolbar returns to the
 * systems above it.
 */
fun Modifier.focusWrap(
    requester: FocusRequester? = null,
    up: FocusRequester? = null,
    down: FocusRequester? = null,
    left: FocusRequester? = null,
    right: FocusRequester? = null,
): Modifier {
    var m = this
    if (requester != null) m = m.focusRequester(requester)
    if (up != null || down != null || left != null || right != null) {
        m = m.focusProperties {
            if (up != null) this.up = up
            if (down != null) this.down = down
            if (left != null) this.left = left
            if (right != null) this.right = right
        }
    }
    return m
}

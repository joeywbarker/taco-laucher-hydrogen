package com.pockettaco.salsa.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import com.pockettaco.salsa.MainActivity
import com.pockettaco.salsa.TouchControls

/**
 * Settings > Touch controls. Everything works by touch out of the box; these let you turn
 * parts of it off. None of them can lock you out: with no controller connected touch always
 * works, and five quick taps turn it back on.
 */
@Composable
fun TouchControlsSection(activity: MainActivity) {
    val st = activity.settings
    val t = TouchControls
    val controller by activity.watcher.deviceName.collectAsState()

    SettingSwitch("Touch controls",
        "Lets you tap and swipe through Taco Launcher's menus. Off: touch is ignored while a controller is " +
            "connected, so a stray finger never starts a game. Tapping 5 times quickly turns it back on.",
        t.enabled.value) { t.enabled.value = it; st.touchEnabled = it }
    if (!t.enabled.value) Text(
        if (controller != null) "Touch is off now. Use your controller here, or tap 5 times quickly to turn it back on."
        else "No controller is connected, so touch keeps working until one is.",
        color = Color(0xFFFFC107), style = MaterialTheme.typography.bodySmall)

    Text("Touch gestures", color = Color.White)
    SettingSwitch("Swipe between consoles",
        "In the one-console view, swipe left or right for the next console. Off: tap the dots instead.",
        t.swipe.value) { t.swipe.value = it; st.touchSwipe = it }
    SettingSwitch("Hold for a menu",
        "Press and hold a console or game to open its menu. Holding A on the controller works either way.",
        t.hold.value) { t.hold.value = it; st.touchHold = it }
    SettingSwitch("Hold and drag to move consoles",
        "In the icon views, hold a console and drag it to a new spot. Off: use Move in its menu instead.",
        t.drag.value) { t.drag.value = it; st.touchDrag = it }
    SettingSwitch("Close and Cancel buttons in menus",
        "Adds on-screen Close and Cancel buttons to Taco Launcher's pop-up menus, so you don't need the B button.",
        t.closeItems.value) { t.closeItems.value = it; st.touchCloseItems = it }
}

/**
 * The button guide bar along the bottom of the home screen and game lists (A Open, B Back...).
 * Shown first on its tab, as one plain on/off switch, so it's easy to find again.
 */
@Composable
fun ButtonGuideSettings(activity: MainActivity) {
    val st = activity.settings
    val t = TouchControls
    val shown = t.hintStyle.value != "hidden"
    SettingSwitch("Show the bottom bar",
        "The strip along the bottom of the screen that shows what A, B and Start do. The view switch stays " +
            "either way; only Lock the view removes it.",
        shown) { on ->
        val style = if (on) "auto" else "hidden"
        t.hintStyle.value = style; st.touchHintStyle = style
    }
    if (!shown) return
    SettingChoice("What the bar shows", null,
        listOf(
            Triple("auto", "Automatic", "Shows the controller buttons while you use the controller, and switches to tap and hold " +
                "once you touch the screen."),
            Triple("buttons", "Controller buttons", "Always shows the controller buttons (A, B, Start...)."),
            Triple("touch", "Touch screen", "Always shows tap and hold, for using the phone without a controller."),
        ),
        t.hintStyle.value) { t.hintStyle.value = it; st.touchHintStyle = it }
    SettingSwitch("Tap the bar to press buttons",
        "Tap \"B Back\" on the bar and it works just like pressing B.",
        t.tapHints.value) { t.tapHints.value = it; st.touchTapHints = it }
    SettingSwitch("Bigger bottom bar",
        "Bigger text and buttons on the bar, easier to read and tap.",
        t.bigHints.value) { t.bigHints.value = it; st.touchBigHints = it }
}

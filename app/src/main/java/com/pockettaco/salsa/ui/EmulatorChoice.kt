package com.pockettaco.salsa.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.pockettaco.salsa.*

/**
 * The first-run "Which emulator?" choice, before the RetroArch check. RetroArch comes first and
 * is recommended (Taco Launcher's game picture, looks and hotkeys are built for it); any other
 * emulator on the phone can be picked instead, or any other app.
 *
 * [onRetroArch] goes on to the RetroArch check; [onOther] skips it.
 */
@Composable
fun EmulatorChoiceCards(
    activity: MainActivity, library: Library, first: FocusRequester,
    onRetroArch: () -> Unit, onOther: () -> Unit,
) {
    var tick by remember { mutableIntStateOf(0) }
    // Re-check every couple of seconds, so installing RetroArch shows up by itself.
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(2000); tick++ } }
    val installed = remember(tick) { installedEmulators(activity) }
    val retroArch = installed.firstOrNull { isRetroArchApp(it) }
    val others = installed.filter { !isRetroArchApp(it) }
    val main = remember(tick) { mainEmulator(activity) }
    val chosenBefore = remember(tick) { emulatorChosen(activity) }
    var showAllApps by remember { mutableStateOf(false) }
    val grey = Color(0xFFAAAAAA)

    fun pickRetroArch() {
        // Undo "Another app": consoles that were given that app go back to RetroArch.
        main?.let { old -> SYSTEMS.forEach { if (activity.settings.emulatorFor(it.id) == old) activity.settings.setEmulatorFor(it.id, null) } }
        setMainEmulator(activity, null); setEmulatorChosen(activity); onRetroArch()
    }
    fun pickOther(pkg: String) {
        setMainEmulator(activity, pkg); setEmulatorChosen(activity); onOther()
    }

    if (retroArch != null) {
        GameCard((if (chosenBefore && main == null) "✓ " else "") + "Use RetroArch (recommended)",
            "${retroArch.name} is installed. Next, test each console with it.",
            SETTINGS_LOOK, tile = "★", focusRequester = first, highlight = chosenBefore && main == null) { pickRetroArch() }
    } else {
        GameCard("Get RetroArch (free, recommended)",
            "Opens its Play Store page. This page notices by itself once it's installed.",
            SETTINGS_LOOK, tile = "★", focusRequester = first) { openStorePage(activity, "com.retroarch") }
        GameCard("Get RetroArch from retroarch.com instead", "For phones without the Play Store, or for the newest version",
            SETTINGS_LOOK, tile = "⤓") {
            runCatching {
                activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.retroarch.com/?page=platforms"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        GameCard("Go on with RetroArch", "I'll install it in a moment. The next page checks it.",
            SETTINGS_LOOK, tile = "▶") { pickRetroArch() }
    }

    if (others.isNotEmpty()) {
        Text("Or use another emulator you have. Consoles it can't play still use RetroArch.",
            color = grey, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
    }
    others.forEach { emu ->
        val names = SYSTEMS.filter { it.id in emu.systems }.map { it.name }
        val withGames = library.count { (sys, games) -> games.isNotEmpty() && sys.id in emu.systems }
        val plays = names.take(4).joinToString(", ") + if (names.size > 4) " and ${names.size - 4} more" else ""
        val picked = chosenBefore && main == emu.pkg
        GameCard((if (picked) "✓ " else "") + "Use ${emu.name}",
            "Plays $plays" + if (withGames > 0) " · $withGames of your consoles" else "",
            SETTINGS_LOOK, tile = "🎮", highlight = picked) { pickOther(emu.pkg) }
    }

    GameCard(if (showAllApps) "Hide the other apps" else "Another app",
        "Any app on this phone. It's used for every console that has games.",
        SETTINGS_LOOK, tile = "☰") { showAllApps = !showAllApps }
    if (showAllApps) {
        val apps by produceState(AppCache.apps, activity) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { AppCache.refresh(activity) }
        }
        val known = installed.map { it.pkg }.toSet()
        val list = apps.orEmpty().filter { it.pkg !in known }
        if (apps == null) Text("Loading your apps…", color = grey, style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp))
        list.forEach { app ->
            val picked = chosenBefore && main == app.pkg
            GameCard((if (picked) "✓ " else "") + app.label, null, SETTINGS_LOOK, tile = "•", highlight = picked) {
                // An app Taco Launcher doesn't know: use it for every console that has games
                // and no app of its own yet.
                library.filter { it.value.isNotEmpty() }.keys.forEach { sys ->
                    if (activity.settings.emulatorFor(sys.id) == null) activity.settings.setEmulatorFor(sys.id, app.pkg)
                }
                pickOther(app.pkg)
            }
        }
    }
}

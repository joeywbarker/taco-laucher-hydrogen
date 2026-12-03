package com.pockettaco.salsa.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pockettaco.salsa.*

/** One thing Taco Launcher needs, whether it's in place, and a button that fixes it. */
data class SetupItem(val ok: Boolean, val title: String, val about: String, val fixLabel: String, val fix: () -> Unit)

/** Everything a new user might be missing. Each is checked live, so fixing one ticks it off. */
fun setupItems(
    activity: MainActivity, library: Library, onPickFolder: () -> Unit,
    onPickSystemFolder: (GameSystem) -> Unit = {},
    onOpenAccessibility: () -> Unit = { openSystemScreen(activity, buttonHelperSettingsIntent(activity)) },
): List<SetupItem> {
    val st = activity.settings
    // Above the Taco Line in a pop-up window where the phone allows it.
    fun open(intent: Intent) = openSystemScreen(activity, intent)
    val appDetails = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${activity.packageName}"))

    val home = activity.packageManager.resolveActivity(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY,
    )?.activityInfo?.packageName == activity.packageName

    val folders = listOfNotNull(st.romFolder) + SYSTEMS.mapNotNull { st.folderFor(it.id) }
    val folderOk = folders.any { canStillRead(activity, it) }

    val installed = installedEmulators(activity)
    val noEmulator = library.filter { (sys, games) -> games.isNotEmpty() && emulatorChoices(activity, sys, installed).isEmpty() }
        .keys.map { it.name }

    val items = mutableListOf(
        SetupItem(home, "Taco Launcher is your Home app",
            "Pressing Home brings you here, and games return here when you leave them.",
            "Choose Home app") { open(Intent(android.provider.Settings.ACTION_HOME_SETTINGS)) },
        SetupItem(isMapperOn(activity), "Hotkeys are on",
            "Exit game, save states and the other hotkeys need Taco Launcher's button helper. " +
                "In the list, tap Taco Launcher (it may be under \"Installed apps\") and turn it on.",
            "Open Accessibility") { onOpenAccessibility() },
        SetupItem(folderOk, "Your games folder is picked",
            "The folder with your game files. Taco Launcher sorts them by console.",
            "Pick folder") { onPickFolder() },
        SetupItem(installed.isNotEmpty() && noEmulator.isEmpty(), "An emulator is installed",
            when {
                installed.isEmpty() -> "Games need an emulator app to play. RetroArch is free and plays almost every system here."
                noEmulator.isNotEmpty() -> "Nothing installed can play: ${noEmulator.joinToString()}. RetroArch plays most of them."
                else -> "Every system with games has an app that plays it."
            },
            "Get RetroArch") { openStorePage(activity, "com.retroarch") },
    )
    items += SetupItem(canUsePopupWindows(activity), "Apps fit above the Taco",
        if (canUsePopupWindows(activity)) "Games and apps open in a window above the Taco Line." else POPUP_WINDOWS_HOWTO,
        "Open Developer options") { openPopupWindowsSetting(activity) }
    // A console's own folder that Android forgot (this happens after reinstalling).
    SYSTEMS.forEach { sys ->
        val f = st.folderFor(sys.id) ?: return@forEach
        if (!canStillRead(activity, f)) items += SetupItem(false, "${sys.name} folder needs permission again",
            "Android forgot Taco Launcher's access to this folder (it does after a reinstall). Pick the same folder again: " +
                "${folderLabel(f)}.", "Pick ${sys.name} folder") { onPickSystemFolder(sys) }
    }
    if (st.openOnConnect) {
        val bt = Build.VERSION.SDK_INT < 31 || hasBluetoothPermission(activity)
        items += SetupItem(bt && canAppearOnTop(activity), "Opens by itself when the Taco connects",
            "Android needs two permissions for this: \"Nearby devices\" and \"Appear on top\". " +
                "Or turn the feature off in Settings → Pocket Taco & Screen Layout.",
            if (!canAppearOnTop(activity)) "Allow Appear on top" else "Allow Nearby devices") {
            if (!canAppearOnTop(activity)) open(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${activity.packageName}")))
            else open(appDetails)
        }
    }
    return items
}

/** The Setup check page: a tick or a fix button for each item. */
@Composable
fun SetupCheckSection(activity: MainActivity, onPickFolder: () -> Unit) {
    val library = remember { loadLibrary(activity) }
    var pendingSystem by remember { mutableStateOf<GameSystem?>(null) }
    val systemPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()) { uri ->
        val sys = pendingSystem
        if (uri != null && sys != null) {
            keepFolderAccess(activity, uri)
            activity.settings.setFolderFor(sys.id, uri)
        }
    }
    val pickSystem: (GameSystem) -> Unit = { pendingSystem = it; systemPicker.launchFolderPicker(activity.settings.folderFor(it.id)) }
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }
    val onOpenAccessibility: () -> Unit = { showAccessibilityDisclosure = true }
    if (showAccessibilityDisclosure) {
        AccessibilityDisclosureDialog(
            onAccept = {
                showAccessibilityDisclosure = false
                openSystemScreen(activity, buttonHelperSettingsIntent(activity))
            },
            onDismiss = { showAccessibilityDisclosure = false },
        )
    }
    var items by remember { mutableStateOf(setupItems(activity, library, onPickFolder, pickSystem, onOpenAccessibility)) }
    // Re-check every couple of seconds, so coming back from Android's settings ticks it off.
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(2000)
            items = setupItems(activity, library, onPickFolder, pickSystem, onOpenAccessibility)
        }
    }
    val missing = items.count { !it.ok }
    Text(if (missing == 0) "✓ Everything's set up." else "$missing thing${if (missing == 1) "" else "s"} to sort out. Each button takes you straight there.",
        color = if (missing == 0) Color(0xFF4CFF9A) else Color(0xFFFFD25A), fontWeight = FontWeight.Bold)
    items.forEach { item ->
        if (item.ok) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text("✓ ${item.title}", color = Color.White)
                Text(item.about, color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
            }
        } else {
            GameCard("⚠ ${item.title}: ${item.fixLabel}", item.about, SETTINGS_LOOK, tile = "!") { item.fix() }
        }
    }
}

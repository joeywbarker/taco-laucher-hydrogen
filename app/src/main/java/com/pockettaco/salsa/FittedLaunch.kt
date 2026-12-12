package com.pockettaco.salsa

import android.app.ActivityOptions
import android.content.Intent
import android.graphics.Rect

/**
 * Starts another app (an emulator) so it only fills the top part of the screen.
 *
 * Android normally opens every app full screen and a home screen app can't
 * change that. The exception is "pop-up"/freeform windows, which Samsung
 * supports: we ask Android to open the app as a window with exact edges.
 * If the phone refuses, the app just opens full screen as before.
 */
fun startFitted(activity: MainActivity, intent: Intent, system: GameSystem? = null) {
    // A game: make sure the emulator starts fresh. "Leave game" keeps the emulator running
    // in the background, and RetroArch shows a black screen if a second game window opens
    // while the old one is still alive. Android only lets us close it once it's out of sight.
    if (system != null) closeLeftoverEmulator(activity, intent)
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    // A game: RetroArch shows a black screen when a game starts while an old game screen of
    // its is still alive (and Android 14+ no longer lets us close other apps). So do what other
    // frontends (ES-DE, Daijishou) do: replace its old screen, and have Android close the game
    // screen once you leave it ("no history"), so it shuts down properly and saves as it goes.
    if (system != null) {
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (intent.component?.className?.contains("RetroActivity") == true) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY)
        }
    }
    if (system != null) {
        ButtonMapperState.gameOpen = true
        ButtonMapperState.raGameIgnoresSelect = false  // set again below if this game needs it
        ButtonMapperState.gamePkg = intent.component?.packageName ?: intent.`package`
    }
    val retroArch = intent.component?.className?.contains("RetroActivity") == true
    if (system != null) {
        // A test can ask for RetroArch's own settings once, to tell "the core doesn't load" apart
        // from "Taco Launcher's picture settings hide the game".
        val skipPlacement = RetroArchPlacement.skipNext.also { RetroArchPlacement.skipNext = false }
        if (retroArch && activity.settings.retroArchFullScreen && !skipPlacement) {
            activity.settings.folderFor(system.id)?.let { f ->
                if (!canStillRead(activity, f)) android.widget.Toast.makeText(activity,
                    "🌮 Taco Launcher lost access to your ${system.name} folder (this happens after reinstalling). " +
                        "Settings → Setup & Backup fixes it in one tap.", android.widget.Toast.LENGTH_LONG).show()
            }
            val ok = RetroArchPlacement.apply(activity, intent, system)
            if (!ok) android.widget.Toast.makeText(activity,
                "🌮 Couldn't set up RetroArch (${RetroArchPlacement.lastError}). The picture and hotkeys use RetroArch's own settings.",
                android.widget.Toast.LENGTH_LONG).show()
        }
        // QUITFOCUS makes RetroArch close itself completely as soon as you leave it (Home).
        // Otherwise it lingers in the background and the next game starts on a black screen.
        if (retroArch && activity.settings.raCommands) intent.putExtra("QUITFOCUS", "")
    }
    // Full screen ("Taco off"): games open normally, using the whole screen.
    val fit = activity.settings.fitEmulators && activity.watcher.connected.value && !ScreenMode.full.value &&
        !(retroArch && activity.settings.retroArchFullScreen)
    if (!fit) {
        activity.startActivity(intent)
        return
    }
    val screen = activity.windowManager.currentWindowMetrics.bounds
    val rect = gameWindowRect(activity.settings, screen.width(), screen.height(), system?.let { SCREEN_SHAPES[it.id] })
    val options = ActivityOptions.makeBasic().setLaunchBounds(rect)
    // 5 = "freeform" window mode. The method is hidden, so call it by name.
    runCatching {
        ActivityOptions::class.java.getMethod("setLaunchWindowingMode", Int::class.javaPrimitiveType)
            .invoke(options, 5)
    }
    runCatching { activity.startActivity(intent, options.toBundle()) }
        .onFailure { activity.startActivity(intent) }
    activity.gameWindowOpen.value = true
}

/**
 * Opens one of Android's own screens (Settings pages, permissions, the Play Store) in a pop-up
 * window above the Taco Line while the Taco is on, so its buttons aren't under the controller.
 * Phones that don't allow pop-up windows open it full screen as before.
 */
fun openSystemScreen(activity: MainActivity, intent: Intent) {
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val taco = activity.watcher.connected.value && !ScreenMode.full.value
    if (!taco) { runCatching { activity.startActivity(intent) }; return }
    val screen = activity.windowManager.currentWindowMetrics.bounds
    val rect = Rect(0, 0, screen.width(), (screen.height() * (1f - activity.settings.coveredFraction)).toInt())
    val options = ActivityOptions.makeBasic().setLaunchBounds(rect)
    runCatching {
        ActivityOptions::class.java.getMethod("setLaunchWindowingMode", Int::class.javaPrimitiveType)
            .invoke(options, 5)
    }
    runCatching { activity.startActivity(intent, options.toBundle()) }
        .onFailure { runCatching { activity.startActivity(intent) } }
}

/** Android's page for switching Taco Launcher's button helper on (straight to its switch where possible). */
fun buttonHelperSettingsIntent(context: android.content.Context): Intent {
    val direct = Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS").putExtra(Intent.EXTRA_COMPONENT_NAME,
        android.content.ComponentName(context, ButtonMapperService::class.java).flattenToString())
    return if (direct.resolveActivity(context.packageManager) != null) direct
    else Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
}

/**
 * Opens an app full screen in a fresh task. Used for RetroArch's own menu (Core Downloader):
 * [openAppFitted] goes through the pop-up window path, which is why RetroArch opened windowed,
 * and it brought back RetroArch's old task instead of starting clean.
 */
fun openAppFullScreen(activity: MainActivity, pkg: String) {
    val intent = activity.packageManager.getLaunchIntentForPackage(pkg) ?: return
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    val options = ActivityOptions.makeBasic()
    // 1 = full screen window mode (hidden method, called by name), so Samsung can't reuse a pop-up window.
    runCatching {
        ActivityOptions::class.java.getMethod("setLaunchWindowingMode", Int::class.javaPrimitiveType)
            .invoke(options, 1)
    }
    runCatching { activity.startActivity(intent, options.toBundle()) }
        .onFailure { runCatching { activity.startActivity(intent) } }
}

/**
 * Android's App info page for an app, where Force stop is. Since Android 14 one app can no longer
 * close another, so this is the only reliable way to clear a stuck RetroArch.
 */
fun openAppInfo(activity: MainActivity, pkg: String) {
    openSystemScreen(activity, Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        android.net.Uri.parse("package:$pkg")))
}

/** Opens an installed app by package name, fitted when Taco mode is on. */
fun openAppFitted(activity: MainActivity, pkg: String) {
    activity.packageManager.getLaunchIntentForPackage(pkg)?.let { startFitted(activity, it) }
}


/** Width ÷ height of each console's picture, used to size the window so the game fills it. */
val SCREEN_SHAPES = mapOf(
    "gba" to 3f / 2f, "gb" to 10f / 9f, "gbc" to 10f / 9f, "gg" to 10f / 9f, "ngp" to 20f / 19f,
    "nes" to 4f / 3f, "snes" to 4f / 3f, "genesis" to 4f / 3f, "sms" to 4f / 3f, "pce" to 4f / 3f,
    "n64" to 4f / 3f, "psx" to 4f / 3f, "psp" to 16f / 9f,
    "nds" to 2f / 3f, // two screens stacked
    "dreamcast" to 4f / 3f, "saturn" to 4f / 3f, "segacd" to 4f / 3f, "sega32x" to 4f / 3f,
    "ps2" to 4f / 3f, "gc" to 4f / 3f, "wii" to 16f / 9f, "3ds" to 5f / 6f, "ps3" to 16f / 9f, "xbox" to 4f / 3f, "x360" to 16f / 9f, "wiiu" to 16f / 9f, "switch" to 16f / 9f, "switch2" to 16f / 9f, "vita" to 16f / 9f, "fds" to 4f / 3f, "3do" to 4f / 3f, "gw" to 4f / 3f,
    "ws" to 14f / 9f, "wsc" to 14f / 9f, "lynx" to 160f / 102f, "neogeo" to 4f / 3f, "arcade" to 4f / 3f,
)

/** Each console's real picture size in pixels, for the "Sharp pixels" game picture. */
val NATIVE_RES: Map<String, Pair<Int, Int>> = mapOf(
    "gb" to (160 to 144), "gbc" to (160 to 144), "gba" to (240 to 160), "gg" to (160 to 144),
    "ngp" to (160 to 152), "lynx" to (160 to 102), "ws" to (224 to 144), "wsc" to (224 to 144),
    "pokemini" to (96 to 64), "virtualboy" to (384 to 224),
    "nes" to (256 to 240), "fds" to (256 to 240), "snes" to (256 to 224), "genesis" to (320 to 224),
    "segacd" to (320 to 224), "sega32x" to (320 to 224), "sms" to (256 to 192), "sg1000" to (256 to 192),
    "pce" to (256 to 224), "pcecd" to (256 to 224), "neogeo" to (320 to 224),
    "colecovision" to (256 to 192), "msx" to (256 to 192), "n64" to (320 to 240), "psx" to (320 to 240),
    "nds" to (256 to 384),
)

/** A rectangle in plain numbers, so placement maths can be unit tested without Android. */
data class FloatRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/** A window rectangle in whole pixels, in plain numbers for unit tests. */
data class WindowBounds(val left: Int, val top: Int, val right: Int, val bottom: Int)

/**
 * Where RetroArch draws the game inside [region] (pixels), as set in Setup → Game picture.
 * [position] 0 puts it at the top of the region, 1 at the bottom (on the Taco Line).
 * "stretch" fills the region, "pixel" uses a whole-number size of [native] ([pixelScale] times,
 * 0 = the largest that fits), anything else keeps the game's [shape].
 */
fun pictureInRegion(
    region: android.graphics.RectF, position: Float, mode: String, pixelScale: Int,
    shape: Float, native: Pair<Int, Int>?,
): android.graphics.RectF {
    val r = pictureInRegion(
        FloatRect(region.left, region.top, region.right, region.bottom),
        position, mode, pixelScale, shape, native,
    )
    return android.graphics.RectF(r.left, r.top, r.right, r.bottom)
}

/** The pure maths behind [pictureInRegion]. */
fun pictureInRegion(
    region: FloatRect, position: Float, mode: String, pixelScale: Int,
    shape: Float, native: Pair<Int, Int>?,
): FloatRect {
    val rw = region.width
    val rh = region.height
    var pw: Float
    var ph: Float
    if (mode == "stretch") {
        pw = rw; ph = rh
    } else if (mode == "pixel" && native != null && native.first <= rw && native.second <= rh) {
        val most = minOf(rw / native.first, rh / native.second).toInt().coerceAtLeast(1)
        val k = if (pixelScale <= 0) most else minOf(pixelScale, most)
        pw = native.first * k.toFloat(); ph = native.second * k.toFloat()
    } else {
        ph = minOf(rh, rw / shape); pw = ph * shape
    }
    val left = region.left + (rw - pw) / 2f
    val top = region.top + (rh - ph) * position.coerceIn(0f, 1f)
    return FloatRect(left, top, left + pw, top + ph)
}

/**
 * Where the game window goes. It always stays in the space above the Taco;
 * [Settings.windowPosition] slides it from the top of that space (0) down to
 * just above the controller (1). Leftover space shows black.
 */
fun gameWindowRect(settings: Settings, width: Int, height: Int, shape: Float?): Rect =
    gameWindowRect(settings.coveredFraction, settings.autoFitGame, settings.windowHeight,
        settings.windowPosition, width, height, shape)

fun gameWindowRect(
    covered: Float, autoFit: Boolean, heightShare: Float, position: Float,
    width: Int, height: Int, shape: Float?,
): Rect {
    val b = gameWindowBounds(covered, autoFit, heightShare, position, width, height, shape)
    return Rect(b.left, b.top, b.right, b.bottom)
}

/**
 * The pure maths behind [gameWindowRect]. The bottom edge never goes past the space
 * above the Taco: bottom is at most height times (1 minus covered).
 */
fun gameWindowBounds(
    covered: Float, autoFit: Boolean, heightShare: Float, position: Float,
    width: Int, height: Int, shape: Float?,
): WindowBounds {
    val available = height * (1f - covered)
    val wanted = if (autoFit && shape != null) width / shape else height * heightShare
    val h = wanted.coerceAtMost(available)
    val top = ((available - h) * position.coerceIn(0f, 1f)).toInt()
    return WindowBounds(0, top, width, top + h.toInt())
}

private fun closeLeftoverEmulator(activity: MainActivity, intent: Intent) {
    val pkg = intent.component?.packageName ?: intent.`package` ?: return
    if (pkg == activity.packageName) return
    val am = activity.getSystemService(android.app.ActivityManager::class.java) ?: return
    // Android doesn't tell us whether another app is running, so always ask; it's a no-op if not.
    runCatching { am.killBackgroundProcesses(pkg) }
}

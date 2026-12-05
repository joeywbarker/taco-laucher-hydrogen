package com.pockettaco.salsa

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.pockettaco.salsa.ui.LauncherRoot

class MainActivity : ComponentActivity() {

    lateinit var settings: Settings
    lateinit var watcher: ControllerWatcher

    /** True while a game is open in its window; the launcher shows plain black behind it. */
    val gameWindowOpen = androidx.compose.runtime.mutableStateOf(false)

    /** You came back to the launcher (Home button, or tapped it): show the menus again. */
    override fun onTopResumedActivityChanged(isTopResumedActivity: Boolean) {
        super.onTopResumedActivityChanged(isTopResumedActivity)
        if (isTopResumedActivity) {
            gameWindowOpen.value = false; ButtonMapperState.gameOpen = false
            PlayTime.stop(this)
        }
    }

    /** Name of the last controller button pressed, shown in Settings to help set things up. */
    val lastButton = androidx.compose.runtime.mutableStateOf<String?>(null)

    /** Set by Settings while it waits for you to press buttons for a new mapping. */
    var onKeyCapture: ((KeyEvent) -> Unit)? = null

    /** Set by the UI so the controller's B button can step back a screen. */
    var onBackRequest: (() -> Boolean)? = null

    /** Set by the home screen: Start opens the menu for the selected system, Select switches view. */
    var onStartButton: (() -> Boolean)? = null
    var onSelectButton: (() -> Boolean)? = null

    /** Set by a game list: the favorite button (Y unless changed in Settings) stars the selected game. */
    var onFavoriteButton: (() -> Boolean)? = null
    /** L (-1) and R (+1) while a game list is showing: jump to the previous/next letter. */
    var onShoulder: ((Int) -> Unit)? = null

    private val screenOff = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: android.content.Context, i: android.content.Intent) {
            PlayTime.stop(c)
            // The game closes with the screen, so don't treat it as still open later: that
            // stopped Taco Launcher from opening when the Taco was clipped on next time.
            ButtonMapperState.gameOpen = false
        }
    }

    // ---- Taco mode or full screen ----

    private var started = false
    /** The phone is being held sideways (only watched while "switch when sideways" is on). */
    private var sideways = false
    private var pendingSideways: Boolean? = null
    private var pendingSince = 0L
    private var tiltOn = false

    /**
     * Feels which way the phone is held, even while the screen is locked upright. Only a turn
     * held for over half a second counts, so a wobble in your hands never flips the screen.
     * Lying flat or upside down changes nothing.
     */
    private val tilt by lazy {
        object : android.view.OrientationEventListener(this) {
            override fun onOrientationChanged(deg: Int) {
                if (deg == android.view.OrientationEventListener.ORIENTATION_UNKNOWN) return
                val now = when {
                    deg in 60..120 || deg in 240..300 -> true
                    deg <= 25 || deg >= 335 -> false
                    else -> return
                }
                if (now == sideways) { pendingSideways = null; return }
                val t = android.os.SystemClock.uptimeMillis()
                if (pendingSideways != now) { pendingSideways = now; pendingSince = t; return }
                if (t - pendingSince >= 600) {
                    sideways = now; pendingSideways = null
                    updateScreenMode()
                }
            }
        }
    }

    /**
     * Works out Taco mode or full screen from Settings (and how the phone is held, if that
     * switch is on), and turns the screen to match. Safe to call any time, as often as needed.
     */
    fun updateScreenMode() {
        val tiltWanted = settings.autoFullSideways && settings.screenMode != "full"
        val watchTilt = started && tiltWanted
        if (watchTilt != tiltOn) {
            tiltOn = watchTilt
            runCatching { if (watchTilt) tilt.enable() else tilt.disable() }
        }
        // Switched off: forget the turn. (While a game is open we just stop watching and keep
        // the last answer, so coming back doesn't flash upright first.)
        if (!tiltWanted) { sideways = false; pendingSideways = null }
        val full = settings.screenMode == "full" || (settings.autoFullSideways && sideways)
        ScreenMode.full.value = full
        val wanted = when {
            // The first-time setup measures the Taco, so it's always upright.
            !full || !settings.setupDone -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            // Turned sideways to get here: stay sideways (either way round) until stood upright.
            settings.screenMode != "full" -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            settings.fullRotation == "upright" -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            settings.fullRotation == "turn" -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR
            else -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        if (requestedOrientation != wanted) runCatching { requestedOrientation = wanted }
    }

    override fun onDestroy() {
        runCatching { if (tiltOn) tilt.disable() }
        runCatching { unregisterReceiver(screenOff) }
        ButtonMapperState.launcherInFront = false
        ProBilling.end()
        PlayUpdater.end()
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        settings = Settings(this)
        ProBilling.init(this)
        PlayUpdater.init(this)
        if (savedInstanceState == null && settings.setupDone) {
            settings.launchCount += 1
        }
        BoxArt.init(this)
        // Read the phone's app list in the background now, so the Apps screen opens at once.
        AppCache.warmUp(this)
        Custom.init(this)
        GameNames.load(settings)
        TouchControls.load(settings)
        Feedback.load(settings)
        watcher = ControllerWatcher(this, settings)
        // Attaching the Taco while Taco Launcher is already open leaves it as it is:
        // no intro and no restart, just the Taco layout.
        // Coming back to the launcher, Android briefly shows a saved picture of the last
        // screen. Turn that off so attaching the Taco goes straight to the intro, not the menus.
        if (android.os.Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
        hidePhoneStatusBar()
        updateScreenMode()
        resetLemuroidPicks(this)
        setContent { LauncherRoot(this) }
        // Stay running while you're on another home screen, so it's never closed and restarted.
        KeepAliveService.update(this)
        // The screen turning off ends a play session (the game closes then too).
        registerReceiver(screenOff, android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_OFF))
        // Newer Android can send a Back button straight to the "back" system instead of to
        // dispatchKeyEvent. Catch it there too, so teaching B and going back always work.
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val capture = onKeyCapture
                if (capture != null) {
                    capture(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
                    capture(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
                } else onBackRequest?.invoke()
            }
        })
        val startupPermissions = buildList {
            if (settings.openOnConnect && !hasBluetoothPermission(this@MainActivity) && android.os.Build.VERSION.SDK_INT >= 31) {
                add(android.Manifest.permission.BLUETOOTH_CONNECT)
            }
            if (settings.keepRunning && android.os.Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                add(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (startupPermissions.isNotEmpty()) requestPermissions(startupPermissions.toTypedArray(), 1)
    }

    /**
     * When the launcher gets the screen back (after a game, Home, or a popup), make sure a
     * menu item has focus again. Without it, A has nothing to press.
     */
    /**
     * Hide the phone's own status bar (time, icons, battery) while Taco Launcher is open:
     * our top line already shows the clock and battery, so it was doubled. Swipe down from
     * the top edge to peek at it; it tucks away again by itself.
     */
    private fun hidePhoneStatusBar() {
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hidePhoneStatusBar()
        ButtonMapperState.launcherInFront = hasFocus
        if (hasFocus) FocusKick.kick()
    }

    override fun onStart() {
        super.onStart()
        // Decide on the intro before the first frame, so the menus never flash first.
        com.pockettaco.salsa.ui.SplashState.playIfJustAttached()
        watcher.start()
        AutoOpen.clearNote(this)
        started = true
        updateScreenMode()
    }

    override fun onResume() {
        super.onResume()
        ProBilling.onResume()
        PlayUpdater.onResume()
    }
    override fun onStop() {
        watcher.stop()
        started = false
        updateScreenMode()   // stops feeling for turns while a game is open
        super.onStop()
    }

    /** Pressing Home while already home: do nothing special, just stay. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        com.pockettaco.salsa.ui.SplashState.playIfJustAttached()
    }

    // ---- Touch controls ----

    /** True while a tapped button hint is being passed on as a button press. */
    private var pressingFromTouch = false
    /** Times of recent taps that were ignored (touch off): five quick ones turn touch back on. */
    private val blockedTaps = ArrayDeque<Long>()

    /** Touch is switched off in Settings and a controller is connected, so taps are ignored. */
    val touchBlocked: Boolean get() = !TouchControls.enabled.value && watcher.deviceName.value != null

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (touchBlocked) {
            if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
                val now = android.os.SystemClock.uptimeMillis()
                blockedTaps.addLast(now)
                while (blockedTaps.isNotEmpty() && now - blockedTaps.first() > 3000) blockedTaps.removeFirst()
                if (blockedTaps.size >= 5) {
                    blockedTaps.clear()
                    settings.touchEnabled = true; TouchControls.enabled.value = true
                    android.widget.Toast.makeText(this, "Touch controls are back on.", android.widget.Toast.LENGTH_SHORT).show()
                } else if (blockedTaps.size == 1) {
                    android.widget.Toast.makeText(this,
                        "Touch is off while a controller is connected. Tap 5 times quickly to turn it back on.",
                        android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            return true
        }
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> TouchControls.fingerDown = true
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> TouchControls.fingerDown = false
        }
        val handled = super.dispatchTouchEvent(ev)
        // Switch the hints to touch tips once the finger lifts (not on the way down, so the
        // hint you're tapping doesn't change under your finger).
        if (ev.actionMasked == android.view.MotionEvent.ACTION_UP) TouchControls.usingTouch.value = true
        return handled
    }

    /**
     * A tapped button hint: works exactly as if that Taco button was pressed and let go,
     * using the signal taught in Settings so every screen reacts the same way.
     */
    fun pressButton(button: TacoButton) {
        val (code, scan) = settings.signalFor(button)
        if (code == 0) return
        val t = android.os.SystemClock.uptimeMillis()
        pressingFromTouch = true
        try {
            for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
                dispatchKeyEvent(KeyEvent(t, t, action, code, 0, 0,
                    android.view.KeyCharacterMap.VIRTUAL_KEYBOARD, scan, 0, android.view.InputDevice.SOURCE_GAMEPAD))
            }
        } finally { pressingFromTouch = false }
    }

    /**
     * Controller buttons -> launcher actions.
     * A = select (same as tapping), B = back. A launcher must never close itself
     * on Back, so at the top level B simply does nothing.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // A real button press: the hint bar goes back to showing controller buttons.
        if (!pressingFromTouch && event.action == KeyEvent.ACTION_DOWN) TouchControls.usingTouch.value = false
        onKeyCapture?.let { it(event); return true }
        if (event.action == KeyEvent.ACTION_DOWN) {
            lastButton.value = "${buttonName(event.keyCode)} (code ${event.keyCode}, scan ${event.scanCode})"
        }
        // Whatever codes the controller sends, use the buttons taught in Settings.
        val button = settings.buttonFor(event)
        if (button != null && button == settings.favoriteButton && button != TacoButton.A && button != TacoButton.B) {
            onFavoriteButton?.let { hook ->
                if (event.action == KeyEvent.ACTION_UP) hook()
                return true
            }
        }
        if ((button == TacoButton.L || button == TacoButton.R) && onShoulder != null) {
            // Held down, it keeps jumping.
            if (event.action == KeyEvent.ACTION_DOWN) onShoulder?.invoke(if (button == TacoButton.L) -1 else 1)
            return true
        }
        val code = when (button) {
            TacoButton.B -> KeyEvent.KEYCODE_BUTTON_B
            TacoButton.A -> KeyEvent.KEYCODE_BUTTON_A
            TacoButton.START -> KeyEvent.KEYCODE_BUTTON_START
            TacoButton.SELECT -> KeyEvent.KEYCODE_BUTTON_SELECT
            TacoButton.HOME -> KeyEvent.KEYCODE_UNKNOWN   // Home does nothing in the menus
            else -> if (event.keyCode == KeyEvent.KEYCODE_BUTTON_A || event.keyCode == KeyEvent.KEYCODE_BUTTON_B)
                KeyEvent.KEYCODE_UNKNOWN else event.keyCode
        }
        when (code) {
            KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_MENU -> {
                val hook = if (code == KeyEvent.KEYCODE_BUTTON_SELECT) onSelectButton else onStartButton
                if (hook != null) {
                    if (event.action == KeyEvent.ACTION_UP) hook()
                    return true
                }
            }
            KeyEvent.KEYCODE_UNKNOWN -> return true
            KeyEvent.KEYCODE_BUTTON_A -> {
                // Keep the controller's details on the event; just make it a "press".
                val handled = super.dispatchKeyEvent(KeyEvent(
                    event.downTime, event.eventTime, event.action, KeyEvent.KEYCODE_DPAD_CENTER,
                    event.repeatCount, event.metaState, event.deviceId, event.scanCode, event.flags, event.source,
                ))
                // Nothing focused, so nothing was pressed: put focus back on the menu.
                if (!handled && event.action == KeyEvent.ACTION_UP) FocusKick.kick()
                return true
            }
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                if (event.action == KeyEvent.ACTION_UP && onBackRequest?.invoke() == true) {
                    Feedback.back(window?.decorView)
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }
}

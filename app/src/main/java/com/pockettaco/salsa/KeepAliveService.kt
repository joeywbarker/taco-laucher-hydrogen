package com.pockettaco.salsa

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.input.InputManager
import android.os.Build
import android.os.IBinder
import android.view.InputDevice

/**
 * Keeps Taco Launcher running while you're on another home screen (like Samsung's One UI)
 * or in another app, so it's still where you left it when you come back.
 *
 * Android (and Samsung especially) closes apps in the background to save memory. An app
 * with a small "running" note in the notification shade is left alone. The note is silent
 * and tapping it opens Taco Launcher. Settings > Launcher Look & Controls can turn this off.
 */
class KeepAliveService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * Watches for the Taco showing up as a controller, so "Open when Taco connects" works even
     * without the Bluetooth "Nearby devices" permission, and when Bluetooth's own signal is missed.
     */
    private var input: InputManager? = null
    private val tacoIds = mutableSetOf<Int>()
    private val tacoListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = check(deviceId)
        override fun onInputDeviceChanged(deviceId: Int) = check(deviceId)
        override fun onInputDeviceRemoved(deviceId: Int) { tacoIds.remove(deviceId) }
    }

    private fun check(deviceId: Int) {
        val device = InputDevice.getDevice(deviceId) ?: return
        if (!isTacoDevice(device, Settings(this))) return
        val wasThere = tacoIds.isNotEmpty()
        if (!tacoIds.add(deviceId) || wasThere) return
        AutoOpen.tacoConnected(this)
    }

    private fun startWatching() {
        if (input != null) return
        val im = getSystemService(InputManager::class.java) ?: return
        input = im
        // Whatever is already connected doesn't count as "just connected".
        val settings = Settings(this)
        InputDevice.getDeviceIds().forEach { id ->
            InputDevice.getDevice(id)?.let { if (isTacoDevice(it, settings)) tacoIds.add(id) }
        }
        im.registerInputDeviceListener(tacoListener, null)
    }

    override fun onDestroy() {
        runCatching { input?.unregisterInputDeviceListener(tacoListener) }
        input = null
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings(this).keepRunning) { stopSelf(); return START_NOT_STICKY }
        val ok = runCatching {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(ID, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else startForeground(ID, note())
        }.isSuccess
        if (!ok) { stopSelf(); return START_NOT_STICKY }
        runCatching { startWatching() }
        return START_STICKY
    }

    private fun note(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Keep Taco Launcher running", NotificationManager.IMPORTANCE_MIN).apply {
                    description = "A quiet note that stops Android from closing Taco Launcher in the background."
                    setShowBadge(false)
                }
            )
        }
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.mipmap.ic_taco)
            .setContentTitle("Taco Launcher is ready")
            .setContentText("Kept open in the background. Tap to open.")
            .setContentIntent(open)
            .setOngoing(true)
            .setShowWhen(false)
            .build()
    }

    companion object {
        private const val CHANNEL = "keep_running"
        private const val ID = 7

        /** Starts or stops the keep-running note to match Settings. Safe to call any time. */
        fun update(context: Context) {
            val intent = Intent(context, KeepAliveService::class.java)
            if (Settings(context).keepRunning) {
                runCatching { context.startForegroundService(intent) }
            } else {
                runCatching { context.stopService(intent) }
            }
        }
    }
}

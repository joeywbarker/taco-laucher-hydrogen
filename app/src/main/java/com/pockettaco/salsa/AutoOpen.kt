package com.pockettaco.salsa

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock

/**
 * "Open Taco Launcher when Taco connects". Two things can notice the Taco: the Bluetooth
 * receiver (needs "Nearby devices") and the keep-running service watching controllers
 * (needs nothing). Both come here, so the rules live in one place.
 */
object AutoOpen {
    private const val CHANNEL = "taco_connected"
    private const val NOTE_ID = 8
    @Volatile private var lastOpen = 0L

    fun tacoConnected(context: Context) {
        val app = context.applicationContext
        val settings = Settings(app)
        if (!settings.openOnConnect) return
        // Already on screen: leave everything as it is.
        if (ButtonMapperState.launcherInFront) return
        // A game is really in front: don't pull you out of it.
        if (gameInFront()) return
        // Bluetooth and the controller list both report the same clip-on; open once.
        val now = SystemClock.elapsedRealtime()
        if (now - lastOpen < 4000) return
        lastOpen = now

        val open = Intent(app, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (canAppearOnTop(app)) {
            runCatching { app.startActivity(open) }.onFailure { tapToOpenNote(app, open) }
        } else {
            // Android won't let an app open itself without "Appear on top", so offer a
            // one-tap note instead of doing nothing.
            tapToOpenNote(app, open)
        }
    }

    /**
     * The "game open" flag can be left on after a game ends in a way we don't see (screen off,
     * Recents, a crash). When the button helper is on it knows the real app in front, so trust that.
     */
    private fun gameInFront(): Boolean {
        if (!ButtonMapperState.gameOpen) return false
        val front = ButtonMapperState.frontApp ?: return true
        val game = ButtonMapperState.gamePkg ?: return true
        if (front == game) return true
        ButtonMapperState.gameOpen = false
        return false
    }

    /** Taco Launcher is on screen now, so the tap-to-open note isn't needed. */
    fun clearNote(context: Context) {
        runCatching { context.getSystemService(NotificationManager::class.java).cancel(NOTE_ID) }
    }

    private fun tapToOpenNote(context: Context, open: Intent) {
        runCatching {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL, "Taco connected", NotificationManager.IMPORTANCE_HIGH).apply {
                        description = "Shown when the Pocket Taco connects and Android won't let Taco Launcher open by itself."
                    }
                )
            }
            val pi = PendingIntent.getActivity(context, 1, open,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            nm.notify(NOTE_ID, Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.mipmap.ic_taco)
                .setContentTitle("Pocket Taco connected")
                .setContentText("Tap to open Taco Launcher. To skip this step, allow \"Appear on top\" in Settings.")
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setTimeoutAfter(60_000)
                .build())
        }
    }
}

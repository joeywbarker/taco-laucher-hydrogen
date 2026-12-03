package com.pockettaco.salsa

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable

data class AppEntry(val label: String, val pkg: String, val icon: Drawable)

/** Every app with a home-screen icon, alphabetical. Used by the normal layout. */
fun loadApps(context: Context): List<AppEntry> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .filter { it.activityInfo.packageName != context.packageName }
        .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.loadIcon(pm)) }
        .distinctBy { it.pkg }
        .sortedBy { it.label.lowercase() }
}

/**
 * The phone's app list, kept between visits. Reading every app's name and icon takes several
 * seconds on a phone with lots of apps, so it's read in the background (when Taco Launcher
 * starts, and again each time the Apps screen opens) and the screen shows the last list at once.
 */
object AppCache {
    @Volatile var apps: List<AppEntry>? = null
        private set

    /** Reads the list again. Slow: call off the main thread. */
    fun refresh(context: Context): List<AppEntry> =
        loadApps(context.applicationContext).also { apps = it }

    fun warmUp(context: Context) {
        if (apps != null) return
        val app = context.applicationContext
        Thread { runCatching { refresh(app) } }.apply { priority = Thread.MIN_PRIORITY }.start()
    }
}

fun openApp(context: Context, pkg: String) {
    context.packageManager.getLaunchIntentForPackage(pkg)?.let {
        context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/**
 * Opens any app (browser, music, settings...) from the Taco menu. While the Taco is on it opens
 * as a pop-up window filling the screen above the Taco Line; phones that don't allow pop-up
 * windows open it full screen instead.
 */
fun openAppAboveTaco(activity: MainActivity, pkg: String) {
    activity.packageManager.getLaunchIntentForPackage(pkg)?.let { openSystemScreen(activity, it) }
}

/**
 * Whether this phone lets apps open in a pop-up window, which is how Taco Launcher keeps
 * other apps above the Taco Line. Samsung phones do; most others need Android's
 * "Enable freeform windows" switch (Developer options) turned on once.
 */
fun canUsePopupWindows(context: android.content.Context): Boolean {
    if (android.os.Build.MANUFACTURER.equals("samsung", ignoreCase = true)) return true
    if (context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT)) return true
    return runCatching {
        android.provider.Settings.Global.getInt(context.contentResolver, "enable_freeform_support", 0) != 0
    }.getOrDefault(false)
}

/** Plain-words steps for phones that need the pop-up window switch turned on. */
const val POPUP_WINDOWS_HOWTO =
    "This phone needs one switch turned on so apps can open above the Taco instead of full screen. " +
        "Do this once, before clipping the Taco on: Settings → About phone → tap \"Build number\" 7 times. " +
        "Then in Developer options turn on \"Enable freeform windows\" and \"Force activities to be resizable\", " +
        "and restart the phone."

/** Opens Developer options, or About phone if Developer options isn't switched on yet. */
fun openPopupWindowsSetting(activity: MainActivity) {
    val dev = Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
    val about = Intent(android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS)
    val devOn = runCatching {
        android.provider.Settings.Global.getInt(activity.contentResolver,
            android.provider.Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) != 0
    }.getOrDefault(false)
    openSystemScreen(activity, if (devOn) dev else about)
}

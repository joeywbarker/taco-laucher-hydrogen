package com.pockettaco.salsa

import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability

/**
 * Checks for and applies Google Play updates via the official Play In-App Updates API.
 */
object PlayUpdater {
    var checking by mutableStateOf(false)
        private set
    var updateAvailable by mutableStateOf(false)
        private set
    var availableVersionCode by mutableStateOf<Int?>(null)
        private set
    var downloading by mutableStateOf(false)
        private set
    var downloadProgress by mutableStateOf<Float?>(null)
        private set
    var readyToInstall by mutableStateOf(false)
        private set
    var statusMessage by mutableStateOf<String?>(null)
        private set

    private var manager: AppUpdateManager? = null
    private var launcher: ActivityResultLauncher<IntentSenderRequest>? = null
    private var latestInfo: AppUpdateInfo? = null
    private var listenerRegistered = false

    private val installListener = InstallStateUpdatedListener { state ->
        when (state.installStatus()) {
            InstallStatus.DOWNLOADING -> {
                downloading = true
                readyToInstall = false
                val total = state.totalBytesToDownload()
                downloadProgress = if (total > 0L) {
                    (state.bytesDownloaded().toFloat() / total.toFloat()).coerceIn(0f, 1f)
                } else null
                statusMessage = "Downloading update from Google Play…"
            }
            InstallStatus.DOWNLOADED -> {
                downloading = false
                downloadProgress = 1f
                readyToInstall = true
                statusMessage = "Update downloaded and ready to install."
            }
            InstallStatus.INSTALLED -> {
                downloading = false
                readyToInstall = false
                updateAvailable = false
                statusMessage = "✓ Update installed."
            }
            InstallStatus.FAILED, InstallStatus.CANCELED -> {
                downloading = false
                downloadProgress = null
                if (state.installStatus() == InstallStatus.FAILED) {
                    statusMessage = "Google Play update failed (error ${state.installErrorCode()})."
                }
            }
            else -> Unit
        }
    }

    fun init(activity: ComponentActivity) {
        if (manager == null) {
            manager = AppUpdateManagerFactory.create(activity.applicationContext)
        }
        launcher = activity.registerForActivityResult(
            ActivityResultContracts.StartIntentSenderForResult()
        ) { result ->
            if (result.resultCode != Activity.RESULT_OK) {
                downloading = false
                if (result.resultCode == Activity.RESULT_CANCELED) {
                    statusMessage = "Update canceled."
                } else {
                    statusMessage = "Google Play update could not start."
                }
            }
        }
        if (!listenerRegistered) {
            manager?.registerListener(installListener)
            listenerRegistered = true
        }
        checkForUpdates(userTriggered = false)
    }

    fun onResume() {
        val m = manager ?: return
        m.appUpdateInfo.addOnSuccessListener { info ->
            latestInfo = info
            when {
                info.installStatus() == InstallStatus.DOWNLOADED -> {
                    downloading = false
                    readyToInstall = true
                    statusMessage = "Update downloaded and ready to install."
                }
                info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS -> {
                    val l = launcher ?: return@addOnSuccessListener
                    runCatching {
                        m.startUpdateFlowForResult(
                            info,
                            l,
                            AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build()
                        )
                    }
                }
            }
        }
    }

    fun end() {
        if (listenerRegistered) {
            runCatching { manager?.unregisterListener(installListener) }
            listenerRegistered = false
        }
        launcher = null
        latestInfo = null
    }

    fun checkForUpdates(userTriggered: Boolean) {
        val m = manager ?: return
        checking = true
        if (userTriggered) statusMessage = "Checking Google Play for updates…"
        m.appUpdateInfo
            .addOnSuccessListener { info ->
                checking = false
                latestInfo = info
                if (info.installStatus() == InstallStatus.DOWNLOADED) {
                    downloading = false
                    readyToInstall = true
                    updateAvailable = true
                    availableVersionCode = info.availableVersionCode()
                    statusMessage = "Update downloaded and ready to install."
                    return@addOnSuccessListener
                }
                if (info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE) {
                    updateAvailable = true
                    availableVersionCode = info.availableVersionCode()
                    if (userTriggered) {
                        startUpdateWith(info)
                    } else {
                        statusMessage = "A new update is available on Google Play."
                    }
                } else {
                    updateAvailable = false
                    availableVersionCode = null
                    if (userTriggered) {
                        statusMessage = "✓ You're already on the latest version."
                    }
                }
            }
            .addOnFailureListener {
                checking = false
                if (userTriggered) {
                    statusMessage = "Could not check Google Play for updates (this build may not be installed from Google Play yet)."
                }
            }
    }

    fun startUpdate() {
        val info = latestInfo
        if (info != null && info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE) {
            startUpdateWith(info)
        } else {
            checkForUpdates(userTriggered = true)
        }
    }

    fun completeUpdate() {
        runCatching { manager?.completeUpdate() }
    }

    private fun startUpdateWith(info: AppUpdateInfo) {
        val m = manager ?: return
        val l = launcher ?: return
        val type = when {
            info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) -> AppUpdateType.FLEXIBLE
            info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> AppUpdateType.IMMEDIATE
            else -> {
                statusMessage = "An update is listed, but Google Play can't install it on this device."
                return
            }
        }
        val started = runCatching {
            m.startUpdateFlowForResult(info, l, AppUpdateOptions.newBuilder(type).build())
        }.getOrDefault(false)
        if (!started) {
            statusMessage = "Could not open the Google Play update prompt."
        }
    }
}

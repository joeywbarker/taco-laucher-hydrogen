package com.pockettaco.salsa.ui

import android.net.Uri
import androidx.activity.result.ActivityResultLauncher
import com.pockettaco.salsa.ButtonMapperState

/**
 * Opens Android's folder picker. While it's open, the button helper shows a "Use this folder" bar
 * above the Taco Line (the picker's own button is under the Taco), and Start presses it too.
 */
fun ActivityResultLauncher<Uri?>.launchFolderPicker(start: Uri? = null) {
    ButtonMapperState.pickingFolder = true
    runCatching { launch(start) }.onFailure { ButtonMapperState.pickingFolder = false }
}

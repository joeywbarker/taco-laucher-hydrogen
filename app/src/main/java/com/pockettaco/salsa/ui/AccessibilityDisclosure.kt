package com.pockettaco.salsa.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pockettaco.salsa.FocusKick
import com.pockettaco.salsa.MainActivity
import com.pockettaco.salsa.ScreenMode

/**
 * Google Play Prominent Disclosure shown before sending the user to Android's Accessibility
 * settings for Taco Launcher's optional button helper. Controller-navigable (D-pad + A/B).
 */
@Composable
fun AccessibilityDisclosureDialog(
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
) {
    val acceptFocus = remember { FocusRequester() }
    LaunchedEffect(FocusKick.count.intValue) {
        withFrameNanos { }
        runCatching { acceptFocus.requestFocus() }
    }
    // A Dialog is its own full-screen window, so it ignores the launcher's Taco padding and
    // centres itself on the whole screen: the bottom of it ended up under the Pocket Taco.
    // Draw it edge to edge ourselves and keep it inside the part of the screen above the Taco Line.
    val activity = LocalContext.current as? MainActivity
    val tacoOn = activity?.watcher?.connected?.collectAsState()?.value ?: false
    val covered = if (activity != null && tacoOn && !ScreenMode.full.value) activity.settings.coveredFraction else 0f
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BackHandler(onBack = onDismiss)
        val shape = RoundedCornerShape(20.dp)
        BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding()) {
        Box(
            Modifier.fillMaxSize().padding(bottom = maxHeight * covered).padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
        Column(
            Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .background(Color(0xFF1C1A2B), shape)
                .border(1.dp, Color(0x44FFFFFF), shape)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Accessibility permission disclosure",
                color = Color(0xFFFFD25A),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "Taco Launcher uses Android's optional Accessibility service (\"Taco Launcher buttons\") to:",
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "• Detect game controller button presses while you are in another app or emulator, so shortcut " +
                    "combos (such as Exit game, Emulator menu, Home, Back, Volume, and Screenshot) work everywhere.\n" +
                    "• Detect when Android's folder picker is open from Taco Launcher, so it can show a \"Use this folder\" " +
                    "button above the Pocket Taco.",
                color = Color(0xFFDDDDE6),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "What it does not do: It does not read text you type, capture personal screen contents, or store or " +
                    "send any data off your phone. You can turn it off at any time in phone Settings → Accessibility.",
                color = Color(0xFFAAAAAA),
                style = MaterialTheme.typography.bodySmall,
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).focusRing(),
                ) {
                    Text("Not now")
                }
                Button(
                    onClick = onAccept,
                    modifier = Modifier.weight(1f).focusRequester(acceptFocus).focusRing(),
                ) {
                    Text("Continue")
                }
            }
        }
        }
        }
    }
}

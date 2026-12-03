package com.pockettaco.salsa.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.pockettaco.salsa.Feedback
import com.pockettaco.salsa.FocusKick
import com.pockettaco.salsa.MainActivity
import com.pockettaco.salsa.ProBilling

/**
 * Controller-friendly Google Play Billing upgrade dialog for Taco Pro.
 * When [askOnceInvite] is true, dismissal copy makes clear it never asks again.
 */
@Composable
fun TacoProDialog(
    activity: MainActivity,
    askOnceInvite: Boolean = false,
    onDismiss: () -> Unit,
) {
    val view = LocalView.current
    val upgradeFocus = remember { FocusRequester() }
    LaunchedEffect(FocusKick.count.intValue) {
        withFrameNanos { }
        runCatching { upgradeFocus.requestFocus() }
    }
    LaunchedEffect(Unit) {
        ProBilling.clearStatus()
    }
    LaunchedEffect(ProBilling.isPro) {
        if (ProBilling.isPro && askOnceInvite) {
            onDismiss()
        }
    }

    val price = ProBilling.priceLabel
    val busy = ProBilling.busy
    val status = ProBilling.statusMessage

    Dialog(onDismissRequest = {
        Feedback.back(view)
        onDismiss()
    }) {
        BackHandler {
            Feedback.back(view)
            onDismiss()
        }
        val shape = RoundedCornerShape(20.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .background(Color(0xFF1C1A2B), shape)
                .border(1.dp, Color(0x55FFD25A), shape)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "★ Taco Pro",
                    color = Color(0xFFFFD25A),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    if (price != null) "$price · One-time" else "One-time upgrade",
                    color = Color(0xFF1A1200),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(Color(0xFFFFD25A), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            Text(
                "Taco Launcher stays free with zero ads forever. Unlock Taco Pro once to support indie " +
                    "development and add extra customization:",
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0x16FFFFFF), RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("• 4 animated backdrops (Famicom, CRT Neon, Atomic, Emerald)",
                    color = Color(0xFFEAEAF4), style = MaterialTheme.typography.bodySmall)
                Text("• 3 retro UI sound packs (8-Bit Pulse, Handheld Chime, Soft Cartridge)",
                    color = Color(0xFFEAEAF4), style = MaterialTheme.typography.bodySmall)
                Text("• Optional gold PRO badge in the top status bar",
                    color = Color(0xFFEAEAF4), style = MaterialTheme.typography.bodySmall)
            }
            if (status != null) {
                Text(
                    status,
                    color = if (ProBilling.isPro) Color(0xFF4CFF9A) else Color(0xFFFFC107),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (!ProBilling.isPro) {
                Button(
                    onClick = {
                        Feedback.confirm(view)
                        ProBilling.launchUpgrade(activity)
                    },
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .focusRequester(upgradeFocus)
                        .focusRing()
                        .testTag("taco_pro_upgrade_button"),
                ) {
                    Text(
                        when {
                            busy -> "Connecting to Google Play…"
                            price != null -> "Upgrade to Taco Pro ($price)"
                            else -> "Upgrade to Taco Pro"
                        },
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        Feedback.tick(view)
                        ProBilling.restorePurchases()
                    },
                    enabled = !busy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .focusRing()
                        .testTag("taco_pro_restore_button"),
                ) {
                    Text("Restore", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        Feedback.back(view)
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = 48.dp)
                        .then(if (ProBilling.isPro) Modifier.focusRequester(upgradeFocus) else Modifier)
                        .focusRing()
                        .testTag("taco_pro_dismiss_button"),
                ) {
                    Text(if (askOnceInvite) "Not now (don't ask again)" else "Close", maxLines = 1)
                }
            }
        }
    }
}

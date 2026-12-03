package com.pockettaco.salsa.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockettaco.salsa.currentAppIcon
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * When the intro should play: on a fresh start, and each time the Taco is attached.
 * Each new play bumps [request]; the screen shows the splash until it has played that one.
 */
object SplashState {
    val request = androidx.compose.runtime.mutableIntStateOf(1)
    /** When the Taco's Bluetooth last connected (set even while the launcher is in the background). */
    @Volatile var attachedAt = 0L
    /** The last request that finished playing (kept if the screen is rebuilt). */
    var played = 0

    fun play() {
        attachedAt = 0L
        // Already waiting to play (or playing): don't start it over.
        if (request.intValue == played) request.intValue++
    }

    /** The launcher just came to the front: play the intro if the Taco was attached a moment ago. */
    fun playIfJustAttached() {
        val at = attachedAt
        if (at != 0L && android.os.SystemClock.elapsedRealtime() - at < 8000) {
            attachedAt = 0L
            play()
        }
    }
}

/**
 * A short intro when Taco Launcher starts: radial golden halo + icon pop-in, title + tagline
 * slide in, a small credit at the bottom, then everything fades out (about two seconds).
 * Tap to skip.
 */
@Composable
fun Splash(onReveal: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val icon = remember { currentAppIcon(context).preview }
    val glowScale = remember { Animatable(0.4f) }
    val glowAlpha = remember { Animatable(0f) }
    val iconAlpha = remember { Animatable(0f) }
    val iconScale = remember { Animatable(0.6f) }
    val nameAlpha = remember { Animatable(0f) }
    val nameShift = remember { Animatable(12f) }
    val creditAlpha = remember { Animatable(0f) }
    val all = remember { Animatable(1f) }
    val done by rememberUpdatedState(onDone)
    val reveal by rememberUpdatedState(onReveal)

    LaunchedEffect(Unit) {
        launch { glowAlpha.animateTo(1f, tween(550)) }
        launch { glowScale.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
        launch { iconAlpha.animateTo(1f, tween(450)) }
        launch { iconScale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow)) }
        delay(320)
        launch { nameAlpha.animateTo(1f, tween(500)) }
        launch { nameShift.animateTo(0f, tween(500, easing = FastOutSlowInEasing)) }
        delay(330)
        creditAlpha.animateTo(1f, tween(400))
        delay(700)
        reveal()   // the menus start zooming in while this fades out
        all.animateTo(0f, tween(450))
        done()
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = all.value }
            .background(Brush.verticalGradient(listOf(Color(0xFF1B1550), Color(0xFF0A0820))))
            .clickable(remember { MutableInteractionSource() }, indication = null) { done() },
    ) {
        // Subtle radial golden ambient halo behind the hero emblem.
        Canvas(
            Modifier
                .size(280.dp)
                .align(Alignment.Center)
                .graphicsLayer {
                    alpha = glowAlpha.value * 0.55f
                    scaleX = glowScale.value
                    scaleY = glowScale.value
                },
        ) {
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0xFFFFD25A).copy(alpha = 0.45f), Color(0xFF8E7CFF).copy(alpha = 0.16f), Color.Transparent),
                ),
            )
        }
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(124.dp)
                    .graphicsLayer { alpha = iconAlpha.value; scaleX = iconScale.value; scaleY = iconScale.value }
                    .shadow(24.dp, RoundedCornerShape(30.dp), ambientColor = Color(0xFFFFD25A), spotColor = Color(0xFFFFD25A))
                    .clip(RoundedCornerShape(30.dp))
                    .border(2.dp, Color(0xFFFFD25A).copy(alpha = 0.45f), RoundedCornerShape(30.dp))
                    .background(Color(0xFF1B1550)),
            ) {
                Image(painterResource(icon), contentDescription = "Taco Launcher", modifier = Modifier.fillMaxSize())
            }
            Spacer(Modifier.height(18.dp))
            Text(
                "TACO LAUNCHER",
                color = Color(0xFFFFD25A), fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = 4.sp,
                modifier = Modifier.graphicsLayer { alpha = nameAlpha.value; translationY = nameShift.value * density },
            )
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .graphicsLayer { alpha = nameAlpha.value * 0.9f; translationY = nameShift.value * density }
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color(0xFFFFD25A).copy(alpha = 0.35f), RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text(
                    "YOUR RETRO HANDHELD HOME",
                    color = Color(0xFFEDE6D8),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp,
                )
            }
        }
        // The credit: small and quiet at the bottom.
        // The splash sits in the area above the Taco, so this stays visible.
        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp, start = 24.dp, end = 24.dp)
                .graphicsLayer { alpha = creditAlpha.value },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("by Joey Wayne Erickson", color = Color.White.copy(alpha = 0.45f), fontSize = 11.sp, letterSpacing = 1.sp)
            Spacer(Modifier.height(4.dp))
            Text(
                "Fan-made and unofficial. Product names are used only to describe compatibility. See About for details.",
                color = Color.White.copy(alpha = 0.28f), fontSize = 9.sp, lineHeight = 12.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

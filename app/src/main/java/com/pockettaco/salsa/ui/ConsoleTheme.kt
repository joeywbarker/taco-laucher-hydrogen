package com.pockettaco.salsa.ui

import android.content.Context
import android.os.BatteryManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Each system gets its own pair of colours for its bubble and cards. */
data class SystemLook(val short: String, val top: Color, val bottom: Color)

val SYSTEM_LOOKS = mapOf(
    "gba" to SystemLook("GBA", Color(0xFF8E7CFF), Color(0xFF4B2FD6)),
    "gbc" to SystemLook("GBC", Color(0xFFFFD25A), Color(0xFFE8892B)),
    "gb" to SystemLook("GB", Color(0xFFB8D86B), Color(0xFF5E8C31)),
    "nes" to SystemLook("NES", Color(0xFFFF6B6B), Color(0xFFB3202A)),
    "snes" to SystemLook("SNES", Color(0xFFB9A7FF), Color(0xFF6A4FC8)),
    "genesis" to SystemLook("GEN", Color(0xFF5AA9FF), Color(0xFF1F4FB8)),
    "sms" to SystemLook("SMS", Color(0xFFFF8A65), Color(0xFFC2410C)),
    "gg" to SystemLook("GG", Color(0xFF4DD0B0), Color(0xFF0F7C6A)),
    "pce" to SystemLook("PCE", Color(0xFFFF7AC6), Color(0xFFB0247A)),
    "ngp" to SystemLook("NGP", Color(0xFF7FD3FF), Color(0xFF2A7FB8)),
    "nds" to SystemLook("DS", Color(0xFFE0E6F0), Color(0xFF8792A8)),
    "n64" to SystemLook("N64", Color(0xFF6EE7A0), Color(0xFF1F8A4C)),
    "psx" to SystemLook("PS1", Color(0xFFC9CED8), Color(0xFF5B6273)),
    "psp" to SystemLook("PSP", Color(0xFF6C7CFF), Color(0xFF1E2A8A)),
    "dreamcast" to SystemLook("DC", Color(0xFFFF9A5C), Color(0xFFD9481E)),
    "saturn" to SystemLook("SAT", Color(0xFF9FA8C0), Color(0xFF3B4257)),
    "segacd" to SystemLook("SCD", Color(0xFF64B5F6), Color(0xFF1A3D8F)),
    "sega32x" to SystemLook("32X", Color(0xFFFFB74D), Color(0xFFB3261E)),
    "sg1000" to SystemLook("SG", Color(0xFFE57373), Color(0xFF7B1F1F)),
    "ps2" to SystemLook("PS2", Color(0xFF5C7CFA), Color(0xFF14286B)),
    "gc" to SystemLook("GC", Color(0xFFA78BFA), Color(0xFF4C1D95)),
    "wii" to SystemLook("Wii", Color(0xFFF1F5F9), Color(0xFF94A3B8)),
    "3ds" to SystemLook("3DS", Color(0xFFFF8A8A), Color(0xFFB91C1C)),
    "ps3" to SystemLook("PS3", Color(0xFF9CA3AF), Color(0xFF111827)),
    "xbox" to SystemLook("XBOX", Color(0xFF7CDA3C), Color(0xFF1B3A0A)),
    "x360" to SystemLook("360", Color(0xFFB4E05A), Color(0xFF3F4A2A)),
    "wiiu" to SystemLook("WiiU", Color(0xFF38BDF8), Color(0xFF0C4A6E)),
    "switch" to SystemLook("NSW", Color(0xFFFF5A5A), Color(0xFF1E3A8A)),
    "switch2" to SystemLook("NS2", Color(0xFF60A5FA), Color(0xFF7F1D1D)),
    "vita" to SystemLook("VITA", Color(0xFF93C5FD), Color(0xFF1E293B)),
    "fds" to SystemLook("FDS", Color(0xFFFFD54F), Color(0xFFB45309)),
    "virtualboy" to SystemLook("VB", Color(0xFFFF5252), Color(0xFF6B0000)),
    "pokemini" to SystemLook("MINI", Color(0xFFFFEB3B), Color(0xFF1E88E5)),
    "pcecd" to SystemLook("PCD", Color(0xFFF48FB1), Color(0xFF880E4F)),
    "ws" to SystemLook("WS", Color(0xFFB0BEC5), Color(0xFF455A64)),
    "wsc" to SystemLook("WSC", Color(0xFF80DEEA), Color(0xFF00838F)),
    "neogeo" to SystemLook("NEO", Color(0xFFFFD700), Color(0xFF8B0000)),
    "arcade" to SystemLook("ARC", Color(0xFFFF6E40), Color(0xFF4A148C)),
    "atari2600" to SystemLook("2600", Color(0xFFD7A86E), Color(0xFF5D3A1A)),
    "atari5200" to SystemLook("5200", Color(0xFFBDBDBD), Color(0xFF424242)),
    "atari7800" to SystemLook("7800", Color(0xFFEF9A9A), Color(0xFF424242)),
    "lynx" to SystemLook("LNX", Color(0xFFFFCC80), Color(0xFFE65100)),
    "jaguar" to SystemLook("JAG", Color(0xFFEF5350), Color(0xFF212121)),
    "colecovision" to SystemLook("CV", Color(0xFF90A4AE), Color(0xFF263238)),
    "intellivision" to SystemLook("INTV", Color(0xFFC5A572), Color(0xFF4E342E)),
    "msx" to SystemLook("MSX", Color(0xFF81D4FA), Color(0xFF01579B)),
    "c64" to SystemLook("C64", Color(0xFFA1887F), Color(0xFF3E2723)),
    "3do" to SystemLook("3DO", Color(0xFFFFD54F), Color(0xFF212121)),
    "gw" to SystemLook("G&W", Color(0xFFFFB74D), Color(0xFF8D6E63)),
)
val EMULATORS_LOOK = SystemLook("EMU", Color(0xFF3DDCFF), Color(0xFF0A6E9E))
val APPS_LOOK = SystemLook("APPS", Color(0xFF3DDCFF), Color(0xFF0A6E9E))
val SETTINGS_LOOK = SystemLook("⚙", Color(0xFF9AA3B5), Color(0xFF3C4354))

fun lookFor(id: String): SystemLook {
    val base = SYSTEM_LOOKS[id] ?: SystemLook(id.uppercase(), Color(0xFF888888), Color(0xFF444444))
    val pick = com.pockettaco.salsa.Custom.colorIndex(id)
    val colors = com.pockettaco.salsa.ICON_COLORS.getOrNull(pick)?.second ?: return base
    return base.copy(top = colors.first, bottom = colors.second)
}

val TextBright = Color(0xFFF4F6FF)
val TextDim = Color(0xFFB4BCD6)

/**
 * Slowly drifting coloured light behind everything. Drawn in code, so it costs
 * nothing to download and looks smooth at any screen size.
 */
@Composable
fun ConsoleBackground(accent: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val t by rememberInfiniteTransition(label = "bg").animateFloat(
        0f, 1f, infiniteRepeatable(tween(18000, easing = LinearEasing), RepeatMode.Reverse), label = "t"
    )
    val glow by animateColorAsState(accent, tween(600), label = "accent")
    val choice = com.pockettaco.salsa.Custom.background
    val picture = if (choice < 0) com.pockettaco.salsa.Custom.backgroundImage() else null
    val rawBackdrop = com.pockettaco.salsa.BACKDROPS.getOrElse(choice) { com.pockettaco.salsa.BACKDROPS[0] }
    val backdrop = if (rawBackdrop.pro && !com.pockettaco.salsa.ProBilling.isPro) com.pockettaco.salsa.BACKDROPS[0] else rawBackdrop
    Box(modifier) {
        // Themes with their own colours draw their own background (Black & Gold: plain near-black).
        if (goldLook) ThemeBackdrop(com.pockettaco.salsa.Custom.theme, Modifier.matchParentSize())
        else if (picture != null) {
            androidx.compose.foundation.Image(picture, contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.matchParentSize())
            // Darken it a little so text stays readable.
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.4f)))
        } else Canvas(Modifier.matchParentSize()) {
            drawRect(Brush.verticalGradient(listOf(backdrop.top, backdrop.bottom)))
            val w = size.width; val h = size.height
            drawCircle(
                Brush.radialGradient(listOf(glow.copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(w * (0.15f + 0.5f * t), h * 0.15f), radius = w * 0.7f),
                radius = w * 0.7f, center = Offset(w * (0.15f + 0.5f * t), h * 0.15f),
            )
            drawCircle(
                Brush.radialGradient(listOf(backdrop.glow.copy(alpha = 0.35f), Color.Transparent),
                    center = Offset(w * (0.9f - 0.4f * t), h * 0.85f), radius = w * 0.6f),
                radius = w * 0.6f, center = Offset(w * (0.9f - 0.4f * t), h * 0.85f),
            )
            // Faint diagonal light streaks.
            for (i in 0..4) {
                val x = w * (i / 4f) + w * 0.2f * t
                drawLine(Color.White.copy(alpha = 0.035f), Offset(x, 0f), Offset(x - w * 0.5f, h), strokeWidth = w * 0.04f)
            }
        }
        content()
    }
}

/** Clock, battery and controller status along the top. */
@Composable
fun StatusBar(context: Context, tacoName: String?, modifier: Modifier = Modifier) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(15_000) } }
    val battery = remember(now) {
        context.getSystemService(BatteryManager::class.java)
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
    }
    // This line sits in the phone's own top strip (where its clock used to be). If the camera
    // hole is in the middle of that strip, the title splits around it: "🌮 TACO" | "LAUNCHER".
    val density = androidx.compose.ui.platform.LocalDensity.current
    val view = androidx.compose.ui.platform.LocalView.current
    val cutTop = WindowInsets.displayCutout.getTop(density)
    val hole = remember(cutTop, view.width) {
        view.rootWindowInsets?.displayCutout?.boundingRectTop?.takeIf { !it.isEmpty }
    }
    val barH = with(density) { maxOf(cutTop.toDp(), 28.dp) }
    val status = if (tacoName != null) "Controller ready" else "No controller"
    @Composable fun dot(font: Float = 12f) {
        Box(Modifier.size(8.dp).background(
            if (tacoName != null) Color(0xFF4CFF9A) else Color(0xFF59607A), CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(status, color = TextDim, fontSize = with(density) { font.dp.toSp() }, maxLines = 1, softWrap = false)
    }
    val clock = @Composable {
        if (battery >= 0) Text("$battery%", color = TextDim, fontSize = 12.sp, maxLines = 1, softWrap = false)
        Spacer(Modifier.width(10.dp))
        Text(SimpleDateFormat("h:mm", Locale.getDefault()).format(now),
            color = TextBright, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
    @Composable fun title(t: String) = Text(t, color = Color(0xFFFFD25A), fontSize = 12.sp,
        fontWeight = FontWeight.Black, letterSpacing = 1.5.sp, maxLines = 1, softWrap = false)
    val proPill = com.pockettaco.salsa.ProBilling.isPro && com.pockettaco.salsa.ProBilling.showBadge
    @Composable fun proBadgeChip() {
        Spacer(Modifier.width(6.dp))
        Text(
            "PRO",
            color = Color(0xFF1A1200),
            fontSize = 9.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.6.sp,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .background(Color(0xFFFFD25A), androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                .padding(horizontal = 4.dp, vertical = 1.dp),
        )
    }
    val w = view.width.toFloat()
    val centred = hole != null && w > 0 && hole.centerX() in (w * 0.3f).toInt()..(w * 0.7f).toInt()
    if (centred && hole != null) {
        val leftW = with(density) { (hole.left - 6.dp.toPx()).coerceAtLeast(0f).toDp() }
        val gapW = with(density) { (hole.width() + 12.dp.toPx()).toDp() }
        Row(modifier.fillMaxWidth().height(barH), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.width(leftW).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                // Shrinks a little if the phone's left half is narrow, so nothing is cut off.
                dot(minOf(12f, (leftW - 12.dp - 14.dp - 64.dp - 8.dp).value / (status.length * 0.53f)).coerceAtLeast(8f))
                Spacer(Modifier.weight(1f))
                title("🌮 TACO")
            }
            Spacer(Modifier.width(gapW))
            Row(Modifier.weight(1f).padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                title("LAUNCHER")
                if (proPill) proBadgeChip()
                Spacer(Modifier.weight(1f))
                clock()
            }
        }
    } else {
        Row(modifier.fillMaxWidth().height(barH).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            dot()
            Spacer(Modifier.weight(1f))
            title("🌮 TACO LAUNCHER")
            if (proPill) proBadgeChip()
            Spacer(Modifier.weight(1f))
            clock()
        }
    }
}

/**
 * One hint along the bottom: [key] is the button's mark ("A", "≡"...), [label] what it does.
 * [button] is the Taco button a tap presses (null = just a tip, nothing to tap).
 */
data class Hint(val key: String, val label: String, val button: com.pockettaco.salsa.TacoButton? = null)

/**
 * Button hints along the bottom of the play area. Tapping one works like pressing that button
 * (Settings > Touch controls). After you touch the screen the bar shows touch tips instead,
 * and controller buttons again once you press one.
 */
@Composable
fun HintBar(activity: com.pockettaco.salsa.MainActivity, allHints: List<Hint>) {
    val touch = com.pockettaco.salsa.TouchControls
    // With the bar turned off, the view switch still stays. It only goes away when the view is
    // locked in Settings (the hint lists already leave it out then).
    val hints = if (touch.hintStyle.value == "hidden") allHints.filter { it.button == com.pockettaco.salsa.TacoButton.SELECT }
        else allHints
    if (hints.isEmpty()) return
    val big = touch.bigHints.value
    val canTap = touch.tapHints.value && touch.enabled.value
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = if (big) 4.dp else 2.dp),
        horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        hints.forEach { hint ->
            val tappable = canTap && hint.button != null
            val shape = androidx.compose.foundation.shape.RoundedCornerShape(50)
            Row(
                Modifier.padding(start = if (big) 6.dp else 4.dp)
                    .then(if (tappable) Modifier
                        // Touch only: the controller's D-pad never stops on the hints.
                        .focusProperties { canFocus = false }
                        .clip(shape)
                        .background(Color.White.copy(alpha = 0.07f), shape)
                        .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {
                            hint.button?.let { activity.pressButton(it) }
                        }
                    else Modifier)
                    .padding(horizontal = if (big) 10.dp else 6.dp, vertical = if (big) 8.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (hint.key.isNotEmpty()) {
                    Box(Modifier.size(if (big) 28.dp else 20.dp).background(Color.White.copy(alpha = 0.15f), CircleShape),
                        contentAlignment = Alignment.Center) {
                        Text(hint.key, color = TextBright, fontSize = if (big) 14.sp else 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(6.dp))
                }
                Text(hint.label, color = if (tappable) TextBright else TextDim, fontSize = if (big) 15.sp else 12.sp,
                    maxLines = 1)
            }
        }
    }
}

val FAVORITES_LOOK = SystemLook("★", Color(0xFFFFD25A), Color(0xFFB8740B))
val RANDOM_LOOK = SystemLook("🎲", Color(0xFFFF8AD8), Color(0xFF8A1F7A))
val RECENT_LOOK = SystemLook("🕘", Color(0xFF8CFFB4), Color(0xFF1E7A4A))
val SEARCH_LOOK = SystemLook("🔍", Color(0xFF66D9FF), Color(0xFF1A5FB4))

/** The still background behind a theme: plain for Black & Gold, drawn patterns for the others. */
@Composable
fun ThemeBackdrop(theme: com.pockettaco.salsa.Theme, modifier: Modifier) {
    val pal = paletteFor(theme)
    Canvas(modifier.background(pal.bg)) {
        val w = size.width; val h = size.height
        when (theme) {
            com.pockettaco.salsa.Theme.NEON -> {
                // Pink glow up top, cyan glow low down, and a faint grid like an arcade cabinet.
                drawCircle(Brush.radialGradient(listOf(pal.main.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(w * 0.2f, h * 0.1f), radius = w * 0.8f), w * 0.8f, Offset(w * 0.2f, h * 0.1f))
                drawCircle(Brush.radialGradient(listOf(pal.bright.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(w * 0.9f, h * 0.9f), radius = w * 0.7f), w * 0.7f, Offset(w * 0.9f, h * 0.9f))
                val step = w / 12f
                var x = 0f
                while (x < w) { drawLine(pal.bright.copy(alpha = 0.05f), Offset(x, 0f), Offset(x, h), 1f); x += step }
                var y = 0f
                while (y < h) { drawLine(pal.main.copy(alpha = 0.05f), Offset(0f, y), Offset(w, y), 1f); y += step }
            }
            com.pockettaco.salsa.Theme.VIDEO_STORE -> {
                // Bold diagonal stripes, like the shop's carpet and signs.
                val gap = w / 7f
                var x = -h
                while (x < w) {
                    drawLine(Color.White.copy(alpha = 0.06f), Offset(x, h), Offset(x + h, 0f), strokeWidth = gap * 0.35f)
                    x += gap
                }
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f))))
            }
            com.pockettaco.salsa.Theme.COMIC -> {
                // Halftone dots fading from the top corner, like a comic page.
                val gap = w / 26f
                var row = 0
                var y = 0f
                while (y < h) {
                    var x = if (row % 2 == 0) 0f else gap / 2
                    while (x < w) {
                        val fade = (1f - (x / w + y / h) / 2f).coerceIn(0f, 1f)
                        if (fade > 0.15f) drawCircle(pal.bright.copy(alpha = 0.10f), gap * 0.28f * fade, Offset(x, y))
                        x += gap
                    }
                    y += gap; row++
                }
            }
            else -> {}
        }
    }
}

package com.pockettaco.salsa.ui

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockettaco.salsa.MainActivity

/** The smallest and largest share of the screen the Taco may hide. Wide enough for small and very tall phones. */
const val MIN_COVERED = 0.10f
const val MAX_COVERED = 0.75f

/**
 * The Taco Line: a bright line across the screen. With the Taco clipped on, you drag it (anywhere on
 * the screen) until it sits right on the Taco's top edge, or nudge it with the D-pad. Everything below
 * the line is the Taco's; every game, look, pop-up window and menu stays above it.
 *
 * The line is saved as a share of this phone's full screen height (the same height every game
 * window is worked out from), so it lands on the same pixel on any screen size.
 */
@Composable
fun TacoLineCalibrator(
    activity: MainActivity,
    covered: Float,
    onChange: (Float) -> Unit,
    saveLabel: String,
    onSave: () -> Unit,
    onBack: () -> Unit,
) {
    // An old saved value (the Settings slider once allowed 0%) still shows a usable line.
    val covered = covered.coerceIn(MIN_COVERED, MAX_COVERED)
    val now by rememberUpdatedState(covered)
    val change by rememberUpdatedState(onChange)
    val saveRaw by rememberUpdatedState(onSave)
    // Saving also stores the line as shown (an old out-of-range value becomes the shown one).
    val save: () -> Unit = { change(now); saveRaw() }
    val back by rememberUpdatedState(onBack)
    var heightPx by remember { mutableIntStateOf(0) }
    // The line and its handle glow together while either is being moved.
    var active by remember { mutableStateOf(false) }
    fun moveBy(px: Float) {
        val h = heightPx.takeIf { it > 0 } ?: return
        // Dragging down = less screen hidden.
        change((now - px / h).coerceIn(MIN_COVERED, MAX_COVERED))
    }
    val density = LocalDensity.current
    // D-pad up/down moves the line a little per press, faster while held. A saves, B goes back.
    DisposableEffect(Unit) {
        val st = activity.settings
        val keys: (KeyEvent) -> Unit = { e ->
            val step = with(density) { 1.dp.toPx() } * (1 + e.repeatCount.coerceAtMost(8))
            if (e.keyCode == KeyEvent.KEYCODE_DPAD_UP || e.keyCode == KeyEvent.KEYCODE_DPAD_DOWN)
                active = e.action == KeyEvent.ACTION_DOWN
            when {
                e.action == KeyEvent.ACTION_DOWN && e.keyCode == KeyEvent.KEYCODE_DPAD_UP -> moveBy(-step)
                e.action == KeyEvent.ACTION_DOWN && e.keyCode == KeyEvent.KEYCODE_DPAD_DOWN -> moveBy(step)
                e.action == KeyEvent.ACTION_UP && (st.isSelect(e) || e.keyCode == KeyEvent.KEYCODE_ENTER ||
                    e.keyCode == KeyEvent.KEYCODE_DPAD_CENTER) -> save()
                e.action == KeyEvent.ACTION_UP && (st.isBack(e) || e.keyCode == KeyEvent.KEYCODE_BACK) -> back()
            }
        }
        val previous = activity.onKeyCapture
        activity.onKeyCapture = keys
        onDispose { if (activity.onKeyCapture === keys) activity.onKeyCapture = previous }
    }

    Box(
        Modifier.fillMaxSize().background(Color(0xFF101014))
            .onSizeChanged { heightPx = it.height }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { active = true }, onDragEnd = { active = false }, onDragCancel = { active = false },
                ) { _, dy -> moveBy(dy) }
            },
    ) {
        Column(Modifier.fillMaxSize()) {
            // Above the line: what you can see.
            Column(Modifier.fillMaxWidth().weight(1f - covered)) {
                Column(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("📏 Set your Taco Line", color = Color(0xFFFFD25A), fontSize = 22.sp, fontWeight = FontWeight.Black)
                    Text("Clip your phone into the Pocket Taco. Then drag anywhere on the screen to move the " +
                        "white Taco Line until it touches the top edge of your Taco. The D-pad moves it a little at a time.",
                        color = Color(0xFFDDDDE6), fontSize = 14.sp, lineHeight = 19.sp)
                    Text("The Taco Line is the bottom edge of the dark part. Every game, screen look and menu stays above it; " +
                        "the coloured part below it is what the Taco covers.",
                        color = Color(0xFFAAAAAA), fontSize = 13.sp, lineHeight = 17.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = save, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD25A),
                            contentColor = Color.Black)) { Text("✓ $saveLabel", fontWeight = FontWeight.Bold) }
                        OutlinedButton(onClick = onBack) { Text("Back") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Fine tune:", color = Color(0xFFAAAAAA), fontSize = 13.sp)
                        OutlinedButton(onClick = { moveBy(-with(density) { 1.dp.toPx() }) }) { Text("▲") }
                        OutlinedButton(onClick = { moveBy(with(density) { 1.dp.toPx() }) }) { Text("▼") }
                    }
                }
            }
            // Below the line: the part the Taco covers. One plain colour, so its top edge is the
            // only edge near the line.
            Box(Modifier.fillMaxWidth().weight(covered).background(TACO_AREA))
        }
        val linePx = heightPx * (1f - covered)
        GlowLine(with(density) { linePx.toDp() }, active,
            label = "Taco Line · ${linePx.toInt()} of $heightPx pixels from the top")
    }
}

/** The part of the screen under the Taco, in the setup screens. */
val TACO_AREA = Color(0xFF2E5E8C)

/**
 * The line: a thin bright line whose bottom edge is exactly the saved edge (it's drawn fully
 * above it, so nothing of it is in the covered part), with a small label above it on the left.
 * It glows while [active] (being dragged or moved with the D-pad).
 */
@Composable
fun GlowLine(lineTop: androidx.compose.ui.unit.Dp, active: Boolean, color: Color = Color.White, label: String? = null) {
    Box(Modifier.fillMaxSize()) {
        if (active) Box(Modifier.fillMaxWidth().offset(y = lineTop - 16.dp).height(16.dp)
            .background(Brush.verticalGradient(listOf(Color.Transparent, color.copy(alpha = 0.45f)))))
        Box(Modifier.fillMaxWidth().offset(y = lineTop - 3.dp).height(3.dp).background(color))
        if (label != null) Text(
            label, color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.offset(x = 12.dp, y = lineTop - 27.dp)
                .background(color, RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

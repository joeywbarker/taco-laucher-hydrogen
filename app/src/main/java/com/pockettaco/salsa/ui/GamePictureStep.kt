package com.pockettaco.salsa.ui

import android.view.KeyEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockettaco.salsa.MainActivity
import com.pockettaco.salsa.NATIVE_RES
import com.pockettaco.salsa.SCREEN_SHAPES
import com.pockettaco.salsa.TacoButton
import com.pockettaco.salsa.pictureInRegion

private val GAME_AREA = Color(0xFF4CFF9A)
private val MODES = listOf(
    "aspect" to "Keep shape",
    "stretch" to "Stretch to fill",
    "pixel" to "Sharp pixels",
)

/**
 * Setup step 2: where RetroArch shows games, inside the space above the Taco Line.
 *
 * Anchor to Top / Anchor to Bottom fixes one edge of the game area (the top of the screen or the
 * Taco Line); dragging moves the other edge, which sets the height. Inside the area the picture
 * keeps its shape, stretches to fill, or uses a whole-number size of the console's real
 * resolution. Saved to the game window settings, so every RetroArch game is placed from them.
 *
 * Controller: D-pad up/down moves the line, left/right changes the fill, L/R anchors to the
 * top/bottom, X/Y change the sharp-pixel size, A saves, B goes back.
 */
@Composable
fun GamePictureStep(
    activity: MainActivity,
    covered: Float,
    saveLabel: String,
    onSave: () -> Unit,
    onBack: () -> Unit,
) {
    val st = activity.settings
    val freeShare = 1f - covered.coerceIn(MIN_COVERED, MAX_COVERED)
    // The game area's height as a share of the whole screen (the same number the game window uses).
    var heightShare by remember {
        mutableFloatStateOf((if (st.autoFitGame) freeShare else st.windowHeight).coerceIn(0.2f, freeShare))
    }
    var bottom by remember { mutableStateOf(st.windowPosition >= 0.5f) }
    var mode by remember { mutableStateOf(st.raScaleMode) }
    var pixelScale by remember { mutableIntStateOf(st.raPixelScale) }
    var active by remember { mutableStateOf(false) }
    var heightPx by remember { mutableIntStateOf(0) }
    var widthPx by remember { mutableIntStateOf(0) }

    val doSave: () -> Unit = {
        st.autoFitGame = false
        st.windowHeight = heightShare
        st.windowPosition = if (bottom) 1f else 0f
        st.raScaleMode = mode
        st.raPixelScale = pixelScale
        onSave()
    }
    val save by rememberUpdatedState(doSave)
    val back by rememberUpdatedState(onBack)
    fun moveBy(px: Float) {
        val h = heightPx.takeIf { it > 0 } ?: return
        // Anchored to the bottom, the line is the area's top edge: dragging down makes it shorter.
        val d = px / h
        heightShare = (heightShare + if (bottom) -d else d).coerceIn(0.2f, freeShare)
    }
    fun cycleMode(step: Int) {
        val i = MODES.indexOfFirst { it.first == mode }.coerceAtLeast(0)
        mode = MODES[(i + step + MODES.size) % MODES.size].first
    }
    val density = LocalDensity.current
    DisposableEffect(Unit) {
        val keys: (KeyEvent) -> Unit = { e ->
            val down = e.action == KeyEvent.ACTION_DOWN
            val up = e.action == KeyEvent.ACTION_UP
            val step = with(density) { 1.dp.toPx() } * (1 + e.repeatCount.coerceAtMost(8))
            if (e.keyCode == KeyEvent.KEYCODE_DPAD_UP || e.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) active = down
            val button = st.buttonFor(e)
            when {
                down && e.keyCode == KeyEvent.KEYCODE_DPAD_UP -> moveBy(-step)
                down && e.keyCode == KeyEvent.KEYCODE_DPAD_DOWN -> moveBy(step)
                up && e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT -> cycleMode(-1)
                up && e.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT -> cycleMode(1)
                up && (button == TacoButton.L || e.keyCode == KeyEvent.KEYCODE_BUTTON_L1) -> bottom = false
                up && (button == TacoButton.R || e.keyCode == KeyEvent.KEYCODE_BUTTON_R1) -> bottom = true
                up && button == TacoButton.X -> pixelScale = (pixelScale - 1).coerceAtLeast(0)
                up && button == TacoButton.Y -> pixelScale = (pixelScale + 1).coerceAtMost(8)
                up && (st.isSelect(e) || e.keyCode == KeyEvent.KEYCODE_ENTER ||
                    e.keyCode == KeyEvent.KEYCODE_DPAD_CENTER) -> save()
                up && (st.isBack(e) || e.keyCode == KeyEvent.KEYCODE_BACK) -> back()
            }
        }
        val previous = activity.onKeyCapture
        activity.onKeyCapture = keys
        onDispose { if (activity.onKeyCapture === keys) activity.onKeyCapture = previous }
    }

    // The example game: a Game Boy (the model every screen look follows).
    val shape = SCREEN_SHAPES["gb"] ?: (10f / 9f)
    val native = NATIVE_RES["gb"]
    val h = heightPx.toFloat()
    val w = widthPx.toFloat()
    val free = h * freeShare
    val areaH = (h * heightShare).coerceAtMost(free)
    val areaTop = if (bottom) free - areaH else 0f
    val lineY = if (bottom) areaTop else areaTop + areaH
    val pic = if (h > 0f && w > 0f) pictureInRegion(android.graphics.RectF(0f, areaTop, w, areaTop + areaH),
        if (bottom) 1f else 0f, mode, pixelScale, shape, native) else null

    Box(
        Modifier.fillMaxSize().background(Color(0xFF101014))
            .onSizeChanged { heightPx = it.height; widthPx = it.width }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { active = true }, onDragEnd = { active = false }, onDragCancel = { active = false },
                ) { _, dy -> moveBy(dy) }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            if (pic == null) return@Canvas
            // The game area, and the example game inside it.
            drawRect(GAME_AREA.copy(alpha = 0.12f), Offset(0f, areaTop), Size(w, areaH))
            drawRect(GAME_AREA, Offset(0f, areaTop), Size(w, areaH), style = Stroke(3f))
            drawRect(Color(0xFF9BBC0F), Offset(pic.left, pic.top), Size(pic.width(), pic.height()))
            drawRect(Color(0xFF306230), Offset(pic.left, pic.top), Size(pic.width(), pic.height()), style = Stroke(4f))
            // The Taco's part, under the Taco Line.
            drawRect(TACO_AREA, Offset(0f, free), Size(w, h - free))
        }
        // The line you drag: the free edge of the game area.
        if (h > 0f) GlowLine(with(density) { lineY.toDp() }, active, color = GAME_AREA,
            label = if (bottom) "Top of the game area" else "Bottom of the game area")

        // The controls sit in the part above the Taco Line, at the other end from the anchor
        // (over the empty part where there is one).
        Box(Modifier.fillMaxWidth().height(with(density) { free.toDp() })) {
        Column(
            Modifier.fillMaxWidth()
                .align(if (bottom) Alignment.TopStart else Alignment.BottomStart)
                .then(if (bottom) Modifier.statusBarsPadding() else Modifier)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .background(Color(0xE6101014), RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("🎮 Game picture (RetroArch)", color = Color(0xFFFFD25A), fontSize = 20.sp, fontWeight = FontWeight.Black)
            Text("Where RetroArch shows your games, inside the space above your Taco Line. Drag the green line to " +
                "change the height. The example is a Game Boy game.",
                color = Color(0xFFDDDDE6), fontSize = 13.sp, lineHeight = 18.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice("⬆ Anchor to Top", !bottom) { bottom = false }
                Choice("⬇ Anchor to Bottom", bottom) { bottom = true }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MODES.forEach { (key, label) -> Choice(label, mode == key) { mode = key } }
            }
            Text(when (mode) {
                "stretch" -> "Stretch to fill: the game fills the whole green area, even if it looks wider or taller than the real console."
                "pixel" -> "Sharp pixels: the console's real resolution times a whole number, so every pixel is the same size."
                else -> "Keep shape: as big as fits in the green area, in the real console's shape."
            }, color = Color(0xFFAAAAAA), fontSize = 12.sp, lineHeight = 16.sp)
            if (mode == "pixel") Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pixelScale = (pixelScale - 1).coerceAtLeast(0) }) { Text("−") }
                Text(if (pixelScale == 0) "Size: largest that fits" else "Size: ${pixelScale}× (smaller if it doesn't fit)",
                    color = Color.White, fontSize = 13.sp)
                OutlinedButton(onClick = { pixelScale = (pixelScale + 1).coerceAtMost(8) }) { Text("+") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = doSave, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD25A),
                    contentColor = Color.Black)) { Text("✓ $saveLabel", fontWeight = FontWeight.Bold) }
                OutlinedButton(onClick = onBack) { Text("Back") }
            }
            Text("Controller: ▲▼ height · ◀▶ fill · L/R top/bottom · A save. Applies from the next game you start.",
                color = Color(0xFF777777), fontSize = 11.sp)
        }
        }
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    if (selected) Button(onClick = onClick, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        colors = ButtonDefaults.buttonColors(containerColor = GAME_AREA, contentColor = Color.Black)) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    } else OutlinedButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
        Text(label, fontSize = 12.sp)
    }
}

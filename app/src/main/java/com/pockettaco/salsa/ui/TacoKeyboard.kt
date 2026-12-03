package com.pockettaco.salsa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Taco Launcher's own keyboard. It sits right where you're typing, above the Taco Line, and
 * works with the D-pad (move, A types the letter) or by touch. The phone's keyboard always
 * opens at the bottom of the screen, under the Taco, so it's never used.
 * B closes it (same as Done).
 */
@Composable
fun TacoKeyboard(
    text: String,
    onText: (String) -> Unit,
    onDone: () -> Unit,
    maxLength: Int = 40,
    startCapital: Boolean = false,
) {
    var caps by remember { mutableStateOf(startCapital) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }
    fun type(s: String) { if (text.length < maxLength) onText(text + s) }
    val rows = listOf("1234567890", "QWERTYUIOP", "ASDFGHJKL'", "ZXCVBNM-.&")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF15151C))
            .border(1.dp, Color(0xFF33333F), RoundedCornerShape(14.dp)).padding(6.dp)
            .onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown && (e.key == Key.ButtonB || e.key == Key.Back || e.key == Key.Escape)) {
                    onDone(); true
                } else false
            },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        rows.forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEachIndexed { i, ch ->
                    val shown = if (caps || !ch.isLetter()) ch.toString() else ch.lowercase()
                    KbKey(shown, Modifier.weight(1f).then(if (r == 1 && i == 0) Modifier.focusRequester(first) else Modifier)) {
                        type(shown)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            KbKey(if (caps) "ABC" else "abc", Modifier.weight(1.3f)) { caps = !caps }
            KbKey("Space", Modifier.weight(3f)) { type(" ") }
            KbKey("⌫ Delete", Modifier.weight(2f)) { if (text.isNotEmpty()) onText(text.dropLast(1)) }
            KbKey("Clear", Modifier.weight(1.4f)) { onText("") }
            KbKey("✓ Done", Modifier.weight(2f), accent = true, onClick = onDone)
        }
    }
}

@Composable
private fun KbKey(label: String, modifier: Modifier, accent: Boolean = false, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier.height(40.dp).clip(RoundedCornerShape(8.dp))
            .background(when {
                focused -> Color(0xFFFFFFFF)
                accent -> Color(0xFF3A5BD9)
                else -> Color(0xFF26262F)
            })
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (focused) Color.Black else Color.White, fontSize = if (label.length > 1) 13.sp else 17.sp,
            fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}

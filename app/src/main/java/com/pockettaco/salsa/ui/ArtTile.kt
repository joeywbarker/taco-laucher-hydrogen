package com.pockettaco.salsa.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockettaco.salsa.ArtSlot
import com.pockettaco.salsa.Custom

/**
 * The uniform fallback when a slot has no picture: the system's short name on
 * its own colours, same plate and size everywhere. This is what a library
 * with no scraped art looks like, deliberate rather than broken.
 */
@Composable
fun SystemTextTile(systemId: String, modifier: Modifier = Modifier) {
    val look = lookFor(systemId)
    Box(
        modifier.clip(RoundedCornerShape(12.dp))
            .background(Brush.verticalGradient(listOf(look.top, look.bottom)))
            .padding(4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            look.short, color = Color.White, fontWeight = FontWeight.Black,
            fontSize = 16.sp, maxLines = 2, textAlign = TextAlign.Center,
        )
    }
}

/**
 * One declared slot for one system, on the same background plate every time:
 * the slot's own picture fitted inside (aspect kept, borders already trimmed
 * on import), or the text tile. Another slot is never substituted.
 */
@Composable
fun SystemArtTile(slot: ArtSlot, systemId: String, modifier: Modifier = Modifier) {
    val image: ImageBitmap? = when (slot) {
        ArtSlot.SYSTEM_LOGO -> Custom.logo(systemId)
        ArtSlot.CONSOLE -> Custom.icon(systemId)
        ArtSlot.CONTROLLER -> Custom.controller(systemId)
        else -> null
    }
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.3f)),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            Image(image, contentDescription = slot.label, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(4.dp))
        } else {
            SystemTextTile(systemId, Modifier.fillMaxSize())
        }
    }
}

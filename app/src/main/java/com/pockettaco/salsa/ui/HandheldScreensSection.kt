package com.pockettaco.salsa.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import com.pockettaco.salsa.HardwareLooks
import com.pockettaco.salsa.MainActivity

/**
 * Settings → Games & Emulators → RetroArch Integration → Real console screen looks: Taco Launcher's real-hardware look for each handheld system in
 * RetroArch (LCD colors, pixel grid, console border) and how big the picture is.
 */
@Composable
fun HandheldScreensSection(activity: MainActivity) {
    val st = activity.settings
    var size by remember { mutableStateOf(st.lookSize) }
    val bounds = remember { activity.windowManager.currentWindowMetrics.bounds }
    val shortPx = minOf(bounds.width(), bounds.height())
    val ppm = remember { HardwareLooks.pxPerMm(activity, shortPx) }

    Text("Makes RetroArch games look like they did on the real console: a handheld's LCD colors, pixel grid and " +
        "border, shown at its real size, or a home console on an old tube TV. Always above the Taco.",
        color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
    Text("Anything you save in RetroArch while playing these games (shaders or core overrides) is kept and wins " +
        "over these looks. Pick \"Your own\" for a system to use your usual RetroArch setup instead.",
        color = Color(0xFF777777), style = MaterialTheme.typography.bodySmall)

    SettingsGroup("Handheld consoles: real screen look") {

    SettingChoice("Picture size",
        "For every handheld below that uses the real screen look.",
        listOf(
            Triple("real", "Real size",
                "Exactly as big as the real console's screen. For example, a Game Boy screen is 47 mm wide, just like " +
                    "the real one. If a screen is wider than your phone (like the Lynx), it's shown just under full width."),
            Triple("sharp", "Sharpest",
                "Very close to real size, adjusted so every pixel is perfectly even and sharp."),
            Triple("fill", "Biggest",
                "As big as fits above the Taco. Not real size, but easiest to see."),
        ), size, Applies.NEXT_GAME) { size = it; st.lookSize = it }

    HardwareLooks.SPECS.forEach { spec ->
        var mode by remember { mutableStateOf(st.lookFor(spec.id)) }
        val s = HardwareLooks.scale(spec, size, ppm, bounds.width().toFloat(),
            bounds.height() * (1f - st.coveredFraction))
        val mmW = spec.nativeW * spec.par * s / ppm
        val mmH = spec.nativeH * s / ppm
        val onPhone = String.format(java.util.Locale.US, "On your phone: %.0f × %.0f mm.", mmW, mmH)
        SettingChoice(spec.name, "Real screen: ${spec.sizeNote} $onPhone",
            listOf(
                Triple("taco", "Real screen",
                    "The real screen's colors, pixel grid and border, at the size picked above."),
                Triple("own", "Your own",
                    "Your usual RetroArch setup for this system, including any EmuDeck borders and shaders."),
                Triple("off", "Plain",
                    "No effects: just the plain game picture, above the Taco as usual."),
            ), mode, Applies.NEXT_GAME) { mode = it; st.setLookFor(spec.id, it) }
    }
    }
    SettingsGroup("Home consoles: old TV look",
        "Each console looks like it did on an old tube TV, through the cable it was usually played with: " +
            "a little softness and colour bleed, a curved screen and scanlines.") {
    HardwareLooks.Signal.entries.forEach { sig ->
        Text("${sig.label}: ${sig.about}", color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
    }
    HardwareLooks.TVS.forEach { tv ->
        var mode by remember { mutableStateOf(st.lookFor(tv.id)) }
        SettingChoice(tv.name, "Signal: ${tv.signal.label}.",
            listOf(
                Triple("taco", "Old TV",
                    "The old tube-TV look through ${tv.signal.label}. Uses RetroArch's Vulkan video driver for these games."),
                Triple("own", "Your own",
                    "Your usual RetroArch setup for this system, including any EmuDeck borders and shaders."),
                Triple("off", "Plain",
                    "No effects: just the plain, sharp game picture."),
            ), mode, Applies.NEXT_GAME) { mode = it; st.setLookFor(tv.id, it) }
    }
    }
    Text("These looks only work for games played in RetroArch. Other emulator apps (like a PS2 or GameCube app) have their own screen settings.",
        color = Color(0xFF777777), style = MaterialTheme.typography.bodySmall)
    Text("Not included: Virtual Boy (it's a headset, so there's no screen to match) and Pokémon Mini.",
        color = Color(0xFF777777), style = MaterialTheme.typography.bodySmall)
}

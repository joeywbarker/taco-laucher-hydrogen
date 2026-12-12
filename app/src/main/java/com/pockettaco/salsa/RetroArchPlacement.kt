package com.pockettaco.salsa

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract

/**
 * Puts the game picture in the right spot when RetroArch opens full screen.
 *
 * RetroArch reads its settings from the file we name when we start it. We write a small
 * settings file of our own that sets where the picture sits (above the Taco, the same spot
 * the pop-up window used), followed by "#include" of RetroArch's normal settings, so all your
 * other RetroArch settings (buttons, hotkeys, cores...) still apply. Our lines come first,
 * and in RetroArch's settings files the first value for a setting wins.
 *
 * The file goes in your games folder, because RetroArch can always read that folder
 * (it loads the games from there).
 */
object RetroArchPlacement {
    // A plain name (no leading dot): some phones refuse to create "hidden" files there.
    private const val FILE_NAME = "taco-launcher-retroarch.cfg"
    private const val PLACEMENT = "#@@placement@@\n"
    private const val CORE_OPTS = "#@@coreoptions@@\n"

    /** Set by the RetroArch test: the next game starts with RetroArch's own settings only. */
    @Volatile var skipNext = false

    /** Why the last settings file couldn't be written, for the note shown at launch. */
    @Volatile var lastError: String? = null

    /** Upright arcade games (romset names). Auto puts these from the top down to the Taco. */
    private val TALL_ARCADE = setOf(
        "1941", "1942", "1943", "1943kai", "1944", "19xx", "galaga", "galaga88", "galaxian", "gaplus",
        "pacman", "puckman", "mspacman", "mspacmab", "mspacmnf", "pacplus", "superpac", "jrpacman", "pengo",
        "dkong", "dkongjr", "dkong3", "digdug", "frogger", "centiped", "milliped", "xevious", "bosco",
        "arkanoid", "invaders", "phoenix", "pleiads", "zaxxon", "ladybug", "mrdo", "amidar", "timeplt",
        "gyruss", "circusc", "bombjack", "commando", "gunsmoke", "exedexes", "ikari", "victroad", "tnk3",
        "mercs", "varth", "truxton", "truxton2", "tatsujin", "batsugun", "vfive", "dogyuun", "outzone",
        "fireshrk", "ktiger", "twincobr", "tigerh", "vimana", "sstriker", "grindstm", "kingdmgp", "shippumd",
        "batrider", "bbakraid", "raiden", "raidendx", "raiden2", "rdft", "donpachi", "ddonpach", "dfeveron",
        "esprade", "guwange", "espgal", "mmatrix", "dimahoo", "gunbird", "gunbird2", "s1945", "s1945ii",
        "s1945iii", "sonicwi", "sonicwi2", "sonicwi3", "terracre", "bgaregga",
    )

    /** Systems with no Select button, whose emulators use Select for something else (Lynx: turn the screen). */
    private val NO_SELECT_SYSTEMS = setOf("lynx")

    fun isTallArcade(system: String, file: String?): Boolean {
        if (system != "arcade" || file == null) return false
        val name = file.substringBeforeLast('.').lowercase()
        return TALL_ARCADE.any { name == it || (name.startsWith(it) && name.length - it.length <= 2) }
    }

    /** How the picture is placed, picked per game (hold A on a game → Screen layout). */
    enum class Layout(val key: String, val label: String, val about: String) {
        AUTO("auto", "Auto", "Keeps its shape, centred on your game spot above the Taco"),
        TOP("top", "Top", "Keeps its shape, starts at the very top of the screen"),
        TALL("tall", "Tall game (top down to the Taco)",
            "For upright arcade games like 1941: fills from the top down to the Taco's edge"),
        ;
        companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } ?: AUTO }
    }

    /**
     * Where the picture goes, as a share of the screen (0..1 for left, top, right, bottom).
     * Used both to tell RetroArch and to draw the little previews.
     */
    fun pictureRect(layout: Layout, w: Float, h: Float, covered: Float, spotCenterY: Float, shape: Float): android.graphics.RectF {
        val r = pictureFractions(layout, w, h, covered, spotCenterY, shape)
        return android.graphics.RectF(r.left, r.top, r.right, r.bottom)
    }

    /**
     * The pure maths behind [pictureRect], as shares of the screen. In Taco mode the
     * bottom share never goes past 1 minus covered, so no part of the game picture
     * is rendered under the Pocket Taco.
     */
    fun pictureFractions(layout: Layout, w: Float, h: Float, covered: Float, spotCenterY: Float, shape: Float): FloatRect {
        val free = h * (1f - covered)
        return when (layout) {
            Layout.TALL -> {
                // Upright arcade screens are 3:4 (narrower than tall).
                var ph = free
                var pw = ph * 3f / 4f
                if (pw > w) { pw = w; ph = pw * 4f / 3f }
                val left = (w - pw) / 2f
                FloatRect(left / w, 0f, (left + pw) / w, ph / h)
            }
            else -> {
                // Cap the height at the visible area: a tall picture (DS, 3DS) must not
                // run under the Taco just because it is narrower than the screen.
                val picH = minOf(w / shape, free)
                val top = if (layout == Layout.TOP) 0f
                // Never lower than the Taco's edge: the bottom of the picture stays above it.
                else (spotCenterY - picH / 2f).coerceIn(0f, (free - picH).coerceAtLeast(0f))
                FloatRect(0f, top / h, 1f, (top + picH) / h)
            }
        }
    }

    /** Rewrites [intent]'s settings file so the picture lands where it should. False if it couldn't. */
    fun apply(activity: MainActivity, intent: Intent, system: GameSystem): Boolean = runCatching {
        val mainConfig = intent.getStringExtra("CONFIGFILE") ?: return false
        // Any games folder we may still write to will do (RetroArch only needs to read the file).
        // After a reinstall Android can forget one folder, so try the others too.
        val writable = activity.contentResolver.persistedUriPermissions.filter { it.isWritePermission }.map { it.uri }.toSet()
        val folders = (listOfNotNull(activity.settings.folderFor(system.id), activity.settings.romFolder) +
            SYSTEMS.mapNotNull { activity.settings.folderFor(it.id) }).distinct().filter { it in writable }
        if (folders.isEmpty()) {
            lastError = "no games folder Taco Launcher may write to. Settings → Setup & Backup fixes it"
            return false
        }
        val screen = activity.windowManager.currentWindowMetrics.bounds
        val w = screen.width().toFloat()
        val h = screen.height().toFloat()
        val shape = SCREEN_SHAPES[system.id] ?: 4f / 3f
        val st = activity.settings
        val full = ScreenMode.full.value
        // Some RetroArch versions ignore "draw over the camera cut-out" and start their picture
        // below the status bar, which pushed everything down by that much and put the bottom of
        // the game (and the Game Boy Color's border) under the Taco. Keep that much extra room
        // above the Taco Line, so the picture stays above it either way.
        val topGap = if (full) 0f else statusBarHeight(activity).toFloat()
        val covered = (st.coveredFraction + topGap / h).coerceAtMost(0.9f)
        // Where the pop-up window would have gone; "Auto" centres the picture on that spot.
        val spot = gameWindowRect(covered, st.autoFitGame, st.windowHeight, st.windowPosition,
            screen.width(), screen.height(), shape)
        val file = intent.getStringExtra("ROM")?.substringAfterLast('/')
        var layout = Layout.of(file?.let { st.layoutForGame(system.id, it) } ?: st.raPictureDefault)
        // Auto knows the well-known upright arcade games (1941, Pac-Man, Galaga...).
        if (layout == Layout.AUTO && isTallArcade(system.id, file)) layout = Layout.TALL
        // Full screen ("Taco off"): nothing to keep clear of, and the phone may be turned either
        // way, so the picture keeps the game's own shape in the middle of the screen (or at the
        // top for "Top"). Tall games get their upright shape from the game itself this way.
        if (full && layout == Layout.TALL) layout = Layout.AUTO
        val lookSpec = HardwareLooks.spec(system.id)
        val tvSpec = HardwareLooks.tv(system.id)
        val lookMode = if (lookSpec != null || tvSpec != null) st.lookFor(system.id) else "own"
        val coreName = HardwareLooks.coreName(intent.getStringExtra("LIBRETRO"))
        val gameName = file?.substringBeforeLast('.')
        val r = if (full) {
            val picH = minOf(w / shape, h)
            val top = if (layout == Layout.TOP) 0f else (h - picH) / 2f
            android.graphics.RectF(0f, top / h, 1f, (top + picH) / h)
        } else pictureRect(layout, w, h, covered, spot.exactCenterY(), shape)
        // Setup → Game picture: your own game area (or a fill mode other than the game's shape).
        // Placed as an exact box inside the area, against the top or the Taco Line.
        val custom: android.graphics.RectF? =
            if (!full && layout == Layout.AUTO && (!st.autoFitGame || st.raScaleMode != "aspect"))
                pictureInRegion(android.graphics.RectF(spot), st.windowPosition, st.raScaleMode, st.raPixelScale,
                    shape, NATIVE_RES[system.id])
            else null
        fun f(v: Float) = String.format(java.util.Locale.US, "%.6f", v)
        // RetroArch 1.22 adds the leftover space times its "anchor" to a custom box's x and y, so a box we
        // already centred (the DS's two screens, tall arcade games) moved right by that much
        // again and went off the screen's edge. Anchor 0 means "no extra shift": the box lands
        // exactly where we put it, on old and new RetroArch alike.
        fun StringBuilder.exactBox() {
            for (prefix in listOf("video_viewport_bias_portrait_", "video_viewport_bias_")) {
                append(prefix).append("x = \"0.000000\"\n")
                append(prefix).append("y = \"0.000000\"\n")
            }
        }
        // Where the picture goes, the usual way (no real-hardware look).
        val normalPlacement = buildString {
            append("video_scale_integer = \"false\"\n")
            if (custom != null) {
                append("aspect_ratio_index = \"23\"\n")
                append("custom_viewport_x = \"").append(custom.left.toInt()).append("\"\n")
                append("custom_viewport_y = \"").append(custom.top.toInt()).append("\"\n")
                append("custom_viewport_width = \"").append(custom.width().toInt()).append("\"\n")
                append("custom_viewport_height = \"").append(custom.height().toInt()).append("\"\n")
                exactBox()
            } else if (layout == Layout.TALL) {
                // An exact box: RetroArch's "custom" picture size (number 23 in its list).
                append("aspect_ratio_index = \"23\"\n")
                append("custom_viewport_x = \"").append((r.left * w).toInt()).append("\"\n")
                append("custom_viewport_y = \"").append((r.top * h).toInt()).append("\"\n")
                append("custom_viewport_width = \"").append((r.width() * w).toInt()).append("\"\n")
                append("custom_viewport_height = \"").append((r.height() * h).toInt()).append("\"\n")
                exactBox()
            } else {
                val picH = r.height() * h
                val bias = when {
                    full -> if (layout == Layout.TOP) 0f else 0.5f
                    h - picH < 1f -> 0f
                    else -> (r.top * h / (h - picH)).coerceIn(0f, 1f)
                }
                append("aspect_ratio_index = \"22\"\n") // the game's own shape
                // Some RetroArch versions and video drivers use the plain anchor (not the
                // "portrait" one) even with the phone upright; its default is the middle of the
                // screen, which put games behind the Taco. Set both so either one is right.
                for (prefix in listOf("video_viewport_bias_portrait_", "video_viewport_bias_")) {
                    append(prefix).append("x = \"0.500000\"\n")
                    append(prefix).append("y = \"").append(f(bias)).append("\"\n")
                }
            }
            append("auto_shaders_enable = \"true\"\n")
            append("video_shader_enable = \"").append(lookMode != "off").append("\"\n")
        }
        // Real-hardware look (handhelds): the shader draws the game at the real console's
        // screen size, centred in a box that spans the screen's width, with the console's
        // border around it. The box is centred on your game spot, and the game never goes
        // below the Taco's edge.
        var lookPreset: String? = null
        val lookGlsl: String? = null  // GL presets are no longer written; place() removes old ones
        var lookPlacement = ""
        // Home consoles: the old-TV look. The picture goes where it always does; only the
        // shader changes. Like the handheld looks, it runs on RetroArch's Vulkan driver: the GL
        // path is the likely reason RetroArch froze on SNES and Genesis in v1.0.204.
        if (tvSpec != null && lookMode == "taco") {
            lookPreset = HardwareLooks.tvPreset(tvSpec.signal, glsl = false)
            lookPlacement = normalPlacement + "video_driver = \"vulkan\"\n"
        }
        if (lookSpec != null && lookMode == "taco") {
            val free = if (full) h else h * (1f - covered)
            val ppm = HardwareLooks.pxPerMm(activity, minOf(screen.width(), screen.height()))
            val s = HardwareLooks.scale(lookSpec, st.lookSize, ppm, w, free)
            val gameH = lookSpec.nativeH * s
            val c = when {
                full -> h / 2f
                layout == Layout.TOP -> gameH / 2f
                // A small gap above the Taco's edge: the Taco's frame can hide a few pixels more
                // than the covered share says, which cut off the Lynx's bottom row.
                else -> (if (st.autoFitGame) spot.exactCenterY()
                    else spot.top + gameH / 2f + (spot.height() - gameH).coerceAtLeast(0f) * st.windowPosition).coerceIn(gameH / 2f,
                    (free - gameH / 2f - h * 0.02f).coerceAtLeast(gameH / 2f))
            }
            // The box ends at the Taco's edge at most, so RetroArch's menu (drawn in the same
            // box) never goes behind the Taco either.
            val boxTop = if (full) 0f else (2f * c - free).coerceAtLeast(0f)
            val boxH = ((if (full) h else minOf(2f * c, free)) - boxTop).toInt()
            lookPreset = HardwareLooks.presetText(lookSpec, s)
            lookPlacement = buildString {
                append("video_scale_integer = \"false\"\n")
                append("aspect_ratio_index = \"23\"\n")
                append("custom_viewport_x = \"0\"\n")
                append("custom_viewport_y = \"").append(boxTop.toInt()).append("\"\n")
                append("custom_viewport_width = \"").append(w.toInt()).append("\"\n")
                append("custom_viewport_height = \"").append(boxH).append("\"\n")
                exactBox()
                // The looks are written for RetroArch's Vulkan video driver (all phones with
                // Vulkan; the S26 Ultra has it). Only for this game: the next game uses yours.
                append("video_driver = \"vulkan\"\n")
                append("auto_shaders_enable = \"true\"\n")
                append("video_shader_enable = \"true\"\n")
            }
        }
        val text = buildString {
            append("# Written by Taco Launcher each time it starts a game. Your own RetroArch\n")
            append("# settings are in the file included below; change them by opening RetroArch itself.\n")
            append(CORE_OPTS)
            append(PLACEMENT)
            append("config_save_on_exit = \"false\"\n")
            // Close Content quits RetroArch completely (it saves first). Otherwise RetroArch stays
            // open in the background, and the next game started from Taco Launcher shows a black
            // screen until RetroArch is swiped away from the recent apps.
            append("quit_on_close_content = \"1\"\n")
            // Draw from the very top of the screen, over the camera cut-out. Otherwise RetroArch
            // starts its picture area below the cut-out, which pushed every picture down by that
            // much (about 3% of the screen) and the bottom of the game went under the Taco.
            append("video_notch_write_over_enable = \"true\"\n")
            if (st.raMenuAboveTaco) {
                // RetroArch's full-screen menus (Ozone, XMB...) always cover the whole screen.
                // Its simple retro-style menu (RGUI), with its shape left unlocked, is drawn into
                // the game's own picture area instead, so it sits exactly where the game does:
                // above the Taco.
                append("menu_driver = \"rgui\"\n")
                append("rgui_aspect_ratio_lock = \"0\"\n")
            }
            // RetroArch can keep extra settings for one game, one games folder or one core
            // ("overrides") and extra button layouts ("remaps"). Overrides load after this file
            // and win over it, so a game could end up with a different menu combo or none.
            // Remaps only change which button does what in the game (the hotkeys are separate),
            // so they're kept by default: that's how you set a game's or system's controls.
            // Skipped files stay untouched; changing the setting brings them back.
            val extras = st.raExtras
            if (extras != "all") append("auto_overrides_enable = \"false\"\n")
            if (extras == "none") append("auto_remaps_enable = \"false\"\n")
            else append("auto_remaps_enable = \"true\"\n")
            // The Lynx has no Select button, so its emulator turns the screen around whenever it
            // sees Select. Keep Select for Taco Launcher's hotkeys and give "turn the screen" to Y
            // instead (Y isn't a Lynx button, so nothing else is lost).
            val noSelect = system.id in NO_SELECT_SYSTEMS
            ButtonMapperState.raGameIgnoresSelect = false
            if (noSelect) {
                append("input_player1_select = \"nul\"\n")
                append("input_player1_select_btn = \"").append(st.signalFor(TacoButton.Y).first).append("\"\n")
                append("input_player1_select_axis = \"nul\"\n")
            }
            if (st.raCommands) {
                // RetroArch's own Select + Start menu combo (4 = START_SELECT), so the menu opens
                // without any help from Taco Launcher.
                append("input_menu_toggle_gamepad_combo = \"4\"\n")
                // No "press again to quit" (older and newer RetroArch names).
                append("quit_press_twice = \"false\"\n")
                append("confirm_quit = \"false\"\n")
                if (noSelect) {
                    // RetroArch's combo above reads the game's Select, which the Lynx doesn't get.
                    // Use RetroArch's hotkey route instead: hold button + Start opens the menu.
                    append("input_enable_hotkey_btn = \"").append(st.signalFor(st.raHotkeyButton).first).append("\"\n")
                    append("input_menu_toggle_btn = \"").append(st.signalFor(TacoButton.START).first).append("\"\n")
                } else if (!st.raStartOpensMenu) {
                    // Start on its own no longer opens the menu; Select + Start still does.
                    append("input_menu_toggle_btn = \"nul\"\n")
                    append("input_menu_toggle_axis = \"nul\"\n")
                }
            }
            if (st.raStateHotkeys) {
                // RetroArch on Android numbers buttons by their Android code (Select 109, L1 102,
                // R1 103). Use the codes your Taco really sends (Settings → Controller → Teach
                // buttons), for the buttons picked in Settings.
                append("input_enable_hotkey_btn = \"").append(st.signalFor(st.raHotkeyButton).first).append("\"\n")
                append("input_save_state_btn = \"").append(st.signalFor(st.raSaveButton).first).append("\"\n")
                append("input_load_state_btn = \"").append(st.signalFor(st.raLoadButton).first).append("\"\n")
                // No keyboard keys or stick moves on these from older RetroArch setups.
                listOf("input_enable_hotkey", "input_save_state", "input_load_state").forEach {
                    append(it).append(" = \"nul\"\n")
                    append(it).append("_axis = \"nul\"\n")
                }
                if (st.raShaderHotkeys) {
                    // Hold button + L2 / R2 flips through RetroArch's shaders while you play
                    // (Android codes: L2 104, R2 105).
                    append("input_shader_prev_btn = \"104\"\n")
                    append("input_shader_next_btn = \"105\"\n")
                }
                // Hotkeys work from any controller, even if Android lists the Taco second.
                append("input_hotkey_device_merge = \"true\"\n")
                if (st.raSaveSlots == "same") {
                    // One slot, overwritten each time; loading always takes it.
                    append("savestate_auto_index = \"false\"\n")
                    append("state_slot = \"0\"\n")
                } else {
                    // Each save goes to the next slot (1, 2, 3...); when a game starts, RetroArch
                    // picks the newest one, so loading always brings back your latest save.
                    append("savestate_auto_index = \"true\"\n")
                    append("savestate_max_keep = \"0\"\n")
                }
            }
            fun choice(key: String, vararg raKeys: String) {
                val v = st.raChoice(key)
                if (v != 0) raKeys.forEach { append(it).append(" = \"").append(v == 1).append("\"\n") }
            }
            choice("smooth", "video_smooth")
            choice("fps", "fps_show")
            // Resume where you left off: RetroArch saves your spot when the game closes and
            // loads it next time, unless you said not to keep it ("Still playing?" prompt).
            when {
                st.raChoice("resume") == 2 -> {
                    append("savestate_auto_save = \"false\"\n")
                    append("savestate_auto_load = \"false\"\n")
                }
                st.raKeepsSpot -> {
                    val fresh = file != null && st.freshStart(system.id, file)
                    if (fresh) st.setFreshStart(system.id, file!!, false)
                    append("savestate_auto_save = \"true\"\n")
                    append("savestate_auto_load = \"").append(!fresh).append("\"\n")
                }
            }
            choice("pauseMenu", "menu_pause_libretro")
            if (st.raAchievements) append("cheevos_enable = \"true\"\n")
            append("#include \"").append(mainConfig).append("\"\n")
        }
        // A core that plays several consoles (Genesis Plus GX: Genesis, Master System, Game Gear)
        // left on "Auto" can pick the wrong one. Set the right console in a core options file of
        // this system's own, so setting Genesis never changes how Game Gear games run.
        val forced = coreIdFromPath(intent.getStringExtra("LIBRETRO"))?.let { forcedCoreOptions(it, system.id) }.orEmpty()
        for (folder in folders) {
            val ok = runCatching {
                val doc = findOrCreate(activity, folder) ?: error("couldn't create the file")
                val coreOptionLines = if (forced.isEmpty()) "" else runCatching {
                    val opt = findOrCreate(activity, folder, "taco-launcher-${system.id}.opt") ?: error("no options file")
                    val old = runCatching {
                        activity.contentResolver.openInputStream(opt)?.use { it.readBytes().toString(Charsets.UTF_8) }
                    }.getOrNull().orEmpty()
                    activity.contentResolver.openOutputStream(opt, "wt")?.use {
                        it.write(mergeCoreOptions(old, forced).toByteArray())
                    } ?: error("couldn't write the options file")
                    // First value wins in RetroArch's settings files, so these beat the
                    // per-core setting further down.
                    "global_core_options = \"true\"\ncore_options_path = \"" + toFilePath(opt) + "\"\n"
                }.getOrDefault("")
                // RetroArch looks for Taco Launcher's look next to this settings file, so it goes
                // in the same folder. If it can't be put there, the game starts the usual way.
                val lookDir = if (lookSpec != null || tvSpec != null) runCatching {
                    HardwareLooks.place(activity, folder, coreName, gameName, lookPreset, lookGlsl)
                }.getOrNull() else null
                val finalText = text.replace(CORE_OPTS, coreOptionLines).replace(PLACEMENT, if (lookDir == null) normalPlacement else buildString {
                    append(lookPlacement)
                    // RetroArch's settings folder for this game: Taco Launcher's own, so EmuDeck's
                    // per-system extras (bezels, stretched sizes, shaders) can't win over the look.
                    append("rgui_config_directory = \"").append(lookDir).append("\"\n")
                    // Only what you save yourself goes in that folder, so it's always used:
                    // save a shader or Core Overrides in RetroArch and it stays for that system.
                    if (st.raExtras != "none") append("auto_overrides_enable = \"true\"\n")
                    // Core options too (one file per core in that folder). A core like Genesis Plus GX
                    // runs Genesis, Master System and Game Gear; an option set for one system (such as
                    // forcing Genesis hardware) would give Game Gear games wrong colors and picture size.
                    append("global_core_options = \"false\"\n")
                })
                activity.contentResolver.openOutputStream(doc, "wt")?.use { it.write(finalText.toByteArray()) }
                    ?: error("couldn't write the file")
                intent.putExtra("CONFIGFILE", toFilePath(doc))
            }.onFailure { lastError = it.message ?: it.javaClass.simpleName }.isSuccess
            if (ok) { lastError = null; return true }
        }
        false
    }.getOrElse { lastError = it.message ?: it.javaClass.simpleName; false }

    /** Height of the status bar (or camera cut-out, whichever is taller) at the top of the screen. */
    private fun statusBarHeight(activity: MainActivity): Int = runCatching {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            activity.windowManager.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(
                android.view.WindowInsets.Type.statusBars() or android.view.WindowInsets.Type.displayCutout()).top
        } else {
            val id = activity.resources.getIdentifier("status_bar_height", "dimen", "android")
            if (id > 0) activity.resources.getDimensionPixelSize(id) else 0
        }
    }.getOrDefault(0)

    private fun findOrCreate(activity: MainActivity, tree: Uri, name: String = FILE_NAME): Uri? {
        val resolver = activity.contentResolver
        val rootId = DocumentsContract.getTreeDocumentId(tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, rootId)
        resolver.query(children, arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        ), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                if (c.getString(1) == name) return DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0))
            }
        }
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, rootId)
        return DocumentsContract.createDocument(resolver, parent, "application/octet-stream", name)
    }
}

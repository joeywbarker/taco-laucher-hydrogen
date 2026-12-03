package com.pockettaco.salsa

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/**
 * "Real hardware" screen looks for handheld systems in RetroArch: the old LCD's colors, its
 * pixel grid, a border that looks like the console around the screen, and the picture shown at
 * the real console's screen size on your phone.
 *
 * How it reaches RetroArch: see [place]. In short, these games use a RetroArch settings folder
 * of Taco Launcher's own ("taco-config" in your games folder), where the look is the global
 * shader and anything you save yourself wins over it.
 *
 * The shader files and pictures ship inside the app (assets/looks) and are copied once to
 * "taco-looks" in that same games folder, because RetroArch can't read inside another app.
 */
object HardwareLooks {
    /** Bump when anything in assets/looks changes, so phones get the new files. */
    private const val ASSETS_VERSION = "2"
    private const val ASSETS_DIR = "taco-looks"

    /**
     * One handheld's real screen. [widthMm] is the width of the lit picture on the real console
     * (null: there is no real screen to match). [par] is how much wider than tall each pixel is.
     */
    data class Spec(
        val id: String, val name: String, val widthMm: Float?, val nativeW: Int, val nativeH: Int,
        val par: Float = 1f, val sizeNote: String,
    ) {
        val heightMm: Float? get() = widthMm?.let { it * nativeH / (nativeW * par) }
    }

    val SPECS = listOf(
        Spec("gb", "Game Boy", 47f, 160, 144,
            sizeNote = "47 × 43 mm (about 2.5 in across the corners). Bigger than the Game Boy Color's screen."),
        Spec("gbc", "Game Boy Color", 44f, 160, 144,
            sizeNote = "44 × 40 mm (about 2.3 in). A little smaller than the original Game Boy's 47 × 43 mm."),
        Spec("gba", "Game Boy Advance", 61.2f, 240, 160,
            sizeNote = "61.2 × 40.8 mm (2.9 in)."),
        Spec("gg", "Game Gear", 65f, 160, 144, par = 1.2f,
            sizeNote = "About 65 × 49 mm (3.2 in). Its pixels are a little wider than tall."),
        Spec("lynx", "Atari Lynx", 75f, 160, 102,
            sizeNote = "About 75 × 48 mm (3.5 in). Slightly wider than your phone, so it is shown almost as wide as the screen, with a sliver of border at the sides."),
        Spec("ngp", "Neo Geo Pocket / Color", 49.7f, 160, 152,
            sizeNote = "About 50 × 47 mm (2.7 in)."),
        Spec("ws", "WonderSwan", 53.2f, 224, 144,
            sizeNote = "About 53 × 34 mm (2.5 in)."),
        Spec("wsc", "WonderSwan Color", 59.8f, 224, 144,
            sizeNote = "About 60 × 38 mm (2.8 in)."),
    )

    fun spec(system: String) = SPECS.firstOrNull { it.id == system }

    /** RetroArch's own name for each core (the folder it looks in for saved shaders). */
    private val CORE_NAMES = mapOf(
        "mgba" to "mGBA", "gambatte" to "Gambatte", "sameboy" to "SameBoy", "gearboy" to "Gearboy",
        "vbam" to "VBA-M", "vba_next" to "VBA Next", "gpsp" to "gpSP", "tgbdual" to "TGB Dual",
        "genesis_plus_gx" to "Genesis Plus GX", "picodrive" to "PicoDrive", "gearsystem" to "Gearsystem",
        "smsplus" to "SMS Plus GX", "handy" to "Handy", "mednafen_lynx" to "Beetle Lynx", "holani" to "Holani",
        "mednafen_ngp" to "Beetle NeoPop", "race" to "RACE", "mednafen_wswan" to "Beetle WonderSwan",
    )

    /** "real", "sharp" or "fill": how big the picture is. */
    fun scale(spec: Spec, sizeMode: String, pxPerMm: Float, availW: Float, availH: Float): Float {
        val fit = minOf(availW / (spec.nativeW * spec.par), availH / spec.nativeH)
        val real = spec.widthMm?.let { it * pxPerMm / (spec.nativeW * spec.par) } ?: fit
        return when (sizeMode) {
            "fill" -> fit
            "sharp" -> {
                val whole = Math.round(minOf(real, fit, availW * 0.94f / (spec.nativeW * spec.par))).toFloat()
                (if (whole > fit) kotlin.math.floor(fit) else whole).coerceAtLeast(1f)
            }
            // A console screen wider than the phone (the Lynx) keeps a sliver of its border at
            // the sides instead of running edge to edge.
            else -> minOf(real, fit, availW * 0.94f / (spec.nativeW * spec.par))
        }
    }

    /**
     * Pixels per millimetre on this phone's screen. The Galaxy S26 Ultra's panel is 73.4 mm wide
     * (6.9 in, 19.5:9); its short side in pixels covers exactly that, whatever resolution is set.
     */
    fun pxPerMm(context: Context, shortSidePx: Int): Float {
        val model = android.os.Build.MODEL ?: ""
        if (model.startsWith("SM-S948")) return shortSidePx / 73.4f
        val m = context.resources.displayMetrics
        val dpi = (m.xdpi + m.ydpi) / 2f
        val use = if (dpi in 150f..900f) dpi else m.densityDpi.toFloat()
        // displayMetrics can describe a different resolution from the one RetroArch draws at.
        val metricsShort = minOf(m.widthPixels, m.heightPixels).takeIf { it > 0 } ?: shortSidePx
        return use / 25.4f * shortSidePx / metricsShort
    }

    private fun f(v: Float) = String.format(java.util.Locale.US, "%.4f", v)

    /** The shader preset text for [spec] at picture size [s] (times the console's own pixels). */
    fun presetText(spec: Spec, s: Float): String {
        val a = "../$ASSETS_DIR/"
        val sb = StringBuilder("# Written by Taco Launcher: ${spec.name} real-hardware look.\n" +
            "# Save your own shader in RetroArch (Shaders → Save) and yours is used instead.\n")
        fun gridAndBorder(first: Int, border: String, grid: Float, extraParams: List<String>, extraValues: String) {
            sb.append("shaders = \"${first + 2}\"\n")
            sb.append("shader$first = \"${a}shaders/lcd-grid.slang\"\nfilter_linear$first = \"false\"\nscale_type$first = \"viewport\"\n")
            val b = first + 1
            sb.append("shader$b = \"${a}shaders/gb-pass-5.slang\"\nfilter_linear$b = \"true\"\n")
            sb.append("parameters = \"").append((listOf("video_scale", "PAR", "GRID_STRENGTH") + extraParams).joinToString(";")).append("\"\n")
            sb.append("video_scale = \"${f(s)}\"\nPAR = \"${f(spec.par)}\"\nGRID_STRENGTH = \"${f(grid)}\"\n")
            sb.append(extraValues)
            sb.append("textures = \"BORDER\"\nBORDER = \"${a}images/$border\"\nBORDER_linear = \"true\"\n")
            sb.append("BORDER_wrap_mode = \"clamp_to_border\"\nBORDER_mipmap = \"false\"\n")
        }
        fun ghost(i: Int) = "shader$i = \"${a}shaders/feedback.slang\"\nfilter_linear$i = \"false\"\n"
        fun color(i: Int, file: String) = "shader$i = \"${a}shaders/$file\"\nfilter_linear$i = \"false\"\n"
        /** Ghosting + LCD colors (taco-screen) + grid + border. */
        fun lcd(border: String, grid: Float, mix: Float, sat: Float, bright: Float, black: Float,
                tint: Triple<Float, Float, Float> = Triple(1f, 1f, 1f)) {
            sb.append(ghost(0)).append(color(1, "taco-screen.slang"))
            gridAndBorder(2, border, grid,
                listOf("mixfactor", "ts_saturation", "ts_brightness", "ts_black", "ts_tint_r", "ts_tint_g", "ts_tint_b"),
                "mixfactor = \"${f(mix)}\"\nts_saturation = \"${f(sat)}\"\nts_brightness = \"${f(bright)}\"\n" +
                    "ts_black = \"${f(black)}\"\nts_tint_r = \"${f(tint.first)}\"\nts_tint_g = \"${f(tint.second)}\"\n" +
                    "ts_tint_b = \"${f(tint.third)}\"\n")
        }
        when (spec.id) {
            // The original Game Boy: the green dot-matrix screen with its soft shadows (libretro's
            // console-border "dmg" look).
            "gb" -> {
                sb.append("shaders = \"6\"\n")
                sb.append("shader0 = \"${a}shaders/gb-pass0.slang\"\nfilter_linear0 = \"false\"\nscale_type0 = \"viewport\"\nscale0 = \"1.0\"\nalias0 = \"PASS0\"\n")
                sb.append("shader1 = \"${a}shaders/gb-pass1.slang\"\nalias1 = \"ConsoleBorderGameBoyDotMatrixAlphaBlend\"\nfilter_linear1 = \"false\"\nscale_type1 = \"source\"\nscale1 = \"1.0\"\n")
                sb.append("shader2 = \"${a}shaders/gb-pass2.slang\"\nfilter_linear2 = \"false\"\nscale_type2 = \"source\"\nscale2 = \"1.0\"\nalias2 = \"PASS2\"\n")
                sb.append("shader3 = \"${a}shaders/gb-pass3.slang\"\nfilter_linear3 = \"false\"\nscale_type3 = \"source\"\nscale3 = \"1.0\"\nalias3 = \"PASS3\"\n")
                sb.append("shader4 = \"${a}shaders/gb-pass4.slang\"\nfilter_linear4 = \"false\"\nscale_type4 = \"source\"\nscale4 = \"1.0\"\nalias4 = \"PASS4\"\n")
                sb.append("shader5 = \"${a}shaders/gb-pass-5.slang\"\nfilter_linear5 = \"true\"\n")
                sb.append("parameters = \"video_scale\"\nvideo_scale = \"${f(s)}\"\n")
                sb.append("textures = \"COLOR_PALETTE;BACKGROUND;BORDER\"\n")
                sb.append("COLOR_PALETTE = \"${a}images/dmg-palette.png\"\nCOLOR_PALETTE_linear = \"false\"\n")
                sb.append("BACKGROUND = \"${a}images/dmg-background.png\"\nBACKGROUND_linear = \"true\"\n")
                sb.append("BORDER = \"${a}images/dmg-border-square-4x.png\"\nBORDER_linear = \"true\"\n")
            }
            // Game Boy Color / Advance: libretro's console-border looks (the LCD's real colors,
            // a little ghosting, the pixel grid and the console's border).
            "gbc", "gba" -> {
                sb.append(ghost(0)).append(color(1, if (spec.id == "gbc") "gbc-color.slang" else "gba-color.slang"))
                gridAndBorder(2, if (spec.id == "gbc") "color-border-square-4x.png" else "gba-border-square-4x.png",
                    0.15f, listOf("mixfactor"), "mixfactor = \"0.50\"\n")
            }
            // Backlit, low-contrast colour LCD with a little smearing.
            "gg" -> lcd("gg-border-square-4x.png", 0.10f, 0.40f, 0.90f, 0.95f, 0.06f, Triple(0.98f, 1f, 1.02f))
            // Backlit LCD: grey blacks, slightly cool, noticeable ghosting.
            "lynx" -> lcd("lynx-border-square-4x.png", 0.06f, 0.45f, 0.90f, 1.0f, 0.05f, Triple(0.97f, 1f, 1.03f))
            // Unlit reflective screen: dimmer, softer colours.
            "ngp" -> lcd("ngpc-border-square-4x.png", 0.12f, 0.30f, 0.80f, 0.90f, 0.07f)
            // Grey-green unlit LCD with heavy ghosting.
            "ws" -> lcd("ws-border-square-4x.png", 0.15f, 0.60f, 0.0f, 0.88f, 0.12f, Triple(0.93f, 0.98f, 0.86f))
            "wsc" -> lcd("wsc-border-square-4x.png", 0.15f, 0.45f, 0.75f, 0.85f, 0.08f)
        }
        return sb.toString()
    }

    /** The video cable a home console was usually played through, and how it looked on a tube TV. */
    enum class Signal(val label: String, val about: String) {
        RF("RF (antenna)", "The aerial plug on the back of the TV: soft, a little smeared, colours bleeding into each other, with the fuzz and rainbow edges of RF."),
        COMPOSITE("AV (composite)", "The yellow AV cable: softer than today's picture, with colour bleed that blends dithered patterns (like waterfalls and shadows) the way the artists intended."),
        COMPONENT("Component", "The best cable most homes had: a clean, sharp picture with no colour bleed, still on a curved tube TV with scanlines."),
    }

    /** A home console and the signal it gets. */
    data class Tv(val id: String, val name: String, val signal: Signal)

    val TVS = listOf(
        Tv("atari2600", "Atari 2600", Signal.RF), Tv("atari5200", "Atari 5200", Signal.RF),
        Tv("atari7800", "Atari 7800", Signal.RF), Tv("colecovision", "ColecoVision", Signal.RF),
        Tv("intellivision", "Intellivision", Signal.RF), Tv("c64", "Commodore 64", Signal.RF),
        Tv("nes", "NES", Signal.RF), Tv("fds", "Famicom Disk System", Signal.RF),
        Tv("sg1000", "SG-1000", Signal.RF), Tv("sms", "Master System", Signal.RF),
        Tv("pce", "TurboGrafx-16 / PC Engine", Signal.RF), Tv("msx", "MSX", Signal.COMPOSITE),
        Tv("genesis", "Genesis / Mega Drive", Signal.COMPOSITE), Tv("segacd", "Sega CD", Signal.COMPOSITE),
        Tv("sega32x", "Sega 32X", Signal.COMPOSITE), Tv("pcecd", "TurboGrafx-CD", Signal.COMPOSITE),
        Tv("snes", "SNES", Signal.COMPOSITE), Tv("neogeo", "Neo Geo", Signal.COMPOSITE),
        Tv("jaguar", "Atari Jaguar", Signal.COMPOSITE), Tv("n64", "Nintendo 64", Signal.COMPOSITE),
        Tv("psx", "PlayStation", Signal.COMPOSITE), Tv("saturn", "Sega Saturn", Signal.COMPOSITE),
        Tv("dreamcast", "Dreamcast", Signal.COMPOSITE),
        Tv("ps2", "PlayStation 2", Signal.COMPONENT), Tv("gc", "GameCube", Signal.COMPONENT),
        Tv("wii", "Wii", Signal.COMPONENT),
    )

    fun tv(system: String) = TVS.firstOrNull { it.id == system }

    /**
     * The old-TV look: the cable's signal (libretro's NTSC-adaptive: RF, composite) and then a
     * curved tube TV with scanlines and a shadow mask (CRT-Geom). [glsl] gives the version for
     * RetroArch's GL video driver; RetroArch picks whichever matches the driver it runs.
     */
    fun tvPreset(signal: Signal, glsl: Boolean): String {
        val a = "../$ASSETS_DIR/" + if (glsl) "glsl/" else "shaders/"
        val ext = if (glsl) "glsl" else "slang"
        val sb = StringBuilder("# Written by Taco Launcher: old TV look (${signal.label}).\n" +
            "# Save your own shader in RetroArch (Shaders → Save) and yours is used instead.\n")
        var i = 0
        if (signal != Signal.COMPONENT) {
            sb.append("shaders = \"3\"\n")
            sb.append("shader0 = \"${a}ntsc-pass1.$ext\"\nscale_type0 = \"source\"\nscale_x0 = \"4.0\"\nscale_y0 = \"1.0\"\n" +
                "filter_linear0 = \"false\"\nfloat_framebuffer0 = \"true\"\n")
            sb.append("shader1 = \"${a}ntsc-pass2.$ext\"\nscale_type1 = \"source\"\nscale_x1 = \"0.5\"\nscale_y1 = \"1.0\"\n" +
                "filter_linear1 = \"true\"\n")
            i = 2
        } else sb.append("shaders = \"1\"\n")
        sb.append("shader$i = \"${a}crt-geom.$ext\"\nscale_type$i = \"viewport\"\nfilter_linear$i = \"false\"\n")
        val quality = when (signal) { Signal.RF -> 2f; Signal.COMPOSITE -> 1f; Signal.COMPONENT -> 0f }
        val params = linkedMapOf(
            "CRTgamma" to 2.4f, "d" to 1.6f, "CURVATURE" to 1f, "R" to 2.2f, "cornersize" to 0.03f,
            "DOTMASK" to (if (signal == Signal.COMPONENT) 0.25f else 0.3f),
            "SHARPER" to (if (signal == Signal.COMPONENT) 2f else 1f),
            "scanline_weight" to 0.3f,
        )
        if (signal != Signal.COMPONENT) params["quality"] = quality
        sb.append("parameters = \"").append(params.keys.joinToString(";")).append("\"\n")
        params.forEach { (k, v) -> sb.append(k).append(" = \"").append(f(v)).append("\"\n") }
        return sb.toString()
    }

    /** Library name RetroArch uses for the core in [intent], or null if we don't know it. */
    fun coreName(libretroPath: String?): String? {
        val id = libretroPath?.substringAfterLast('/')?.removeSuffix("_libretro_android.so") ?: return null
        return CORE_NAMES[id]
    }

    /** RetroArch's settings folder for games with Taco Launcher's look (inside the games folder). */
    private const val CONFIG_DIR = "taco-config"

    /**
     * Puts the look in place for one game. Returns the folder RetroArch should use as its own
     * settings folder for this game ("taco-config" in the games folder), or null when the look
     * isn't used ([preset] null) or couldn't be put in place.
     *
     * Why a separate settings folder: RetroArch looks in its usual settings folder first, and
     * EmuDeck keeps its own per-system extras there (bezel overlays, stretched picture sizes,
     * shaders) that win over anything Taco Launcher sets. Games with the real-hardware look use
     * "taco-config" instead, where the look is the "global" shader: the weakest kind, so a
     * shader or setting you save yourself in RetroArch (it's saved into taco-config too) still
     * wins and stays. Your usual RetroArch folder isn't touched.
     */
    fun place(context: Context, tree: Uri, coreName: String?, gameName: String?, preset: String?, glslPreset: String? = null): String? {
        val resolver = context.contentResolver
        val root = DocumentsContract.getTreeDocumentId(tree)
        // Version 1.0.198 wrote a per-game look next to Taco Launcher's settings file; it would
        // still apply with "Your own" picked, so take it away.
        if (coreName != null && gameName != null) findChild(context, tree, root, coreName)?.let { dir ->
            findChild(context, tree, dir, "$gameName.slangp")?.let {
                runCatching { DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, it)) }
            }
        }
        if (preset == null) return null
        if (!installAssets(context, tree, root)) return null
        val dir = dirOf(context, tree, root, CONFIG_DIR) ?: return null
        val doc = fileOf(context, tree, dir, "global.slangp") ?: return null
        resolver.openOutputStream(doc, "wt")?.use { it.write(preset.toByteArray()) } ?: return null
        // A GL version, for when RetroArch runs its GL video driver (it picks the one it can use).
        if (glslPreset != null) {
            val g = fileOf(context, tree, dir, "global.glslp") ?: return null
            resolver.openOutputStream(g, "wt")?.use { it.write(glslPreset.toByteArray()) } ?: return null
        } else findChild(context, tree, dir, "global.glslp")?.let {
            runCatching { DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, it)) }
        }
        return toFilePath(DocumentsContract.buildDocumentUriUsingTree(tree, dir))
    }

    /** Copies assets/looks to "taco-looks" in the games folder, once per app version of them. */
    private fun installAssets(context: Context, tree: Uri, root: String): Boolean = runCatching {
        val resolver = context.contentResolver
        val base = dirOf(context, tree, root, ASSETS_DIR) ?: return false
        findChild(context, tree, base, "version.txt")?.let { id ->
            val have = resolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, id))
                ?.use { it.readBytes().toString(Charsets.UTF_8).trim() }
            if (have == ASSETS_VERSION) return true
        }
        for (sub in listOf("shaders", "glsl", "images")) {
            val dir = dirOf(context, tree, base, sub) ?: return false
            for (name in context.assets.list("looks/$sub").orEmpty()) {
                val doc = fileOf(context, tree, dir, name) ?: return false
                context.assets.open("looks/$sub/$name").use { input ->
                    resolver.openOutputStream(doc, "wt")?.use { input.copyTo(it) } ?: return false
                }
            }
        }
        val v = fileOf(context, tree, base, "version.txt") ?: return false
        resolver.openOutputStream(v, "wt")?.use { it.write(ASSETS_VERSION.toByteArray()) }
        true
    }.getOrDefault(false)

    private fun findChild(context: Context, tree: Uri, parentId: String, name: String): String? {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        context.contentResolver.query(children, arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        ), null, null, null)?.use { c ->
            while (c.moveToNext()) if (c.getString(1) == name) return c.getString(0)
        }
        return null
    }

    private fun dirOf(context: Context, tree: Uri, parentId: String, name: String): String? =
        findChild(context, tree, parentId, name) ?: DocumentsContract.createDocument(context.contentResolver,
            DocumentsContract.buildDocumentUriUsingTree(tree, parentId), DocumentsContract.Document.MIME_TYPE_DIR, name)
            ?.let { DocumentsContract.getDocumentId(it) }

    private fun fileOf(context: Context, tree: Uri, parentId: String, name: String): Uri? =
        findChild(context, tree, parentId, name)?.let { DocumentsContract.buildDocumentUriUsingTree(tree, it) }
            ?: DocumentsContract.createDocument(context.contentResolver,
                DocumentsContract.buildDocumentUriUsingTree(tree, parentId), "application/octet-stream", name)
}

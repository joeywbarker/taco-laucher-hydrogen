package com.pockettaco.salsa

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.LinearLayout

/**
 * Android's folder picker always opens full screen, so its "Use this folder" button ends up under
 * the Pocket Taco. While Taco Launcher has the picker open, the button helper shows a bar of its
 * own just above the Taco Line with "Use this folder" and "Cancel", and presses the picker's real
 * buttons for you (including the "Allow" question after it). Start on the controller does the same.
 * Nothing here runs unless Taco Launcher opened the picker.
 */
class FolderPickerBar(private val service: AccessibilityService) {
    private var bar: LinearLayout? = null
    /** After "Use this folder", Android asks "Allow access?": answer it for a few seconds. */
    @Volatile private var allowUntil = 0L

    private val wm get() = service.getSystemService(WindowManager::class.java)

    fun isPicker(pkg: String?) = pkg != null && "documentsui" in pkg

    /** Called on every window change. */
    fun onWindowChanged(pkg: String?) {
        val picking = ButtonMapperState.pickingFolder
        if (picking && isPicker(pkg)) {
            show()
            if (System.currentTimeMillis() < allowUntil) service.mainLooperPost(300) { pressAllow() }
        } else if (pkg != null && pkg != "com.android.systemui") {
            hide()
            if (!isPicker(pkg)) ButtonMapperState.pickingFolder = false
        }
    }

    fun useThisFolder() {
        val root = service.rootInActiveWindow ?: return
        val ids = listOf("com.android.documentsui:id/action_menu_select", "com.google.android.documentsui:id/action_menu_select",
            "com.android.documentsui:id/button_select", "com.google.android.documentsui:id/button_select")
        val byId = ids.firstNotNullOfOrNull { id -> root.findAccessibilityNodeInfosByViewId(id).firstOrNull() }
        val node = byId ?: listOf("Use this folder", "USE THIS FOLDER", "Select", "SELECT").firstNotNullOfOrNull { t ->
            root.findAccessibilityNodeInfosByText(t).firstOrNull()
        }
        if (node != null && click(node)) allowUntil = System.currentTimeMillis() + 6000
        service.mainLooperPost(400) { pressAllow() }
    }

    fun cancel() {
        ButtonMapperState.pickingFolder = false
        hide()
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
    }

    /** The "Allow Taco Launcher to access files in …?" question: press Allow (only right after Use this folder). */
    private fun pressAllow() {
        if (System.currentTimeMillis() > allowUntil) return
        val root = service.rootInActiveWindow ?: return
        if (!isPicker(root.packageName?.toString())) return
        val node = root.findAccessibilityNodeInfosByViewId("android:id/button1").firstOrNull()
            ?: listOf("Allow", "ALLOW").firstNotNullOfOrNull { root.findAccessibilityNodeInfosByText(it).firstOrNull() }
            ?: return
        if (click(node)) allowUntil = 0L
    }

    private fun click(node: AccessibilityNodeInfo): Boolean {
        var n: AccessibilityNodeInfo? = node
        while (n != null) {
            if (n.isClickable) return n.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            n = n.parent
        }
        return false
    }

    private fun show() {
        if (bar != null) return
        val d = service.resources.displayMetrics.density
        val screen = wm.currentWindowMetrics.bounds
        val covered = runCatching { Settings(service).coveredFraction }.getOrDefault(0.4f)
        val barH = (76 * d).toInt()
        val lineY = (screen.height() * (1f - covered)).toInt()
        fun button(label: String, bg: Int, fg: Int, onClick: () -> Unit) = Button(service).apply {
            text = label
            textSize = 17f
            setTextColor(fg)
            setBackgroundColor(bg)
            setOnClickListener { onClick() }
        }
        val layout = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#EE101014"))
            val pad = (8 * d).toInt()
            setPadding(pad, pad, pad, pad)
            addView(button("✓ Use this folder (Start)", Color.parseColor("#FFD25A"), Color.BLACK) { useThisFolder() },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 2f).apply { marginEnd = pad })
            addView(button("✕ Cancel", Color.parseColor("#444450"), Color.WHITE) { cancel() },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, barH,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            // Sits right on the Taco Line, inside the part of the screen you can see.
            y = (lineY - barH).coerceAtLeast(0)
        }
        runCatching { wm.addView(layout, params); bar = layout }
    }

    fun hide() {
        val b = bar ?: return
        bar = null
        runCatching { wm.removeView(b) }
    }
}

private val pickerHandler = android.os.Handler(android.os.Looper.getMainLooper())
private fun AccessibilityService.mainLooperPost(delayMs: Long, block: () -> Unit) {
    pickerHandler.postDelayed({ runCatching(block) }, delayMs)
}

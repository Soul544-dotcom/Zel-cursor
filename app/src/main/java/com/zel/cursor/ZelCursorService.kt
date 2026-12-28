package com.zel.cursor

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.SharedPreferences
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import kotlin.math.min

class ZelCursorService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var overlay: CursorOverlay? = null

    // Only true when the overlay is really showing. Keys are consumed ONLY when active.
    private var active = false
    private var scrollMode = false

    // Cursor movement state
    private var currentDx = 0
    private var currentDy = 0
    private var holdStartTime = 0L
    private var moveRunnable: Runnable? = null

    // Scroll state
    private var currentScrollDir = 0
    private var scrollRunnable: Runnable? = null
    private var gestureInFlight = false

    // Center key / long press state
    private var longPressTriggered = false
    private var centerDown = false
    private var longPressRunnable: Runnable? = null

    // BACK key consumed on DOWN (to leave scroll mode) must also be consumed on UP
    private var backConsumed = false

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == Prefs.KEY_ENABLED || key == Prefs.KEY_TARGETS) {
            handler.post { reevaluate() }
        }
    }

    // ---------------------------------------------------------------- lifecycle

    override fun onServiceConnected() {
        super.onServiceConnected()
        overlay = CursorOverlay(this)
        Prefs.get(this).registerOnSharedPreferenceChangeListener(prefsListener)
        reevaluate()
    }

    override fun onInterrupt() {
        // Nothing to do.
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        Prefs.get(this).unregisterOnSharedPreferenceChangeListener(prefsListener)
        deactivate()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        Prefs.get(this).unregisterOnSharedPreferenceChangeListener(prefsListener)
        deactivate()
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        var pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) {
            // Could be our own overlay window or our own settings activity: ask the active window.
            pkg = rootInActiveWindow?.packageName?.toString() ?: pkg
        }
        applyForPackage(pkg)
    }

    private fun reevaluate() {
        val pkg = rootInActiveWindow?.packageName?.toString()
        if (pkg == null) {
            if (!Prefs.isEnabled(this)) deactivate()
            return
        }
        applyForPackage(pkg)
    }

    private fun applyForPackage(pkg: String) {
        if (Prefs.isEnabled(this) && Prefs.getTargets(this).contains(pkg)) {
            activate()
        } else {
            deactivate()
        }
    }

    // ---------------------------------------------------------------- activation

    private fun activate() {
        if (!Prefs.isEnabled(this)) return
        val ov = overlay ?: return
        if (active && ov.isShowing()) return
        ov.show()
        active = ov.isShowing()
        scrollMode = false
        stopMoving()
        stopScrolling()
    }

    private fun deactivate() {
        active = false
        scrollMode = false
        centerDown = false
        longPressTriggered = false
        backConsumed = false
        longPressRunnable?.let { handler.removeCallbacks(it) }
        longPressRunnable = null
        stopMoving()
        stopScrolling()
        overlay?.hide()
    }

    private fun stopMoving() {
        currentDx = 0
        currentDy = 0
        moveRunnable?.let { handler.removeCallbacks(it) }
        moveRunnable = null
    }

    private fun stopScrolling() {
        currentScrollDir = 0
        scrollRunnable?.let { handler.removeCallbacks(it) }
        scrollRunnable = null
    }

    // ---------------------------------------------------------------- key handling

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event == null) return false
        if (!active) return false
        // Safety: if overlay vanished, stop consuming keys.
        if (overlay?.isShowing() != true) {
            deactivate()
            return false
        }

        val code = event.keyCode
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                when (code) {
                    KeyEvent.KEYCODE_DPAD_UP,
                    KeyEvent.KEYCODE_DPAD_DOWN,
                    KeyEvent.KEYCODE_DPAD_LEFT,
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (scrollMode) handleScrollKey(code, true) else handleMoveKey(code, true)
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER -> {
                        if (!centerDown) {
                            centerDown = true
                            longPressTriggered = false
                            val r = Runnable {
                                longPressTriggered = true
                                setScrollMode(!scrollMode)
                            }
                            longPressRunnable = r
                            handler.postDelayed(r, Prefs.getLongPressMs(this))
                        }
                        return true
                    }
                    KeyEvent.KEYCODE_BACK,
                    KeyEvent.KEYCODE_ESCAPE -> {
                        if (scrollMode) {
                            backConsumed = true
                            setScrollMode(false)
                            return true
                        }
                        return false
                    }
                }
            }
            KeyEvent.ACTION_UP -> {
                when (code) {
                    KeyEvent.KEYCODE_DPAD_UP,
                    KeyEvent.KEYCODE_DPAD_DOWN,
                    KeyEvent.KEYCODE_DPAD_LEFT,
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (scrollMode) handleScrollKey(code, false) else handleMoveKey(code, false)
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER -> {
                        longPressRunnable?.let { handler.removeCallbacks(it) }
                        longPressRunnable = null
                        val wasDown = centerDown
                        centerDown = false
                        if (wasDown && !longPressTriggered) {
                            performClick()
                        }
                        longPressTriggered = false
                        return true
                    }
                    KeyEvent.KEYCODE_BACK,
                    KeyEvent.KEYCODE_ESCAPE -> {
                        if (backConsumed) {
                            backConsumed = false
                            return true
                        }
                        return false
                    }
                }
            }
        }
        return false
    }

    private fun setScrollMode(enabled: Boolean) {
        if (scrollMode == enabled) return
        scrollMode = enabled
        // Changing mode stops any running movement / scrolling loops.
        stopMoving()
        stopScrolling()
        try {
            Toast.makeText(
                this,
                if (enabled) "Scroll mode ON" else "Scroll mode OFF",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            // ignore
        }
    }

    // ---------------------------------------------------------------- cursor movement

    private fun handleMoveKey(code: Int, down: Boolean) {
        val wasIdle = currentDx == 0 && currentDy == 0
        when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> if (down) currentDy = -1 else if (currentDy == -1) currentDy = 0
            KeyEvent.KEYCODE_DPAD_DOWN -> if (down) currentDy = 1 else if (currentDy == 1) currentDy = 0
            KeyEvent.KEYCODE_DPAD_LEFT -> if (down) currentDx = -1 else if (currentDx == -1) currentDx = 0
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (down) currentDx = 1 else if (currentDx == 1) currentDx = 0
        }
        val idleNow = currentDx == 0 && currentDy == 0
        if (idleNow) {
            moveRunnable?.let { handler.removeCallbacks(it) }
            moveRunnable = null
            return
        }
        if (wasIdle) holdStartTime = SystemClock.uptimeMillis()
        if (moveRunnable == null) startMoveLoop()
    }

    private fun startMoveLoop() {
        val r = object : Runnable {
            override fun run() {
                if (!active || scrollMode || (currentDx == 0 && currentDy == 0)) {
                    moveRunnable = null
                    return
                }
                val ov = overlay
                if (ov == null) {
                    moveRunnable = null
                    return
                }
                val heldSeconds = (SystemClock.uptimeMillis() - holdStartTime) / 1000f
                val base = 3f * Prefs.getCursorSpeed(this@ZelCursorService) *
                    resources.displayMetrics.density
                val acceleration = 1f + min(heldSeconds, 3f) * 2f
                val step = base * acceleration
                ov.move(currentDx * step, currentDy * step)
                handler.postDelayed(this, 16L)
            }
        }
        moveRunnable = r
        handler.post(r)
    }

    // ---------------------------------------------------------------- click

    private fun performClick() {
        val ov = overlay ?: return
        val x = ov.x
        val y = ov.y
        if (clickNodeAt(x, y)) return
        dispatchTap(x, y)
    }

    private fun clickNodeAt(x: Float, y: Float): Boolean {
        return try {
            val root = rootInActiveWindow ?: return false
            val node = findClickableNodeAt(root, x.toInt(), y.toInt(), 0) ?: return false
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        } catch (e: Exception) {
            false
        }
    }

    private fun findClickableNodeAt(
        node: AccessibilityNodeInfo?,
        x: Int,
        y: Int,
        depth: Int
    ): AccessibilityNodeInfo? {
        if (node == null || depth > MAX_DEPTH) return null
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (!bounds.contains(x, y)) return null
        for (i in node.childCount - 1 downTo 0) {
            val found = findClickableNodeAt(node.getChild(i), x, y, depth + 1)
            if (found != null) return found
        }
        return if (node.isClickable && node.isVisibleToUser) node else null
    }

    private fun dispatchTap(x: Float, y: Float) {
        try {
            val path = Path().apply { moveTo(x, y) }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, 50L))
                .build()
            dispatchGesture(gesture, null, null)
        } catch (e: Exception) {
            // ignore
        }
    }

    // ---------------------------------------------------------------- scroll mode

    private fun handleScrollKey(code: Int, down: Boolean) {
        val dir = when (code) {
            KeyEvent.KEYCODE_DPAD_DOWN -> DIR_DOWN
            KeyEvent.KEYCODE_DPAD_UP -> DIR_UP
            KeyEvent.KEYCODE_DPAD_RIGHT -> DIR_RIGHT
            KeyEvent.KEYCODE_DPAD_LEFT -> DIR_LEFT
            else -> 0
        }
        if (dir == 0) return
        if (down) {
            currentScrollDir = dir
            if (scrollRunnable == null) startScrollLoop()
        } else if (currentScrollDir == dir) {
            stopScrolling()
        }
    }

    private fun startScrollLoop() {
        val r = object : Runnable {
            override fun run() {
                if (!active || !scrollMode || currentScrollDir == 0) {
                    scrollRunnable = null
                    return
                }
                scrollStep(currentScrollDir)
                handler.postDelayed(this, 80L)
            }
        }
        scrollRunnable = r
        handler.post(r)
    }

    private fun scrollStep(dir: Int) {
        val ov = overlay ?: return
        val x = ov.x
        val y = ov.y
        try {
            val root = rootInActiveWindow
            val node = if (root != null) findScrollableNodeAt(root, x.toInt(), y.toInt(), 0) else null
            if (node != null) {
                val forward = dir == DIR_DOWN || dir == DIR_RIGHT
                val directional = when (dir) {
                    DIR_DOWN -> AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_DOWN.id
                    DIR_UP -> AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_UP.id
                    DIR_RIGHT -> AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_RIGHT.id
                    else -> AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_LEFT.id
                }
                val done = node.performAction(directional)
                if (!done) {
                    node.performAction(
                        if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                        else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                    )
                }
            } else {
                swipe(dir, x, y)
            }
        } catch (e: Exception) {
            // ignore
        }
    }

    private fun findScrollableNodeAt(
        node: AccessibilityNodeInfo?,
        x: Int,
        y: Int,
        depth: Int
    ): AccessibilityNodeInfo? {
        if (node == null || depth > MAX_DEPTH) return null
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (!bounds.contains(x, y)) return null
        for (i in node.childCount - 1 downTo 0) {
            val found = findScrollableNodeAt(node.getChild(i), x, y, depth + 1)
            if (found != null) return found
        }
        return if (node.isScrollable && node.isVisibleToUser) node else null
    }

    private fun swipe(dir: Int, cx: Float, cy: Float) {
        if (gestureInFlight) return
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()
        val path = Path()
        when (dir) {
            DIR_DOWN -> { // content moves up: swipe upward
                path.moveTo(cx, h * 0.75f); path.lineTo(cx, h * 0.25f)
            }
            DIR_UP -> {
                path.moveTo(cx, h * 0.25f); path.lineTo(cx, h * 0.75f)
            }
            DIR_RIGHT -> {
                path.moveTo(w * 0.25f, cy); path.lineTo(w * 0.75f, cy)
            }
            else -> {
                path.moveTo(w * 0.75f, cy); path.lineTo(w * 0.25f, cy)
            }
        }
        try {
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, 80L))
                .build()
            val callback = object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    gestureInFlight = false
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    gestureInFlight = false
                }
            }
            gestureInFlight = dispatchGesture(gesture, callback, null)
        } catch (e: Exception) {
            gestureInFlight = false
        }
    }

    companion object {
        private const val MAX_DEPTH = 80
        private const val DIR_DOWN = 1
        private const val DIR_UP = -1
        private const val DIR_RIGHT = 2
        private const val DIR_LEFT = -2
    }
}

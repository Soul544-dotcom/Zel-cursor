package com.zel.cursor

import android.content.Context
import android.graphics.PixelFormat
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.WindowManager
import android.widget.ImageView

/**
 * Draws a mouse cursor on top of everything using TYPE_ACCESSIBILITY_OVERLAY.
 * [context] must be the AccessibilityService instance.
 */
class CursorOverlay(private val context: Context) {

    private val windowManager: WindowManager =
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var view: ImageView? = null
    private var params: WindowManager.LayoutParams? = null
    private var attached = false
    private var positioned = false

    var x: Float = 0f
        private set
    var y: Float = 0f
        private set

    private fun screenSize(): Pair<Int, Int> {
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(dm)
        return Pair(dm.widthPixels, dm.heightPixels)
    }

    fun isShowing(): Boolean = attached && view != null

    fun show() {
        if (attached) return
        try {
            val (w, h) = screenSize()
            if (!positioned) {
                x = w / 2f
                y = h / 2f
                positioned = true
            }
            val iv = ImageView(context).apply {
                setImageResource(R.drawable.ic_cursor)
            }
            val size = (24 * context.resources.displayMetrics.density).toInt()
            val startX = x.toInt()
            val startY = y.toInt()
            val lp = WindowManager.LayoutParams(
                size,
                size,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                this.x = startX
                this.y = startY
            }
            windowManager.addView(iv, lp)
            view = iv
            params = lp
            attached = true
        } catch (e: Exception) {
            view = null
            params = null
            attached = false
        }
    }

    fun hide() {
        val v = view
        if (v != null && attached) {
            try {
                windowManager.removeViewImmediate(v)
            } catch (e: Exception) {
                // ignore
            }
        }
        view = null
        params = null
        attached = false
    }

    fun update(newX: Float, newY: Float) {
        val (w, h) = screenSize()
        x = newX.coerceIn(0f, (w - 1).toFloat())
        y = newY.coerceIn(0f, (h - 1).toFloat())
        val v = view
        val lp = params
        if (!attached || v == null || lp == null) return
        try {
            lp.x = x.toInt()
            lp.y = y.toInt()
            windowManager.updateViewLayout(v, lp)
        } catch (e: Exception) {
            // ignore
        }
    }

    fun move(dx: Float, dy: Float) {
        update(x + dx, y + dy)
    }
}

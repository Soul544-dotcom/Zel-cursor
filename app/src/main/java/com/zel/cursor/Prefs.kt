package com.zel.cursor

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    const val NAME = "zel_cursor_prefs"
    const val KEY_ENABLED = "enabled"
    const val KEY_TARGETS = "target_packages"
    const val KEY_CURSOR_SPEED = "cursor_speed"
    const val KEY_SCROLL_SPEED = "scroll_speed"
    const val KEY_LONG_PRESS_MS = "long_press_ms"

    fun get(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = get(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        get(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun getTargets(context: Context): Set<String> =
        HashSet(get(context).getStringSet(KEY_TARGETS, emptySet()) ?: emptySet())

    fun setTargets(context: Context, targets: Set<String>) {
        get(context).edit().putStringSet(KEY_TARGETS, HashSet(targets)).apply()
    }

    fun addTarget(context: Context, pkg: String) {
        val set = getTargets(context).toMutableSet()
        set.add(pkg)
        setTargets(context, set)
    }

    fun removeTarget(context: Context, pkg: String) {
        val set = getTargets(context).toMutableSet()
        set.remove(pkg)
        setTargets(context, set)
    }

    fun getCursorSpeed(context: Context): Float = get(context).getFloat(KEY_CURSOR_SPEED, 1.0f)

    fun getScrollSpeed(context: Context): Float = get(context).getFloat(KEY_SCROLL_SPEED, 1.0f)

    fun getLongPressMs(context: Context): Long = get(context).getLong(KEY_LONG_PRESS_MS, 5000L)
}

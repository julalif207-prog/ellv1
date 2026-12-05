package com.ellv1.overlay

import android.content.Context

class Ellv1Prefs(context: Context) {
    private val prefs = context.getSharedPreferences("ellv1_prefs", Context.MODE_PRIVATE)

    var autoRunEnabled: Boolean
        get() = prefs.getBoolean("auto_run_enabled", true)
        set(value) = prefs.edit().putBoolean("auto_run_enabled", value).apply()

    var manualStop: Boolean
        get() = prefs.getBoolean("manual_stop", false)
        set(value) = prefs.edit().putBoolean("manual_stop", value).apply()

    var sensX: Float
        get() = prefs.getFloat("sens_x", 20.0f)
        set(value) = prefs.edit().putFloat("sens_x", value.coerceIn(1f, 20f)).apply()

    var sensY: Float
        get() = prefs.getFloat("sens_y", 20.0f)
        set(value) = prefs.edit().putFloat("sens_y", value.coerceIn(1f, 20f)).apply()

    var acceleration: Float
        get() = prefs.getFloat("accel", 1.2f)
        set(value) = prefs.edit().putFloat("accel", value.coerceIn(0.5f, 3.0f)).apply()

    var dragPower: Int
        get() = prefs.getInt("drag_power", 90)
        set(value) = prefs.edit().putInt("drag_power", value.coerceIn(0, 100)).apply()

    var dragSize: Int
        get() = prefs.getInt("drag_size", 68)
        set(value) = prefs.edit().putInt("drag_size", value.coerceIn(44, 104)).apply()

    var dragOpacity: Float
        get() = prefs.getFloat("drag_opacity", 0.85f)
        set(value) = prefs.edit().putFloat("drag_opacity", value.coerceIn(0.2f, 1.0f)).apply()

    var dragLocked: Boolean
        get() = prefs.getBoolean("drag_locked", false)
        set(value) = prefs.edit().putBoolean("drag_locked", value).apply()

    var dragBtnX: Int
        get() = prefs.getInt("drag_btn_x", 650)
        set(value) = prefs.edit().putInt("drag_btn_x", value).apply()

    var dragBtnY: Int
        get() = prefs.getInt("drag_btn_y", 1150)
        set(value) = prefs.edit().putInt("drag_btn_y", value).apply()
}

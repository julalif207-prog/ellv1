package com.ellv1.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.ContextCompat

class OverlayWatchdogReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val prefs = Ellv1Prefs(context)
        if (!prefs.autoRunEnabled || prefs.manualStop) return
        if (!Settings.canDrawOverlays(context)) return

        val serviceIntent = Intent(context, OverlayService::class.java)
        try {
            ContextCompat.startForegroundService(context, serviceIntent)
        } catch (_: Throwable) {
        }
    }
}

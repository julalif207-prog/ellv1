package com.ellv1.overlay

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import org.json.JSONObject
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.roundToInt

class OverlayService : Service() {

    companion object {
        @Volatile
        var isRunning: Boolean = false
    }

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: Ellv1Prefs

    // 1. Panel Utama (WebView Sensi + Drag Config)
    private lateinit var panelWebView: WebView
    private lateinit var panelParams: WindowManager.LayoutParams

    // 2. Garis Lurus Kecil Vertikal (Minimize Handle ala Zayon)
    private lateinit var minimizePill: View
    private lateinit var pillParams: WindowManager.LayoutParams

    // 3. Tombol Drag Terpisah di Layar Gameplay (Anti-Freeze, posisi independen)
    private lateinit var floatingDragBtn: TextView
    private lateinit var dragBtnParams: WindowManager.LayoutParams
    private var dragBtnVisible = false

    private val executor = Executors.newSingleThreadExecutor()
    private val dragInProgress = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var viewsAttached = false

    private val watchdogCheckRunnable = object : Runnable {
        override fun run() {
            if (isRunning && prefs.autoRunEnabled && !prefs.manualStop) {
                ensureViewsAttached()
            }
            mainHandler.postDelayed(this, 2500L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        prefs = Ellv1Prefs(this)
        prefs.manualStop = false
        isRunning = true
        startForegroundNotification()
        ensureViewsAttached()
        mainHandler.removeCallbacks(watchdogCheckRunnable)
        mainHandler.postDelayed(watchdogCheckRunnable, 2500L)
        return START_STICKY
    }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    override fun onCreate() {
        super.onCreate()
        isRunning = true
        prefs = Ellv1Prefs(this)
        startForegroundNotification()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        setupMainPanel(overlayType)
        setupMinimizePill(overlayType)
        setupFloatingDragButton(overlayType)
        ensureViewsAttached()
        mainHandler.postDelayed(watchdogCheckRunnable, 2500L)
    }

    private fun ensureViewsAttached() {
        if (!::windowManager.isInitialized || !::panelWebView.isInitialized) return
        try {
            if (!panelWebView.isAttachedToWindow) {
                windowManager.addView(panelWebView, panelParams)
            }
        } catch (_: Throwable) {
        }
        try {
            if (!minimizePill.isAttachedToWindow) {
                windowManager.addView(minimizePill, pillParams)
            }
        } catch (_: Throwable) {
        }
        try {
            if (!floatingDragBtn.isAttachedToWindow) {
                windowManager.addView(floatingDragBtn, dragBtnParams)
            }
        } catch (_: Throwable) {
        }
        viewsAttached = true
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupMainPanel(overlayType: Int) {
        panelParams = WindowManager.LayoutParams(
            dp(286),
            dp(366),
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(24)
            y = dp(84)
        }

        panelWebView = WebView(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            addJavascriptInterface(Ellv1NativeBridge(), "Ellv1Native")
            loadUrl("file:///android_asset/mobileController.html")
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupMinimizePill(overlayType: Int) {
        pillParams = WindowManager.LayoutParams(
            dp(7),
            dp(82),
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            x = 0
            y = 0
        }

        minimizePill = View(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#38BDF8"))
                cornerRadii = floatArrayOf(0f, 0f, dp(6).toFloat(), dp(6).toFloat(), dp(6).toFloat(), dp(6).toFloat(), 0f, 0f)
            }
            alpha = 0.88f
            visibility = View.GONE
        }

        var startY = 0
        var touchStartY = 0f
        var moved = false

        minimizePill.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startY = pillParams.y
                    touchStartY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = (event.rawY - touchStartY).roundToInt()
                    if (abs(dy) > 8) moved = true
                    pillParams.y = startY + dy
                    windowManager.updateViewLayout(minimizePill, pillParams)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) restorePanel()
                    true
                }
                else -> false
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupFloatingDragButton(overlayType: Int) {
        val sizePx = dp(prefs.dragSize)
        dragBtnParams = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.dragBtnX
            y = prefs.dragBtnY
        }

        floatingDragBtn = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            visibility = View.GONE
        }
        refreshFloatingDragAppearance()

        var initX = 0
        var initY = 0
        var rawStartX = 0f
        var rawStartY = 0f
        var moved = false

        floatingDragBtn.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initX = dragBtnParams.x
                    initY = dragBtnParams.y
                    rawStartX = event.rawX
                    rawStartY = event.rawY
                    moved = false

                    if (prefs.dragLocked) {
                        val cx = dragBtnParams.x + (dragBtnParams.width / 2)
                        val cy = dragBtnParams.y + (dragBtnParams.height / 2)
                        performAutoDrag(cx, cy)
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!prefs.dragLocked) {
                        val dx = (event.rawX - rawStartX).roundToInt()
                        val dy = (event.rawY - rawStartY).roundToInt()
                        if (abs(dx) > 6 || abs(dy) > 6) moved = true
                        dragBtnParams.x = initX + dx
                        dragBtnParams.y = initY + dy
                        windowManager.updateViewLayout(floatingDragBtn, dragBtnParams)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!prefs.dragLocked) {
                        if (moved) {
                            prefs.dragBtnX = dragBtnParams.x
                            prefs.dragBtnY = dragBtnParams.y
                        } else {
                            val cx = dragBtnParams.x + (dragBtnParams.width / 2)
                            val cy = dragBtnParams.y + (dragBtnParams.height / 2)
                            performAutoDrag(cx, cy)
                        }
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun refreshFloatingDragAppearance() {
        val sizePx = dp(prefs.dragSize)
        dragBtnParams.width = sizePx
        dragBtnParams.height = sizePx
        floatingDragBtn.alpha = prefs.dragOpacity
        floatingDragBtn.text = if (prefs.dragLocked) {
            "DRAG
${prefs.dragPower}%"
        } else {
            "MOVE
${prefs.dragPower}%"
        }
        floatingDragBtn.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor(if (prefs.dragLocked) "#660284C7" else "#66334155"))
            setStroke(dp(2), Color.parseColor(if (prefs.dragLocked) "#38BDF8" else "#94A3B8"))
        }
        if (floatingDragBtn.isAttachedToWindow) {
            windowManager.updateViewLayout(floatingDragBtn, dragBtnParams)
        }
    }

    private fun performAutoDrag(anchorX: Int, anchorY: Int) {
        if (!dragInProgress.compareAndSet(false, true)) return

        val power = prefs.dragPower
        if (power <= 0) {
            dragInProgress.set(false)
            return
        }

        val sx = prefs.sensX
        val sy = prefs.sensY
        val accel = prefs.acceleration

        val yFactor = 0.65f + (sy / 20f) * 0.85f
        val pullY = ((power / 100f) * 280f * yFactor).roundToInt().coerceAtLeast(22)

        val xDrift = (((sx - 10f) / 10f) * 14f * (power / 100f)).roundToInt()
        val targetX = (anchorX + xDrift).coerceAtLeast(20)
        val targetY = (anchorY - pullY).coerceAtLeast(40)

        val baseDuration = 52f - (power * 0.24f)
        val durationMs = (baseDuration / accel).roundToInt().coerceIn(14, 70)

        executor.execute {
            try {
                if (!Shizuku.pingBinder() || Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                    return@execute
                }
                val cmd = arrayOf(
                    "input",
                    "swipe",
                    anchorX.toString(),
                    anchorY.toString(),
                    targetX.toString(),
                    targetY.toString(),
                    durationMs.toString()
                )
                val method = Shizuku::class.java.getDeclaredMethod(
                    "newProcess",
                    Array<String>::class.java,
                    Array<String>::class.java,
                    String::class.java
                )
                method.isAccessible = true
                val process = method.invoke(null, cmd, null, null) as Process
                BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
                process.waitFor()
            } catch (_: Throwable) {
            } finally {
                dragInProgress.set(false)
            }
        }
    }

    private fun minimizePanel() {
        panelWebView.post {
            panelWebView.visibility = View.GONE
            minimizePill.visibility = View.VISIBLE
        }
    }

    private fun restorePanel() {
        panelWebView.post {
            minimizePill.visibility = View.GONE
            panelWebView.visibility = View.VISIBLE
        }
    }

    private fun scheduleWatchdogRestart() {
        if (!prefs.autoRunEnabled || prefs.manualStop) return
        try {
            val intent = Intent(this, OverlayWatchdogReceiver::class.java).apply {
                action = "com.ellv1.overlay.ACTION_RESTART_OVERLAY"
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
            val pending = PendingIntent.getBroadcast(this, 202, intent, flags)
            val alarm = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val triggerAt = SystemClock.elapsedRealtime() + 1200L
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarm.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pending)
            } else {
                alarm.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pending)
            }
        } catch (_: Throwable) {
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (prefs.autoRunEnabled && !prefs.manualStop) {
            scheduleWatchdogRestart()
        }
    }

    inner class Ellv1NativeBridge {
        @JavascriptInterface
        fun getInitialState(): String {
            return JSONObject().apply {
                put("x", prefs.sensX.toDouble())
                put("y", prefs.sensY.toDouble())
                put("accel", prefs.acceleration.toDouble())
                put("power", prefs.dragPower)
                put("size", prefs.dragSize)
                put("opacity", prefs.dragOpacity.toDouble())
                put("visible", dragBtnVisible)
                put("locked", prefs.dragLocked)
            }.toString()
        }

        @JavascriptInterface
        fun updateSensitivity(x: Float, y: Float, acceleration: Float) {
            prefs.sensX = x
            prefs.sensY = y
            prefs.acceleration = acceleration
        }

        @JavascriptInterface
        fun updateDragConfig(power: Int, size: Int, opacity: Float) {
            prefs.dragPower = power
            prefs.dragSize = size
            prefs.dragOpacity = opacity
            floatingDragBtn.post { refreshFloatingDragAppearance() }
        }

        @JavascriptInterface
        fun setDragButtonVisible(visible: Boolean) {
            dragBtnVisible = visible
            floatingDragBtn.post {
                floatingDragBtn.visibility = if (visible) View.VISIBLE else View.GONE
                refreshFloatingDragAppearance()
            }
        }

        @JavascriptInterface
        fun setDragButtonLocked(locked: Boolean) {
            prefs.dragLocked = locked
            floatingDragBtn.post { refreshFloatingDragAppearance() }
        }

        @JavascriptInterface
        fun triggerAutoDragFromPanel() {
            val cx = dragBtnParams.x + (dragBtnParams.width / 2)
            val cy = dragBtnParams.y + (dragBtnParams.height / 2)
            performAutoDrag(cx, cy)
        }

        @JavascriptInterface
        fun movePanel(dx: Int, dy: Int) {
            panelWebView.post {
                panelParams.x += dx
                panelParams.y += dy
                windowManager.updateViewLayout(panelWebView, panelParams)
            }
        }

        @JavascriptInterface
        fun minimize() {
            minimizePanel()
        }

        @JavascriptInterface
        fun stopOverlay() {
            prefs.manualStop = true
            stopSelf()
        }
    }

    private fun startForegroundNotification() {
        val channelId = "ellv1_overlay_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "ellv1 Overlay Service",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("ellv1 Aktif")
            .setContentText("Auto-save & Auto-run aktif (Shizuku Mode)")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .build()
        startForeground(101, notification)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        isRunning = false
        viewsAttached = false
        mainHandler.removeCallbacks(watchdogCheckRunnable)
        try {
            if (panelWebView.isAttachedToWindow) windowManager.removeView(panelWebView)
            if (minimizePill.isAttachedToWindow) windowManager.removeView(minimizePill)
            if (floatingDragBtn.isAttachedToWindow) windowManager.removeView(floatingDragBtn)
        } catch (_: Throwable) {
        }
        if (::prefs.isInitialized && prefs.autoRunEnabled && !prefs.manualStop) {
            scheduleWatchdogRestart()
        }
        executor.shutdownNow()
        super.onDestroy()
    }
}

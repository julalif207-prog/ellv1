package com.ellv1.overlay

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import rikka.shizuku.Shizuku

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: Ellv1Prefs
    private lateinit var tvOverlayBadge: TextView
    private lateinit var tvShizukuBadge: TextView
    private lateinit var tvServiceBadge: TextView
    private lateinit var tvAutoRunBadge: TextView

    private val shizukuReqCode = 1001
    private val notifReqCode = 1002
    private var shizukuListenersRegistered = false

    private val binderListener = Shizuku.OnBinderReceivedListener {
        runOnUiThread { if (!isFinishing && !isDestroyed) refreshStatus() }
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        runOnUiThread { if (!isFinishing && !isDestroyed) refreshStatus() }
    }

    private val permListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == shizukuReqCode) {
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                refreshStatus()
                val ok = grantResult == PackageManager.PERMISSION_GRANTED
                Toast.makeText(
                    this,
                    if (ok) "Shizuku berhasil diotorisasi" else "Izin Shizuku ditolak",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Ellv1Prefs(this)

        registerShizukuListenersSafe()
        requestNotificationPermissionIfNeeded()

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0B0F17"))
            isFillViewport = true
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(28), dp(22), dp(28))
        }

        val title = TextView(this).apply {
            text = "ellv1"
            textSize = 28f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#38BDF8"))
        }

        val subtitle = TextView(this).apply {
            text = "Sensitivitas & Auto Drag Controller (Shizuku Mode)"
            textSize = 13f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(4), 0, dp(20))
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#111827"))
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.parseColor("#1E293B"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(18)
            }
        }

        tvOverlayBadge = createStatusRow(card, "Tampil di Atas Aplikasi Lain")
        tvShizukuBadge = createStatusRow(card, "Otorisasi Shizuku (Tanpa Accessibility)")
        tvServiceBadge = createStatusRow(card, "Status Panel Overlay")
        tvAutoRunBadge = createStatusRow(card, "Auto Run Ulang (Anti Booster Kill)")

        val btnOverlay = createActionButton("1. Aktifkan Tampil di Atas Aplikasi Lain", "#1E293B", "#38BDF8") {
            try {
                if (!Settings.canDrawOverlays(this)) {
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                } else {
                    Toast.makeText(this, "Izin overlay sudah aktif", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Throwable) {
                Toast.makeText(this, "Gagal buka pengaturan overlay: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }

        val btnShizuku = createActionButton("2. Authorize Shizuku", "#1E293B", "#38BDF8") {
            authorizeShizuku()
        }

        val btnStart = createActionButton("3. Nyalakan Panel ellv1", "#0284C7", "#38BDF8") {
            try {
                if (!Settings.canDrawOverlays(this)) {
                    Toast.makeText(this, "Nyalakan izin tampil di atas aplikasi lain terlebih dahulu", Toast.LENGTH_SHORT).show()
                    return@createActionButton
                }
                prefs.manualStop = false
                prefs.autoRunEnabled = true
                val intent = Intent(this, OverlayService::class.java)
                ContextCompat.startForegroundService(this, intent)
                OverlayService.isRunning = true
                refreshStatus()
                Toast.makeText(this, "Panel ellv1 aktif & auto-run menyala", Toast.LENGTH_SHORT).show()
            } catch (e: Throwable) {
                Toast.makeText(this, "Gagal menyalakan panel: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }

        val btnAutoRun = createActionButton("Toggle Auto Run Ulang", "#172554", "#60A5FA") {
            prefs.autoRunEnabled = !prefs.autoRunEnabled
            if (prefs.autoRunEnabled) prefs.manualStop = false
            refreshStatus()
            Toast.makeText(
                this,
                if (prefs.autoRunEnabled) "Auto Run Ulang AKTIF" else "Auto Run Ulang NONAKTIF",
                Toast.LENGTH_SHORT
            ).show()
        }

        val btnStop = createActionButton("Matikan Panel", "#1F1318", "#F43F5E") {
            try {
                prefs.manualStop = true
                stopService(Intent(this, OverlayService::class.java))
                OverlayService.isRunning = false
                refreshStatus()
                Toast.makeText(this, "Panel ellv1 dimatikan", Toast.LENGTH_SHORT).show()
            } catch (e: Throwable) {
                Toast.makeText(this, "Gagal mematikan panel: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }

        root.addView(title)
        root.addView(subtitle)
        root.addView(card)
        root.addView(btnOverlay)
        root.addView(btnShizuku)
        root.addView(btnStart)
        root.addView(btnAutoRun)
        root.addView(btnStop)

        scroll.addView(root)
        setContentView(scroll)
        refreshStatus()
    }

    private fun registerShizukuListenersSafe() {
        if (shizukuListenersRegistered) return
        try {
            Shizuku.addBinderReceivedListenerSticky(binderListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permListener)
            shizukuListenersRegistered = true
        } catch (_: Throwable) {
            shizukuListenersRegistered = false
        }
    }

    private fun createStatusRow(parent: LinearLayout, label: String): TextView {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(6))
        }
        val tvLabel = TextView(this).apply {
            text = label
            textSize = 13f
            setTextColor(Color.parseColor("#CBD5E1"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val tvBadge = TextView(this).apply {
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
        }
        row.addView(tvLabel)
        row.addView(tvBadge)
        parent.addView(row)
        return tvBadge
    }

    private fun createActionButton(label: String, bgHex: String, strokeHex: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor(strokeHex))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(46)
            ).apply {
                bottomMargin = dp(10)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    ActivityCompat.requestPermissions(
                        this,
                        arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                        notifReqCode
                    )
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun authorizeShizuku() {
        try {
            if (!Shizuku.pingBinder()) {
                Toast.makeText(this, "Buka & jalankan aplikasi Shizuku dulu", Toast.LENGTH_SHORT).show()
                return
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Shizuku sudah terhubung", Toast.LENGTH_SHORT).show()
            } else {
                Shizuku.requestPermission(shizukuReqCode)
            }
        } catch (e: Throwable) {
            Toast.makeText(this, "Gagal cek Shizuku: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshStatus() {
        val overlayOk = try {
            Settings.canDrawOverlays(this)
        } catch (_: Throwable) {
            false
        }
        val shizukuRunning = try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
        val shizukuGranted = shizukuRunning && try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }

        tvOverlayBadge.text = if (overlayOk) "AKTIF" else "BELUM"
        tvOverlayBadge.setTextColor(Color.parseColor(if (overlayOk) "#34D399" else "#F87171"))

        tvShizukuBadge.text = when {
            shizukuGranted -> "AUTHORIZED"
            shizukuRunning -> "PERLU IZIN"
            else -> "OFFLINE"
        }
        tvShizukuBadge.setTextColor(Color.parseColor(if (shizukuGranted) "#34D399" else "#FBBF24"))

        tvServiceBadge.text = if (OverlayService.isRunning) "ON" else "OFF"
        tvServiceBadge.setTextColor(Color.parseColor(if (OverlayService.isRunning) "#38BDF8" else "#94A3B8"))

        tvAutoRunBadge.text = if (prefs.autoRunEnabled && !prefs.manualStop) "ON" else "OFF"
        tvAutoRunBadge.setTextColor(Color.parseColor(if (prefs.autoRunEnabled && !prefs.manualStop) "#34D399" else "#F87171"))
    }

    override fun onResume() {
        super.onResume()
        registerShizukuListenersSafe()
        refreshStatus()
    }

    override fun onDestroy() {
        if (shizukuListenersRegistered) {
            try {
                Shizuku.removeBinderReceivedListener(binderListener)
                Shizuku.removeBinderDeadListener(binderDeadListener)
                Shizuku.removeRequestPermissionResultListener(permListener)
            } catch (_: Throwable) {
            }
        }
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}

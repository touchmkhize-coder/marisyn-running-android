package com.marisyn.running

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var distanceText: TextView
    private lateinit var timeText: TextView
    private lateinit var paceText: TextView
    private lateinit var actionButton: Button
    private lateinit var historyText: TextView
    private var running = false
    private var distance = 0.0
    private var elapsed = 0L
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                RunTrackingService.ACTION_UPDATE -> {
                    distance = intent.getDoubleExtra("distance", 0.0)
                    elapsed = intent.getLongExtra("elapsed", 0L)
                    refreshMetrics()
                }
                RunTrackingService.ACTION_FINISHED -> {
                    running = false
                    actionButton.text = "START RUN"
                    refreshHistory()
                    Toast.makeText(this@MainActivity, "Run saved on this device", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        val filter = IntentFilter().apply { addAction(RunTrackingService.ACTION_UPDATE); addAction(RunTrackingService.ACTION_FINISHED) }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED) else @Suppress("DEPRECATION") registerReceiver(receiver, filter)
        refreshHistory()
    }
    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(28, 38, 28, 24); setBackgroundColor(0xFF101312.toInt())
        }
        fun label(value: String, size: Float, color: Int, bold: Boolean = false): TextView =
            TextView(this).apply { text = value; textSize = size; setTextColor(color); if (bold) setTypeface(null, 1) }
        root.addView(label("MARISYN", 15f, 0xFFB8F34A.toInt(), true))
        root.addView(label("RUNNING", 30f, 0xFFFFFFFF.toInt(), true))
        root.addView(label("YOUR PACE. YOUR PROGRESS.", 11f, 0xFF9BA49E.toInt()))
        val spacer = View(this); root.addView(spacer, LinearLayout.LayoutParams(1, 30))
        distanceText = label("0.00", 58f, 0xFFB8F34A.toInt(), true)
        root.addView(distanceText)
        root.addView(label("KILOMETRES", 12f, 0xFF9BA49E.toInt(), true))
        val metrics = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 28, 0, 28) }
        val timeCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        val paceCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        timeText = label("00:00:00", 22f, 0xFFFFFFFF.toInt(), true)
        paceText = label("--:--", 22f, 0xFFFFFFFF.toInt(), true)
        timeCol.addView(timeText); timeCol.addView(label("TIME", 11f, 0xFF9BA49E.toInt()))
        paceCol.addView(paceText); paceCol.addView(label("MIN / KM", 11f, 0xFF9BA49E.toInt()))
        metrics.addView(timeCol); metrics.addView(paceCol); root.addView(metrics)
        actionButton = Button(this).apply {
            text = "START RUN"; textSize = 16f; setTextColor(0xFF101312.toInt()); setBackgroundColor(0xFFB8F34A.toInt())
            setOnClickListener { if (running) stopRun() else requestAndStart() }
        }
        root.addView(actionButton, LinearLayout.LayoutParams(-1, 58))
        root.addView(label("RECENT RUNS", 13f, 0xFFB8F34A.toInt(), true).apply { setPadding(0, 32, 0, 12) })
        historyText = label("No runs recorded yet. Your first run starts here.", 14f, 0xFFDCE2DD.toInt())
        root.addView(historyText)
        root.addView(label("GPS tracking • Offline run history", 11f, 0xFF69746D.toInt()).apply { gravity = Gravity.CENTER; setPadding(0, 30, 0, 0) })
        setContentView(root)
    }
    private fun requestAndStart() {
        val permissions = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = permissions.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 20) else startRun()
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 20 && grantResults.isNotEmpty() && grantResults.any { it == PackageManager.PERMISSION_GRANTED }) startRun()
        else if (requestCode == 20) Toast.makeText(this, "Location permission is needed to record a run.", Toast.LENGTH_LONG).show()
    }
    private fun startRun() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Please allow precise location for accurate GPS tracking.", Toast.LENGTH_LONG).show(); return
        }
        running = true; distance = 0.0; elapsed = 0L; refreshMetrics(); actionButton.text = "FINISH RUN"
        val intent = Intent(this, RunTrackingService::class.java).setAction(RunTrackingService.ACTION_START)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
    }
    private fun stopRun() {
        startService(Intent(this, RunTrackingService::class.java).setAction(RunTrackingService.ACTION_STOP))
    }
    private fun refreshMetrics() {
        distanceText.text = String.format(Locale.getDefault(), "%.2f", distance / 1000.0)
        val seconds = elapsed / 1000
        timeText.text = String.format(Locale.getDefault(), "%02d:%02d:%02d", seconds / 3600, (seconds % 3600) / 60, seconds % 60)
        val pace = if (distance > 0) (elapsed / 60000.0) / (distance / 1000.0) else 0.0
        paceText.text = if (pace > 0) String.format(Locale.getDefault(), "%d:%02d", pace.toInt(), ((pace - pace.toInt()) * 60).toInt()) else "--:--"
    }
    private fun refreshHistory() {
        val runs = RunDatabase(this).recent()
        historyText.text = if (runs.isEmpty()) "No runs recorded yet. Your first run starts here."
        else runs.joinToString("\n\n") { "${it.date}\n${String.format(Locale.getDefault(), "%.2f km  •  %d min", it.distance, it.duration / 60000)}" }
    }
    override fun onDestroy() {
        try { unregisterReceiver(receiver) } catch (_: Exception) {}
        super.onDestroy()
    }
}

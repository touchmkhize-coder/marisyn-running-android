package com.marisyn.running

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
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
    private val lime = Color.rgb(190, 245, 75)
    private val muted = Color.rgb(155, 166, 158)
    private val panel = Color.rgb(27, 34, 30)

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
        val filter = IntentFilter().apply {
            addAction(RunTrackingService.ACTION_UPDATE)
            addAction(RunTrackingService.ACTION_FINISHED)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED)
        else {
            @Suppress("DEPRECATION")
            registerReceiver(receiver, filter)
        }
        refreshHistory()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = value
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }

    private fun rounded(color: Int, radius: Int = 18) =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    private fun buildScreen() {
        val scroll = ScrollView(this).apply {
            setFillViewport(true)
            isVerticalScrollBarEnabled = false
            setBackgroundColor(Color.rgb(14, 18, 16))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(28))
        }
        scroll.addView(root, ScrollView.LayoutParams(-1, -2))

        val brandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brand = text("MARISYN", 15f, lime, true).apply { letterSpacing = 0.18f }
        brandRow.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        brandRow.addView(text("RUN CLUB  /  01", 10f, muted, true))
        root.addView(brandRow)

        root.addView(text("Your next run\nstarts here.", 31f, Color.WHITE, true).apply {
            setPadding(0, dp(18), 0, dp(5))
        })
        root.addView(text("YOUR PACE. YOUR PROGRESS.", 11f, muted, true))

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
            background = rounded(panel, 22)
        }
        hero.addView(text("DISTANCE", 11f, muted, true).apply { letterSpacing = 0.12f })
        distanceText = text("0.00", 60f, lime, true)
        hero.addView(distanceText)
        hero.addView(text("KILOMETRES", 11f, muted, true))

        val metricRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(22), 0, 0)
        }
        val timeCard = metricColumn("TIME", "00:00:00")
        timeText = timeCard.second
        val paceCard = metricColumn("AVG. PACE", "--:--")
        paceText = paceCard.second
        metricRow.addView(timeCard.first, LinearLayout.LayoutParams(0, -2, 1f))
        metricRow.addView(View(this), LinearLayout.LayoutParams(dp(12), 1))
        metricRow.addView(paceCard.first, LinearLayout.LayoutParams(0, -2, 1f))
        hero.addView(metricRow)
        root.addView(hero, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24) })

        actionButton = Button(this).apply {
            text = "START RUN"
            textSize = 15f
            letterSpacing = 0.08f
            isAllCaps = false
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(Color.rgb(15, 20, 16))
            background = rounded(lime, 16)
            minHeight = dp(58)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            stateListAnimator = null
            setOnClickListener { if (running) stopRun() else requestAndStart() }
        }
        root.addView(actionButton, LinearLayout.LayoutParams(-1, dp(60)).apply { topMargin = dp(16) })

        val historyHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(30), 0, dp(12))
        }
        historyHeader.addView(text("RECENT RUNS", 13f, Color.WHITE, true), LinearLayout.LayoutParams(0, -2, 1f))
        historyHeader.addView(text("ON THIS DEVICE", 9f, muted, true))
        root.addView(historyHeader)

        historyText = text("No runs recorded yet. Your first run starts here.", 13f, Color.rgb(220, 226, 221))
        historyText.setPadding(dp(16), dp(16), dp(16), dp(16))
        historyText.background = rounded(panel, 16)
        root.addView(historyText, LinearLayout.LayoutParams(-1, -2))

        root.addView(text("GPS TRACKING  •  OFFLINE RUN HISTORY", 10f, muted, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, 0)
        })
        setContentView(scroll)
    }

    private fun metricColumn(title: String, initial: String): Pair<LinearLayout, TextView> {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(10), dp(12))
            background = rounded(Color.rgb(37, 45, 40), 14)
        }
        column.addView(text(title, 10f, muted, true))
        val value = text(initial, 23f, Color.WHITE, true).apply { setPadding(0, dp(5), 0, 0) }
        column.addView(value)
        return Pair(column, value)
    }

    private fun requestAndStart() {
        val permissions = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = permissions.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 20) else startRun()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 20 && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            startRun()
        } else if (requestCode == 20) {
            Toast.makeText(this, "Precise location permission is needed to record your route.", Toast.LENGTH_LONG).show()
        }
    }

    private fun startRun() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Please allow precise location for accurate GPS tracking.", Toast.LENGTH_LONG).show()
            return
        }
        running = true
        distance = 0.0
        elapsed = 0L
        refreshMetrics()
        actionButton.text = "FINISH RUN"
        val serviceIntent = Intent(this, RunTrackingService::class.java).setAction(RunTrackingService.ACTION_START)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent) else startService(serviceIntent)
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

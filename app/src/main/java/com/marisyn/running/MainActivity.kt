package com.marisyn.running

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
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
import kotlin.math.max
import kotlin.math.min

class MainActivity : Activity() {
    private lateinit var distanceText: TextView
    private lateinit var timeText: TextView
    private lateinit var paceText: TextView
    private lateinit var cadenceText: TextView
    private lateinit var statusText: TextView
    private lateinit var mainButton: Button
    private lateinit var pauseButton: Button
    private lateinit var routeView: RouteView
    private lateinit var historyContainer: LinearLayout
    private lateinit var statsContainer: LinearLayout
    private var running = false
    private var paused = false
    private var distance = 0.0
    private var elapsed = 0L
    private var cadence = 0
    private var route = ""
    private val lime = Color.rgb(190, 245, 75)
    private val muted = Color.rgb(151, 163, 155)
    private val panel = Color.rgb(27, 34, 30)
    private val bg = Color.rgb(14, 18, 16)

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                RunTrackingService.ACTION_UPDATE -> {
                    distance = intent.getDoubleExtra("distance", 0.0)
                    elapsed = intent.getLongExtra("elapsed", 0L)
                    cadence = intent.getIntExtra("cadence", 0)
                    paused = intent.getBooleanExtra("paused", false)
                    route = intent.getStringExtra("route") ?: route
                    running = true
                    routeView.setRoute(route)
                    refreshMetrics()
                    refreshButtons()
                }
                RunTrackingService.ACTION_FINISHED -> {
                    running = false; paused = false
                    distance = 0.0; elapsed = 0L; cadence = 0; route = ""
                    routeView.setRoute("")
                    refreshMetrics(); refreshButtons(); refreshHistory(); refreshStats()
                    Toast.makeText(this@MainActivity, "Run saved on this device", Toast.LENGTH_SHORT).show()
                }
                RunTrackingService.ACTION_ERROR -> Toast.makeText(this@MainActivity, intent.getStringExtra("message") ?: "Tracking issue", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        val filter = IntentFilter().apply {
            addAction(RunTrackingService.ACTION_UPDATE)
            addAction(RunTrackingService.ACTION_FINISHED)
            addAction(RunTrackingService.ACTION_ERROR)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED)
        else {
            @Suppress("DEPRECATION")
            registerReceiver(receiver, filter)
        }
        refreshHistory()
        refreshStats()
        startService(Intent(this, RunTrackingService::class.java).setAction(RunTrackingService.ACTION_QUERY))
        refreshMetrics()
        refreshButtons()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value; textSize = size; setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
    private fun rounded(color: Int, radius: Int = 18) =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    private fun buildScreen() {
        val scroll = ScrollView(this).apply { setFillViewport(true); isVerticalScrollBarEnabled = false; setBackgroundColor(bg) }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(22), dp(20), dp(34)) }
        scroll.addView(root, android.widget.FrameLayout.LayoutParams(-1, -2))
        val brand = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        brand.addView(label("MARISYN", 16f, lime, true).apply { letterSpacing = .18f }, LinearLayout.LayoutParams(0, -2, 1f))
        brand.addView(label("RUN CLUB  /  01", 10f, muted, true))
        root.addView(brand)
        root.addView(label("Move with purpose.", 30f, Color.WHITE, true).apply { setPadding(0, dp(22), 0, dp(4)) })
        root.addView(label("YOUR PACE. YOUR PROGRESS.", 11f, muted, true))
        val hero = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(20), dp(20), dp(20)); background = rounded(panel, 22) }
        hero.addView(label("DISTANCE  /  KM", 11f, muted, true))
        distanceText = label("0.00", 58f, lime, true)
        hero.addView(distanceText)
        val metrics = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(18), 0, 0) }
        val time = metric("TIME", "00:00:00"); timeText = time.second
        val pace = metric("AVG PACE", "--:--"); paceText = pace.second
        val cad = metric("CADENCE", "-- spm"); cadenceText = cad.second
        metrics.addView(time.first, LinearLayout.LayoutParams(0, -2, 1f))
        metrics.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
        metrics.addView(pace.first, LinearLayout.LayoutParams(0, -2, 1f))
        metrics.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
        metrics.addView(cad.first, LinearLayout.LayoutParams(0, -2, 1f))
        hero.addView(metrics)
        root.addView(hero, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(22) })
        statusText = label("READY WHEN YOU ARE", 10f, muted, true).apply { setPadding(0, dp(18), 0, dp(8)) }
        root.addView(statusText)
        mainButton = Button(this).apply {
            text = "START RUN"; isAllCaps = false; textSize = 15f; letterSpacing = .07f
            typeface = Typeface.DEFAULT_BOLD; setTextColor(bg); background = rounded(lime, 16)
            minHeight = dp(58); stateListAnimator = null
            setOnClickListener { if (running) finishRun() else requestAndStart() }
        }
        root.addView(mainButton, LinearLayout.LayoutParams(-1, dp(60)))
        pauseButton = Button(this).apply {
            text = "PAUSE RUN"; isAllCaps = false; textSize = 13f; setTextColor(Color.WHITE)
            background = rounded(Color.rgb(55, 65, 58), 14); stateListAnimator = null
            setOnClickListener { if (paused) sendService(RunTrackingService.ACTION_RESUME) else sendService(RunTrackingService.ACTION_PAUSE) }
        }
        root.addView(pauseButton, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(9) })
        sectionTitle(root, "LIVE ROUTE", "GPS TRACE")
        routeView = RouteView(this).apply { background = rounded(panel, 18) }
        root.addView(routeView, LinearLayout.LayoutParams(-1, dp(190)))
        sectionTitle(root, "YOUR RUNS", "SAVED ON DEVICE")
        historyContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = rounded(panel, 16); setPadding(dp(15), dp(14), dp(15), dp(14)) }
        root.addView(historyContainer, LinearLayout.LayoutParams(-1, -2))
        sectionTitle(root, "YOUR PROGRESS", "ALL-TIME")
        statsContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = rounded(panel, 16); setPadding(dp(15), dp(14), dp(15), dp(14)) }
        root.addView(statsContainer, LinearLayout.LayoutParams(-1, -2))
        sectionTitle(root, "TRAINING ROOM", "BEFORE + AFTER")
        addTrainingCard(root, "BEFORE YOUR RUN", "5-minute warm-up", "2 min brisk walk • 1 min ankle circles • 1 min leg swings • 1 min easy jog. Start gently and build up.")
        addTrainingCard(root, "AFTER YOUR RUN", "5–8-minute cool-down", "Walk until your breathing settles, then gently stretch calves, quadriceps, hamstrings and hip flexors. Hold each stretch for 20–30 seconds without bouncing.")
        addTrainingCard(root, "RUN SMART", "Build consistency first", "Keep most runs at a conversational effort. Increase distance gradually, take recovery days and stop if you feel chest pain, dizziness or sharp pain.")
        root.addView(label("MARISYN RUNNING  •  VERSION 1", 10f, muted, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(26), 0, 0) })
        setContentView(scroll)
    }

    private fun metric(title: String, initial: String): Pair<LinearLayout, TextView> {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(9), dp(11), dp(6), dp(10)); background = rounded(Color.rgb(37, 45, 40), 13) }
        box.addView(label(title, 9f, muted, true))
        val value = label(initial, 14f, Color.WHITE, true).apply { setPadding(0, dp(6), 0, 0) }
        box.addView(value)
        return Pair(box, value)
    }

    private fun sectionTitle(root: LinearLayout, title: String, meta: String) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(27), 0, dp(10)) }
        row.addView(label(title, 13f, Color.WHITE, true), LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(label(meta, 9f, muted, true))
        root.addView(row)
    }

    private fun addTrainingCard(root: LinearLayout, eyebrow: String, title: String, body: String) {
        val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(15)); background = rounded(panel, 15) }
        card.addView(label(eyebrow, 9f, lime, true))
        card.addView(label(title, 17f, Color.WHITE, true).apply { setPadding(0, dp(5), 0, dp(5)) })
        card.addView(label(body, 12f, Color.rgb(213, 220, 214)))
        val button = Button(this).apply {
            text = if (eyebrow == "RUN SMART") "READ RUNNING TIPS" else "START GUIDED SESSION"
            isAllCaps = false; textSize = 12f; setTextColor(bg); background = rounded(lime, 12); stateListAnimator = null
            setOnClickListener {
                when (eyebrow) {
                    "BEFORE YOUR RUN" -> TrainingRoom.show(this@MainActivity, true)
                    "AFTER YOUR RUN" -> TrainingRoom.show(this@MainActivity, false)
                    else -> TrainingRoom.showTips(this@MainActivity)
                }
            }
        }
        card.addView(button, LinearLayout.LayoutParams(-1, dp(44)).apply { topMargin = dp(12) })
        root.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) })
    }

    private fun requestAndStart() {
        val required = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) required.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = required.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 20) else startRun()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 20 && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) startRun()
        else if (requestCode == 20) Toast.makeText(this, "Please allow precise location to record your route.", Toast.LENGTH_LONG).show()
    }

    private fun startRun() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Precise location permission is needed.", Toast.LENGTH_LONG).show(); return
        }
        distance = 0.0; elapsed = 0L; cadence = 0; route = ""; paused = false; running = true
        routeView.setRoute("")
        refreshMetrics(); refreshButtons()
        sendService(RunTrackingService.ACTION_START)
    }

    private fun sendService(action: String) {
        val i = Intent(this, RunTrackingService::class.java).setAction(action)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
    }

    private fun finishRun() { sendService(RunTrackingService.ACTION_STOP) }

    private fun refreshButtons() {
        mainButton.text = if (running) "FINISH RUN" else "START RUN"
        pauseButton.visibility = if (running) View.VISIBLE else View.GONE
        pauseButton.text = if (paused) "RESUME RUN" else "PAUSE RUN"
        statusText.text = when { !running -> "READY WHEN YOU ARE"; paused -> "RUN PAUSED  •  TAKE YOUR TIME"; else -> "GPS TRACKING ACTIVE  •  KEEP MOVING" }
        statusText.setTextColor(if (running && !paused) lime else muted)
    }

    private fun refreshMetrics() {
        distanceText.text = String.format(Locale.getDefault(), "%.2f", distance / 1000.0)
        val seconds = elapsed / 1000
        timeText.text = String.format(Locale.getDefault(), "%02d:%02d:%02d", seconds / 3600, (seconds % 3600) / 60, seconds % 60)
        val km = distance / 1000.0
        val pace = if (km > 0) (elapsed / 60000.0) / km else 0.0
        paceText.text = if (pace > 0) formatPace(pace) else "--:--"
        cadenceText.text = if (cadence > 0) "$cadence spm" else "-- spm"
    }

    private fun formatPace(value: Double): String {
        val whole = value.toInt()
        return String.format(Locale.getDefault(), "%d:%02d", whole, ((value - whole) * 60).toInt())
    }

    private fun refreshHistory() {
        historyContainer.removeAllViews()
        val runs = RunDatabase(this).recent()
        if (runs.isEmpty()) {
            historyContainer.addView(label("Your first run is waiting. Finish a run and it will appear here.", 12f, muted))
            return
        }
        runs.take(10).forEach { run ->
            val item = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(5), 0, dp(12)) }
            item.addView(label(run.date, 11f, muted, true))
            item.addView(label(String.format(Locale.getDefault(), "%.2f km     %s     %d spm", run.distance, durationText(run.duration), run.cadence), 14f, Color.WHITE, true).apply { setPadding(0, dp(4), 0, dp(2)) })
            item.addView(label("Average pace  ${if (run.distance > 0) formatPace(run.pace) else "--:--"} min/km", 11f, lime))
            if (run.splits.isNotBlank()) item.addView(label("KM splits: " + run.splits.replace(";", "  •  "), 10f, muted).apply { setPadding(0, dp(4), 0, 0) })
            if (run.route.isNotBlank()) item.addView(label("GPS route recorded  •  ${run.route.split(";").size} points", 10f, muted))
            historyContainer.addView(item)
            val divider = View(this).apply { setBackgroundColor(Color.rgb(52, 61, 55)) }
            historyContainer.addView(divider, LinearLayout.LayoutParams(-1, dp(1)).apply { bottomMargin = dp(9) })
        }
    }

    private fun refreshStats() {
        statsContainer.removeAllViews()
        val s = RunDatabase(this).stats()
        val hours = s.totalDuration / 3600000
        statsContainer.addView(label("${s.count} RUNS COMPLETED", 12f, lime, true))
        statsContainer.addView(label(String.format(Locale.getDefault(), "%.2f km TOTAL DISTANCE", s.totalDistance), 22f, Color.WHITE, true).apply { setPadding(0, dp(5), 0, dp(4)) })
        statsContainer.addView(label("${hours}h ${(s.totalDuration / 60000) % 60}m moving time", 12f, muted))
        statsContainer.addView(label(String.format(Locale.getDefault(), "Longest run: %.2f km", s.longestRun), 11f, Color.WHITE).apply { setPadding(0, dp(7), 0, 0) })
        statsContainer.addView(label(if (s.bestPace > 0) "Best average pace (runs 1 km+): ${formatPace(s.bestPace)} min/km" else "Your personal best pace will appear after a run of at least 1 km.", 11f, muted).apply { setPadding(0, dp(5), 0, 0) })
    }

    private fun durationText(ms: Long): String {
        val sec = ms / 1000
        return String.format(Locale.getDefault(), "%d:%02d:%02d", sec / 3600, (sec % 3600) / 60, sec % 60)
    }

    override fun onDestroy() {
        try { unregisterReceiver(receiver) } catch (_: Exception) {}
        super.onDestroy()
    }

    private class RouteView(context: Context) : View(context) {
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(190, 245, 75); strokeWidth = 5f; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
        private val hint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(151, 163, 155); textSize = 13f }
        private var coordinates: List<Pair<Double, Double>> = emptyList()

        fun setRoute(raw: String) {
            coordinates = raw.split(";").mapNotNull {
                val p = it.split(",")
                if (p.size >= 2) try { Pair(p[0].toDouble(), p[1].toDouble()) } catch (_: Exception) { null } else null
            }
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (coordinates.size < 2) {
                canvas.drawText("Your GPS route will appear here", 22f, height / 2f, hint)
                return
            }
            val minLat = coordinates.minOf { it.first }; val maxLat = coordinates.maxOf { it.first }
            val minLon = coordinates.minOf { it.second }; val maxLon = coordinates.maxOf { it.second }
            val latRange = max(maxLat - minLat, 0.00001); val lonRange = max(maxLon - minLon, 0.00001)
            val scale = min((width - 44f) / lonRange.toFloat(), (height - 44f) / latRange.toFloat())
            val path = Path()
            coordinates.forEachIndexed { index, point ->
                val x = width / 2f + ((point.second - (minLon + maxLon) / 2.0) * scale).toFloat()
                val y = height / 2f - ((point.first - (minLat + maxLat) / 2.0) * scale).toFloat()
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            canvas.drawPath(path, line)
            val first = coordinates.first()
            val x = width / 2f + ((first.second - (minLon + maxLon) / 2.0) * scale).toFloat()
            val y = height / 2f - ((first.first - (minLat + maxLat) / 2.0) * scale).toFloat()
            canvas.drawCircle(x, y, 7f, dot)
        }
    }
}

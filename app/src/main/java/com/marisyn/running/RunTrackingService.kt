package com.marisyn.running

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RunTrackingService : Service(), LocationListener, SensorEventListener {
    private lateinit var locationManager: LocationManager
    private lateinit var sensorManager: SensorManager
    private val points = mutableListOf<String>()
    private val splitTimes = mutableListOf<String>()
    private var distance = 0.0
    private var startedAt = 0L
    private var segmentStartedAt = 0L
    private var accumulatedTime = 0L
    private var lastLocation: Location? = null
    private var running = false
    private var paused = false
    private var steps = 0
    private var nextSplit = 1000.0
    private var splitStartElapsed = 0L
    private var lastStepAt = 0L
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            if (running) {
                broadcast()
                handler.postDelayed(this, 1000L)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> if (!running) startRun()
            ACTION_PAUSE -> pauseRun()
            ACTION_RESUME -> resumeRun()
            ACTION_STOP -> stopRun()
            ACTION_QUERY -> if (running) broadcast() else stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    private fun startRun() {
        startedAt = System.currentTimeMillis()
        segmentStartedAt = startedAt
        accumulatedTime = 0L
        distance = 0.0
        steps = 0
        nextSplit = 1000.0
        splitStartElapsed = 0L
        lastStepAt = 0L
        points.clear()
        splitTimes.clear()
        lastLocation = null
        running = true
        paused = false
        startForeground(NOTIFICATION_ID, notification("GPS acquiring • Run in progress"))
        registerSensors()
        requestLocations()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
        broadcast()
    }

    private fun requestLocations() {
        try {
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 1f, this, Looper.getMainLooper())
            }
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 3000L, 5f, this, Looper.getMainLooper())
            }
        } catch (_: SecurityException) {
            broadcastError("Location permission was lost. Please allow precise location.")
            stopRun()
        } catch (_: Exception) {
            broadcastError("GPS is unavailable. Check that Location is switched on.")
        }
    }

    private fun registerSensors() {
        val stepSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
        if (stepSensor != null) sensorManager.registerListener(this, stepSensor, SensorManager.SENSOR_DELAY_NORMAL)
        else sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    private fun pauseRun() {
        if (!running || paused) return
        accumulatedTime += System.currentTimeMillis() - segmentStartedAt
        paused = true
        lastLocation = null
        try { locationManager.removeUpdates(this) } catch (_: Exception) {}
        sensorManager.unregisterListener(this)
        broadcast()
        updateNotification("Run paused")
    }

    private fun resumeRun() {
        if (!running || !paused) return
        paused = false
        segmentStartedAt = System.currentTimeMillis()
        registerSensors()
        requestLocations()
        broadcast()
        updateNotification("Run in progress")
    }

    private fun elapsed(): Long =
        accumulatedTime + if (running && !paused) System.currentTimeMillis() - segmentStartedAt else 0L

    override fun onLocationChanged(location: Location) {
        if (!running || paused || !location.hasAccuracy() || location.accuracy > 35f) return
        val previous = lastLocation
        if (previous != null) {
            val segment = previous.distanceTo(location).toDouble()
            val seconds = (location.time - previous.time).coerceAtLeast(1L) / 1000.0
            // Reject GPS jumps and implausible running speeds.
            if (segment in 2.0..60.0 && segment / seconds <= 8.0) {
                distance += segment
                while (distance >= nextSplit) {
                    val nowElapsed = elapsed()
                    splitTimes.add("${(nextSplit / 1000.0).toInt()} km: ${formatSplitPace(nowElapsed - splitStartElapsed)}")
                    splitStartElapsed = nowElapsed
                    nextSplit += 1000.0
                }
            }
        }
        lastLocation = location
        points.add("${location.latitude},${location.longitude},${location.time}")
        broadcast()
        val km = distance / 1000.0
        val pace = if (km > 0) (elapsed() / 60000.0) / km else 0.0
        updateNotification(if (km > 0) String.format(Locale.getDefault(), "%.2f km • %.1f min/km", km, pace) else "GPS acquired • Run in progress")
    }

    private fun formatSplitPace(ms: Long): String {
        val pace = ms / 60000.0
        val whole = pace.toInt()
        return String.format(Locale.getDefault(), "%d:%02d", whole, ((pace - whole) * 60).toInt())
    }

    private fun broadcast() {
        val activeSeconds = elapsed()
        val cadence = if (activeSeconds > 0) (steps * 60000.0 / activeSeconds).toInt() else 0
        sendBroadcast(Intent(ACTION_UPDATE).setPackage(packageName)
            .putExtra("distance", distance).putExtra("elapsed", activeSeconds)
            .putExtra("cadence", cadence).putExtra("paused", paused)
            .putExtra("steps", steps).putExtra("route", points.joinToString(";")))
    }

    private fun stopRun() {
        if (!running) { stopSelf(); return }
        if (!paused) accumulatedTime += System.currentTimeMillis() - segmentStartedAt
        running = false
        paused = false
        handler.removeCallbacks(ticker)
        try { locationManager.removeUpdates(this) } catch (_: Exception) {}
        sensorManager.unregisterListener(this)
        val duration = accumulatedTime
        val km = distance / 1000.0
        val pace = if (km > 0) (duration / 60000.0) / km else 0.0
        val cadence = if (duration > 0) (steps * 60000.0 / duration).toInt() else 0
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(startedAt))
        RunDatabase(this).save(date, km, duration, pace, points.joinToString(";"), cadence, splitTimes.joinToString(";"))
        sendBroadcast(Intent(ACTION_FINISHED).setPackage(packageName))
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!running || paused || event == null) return
        if (event.sensor.type == Sensor.TYPE_STEP_DETECTOR) {
            steps += event.values.firstOrNull()?.toInt() ?: 1
            broadcast()
        } else if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            val magnitude = kotlin.math.sqrt(event.values[0] * event.values[0] + event.values[1] * event.values[1] + event.values[2] * event.values[2])
            val now = System.currentTimeMillis()
            if (magnitude > 12.0f && now - lastStepAt > 300L) {
                steps++
                lastStepAt = now
                broadcast()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "Run tracking", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    private fun notification(message: String): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Marisyn Running").setContentText(message).setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentIntent(open).setOngoing(true).build()
        else @Suppress("DEPRECATION") (Notification.Builder(this).setContentTitle("Marisyn Running").setContentText(message).setSmallIcon(android.R.drawable.ic_menu_mylocation).setContentIntent(open).build())
    }

    private fun updateNotification(message: String) {
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIFICATION_ID, notification(message))
    }

    private fun broadcastError(message: String) {
        sendBroadcast(Intent(ACTION_ERROR).setPackage(packageName).putExtra("message", message))
    }

    override fun onBind(intent: Intent?): IBinder? = null
    @Deprecated("Deprecated in Android")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) { broadcastError("GPS provider is off. Switch on Location to continue.") }

    companion object {
        const val ACTION_START = "com.marisyn.running.START"
        const val ACTION_PAUSE = "com.marisyn.running.PAUSE"
        const val ACTION_RESUME = "com.marisyn.running.RESUME"
        const val ACTION_STOP = "com.marisyn.running.STOP"
        const val ACTION_UPDATE = "com.marisyn.running.UPDATE"
        const val ACTION_FINISHED = "com.marisyn.running.FINISHED"
        const val ACTION_ERROR = "com.marisyn.running.ERROR"
        const val ACTION_QUERY = "com.marisyn.running.QUERY"
        private const val CHANNEL_ID = "marisyn_run_tracking"
        private const val NOTIFICATION_ID = 41
    }
}

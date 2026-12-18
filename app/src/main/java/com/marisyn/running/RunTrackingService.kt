package com.marisyn.running

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RunTrackingService : Service(), LocationListener {
    private lateinit var locationManager: LocationManager
    private val points = mutableListOf<String>()
    private var distance = 0.0
    private var startedAt = 0L
    private var lastLocation: Location? = null
    private var running = false

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        createChannel()
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopRun()
            else -> if (!running) startRun()
        }
        return START_NOT_STICKY
    }
    private fun startRun() {
        startedAt = System.currentTimeMillis()
        distance = 0.0
        points.clear()
        lastLocation = null
        running = true
        startForeground(NOTIFICATION_ID, notification("Run in progress"))
        try {
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 1f, this, Looper.getMainLooper())
            locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 3000L, 5f, this, Looper.getMainLooper())
        } catch (_: SecurityException) { stopSelf() }
        broadcast()
    }
    override fun onLocationChanged(location: Location) {
        if (!running || !location.hasAccuracy() || location.accuracy > 50f) return
        val previous = lastLocation
        if (previous != null) {
            val segment = previous.distanceTo(location).toDouble()
            if (segment in 2.0..100.0) distance += segment
        }
        lastLocation = location
        points.add("${location.latitude},${location.longitude},${location.time}")
        broadcast()
        val mins = (System.currentTimeMillis() - startedAt) / 60000.0
        val pace = if (distance > 0) mins / (distance / 1000.0) else 0.0
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIFICATION_ID, notification(String.format(Locale.getDefault(), "%.2f km • %.1f min/km", distance / 1000.0, pace)))
    }
    private fun broadcast() {
        sendBroadcast(Intent(ACTION_UPDATE).setPackage(packageName).putExtra("distance", distance).putExtra("elapsed", System.currentTimeMillis() - startedAt))
    }
    private fun stopRun() {
        if (!running) { stopSelf(); return }
        running = false
        try { locationManager.removeUpdates(this) } catch (_: Exception) {}
        val duration = System.currentTimeMillis() - startedAt
        val km = distance / 1000.0
        val pace = if (km > 0) (duration / 60000.0) / km else 0.0
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(startedAt))
        RunDatabase(this).save(date, km, duration, pace, points.joinToString(";"))
        sendBroadcast(Intent(ACTION_FINISHED).setPackage(packageName))
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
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
    override fun onBind(intent: Intent?): IBinder? = null
    @Deprecated("Deprecated in Android")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}
    companion object {
        const val ACTION_START = "com.marisyn.running.START"
        const val ACTION_STOP = "com.marisyn.running.STOP"
        const val ACTION_UPDATE = "com.marisyn.running.UPDATE"
        const val ACTION_FINISHED = "com.marisyn.running.FINISHED"
        private const val CHANNEL_ID = "marisyn_run_tracking"
        private const val NOTIFICATION_ID = 41
    }
}

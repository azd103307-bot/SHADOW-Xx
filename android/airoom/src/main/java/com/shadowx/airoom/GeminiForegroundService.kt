package com.shadowx.airoom

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat

class GeminiForegroundService : Service() {
    companion object {
        const val ACTION_START = "com.shadowx.airoom.action.START"
        const val ACTION_STOP = "com.shadowx.airoom.action.STOP"
        private const val CHANNEL_ID = "gemini_room_running"
        private const val NOTIFICATION_ID = 4107
    }

    private lateinit var connectivity: ConnectivityManager
    private var callbackRegistered = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var lastNetworkState: Boolean? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        connectivity = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            GeminiRuntime.manager?.stop()
            RoomRepository(this).saveRunState(null)
            stopSelf()
            return START_NOT_STICKY
        }

        val savedRun = RoomRepository(this).loadRunState()
        if (GeminiRuntime.manager?.isRunning() != true && savedRun.isNullOrBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }

        startForegroundCompat()
        acquireWakeLock()
        registerNetworkCallback()
        updateNotification(if (GeminiRuntime.networkAvailable) "جاري التنفيذ" else "بانتظار الشبكة")
        return START_STICKY
    }

    private fun startForegroundCompat() {
        val notification = buildNotification("جاري التنفيذ")
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val power = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:GeminiRoom")
        wakeLock?.setReferenceCounted(false)
        wakeLock?.acquire()
    }

    private fun registerNetworkCallback() {
        if (callbackRegistered) return
        networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                evaluateNetwork(network)
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                val available =
                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                setNetworkState(available)
            }

            override fun onLost(network: Network) {
                val active = connectivity.activeNetwork
                val capabilities = active?.let { connectivity.getNetworkCapabilities(it) }
                val available =
                    capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                setNetworkState(available)
            }
        }

        try {
            if (Build.VERSION.SDK_INT >= 24) {
                connectivity.registerDefaultNetworkCallback(networkCallback!!)
            } else {
                val request = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
                connectivity.registerNetworkCallback(request, networkCallback!!)
            }
            callbackRegistered = true
            val active = connectivity.activeNetwork
            val capabilities = active?.let { connectivity.getNetworkCapabilities(it) }
            setNetworkState(
                capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            )
        } catch (_: Exception) {
            setNetworkState(false)
        }
    }

    private fun evaluateNetwork(network: Network) {
        val caps = connectivity.getNetworkCapabilities(network)
        val available =
            caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        setNetworkState(available)
    }

    private fun setNetworkState(available: Boolean) {
        if (lastNetworkState == available) return
        lastNetworkState = available
        GeminiRuntime.networkChanged(available)
        updateNotification(if (available) "جاري التنفيذ" else "بانتظار الشبكة")
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "غرفة الذكاء",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "إشعار استمرار تنفيذ غرفة جيمناي"
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(status: String): Notification {
        val openIntent = Intent(this, AiRoomActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this, 4107, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPending = PendingIntent.getService(
            this, 4108,
            Intent(this, GeminiForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("غرفة الذكاء تعمل الآن - اضغط للعودة")
            .setContentText(status)
            .setContentIntent(openPending)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .addAction(0, "إيقاف", stopPending)
            .build()
    }

    private fun updateNotification(status: String) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification(status))
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // The active foreground session intentionally survives task dismissal.
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        if (callbackRegistered) {
            runCatching { networkCallback?.let { connectivity.unregisterNetworkCallback(it) } }
            callbackRegistered = false
        }
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

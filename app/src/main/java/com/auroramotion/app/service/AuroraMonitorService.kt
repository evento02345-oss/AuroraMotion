package com.auroramotion.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.auroramotion.app.AuroraApp
import com.auroramotion.app.R
import com.auroramotion.app.ui.MainActivity

/**
 * Lightweight, event-driven Foreground Service started ONLY when the user explicitly
 * enables Charging Bloom / Screen-Off background monitoring from the app UI.
 *
 * - Zero background loops, zero polling timers, zero rendering while idle.
 * - Provides a direct user-visible "หยุดทันที" (Stop) button in the status notification.
 * - Cleanly unregisters all receivers and thermal listeners in onDestroy().
 */
class AuroraMonitorService : Service() {

    private var receiver: ChargingStateReceiver? = null
    private var receiverRegistered = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            val app = application as? AuroraApp
            app?.coordinator?.emergencyStop()
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildStatusNotification()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else 0

        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
        }.onFailure {
            stopSelf()
            return START_NOT_STICKY
        }

        registerEventReceivers()
        (application as? AuroraApp)?.performancePolicy?.startThermalCallback()
        isRunning = true
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        unregisterEventReceivers()
        val app = application as? AuroraApp
        app?.performancePolicy?.stopThermalCallback()
        app?.overlayController?.detachImmediate()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun registerEventReceivers() {
        if (receiverRegistered) return
        val r = ChargingStateReceiver()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(this, r, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        receiver = r
        receiverRegistered = true
    }

    private fun unregisterEventReceivers() {
        if (!receiverRegistered) return
        receiver?.let { r -> runCatching { unregisterReceiver(r) } }
        receiver = null
        receiverRegistered = false
    }

    private fun stopForegroundCompat() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.monitor_channel_name),
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = getString(R.string.monitor_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildStatusNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val openPi = PendingIntent.getActivity(
            this,
            10,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, AuroraMonitorService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPi = PendingIntent.getService(
            this,
            11,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_aurora_orb)
            .setContentTitle(getString(R.string.monitor_notif_title))
            .setContentText(getString(R.string.monitor_notif_text))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(openPi)
            .addAction(R.drawable.ic_stop, getString(R.string.action_stop_now), stopPi)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "aurora_monitor_status"
        private const val NOTIFICATION_ID = 4102
        const val ACTION_STOP = "com.auroramotion.app.ACTION_STOP_MONITOR"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            val intent = Intent(context, AuroraMonitorService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AuroraMonitorService::class.java))
        }
    }
}

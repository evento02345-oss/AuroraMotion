package com.auroramotion.app.service

import android.app.Notification
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.auroramotion.app.AuroraApp
import com.auroramotion.app.model.EffectPayload
import com.auroramotion.app.model.EffectType
import com.auroramotion.app.model.EventOrigin

/**
 * Privacy-first opt-in NotificationListenerService.
 * - Triggers ONLY for packages explicitly enabled by the user in Per-App Settings.
 * - Filters out ongoing notifications, foreground service notifications, group summaries,
 *   and rapid duplicate updates from the same notification key.
 * - Reads ONLY the application label and launcher icon (never reads message text,
 *   never stores notification history).
 */
class AuroraNotificationListener : NotificationListenerService() {

    private var lastKey: String? = null
    private var lastKeyTimestampMs: Long = 0L

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        val app = application as? AuroraApp ?: return
        val settings = app.settingsRepository.current
        if (!settings.masterEnabled || !settings.notificationEffectsEnabled) return

        // Opt-in strictly per app
        val rule = settings.appRules[pkg] ?: return
        if (!rule.enabled) return

        val notification = sbn.notification ?: return
        val flags = notification.flags

        // Filter out ongoing, foreground service, and group summary notifications
        if ((flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if ((flags and Notification.FLAG_FOREGROUND_SERVICE) != 0) return
        if ((flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((flags and Notification.FLAG_LOCAL_ONLY) != 0 && sbn.isOngoing) return

        // Filter rapid duplicate updates for the exact same notification key
        val now = SystemClock.elapsedRealtime()
        val key = sbn.key
        if (key == lastKey && (now - lastKeyTimestampMs) < DUPLICATE_KEY_WINDOW_MS) {
            return
        }
        lastKey = key
        lastKeyTimestampMs = now

        val appLabel = resolveAppLabel(pkg)
        val iconBmp = if (settings.notificationShowCapsule && rule.useCapsule) {
            loadSmallAppIconBitmap(pkg)
        } else null

        val effectType = if (settings.notificationShowCapsule && rule.useCapsule) {
            EffectType.NOTIFICATION_CAPSULE
        } else {
            EffectType.EDGE_MIST
        }

        app.coordinator.triggerOverlayEffect(
            EffectPayload(
                type = effectType,
                origin = EventOrigin.NOTIFICATION_EVENT,
                title = appLabel,
                subtitle = "มีการแจ้งเตือนใหม่",
                overridePresetId = rule.presetId,
                appIconBitmap = iconBmp
            )
        )
    }

    private fun resolveAppLabel(pkg: String): String {
        return runCatching {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(pkg.substringAfterLast('.'))
    }

    private fun loadSmallAppIconBitmap(pkg: String): Bitmap? {
        return runCatching {
            val drawable: Drawable = packageManager.getApplicationIcon(pkg)
            val sizePx = (32f * resources.displayMetrics.density).toInt().coerceIn(32, 96)
            val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(canvas)
            bmp
        }.getOrNull()
    }

    companion object {
        private const val DUPLICATE_KEY_WINDOW_MS = 4000L
    }
}

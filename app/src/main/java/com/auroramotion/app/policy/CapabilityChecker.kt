package com.auroramotion.app.policy

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.input.InputManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.auroramotion.app.model.DeviceCapabilitySnapshot
import com.auroramotion.app.service.AuroraNotificationListener

/**
 * Runtime Capability Checker: reads real system flags without fabricating device states
 * or assuming fixed OEM menu paths across Funtouch OS versions.
 */
class CapabilityChecker(private val context: Context) {

    fun inspect(policyManager: PerformancePolicyManager): DeviceCapabilitySnapshot {
        val manufacturer = Build.MANUFACTURER ?: "Unknown"
        val model = Build.MODEL ?: "Unknown"
        val isVivo = manufacturer.equals("vivo", ignoreCase = true) ||
            Build.BRAND.equals("vivo", ignoreCase = true) ||
            Build.BRAND.equals("iqoo", ignoreCase = true)

        return DeviceCapabilitySnapshot(
            manufacturer = manufacturer,
            model = model,
            androidVersion = Build.VERSION.RELEASE ?: "?",
            apiLevel = Build.VERSION.SDK_INT,
            isVivoDevice = isVivo,
            overlayGranted = hasOverlayPermission(),
            notificationAccessGranted = isNotificationListenerEnabled(),
            postNotificationGranted = hasPostNotificationsPermission(),
            agslSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
            powerSaveEnabled = policyManager.isPowerSaveMode(),
            thermalStatusLabel = policyManager.currentThermalLabel(),
            systemReduceMotion = policyManager.isSystemReduceMotion(),
            maxObscuringOpacityForTouch = readMaxObscuringOpacity()
        )
    }

    fun hasOverlayPermission(): Boolean = Settings.canDrawOverlays(context)

    fun hasPostNotificationsPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    fun isNotificationListenerEnabled(): Boolean {
        val flat = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        val target = ComponentName(context, AuroraNotificationListener::class.java).flattenToString()
        val shortTarget = ComponentName(context, AuroraNotificationListener::class.java).flattenToShortString()
        return flat.split(":").any { it.equals(target, ignoreCase = true) || it.equals(shortTarget, ignoreCase = true) }
    }

    /**
     * On Android 12+ (API 31+), WindowManager enforces touch occlusion if untrusted overlays
     * exceed InputManager.getMaximumObscuringOpacityForTouch() (typically 0.8f).
     */
    fun readMaxObscuringOpacity(): Float {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val inputManager = context.getSystemService(Context.INPUT_SERVICE) as InputManager
                inputManager.maximumObscuringOpacityForTouch
            }.getOrDefault(0.8f)
        } else {
            1.0f
        }
    }
}

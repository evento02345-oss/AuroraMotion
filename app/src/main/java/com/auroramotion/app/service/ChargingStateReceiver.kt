package com.auroramotion.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.auroramotion.app.AuroraApp
import com.auroramotion.app.model.EffectPayload
import com.auroramotion.app.model.EffectType
import com.auroramotion.app.model.EventOrigin

/**
 * Dynamic BroadcastReceiver registered ONLY while AuroraMonitorService is active.
 * - ACTION_SCREEN_OFF: immediately stops any running animation and detaches overlay.
 * - ACTION_POWER_CONNECTED: plays a ~3s Charging Bloom using real OS battery percentage
 *   ONLY if screen is already interactive (never wakes the screen).
 */
class ChargingStateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val app = context.applicationContext as? AuroraApp ?: return

        when (action) {
            Intent.ACTION_SCREEN_OFF -> {
                app.coordinator.onScreenOff()
            }
            Intent.ACTION_POWER_CONNECTED -> {
                val settings = app.settingsRepository.current
                if (!settings.masterEnabled || !settings.chargingBloomEnabled) return
                if (!app.performancePolicy.isScreenInteractive()) return

                val realPercent = app.performancePolicy.readBatteryPercentSnapshot()
                app.coordinator.triggerOverlayEffect(
                    EffectPayload(
                        type = EffectType.CHARGING_BLOOM,
                        origin = EventOrigin.CHARGING_EVENT,
                        batteryPercent = if (realPercent in 0..100) realPercent else null,
                        subtitle = "เชื่อมต่อที่ชาร์จแล้ว"
                    )
                )
            }
        }
    }
}

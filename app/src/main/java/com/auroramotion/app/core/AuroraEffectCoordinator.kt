package com.auroramotion.app.core

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.auroramotion.app.data.AuroraSettingsRepository
import com.auroramotion.app.model.EffectPayload
import com.auroramotion.app.model.EffectType
import com.auroramotion.app.model.EventOrigin
import com.auroramotion.app.overlay.AuroraOverlayController
import com.auroramotion.app.policy.PerformancePolicyManager
import com.auroramotion.app.service.AuroraMonitorService
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Central event coordinator enforcing:
 * - Single active main effect at a time (coalescing / replacing instead of queueing)
 * - Cooldown & debounce for rapid bursts (e.g., notification floods)
 * - Strict Screen-Off & Master-Disable gates
 * - Immediate Emergency Stop
 * - Lightweight built-in AURORA Timer (event-driven Handler delay, zero animation loop while waiting)
 */
class AuroraEffectCoordinator(
    private val context: Context,
    private val settingsRepository: AuroraSettingsRepository,
    private val performancePolicy: PerformancePolicyManager,
    private val overlayController: AuroraOverlayController
) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val statusListeners = CopyOnWriteArraySet<(String) -> Unit>()

    @Volatile
    private var lastNotificationDispatchElapsedMs: Long = 0L

    @Volatile
    private var lastEventSummary: String = "พร้อมทำงาน (Idle — 0 FPS)"

    private var timerEndElapsedMs: Long = 0L
    private var timerRunnable: Runnable? = null

    fun currentStatusSummary(): String = lastEventSummary

    fun addStatusListener(listener: (String) -> Unit) {
        statusListeners.add(listener)
    }

    fun removeStatusListener(listener: (String) -> Unit) {
        statusListeners.remove(listener)
    }

    fun triggerOverlayEffect(payload: EffectPayload): Boolean {
        val settings = settingsRepository.current

        // Gate 1: Master enable check (manual orb trigger still requires master enabled unless preview)
        if (!settings.masterEnabled && payload.origin != EventOrigin.MANUAL_TRIGGER) {
            return false
        }

        // Gate 2: Never animate when screen is off — never wake the screen
        if (!performancePolicy.isScreenInteractive()) {
            overlayController.detachImmediate()
            return false
        }

        // Gate 3: Notification flood cooldown (coalesce instead of endlessly extending animations)
        if (payload.origin == EventOrigin.NOTIFICATION_EVENT) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastNotificationDispatchElapsedMs < NOTIFICATION_COOLDOWN_MS) {
                publishStatus("กรอง Notification ซ้ำซ้อน (Cooldown)")
                return false
            }
            lastNotificationDispatchElapsedMs = now
        }

        val budget = performancePolicy.resolveBudget(settings)
        val shown = overlayController.showEffect(payload, settings, budget)
        if (shown) {
            publishStatus("แสดงเอฟเฟกต์จริง: ${payload.type.name} (${budget.targetFps} FPS, ${budget.maxParticles} อนุภาค)")
        } else {
            publishStatus("ไม่สามารถแสดง Overlay ได้ (ตรวจสอบสิทธิ์แสดงทับแอปอื่น)")
        }
        return shown
    }

    fun onScreenOff() {
        overlayController.detachImmediate()
        publishStatus("หยุดเอฟเฟกต์อัตโนมัติ (หน้าจอดับ — 0 FPS)")
    }

    fun onMasterToggleChanged(enabled: Boolean) {
        settingsRepository.update(immediateDiskWrite = true) { it.copy(masterEnabled = enabled) }
        if (!enabled) {
            overlayController.detachImmediate()
            cancelInAppTimer()
            AuroraMonitorService.stop(context)
            publishStatus("ปิดระบบหลักแล้ว (Idle — 0 FPS)")
        } else {
            publishStatus("เปิดระบบหลักพร้อมรอเหตุการณ์ (Idle — 0 FPS)")
        }
    }

    fun emergencyStop() {
        overlayController.detachImmediate()
        cancelInAppTimer()
        settingsRepository.update(immediateDiskWrite = true) {
            it.copy(
                masterEnabled = false,
                monitorServiceEnabled = false
            )
        }
        AuroraMonitorService.stop(context)
        publishStatus("Emergency Stop: หยุดเอฟเฟกต์และถอด Overlay ทั้งหมดแล้ว")
    }

    /**
     * Built-in AURORA countdown timer: schedules a single one-shot callback without running
     * any continuous background loop or keeping an animation open while counting down.
     */
    fun startInAppTimer(seconds: Int) {
        cancelInAppTimer()
        val clampedSec = seconds.coerceIn(5, 3600)
        timerEndElapsedMs = SystemClock.elapsedRealtime() + clampedSec * 1000L

        // Optional brief confirmation capsule if master enabled
        if (settingsRepository.current.masterEnabled) {
            triggerOverlayEffect(
                EffectPayload(
                    type = EffectType.TIMER_CAPSULE,
                    origin = EventOrigin.IN_APP_TIMER,
                    title = "AURORA Timer",
                    subtitle = "เริ่มนับถอยหลัง ${clampedSec} วินาที"
                )
            )
        }

        val runnable = Runnable {
            timerEndElapsedMs = 0L
            timerRunnable = null
            if (settingsRepository.current.masterEnabled && performancePolicy.isScreenInteractive()) {
                triggerOverlayEffect(
                    EffectPayload(
                        type = EffectType.TIMER_CAPSULE,
                        origin = EventOrigin.IN_APP_TIMER,
                        title = "AURORA Timer",
                        subtitle = "ครบเวลาที่ตั้งไว้แล้ว"
                    )
                )
            }
            publishStatus("Timer ครบกำหนดเวลาแล้ว")
        }
        timerRunnable = runnable
        mainHandler.postDelayed(runnable, clampedSec * 1000L)
        publishStatus("ตั้งเวลา AURORA Timer ${clampedSec} วินาที (ไม่รัน Animation ระหว่างรอ)")
    }

    fun cancelInAppTimer() {
        timerRunnable?.let { mainHandler.removeCallbacks(it) }
        timerRunnable = null
        timerEndElapsedMs = 0L
    }

    fun remainingTimerSeconds(): Int {
        if (timerEndElapsedMs <= 0L) return 0
        val rem = ((timerEndElapsedMs - SystemClock.elapsedRealtime()) / 1000L).toInt()
        return rem.coerceAtLeast(0)
    }

    private fun publishStatus(text: String) {
        lastEventSummary = text
        mainHandler.post {
            statusListeners.forEach { it(text) }
        }
    }

    companion object {
        private const val NOTIFICATION_COOLDOWN_MS = 2500L
    }
}

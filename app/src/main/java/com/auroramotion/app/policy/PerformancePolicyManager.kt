package com.auroramotion.app.policy

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.auroramotion.app.model.AuroraSettings
import com.auroramotion.app.model.PerformanceMode
import com.auroramotion.app.model.ResolvedPerformanceBudget
import kotlin.math.roundToInt

/**
 * Event-driven performance budget resolver.
 * Never uses background polling loops: queries cached system state or registers
 * lightweight OS thermal callbacks only when active.
 */
class PerformancePolicyManager(context: Context) {

    private val appContext = context.applicationContext
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager

    @Volatile
    private var cachedThermalStatus: Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) powerManager.currentThermalStatus else 0

    private var thermalListenerRegistered = false

    private val thermalListener: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        PowerManager.OnThermalStatusChangedListener { status ->
            cachedThermalStatus = status
        }
    } else null

    fun startThermalCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !thermalListenerRegistered) {
            runCatching {
                powerManager.addThermalStatusListener(
                    thermalListener as PowerManager.OnThermalStatusChangedListener
                )
                cachedThermalStatus = powerManager.currentThermalStatus
                thermalListenerRegistered = true
            }
        }
    }

    fun stopThermalCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && thermalListenerRegistered) {
            runCatching {
                powerManager.removeThermalStatusListener(
                    thermalListener as PowerManager.OnThermalStatusChangedListener
                )
            }
            thermalListenerRegistered = false
        }
    }

    fun isScreenInteractive(): Boolean = powerManager.isInteractive

    fun isPowerSaveMode(): Boolean = powerManager.isPowerSaveMode

    fun isSystemReduceMotion(): Boolean {
        val scale = runCatching {
            Settings.Global.getFloat(
                appContext.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1.0f
            )
        }.getOrDefault(1.0f)
        return scale <= 0.01f
    }

    fun readBatteryPercentSnapshot(): Int {
        val intent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        return extractBatteryPercent(intent)
    }

    fun currentThermalLabel(): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "ไม่รองรับ (API < 29)"
        return when (powerManager.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE -> "ปกติ (NONE)"
            PowerManager.THERMAL_STATUS_LIGHT -> "อุ่นเล็กน้อย (LIGHT)"
            PowerManager.THERMAL_STATUS_MODERATE -> "อุ่นปานกลาง (MODERATE)"
            PowerManager.THERMAL_STATUS_SEVERE -> "ร้อน (SEVERE)"
            PowerManager.THERMAL_STATUS_CRITICAL -> "ร้อนมาก (CRITICAL)"
            else -> "สูงมาก (EMERGENCY/SHUTDOWN)"
        }
    }

    fun resolveBudget(settings: AuroraSettings): ResolvedPerformanceBudget {
        val batteryPct = readBatteryPercentSnapshot()
        val powerSave = isPowerSaveMode()
        val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cachedThermalStatus.coerceAtLeast(powerManager.currentThermalStatus)
        } else 0
        val sysReduce = isSystemReduceMotion()
        val agslAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            settings.useAgslWhenAvailable

        return computeBudget(
            settings = settings,
            batteryPercent = batteryPct,
            powerSaveMode = powerSave,
            thermalStatus = thermal,
            systemReduceMotion = sysReduce,
            agslAvailable = agslAvailable
        )
    }

    companion object {
        const val MAX_PARTICLES_ULTRA_LIGHT = 0
        const val MAX_PARTICLES_BALANCED = 12
        const val MAX_PARTICLES_SMOOTH = 24

        fun extractBatteryPercent(intent: Intent?): Int {
            if (intent == null) return -1
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level < 0 || scale <= 0) return -1
            return ((level * 100f) / scale).roundToInt().coerceIn(0, 100)
        }

        /**
         * Pure deterministic function (unit-testable without Android runtime).
         * Degradation order for Adaptive / thermal / battery saver:
         * 1. Reduce particles first -> 2. Reduce glow layers -> 3. Reduce FPS -> 4. Shorten duration.
         */
        fun computeBudget(
            settings: AuroraSettings,
            batteryPercent: Int,
            powerSaveMode: Boolean,
            thermalStatus: Int,
            systemReduceMotion: Boolean,
            agslAvailable: Boolean
        ): ResolvedPerformanceBudget {
            val reduceMotion = settings.reduceMotion || systemReduceMotion
            if (reduceMotion) {
                return ResolvedPerformanceBudget(
                    targetFps = 20,
                    glowLayers = 2,
                    maxParticles = 0,
                    effectiveDurationMs = settings.durationMs.coerceAtMost(1800L),
                    reduceMotionActive = true,
                    allowAgsl = false,
                    reasonNote = "Reduce Motion: แสงคงที่พร้อม Fade สั้น ไม่มี Particle"
                )
            }

            var targetFps: Int
            var glowLayers: Int
            var modeMaxParticles: Int
            var durationMs = settings.durationMs
            var allowAgsl = agslAvailable
            var note = settings.performanceMode.labelTh

            when (settings.performanceMode) {
                PerformanceMode.ULTRA_LIGHT -> {
                    targetFps = 20
                    glowLayers = 2
                    modeMaxParticles = MAX_PARTICLES_ULTRA_LIGHT
                    durationMs = durationMs.coerceAtMost(2200L)
                    allowAgsl = false
                }
                PerformanceMode.BALANCED -> {
                    targetFps = 30
                    glowLayers = 3
                    modeMaxParticles = MAX_PARTICLES_BALANCED
                }
                PerformanceMode.SMOOTH -> {
                    targetFps = 60
                    glowLayers = 3
                    modeMaxParticles = MAX_PARTICLES_SMOOTH
                    // Graceful step-down if device thermal or battery saver kicks in even in Smooth mode
                    if (powerSaveMode || thermalStatus >= 3) {
                        modeMaxParticles = 0
                        glowLayers = 2
                        targetFps = 30
                        allowAgsl = false
                        note = "Smooth (ลดภาระอัตโนมัติตามระบบ)"
                    }
                }
                PerformanceMode.ADAPTIVE -> {
                    targetFps = 45
                    glowLayers = 3
                    modeMaxParticles = MAX_PARTICLES_BALANCED
                    note = "Adaptive (ปกติ)"

                    // Step 1: Mild constraint -> reduce particles first
                    if (batteryPercent in 1..25 || thermalStatus == 1) {
                        modeMaxParticles = 6
                        note = "Adaptive (ลด Particle ตามแบตเตอรี่/ความร้อน)"
                    }
                    // Step 2: Moderate constraint -> 0 particles, 2 glow layers, 30 FPS
                    if (batteryPercent in 1..15 || thermalStatus == 2) {
                        modeMaxParticles = 0
                        glowLayers = 2
                        targetFps = 30
                        allowAgsl = false
                        note = "Adaptive (ลดชั้นแสงและปิด Particle)"
                    }
                    // Step 3: Severe constraint or Battery Saver -> Ultra Light profile
                    if (powerSaveMode || thermalStatus >= 3 || batteryPercent in 1..10) {
                        modeMaxParticles = 0
                        glowLayers = 2
                        targetFps = 20
                        durationMs = durationMs.coerceAtMost(2000L)
                        allowAgsl = false
                        note = "Adaptive (โหมดประหยัดพลังงานสูงสุด)"
                    }
                }
            }

            val finalParticles = if (!settings.particlesEnabled || modeMaxParticles == 0) {
                0
            } else {
                (modeMaxParticles * settings.particleAmount).roundToInt().coerceIn(0, modeMaxParticles)
            }

            return ResolvedPerformanceBudget(
                targetFps = targetFps,
                glowLayers = glowLayers,
                maxParticles = finalParticles,
                effectiveDurationMs = durationMs,
                reduceMotionActive = false,
                allowAgsl = allowAgsl,
                reasonNote = note
            )
        }
    }
}

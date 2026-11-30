package com.auroramotion.app.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import com.auroramotion.app.model.AppNotificationRule
import com.auroramotion.app.model.AuroraSettings
import com.auroramotion.app.model.ColorPresets
import com.auroramotion.app.model.EdgeMistStyle
import com.auroramotion.app.model.PerformanceMode
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArraySet

class AuroraSettingsRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArraySet<(AuroraSettings) -> Unit>()

    @Volatile
    var current: AuroraSettings = loadFromDisk()
        private set

    private val pendingWriteRunnable = Runnable {
        persistToDisk(current)
    }

    fun addListener(listener: (AuroraSettings) -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: (AuroraSettings) -> Unit) {
        listeners.remove(listener)
    }

    /**
     * Updates settings immediately in memory for instant Live Preview,
     * while debouncing disk persistence so slider scrubbing never hammers flash storage.
     */
    fun update(immediateDiskWrite: Boolean = false, transform: (AuroraSettings) -> AuroraSettings) {
        val next = transform(current)
        if (next == current) return
        current = next
        listeners.forEach { it(next) }

        mainHandler.removeCallbacks(pendingWriteRunnable)
        if (immediateDiskWrite) {
            persistToDisk(next)
        } else {
            mainHandler.postDelayed(pendingWriteRunnable, DISK_WRITE_DEBOUNCE_MS)
        }
    }

    fun resetToDefaults() {
        update(immediateDiskWrite = true) { AuroraSettings() }
    }

    fun flushPendingWrites() {
        mainHandler.removeCallbacks(pendingWriteRunnable)
        persistToDisk(current)
    }

    private fun loadFromDisk(): AuroraSettings {
        val styleName = prefs.getString("edge_style", EdgeMistStyle.AURORA_FLOW.name)
        val style = runCatching { EdgeMistStyle.valueOf(styleName ?: "") }
            .getOrDefault(EdgeMistStyle.AURORA_FLOW)

        val modeName = prefs.getString("perf_mode", PerformanceMode.BALANCED.name)
        val mode = runCatching { PerformanceMode.valueOf(modeName ?: "") }
            .getOrDefault(PerformanceMode.BALANCED)

        val customColors = parseIntArray(
            prefs.getString("custom_colors", null),
            intArrayOf(0xFF5CF2D6.toInt(), 0xFFB794F6.toInt(), 0xFFEAF8FF.toInt())
        )

        val appRules = parseAppRules(prefs.getString("app_rules_json", null))

        return AuroraSettings(
            masterEnabled = prefs.getBoolean("master_enabled", false),
            edgeMistStyle = style,
            selectedPresetId = prefs.getString("preset_id", ColorPresets.DEFAULT_ID)
                ?: ColorPresets.DEFAULT_ID,
            useCustomGradient = prefs.getBoolean("use_custom_gradient", false),
            customColors = customColors,
            performanceMode = mode,
            useAgslWhenAvailable = prefs.getBoolean("use_agsl", true),
            reduceMotion = prefs.getBoolean("reduce_motion", false),
            coreThicknessDp = prefs.getFloat("core_thickness_dp", 1.6f).coerceIn(1.0f, 3.0f),
            glowSoftness = prefs.getFloat("glow_softness", 0.65f).coerceIn(0.15f, 1.0f),
            glowIntensity = prefs.getFloat("glow_intensity", 0.72f).coerceIn(0.15f, 1.0f),
            motionSpeed = prefs.getFloat("motion_speed", 0.55f).coerceIn(0.2f, 1.5f),
            durationMs = prefs.getLong("duration_ms", 3000L).coerceIn(1200L, 6000L),
            cornerRadiusDp = prefs.getFloat("corner_radius_dp", 28f).coerceIn(0f, 52f),
            edgeInsetOffsetDp = prefs.getFloat("edge_inset_offset_dp", 0f).coerceIn(0f, 16f),
            particlesEnabled = prefs.getBoolean("particles_enabled", true),
            particleAmount = prefs.getFloat("particle_amount", 0.7f).coerceIn(0f, 1f),
            particleSize = prefs.getFloat("particle_size", 1.0f).coerceIn(0.5f, 1.8f),
            particleDriftSpeed = prefs.getFloat("particle_drift_speed", 0.8f).coerceIn(0.3f, 1.6f),
            particleTrailLength = prefs.getFloat("particle_trail_length", 0.5f).coerceIn(0f, 1f),
            notificationEffectsEnabled = prefs.getBoolean("notif_enabled", false),
            notificationShowCapsule = prefs.getBoolean("notif_capsule", true),
            chargingBloomEnabled = prefs.getBoolean("charging_enabled", false),
            touchFeedbackEnabled = prefs.getBoolean("touch_enabled", true),
            monitorServiceEnabled = prefs.getBoolean("monitor_service_enabled", false),
            appRules = appRules
        )
    }

    private fun persistToDisk(s: AuroraSettings) {
        prefs.edit()
            .putBoolean("master_enabled", s.masterEnabled)
            .putString("edge_style", s.edgeMistStyle.name)
            .putString("preset_id", s.selectedPresetId)
            .putBoolean("use_custom_gradient", s.useCustomGradient)
            .putString("custom_colors", s.customColors.joinToString(","))
            .putString("perf_mode", s.performanceMode.name)
            .putBoolean("use_agsl", s.useAgslWhenAvailable)
            .putBoolean("reduce_motion", s.reduceMotion)
            .putFloat("core_thickness_dp", s.coreThicknessDp)
            .putFloat("glow_softness", s.glowSoftness)
            .putFloat("glow_intensity", s.glowIntensity)
            .putFloat("motion_speed", s.motionSpeed)
            .putLong("duration_ms", s.durationMs)
            .putFloat("corner_radius_dp", s.cornerRadiusDp)
            .putFloat("edge_inset_offset_dp", s.edgeInsetOffsetDp)
            .putBoolean("particles_enabled", s.particlesEnabled)
            .putFloat("particle_amount", s.particleAmount)
            .putFloat("particle_size", s.particleSize)
            .putFloat("particle_drift_speed", s.particleDriftSpeed)
            .putFloat("particle_trail_length", s.particleTrailLength)
            .putBoolean("notif_enabled", s.notificationEffectsEnabled)
            .putBoolean("notif_capsule", s.notificationShowCapsule)
            .putBoolean("charging_enabled", s.chargingBloomEnabled)
            .putBoolean("touch_enabled", s.touchFeedbackEnabled)
            .putBoolean("monitor_service_enabled", s.monitorServiceEnabled)
            .putString("app_rules_json", serializeAppRules(s.appRules))
            .apply()
    }

    private fun parseIntArray(raw: String?, fallback: IntArray): IntArray {
        if (raw.isNullOrBlank()) return fallback
        val parsed = raw.split(",").mapNotNull { it.trim().toIntOrNull() }
        return if (parsed.size >= 2) parsed.toIntArray() else fallback
    }

    private fun serializeAppRules(rules: Map<String, AppNotificationRule>): String {
        val arr = JSONArray()
        rules.values.forEach { r ->
            val obj = JSONObject()
            obj.put("pkg", r.packageName)
            obj.put("enabled", r.enabled)
            if (r.presetId != null) obj.put("preset", r.presetId)
            obj.put("capsule", r.useCapsule)
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun parseAppRules(raw: String?): Map<String, AppNotificationRule> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            val map = LinkedHashMap<String, AppNotificationRule>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val pkg = obj.optString("pkg")
                if (pkg.isNotEmpty()) {
                    val preset = if (obj.has("preset") && !obj.isNull("preset")) {
                        obj.optString("preset").takeIf { it.isNotEmpty() }
                    } else null
                    map[pkg] = AppNotificationRule(
                        packageName = pkg,
                        enabled = obj.optBoolean("enabled", true),
                        presetId = preset,
                        useCapsule = obj.optBoolean("capsule", true)
                    )
                }
            }
            map
        }.getOrDefault(emptyMap())
    }

    companion object {
        private const val PREFS_NAME = "aurora_motion_prefs"
        private const val DISK_WRITE_DEBOUNCE_MS = 250L
    }
}

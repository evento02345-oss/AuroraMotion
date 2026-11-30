package com.auroramotion.app.model

import androidx.annotation.ColorInt

enum class EffectType {
    EDGE_MIST,
    FLUID_ORB,
    NOTIFICATION_CAPSULE,
    CHARGING_BLOOM,
    TOUCH_RIPPLE,
    TIMER_CAPSULE
}

enum class EdgeMistStyle(val labelTh: String) {
    AURORA_FLOW("Aurora Flow"),
    SOFT_BREATHING("Soft Breathing"),
    MOVING_LIGHT_WAVE("Moving Light Wave"),
    IRIDESCENT_RIBBON("Iridescent Ribbon"),
    MINIMAL_NEON("Minimal Neon")
}

enum class PerformanceMode(val labelTh: String) {
    ULTRA_LIGHT("Ultra Light (~20 FPS)"),
    BALANCED("Balanced (30 FPS - แนะนำ)"),
    SMOOTH("Smooth (สูงสุด 60 FPS)"),
    ADAPTIVE("Adaptive (ปรับตามแบตและความร้อน)")
}

enum class EventOrigin {
    PREVIEW_TEST,
    MANUAL_TRIGGER,
    NOTIFICATION_EVENT,
    CHARGING_EVENT,
    IN_APP_TIMER,
    IN_APP_TOUCH
}

enum class ShaderBackend(val label: String) {
    AGSL_RUNTIME_SHADER("AGSL RuntimeShader (Android 13+)"),
    CANVAS_FALLBACK("Hardware Canvas Fallback")
}

data class AuroraPalette(
    val id: String,
    val name: String,
    @ColorInt val colors: IntArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AuroraPalette) return false
        return id == other.id && name == other.name && colors.contentEquals(other.colors)
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + name.hashCode()
        result = 31 * result + colors.contentHashCode()
        return result
    }
}

data class AppNotificationRule(
    val packageName: String,
    val enabled: Boolean = true,
    val presetId: String? = null,
    val useCapsule: Boolean = true
)

data class AuroraSettings(
    val masterEnabled: Boolean = false,
    val edgeMistStyle: EdgeMistStyle = EdgeMistStyle.AURORA_FLOW,
    val selectedPresetId: String = ColorPresets.DEFAULT_ID,
    val useCustomGradient: Boolean = false,
    val customColors: IntArray = intArrayOf(0xFF5CF2D6.toInt(), 0xFFB794F6.toInt(), 0xFFEAF8FF.toInt()),
    val performanceMode: PerformanceMode = PerformanceMode.BALANCED,
    val useAgslWhenAvailable: Boolean = true,
    val reduceMotion: Boolean = false,

    // Optical geometry & timing
    val coreThicknessDp: Float = 1.6f,       // ~1-2 dp
    val glowSoftness: Float = 0.65f,         // Scales halo (8-16 dp) & haze (20-36 dp)
    val glowIntensity: Float = 0.72f,        // Master luminance alpha (0.15..1.0)
    val motionSpeed: Float = 0.55f,          // 0.2..1.5
    val durationMs: Long = 3000L,            // Default ~3000 ms
    val cornerRadiusDp: Float = 28f,         // User adjustable screen corner curve
    val edgeInsetOffsetDp: Float = 0f,       // Fine position adjustment for cutout/case

    // Particle controls (independent from Glow)
    val particlesEnabled: Boolean = true,
    val particleAmount: Float = 0.7f,        // 0.0..1.0 scaled by performance budget
    val particleSize: Float = 1.0f,          // 0.5..1.8
    val particleDriftSpeed: Float = 0.8f,    // 0.3..1.6
    val particleTrailLength: Float = 0.5f,   // 0.0..1.0

    // Feature opt-ins
    val notificationEffectsEnabled: Boolean = false,
    val notificationShowCapsule: Boolean = true,
    val chargingBloomEnabled: Boolean = false,
    val touchFeedbackEnabled: Boolean = true,
    val monitorServiceEnabled: Boolean = false,

    // Opt-in per-app rules (map by packageName)
    val appRules: Map<String, AppNotificationRule> = emptyMap()
) {
    fun resolvePalette(overridePresetId: String? = null): AuroraPalette {
        if (overridePresetId != null) {
            ColorPresets.findById(overridePresetId)?.let { return it }
        }
        if (useCustomGradient && customColors.size >= 2) {
            return AuroraPalette("custom", "Custom Gradient", customColors)
        }
        return ColorPresets.findById(selectedPresetId) ?: ColorPresets.defaultPreset
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AuroraSettings) return false
        return masterEnabled == other.masterEnabled &&
            edgeMistStyle == other.edgeMistStyle &&
            selectedPresetId == other.selectedPresetId &&
            useCustomGradient == other.useCustomGradient &&
            customColors.contentEquals(other.customColors) &&
            performanceMode == other.performanceMode &&
            useAgslWhenAvailable == other.useAgslWhenAvailable &&
            reduceMotion == other.reduceMotion &&
            coreThicknessDp == other.coreThicknessDp &&
            glowSoftness == other.glowSoftness &&
            glowIntensity == other.glowIntensity &&
            motionSpeed == other.motionSpeed &&
            durationMs == other.durationMs &&
            cornerRadiusDp == other.cornerRadiusDp &&
            edgeInsetOffsetDp == other.edgeInsetOffsetDp &&
            particlesEnabled == other.particlesEnabled &&
            particleAmount == other.particleAmount &&
            particleSize == other.particleSize &&
            particleDriftSpeed == other.particleDriftSpeed &&
            particleTrailLength == other.particleTrailLength &&
            notificationEffectsEnabled == other.notificationEffectsEnabled &&
            notificationShowCapsule == other.notificationShowCapsule &&
            chargingBloomEnabled == other.chargingBloomEnabled &&
            touchFeedbackEnabled == other.touchFeedbackEnabled &&
            monitorServiceEnabled == other.monitorServiceEnabled &&
            appRules == other.appRules
    }

    override fun hashCode(): Int {
        var result = masterEnabled.hashCode()
        result = 31 * result + edgeMistStyle.hashCode()
        result = 31 * result + selectedPresetId.hashCode()
        result = 31 * result + useCustomGradient.hashCode()
        result = 31 * result + customColors.contentHashCode()
        result = 31 * result + performanceMode.hashCode()
        result = 31 * result + durationMs.hashCode()
        result = 31 * result + appRules.hashCode()
        return result
    }
}

data class ResolvedPerformanceBudget(
    val targetFps: Int,
    val glowLayers: Int,             // 2 or 3 layers (Core + Halo + optional Haze)
    val maxParticles: Int,           // Ultra Light: 0, Balanced: 12, Smooth: 24
    val effectiveDurationMs: Long,
    val reduceMotionActive: Boolean,
    val allowAgsl: Boolean,
    val reasonNote: String
)

data class EffectPayload(
    val type: EffectType,
    val origin: EventOrigin,
    val title: String? = null,
    val subtitle: String? = null,
    val batteryPercent: Int? = null,
    val overridePresetId: String? = null,
    val touchX: Float = 0.5f,
    val touchY: Float = 0.5f,
    val appIconBitmap: android.graphics.Bitmap? = null
)

data class DeviceCapabilitySnapshot(
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val apiLevel: Int,
    val isVivoDevice: Boolean,
    val overlayGranted: Boolean,
    val notificationAccessGranted: Boolean,
    val postNotificationGranted: Boolean,
    val agslSupported: Boolean,
    val powerSaveEnabled: Boolean,
    val thermalStatusLabel: String,
    val systemReduceMotion: Boolean,
    val maxObscuringOpacityForTouch: Float
)

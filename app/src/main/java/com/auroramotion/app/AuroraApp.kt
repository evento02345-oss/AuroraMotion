package com.auroramotion.app

import android.app.Application
import com.auroramotion.app.core.AuroraEffectCoordinator
import com.auroramotion.app.data.AuroraSettingsRepository
import com.auroramotion.app.engine.GlowSpriteCache
import com.auroramotion.app.overlay.AuroraOverlayController
import com.auroramotion.app.policy.CapabilityChecker
import com.auroramotion.app.policy.PerformancePolicyManager

class AuroraApp : Application() {

    lateinit var settingsRepository: AuroraSettingsRepository
        private set
    lateinit var performancePolicy: PerformancePolicyManager
        private set
    lateinit var capabilityChecker: CapabilityChecker
        private set
    lateinit var overlayController: AuroraOverlayController
        private set
    lateinit var coordinator: AuroraEffectCoordinator
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = AuroraSettingsRepository(this)
        performancePolicy = PerformancePolicyManager(this)
        capabilityChecker = CapabilityChecker(this)
        overlayController = AuroraOverlayController(this)
        coordinator = AuroraEffectCoordinator(
            context = this,
            settingsRepository = settingsRepository,
            performancePolicy = performancePolicy,
            overlayController = overlayController
        )
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            GlowSpriteCache.clear()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        GlowSpriteCache.clear()
        coordinator.emergencyStop()
    }
}

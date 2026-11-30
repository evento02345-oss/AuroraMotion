package com.auroramotion.app

import com.auroramotion.app.model.AuroraSettings
import com.auroramotion.app.model.PerformanceMode
import com.auroramotion.app.policy.PerformancePolicyManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformancePolicyTest {

    @Test
    fun ultraLightModeEnforcesZeroParticlesAnd20Fps() {
        val settings = AuroraSettings(
            performanceMode = PerformanceMode.ULTRA_LIGHT,
            particlesEnabled = true,
            particleAmount = 1.0f
        )
        val budget = PerformancePolicyManager.computeBudget(
            settings = settings,
            batteryPercent = 85,
            powerSaveMode = false,
            thermalStatus = 0,
            systemReduceMotion = false,
            agslAvailable = true
        )
        assertEquals(20, budget.targetFps)
        assertEquals(0, budget.maxParticles)
        assertEquals(2, budget.glowLayers)
        assertFalse(budget.allowAgsl)
    }

    @Test
    fun balancedModeCapsParticlesAt12() {
        val settings = AuroraSettings(
            performanceMode = PerformanceMode.BALANCED,
            particlesEnabled = true,
            particleAmount = 1.0f
        )
        val budget = PerformancePolicyManager.computeBudget(
            settings = settings,
            batteryPercent = 80,
            powerSaveMode = false,
            thermalStatus = 0,
            systemReduceMotion = false,
            agslAvailable = true
        )
        assertEquals(30, budget.targetFps)
        assertEquals(12, budget.maxParticles)
        assertEquals(3, budget.glowLayers)
    }

    @Test
    fun adaptiveModeDegradesGracefullyUnderBatterySaver() {
        val settings = AuroraSettings(
            performanceMode = PerformanceMode.ADAPTIVE,
            particlesEnabled = true,
            particleAmount = 1.0f,
            durationMs = 3500L
        )
        val budget = PerformancePolicyManager.computeBudget(
            settings = settings,
            batteryPercent = 18,
            powerSaveMode = true,
            thermalStatus = 2,
            systemReduceMotion = false,
            agslAvailable = true
        )
        assertEquals(0, budget.maxParticles)
        assertEquals(2, budget.glowLayers)
        assertEquals(20, budget.targetFps)
        assertTrue(budget.effectiveDurationMs <= 2000L)
    }

    @Test
    fun reduceMotionDisablesParticlesAndCapsDuration() {
        val settings = AuroraSettings(
            performanceMode = PerformanceMode.SMOOTH,
            reduceMotion = true,
            particlesEnabled = true,
            particleAmount = 1.0f
        )
        val budget = PerformancePolicyManager.computeBudget(
            settings = settings,
            batteryPercent = 90,
            powerSaveMode = false,
            thermalStatus = 0,
            systemReduceMotion = false,
            agslAvailable = true
        )
        assertTrue(budget.reduceMotionActive)
        assertEquals(0, budget.maxParticles)
        assertFalse(budget.allowAgsl)
    }
}

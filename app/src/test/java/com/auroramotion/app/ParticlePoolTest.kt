package com.auroramotion.app

import com.auroramotion.app.engine.ParticlePool
import com.auroramotion.app.model.ColorPresets
import com.auroramotion.app.model.EffectType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParticlePoolTest {

    @Test
    fun poolRespectsHardMaximumOf24AndAutoExpires() {
        val pool = ParticlePool()
        pool.spawnForEffect(
            type = EffectType.EDGE_MIST,
            budgetCount = 100, // Deliberately request above cap
            width = 1080f,
            height = 2400f,
            density = 3f,
            durationMs = 2000L,
            sizeScale = 1f,
            driftSpeed = 1f,
            palette = ColorPresets.defaultPreset,
            focusX = 540f,
            focusY = 1200f,
            insetLeft = 0f,
            insetTop = 80f,
            insetRight = 0f,
            insetBottom = 48f
        )
        assertEquals(ParticlePool.MAX_POOL_SIZE, pool.activeCount)

        // Advance well beyond max lifetime -> all particles must self-expire
        repeat(100) {
            pool.step(0.05f)
        }
        assertEquals(0, pool.activeCount)
    }

    @Test
    fun zeroBudgetSpawnsZeroParticles() {
        val pool = ParticlePool()
        pool.spawnForEffect(
            type = EffectType.FLUID_ORB,
            budgetCount = 0,
            width = 1080f,
            height = 2400f,
            density = 3f,
            durationMs = 3000L,
            sizeScale = 1f,
            driftSpeed = 1f,
            palette = ColorPresets.defaultPreset,
            focusX = 540f,
            focusY = 1200f,
            insetLeft = 0f,
            insetTop = 0f,
            insetRight = 0f,
            insetBottom = 0f
        )
        assertEquals(0, pool.activeCount)
        assertTrue(pool.activeCount == 0)
    }
}

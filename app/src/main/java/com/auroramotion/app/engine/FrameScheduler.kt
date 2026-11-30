package com.auroramotion.app.engine

import android.view.Choreographer

/**
 * Single centralized Choreographer-driven scheduler per view/engine instance.
 * Throttles frame dispatch to the target FPS budget and guarantees 0 callbacks when idle.
 */
class FrameScheduler(
    private val onFrame: (nowNanos: Long, dtSeconds: Float) -> Boolean
) : Choreographer.FrameCallback {

    private var running = false
    private var minIntervalNanos = 33_333_333L // Default 30 FPS
    private var lastDispatchNanos = 0L

    fun start(targetFps: Int) {
        val clampedFps = targetFps.coerceIn(15, 60)
        minIntervalNanos = (1_000_000_000L / clampedFps)
        if (running) return
        running = true
        lastDispatchNanos = 0L
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun updateTargetFps(targetFps: Int) {
        minIntervalNanos = (1_000_000_000L / targetFps.coerceIn(15, 60))
    }

    fun stop() {
        if (!running) return
        running = false
        Choreographer.getInstance().removeFrameCallback(this)
        lastDispatchNanos = 0L
    }

    fun isRunning(): Boolean = running

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return

        val shouldDispatch = if (lastDispatchNanos == 0L) {
            true
        } else {
            (frameTimeNanos - lastDispatchNanos) >= (minIntervalNanos - 1_500_000L)
        }

        if (shouldDispatch) {
            val dtSec = if (lastDispatchNanos == 0L) {
                0.016f
            } else {
                ((frameTimeNanos - lastDispatchNanos) / 1_000_000_000f).coerceIn(0.004f, 0.1f)
            }
            lastDispatchNanos = frameTimeNanos
            val keepGoing = onFrame(frameTimeNanos, dtSec)
            if (!keepGoing) {
                stop()
                return
            }
        }

        if (running) {
            Choreographer.getInstance().postFrameCallback(this)
        }
    }
}

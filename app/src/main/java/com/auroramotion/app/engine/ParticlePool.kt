package com.auroramotion.app.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import com.auroramotion.app.model.AuroraPalette
import com.auroramotion.app.model.EffectType
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Fixed-size pre-allocated particle pool (max 24 particles across all active effects).
 * Randomization happens once on effect spawn; draw & step perform zero object allocations.
 */
class ParticlePool {

    class Particle {
        var active: Boolean = false
        var x: Float = 0f
        var y: Float = 0f
        var prevX: Float = 0f
        var prevY: Float = 0f
        var vx: Float = 0f
        var vy: Float = 0f
        var radiusPx: Float = 2f
        var ageMs: Float = 0f
        var lifeMs: Float = 1200f
        var baseAlpha: Float = 0.6f
        var phase: Float = 0f
        var curveFreq: Float = 2.0f
        var curveAmpPx: Float = 10f
        var colorIndex: Int = 0
        var isSparkle: Boolean = false
        var inwardTargetX: Float = 0f
        var inwardTargetY: Float = 0f
        var inwardMode: Boolean = false
    }

    private val pool = Array(MAX_POOL_SIZE) { Particle() }
    private val rng = Random()
    private val spriteRect = RectF()
    private val spritePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val colorFilters = arrayOfNulls<PorterDuffColorFilter>(4)
    private val cachedPaletteColors = IntArray(4)
    private var cachedPaletteCount = 0

    var activeCount: Int = 0
        private set

    fun clear() {
        for (i in 0 until MAX_POOL_SIZE) {
            pool[i].active = false
        }
        activeCount = 0
    }

    fun spawnForEffect(
        type: EffectType,
        budgetCount: Int,
        width: Float,
        height: Float,
        density: Float,
        durationMs: Long,
        sizeScale: Float,
        driftSpeed: Float,
        palette: AuroraPalette,
        focusX: Float,
        focusY: Float,
        insetLeft: Float,
        insetTop: Float,
        insetRight: Float,
        insetBottom: Float
    ) {
        clear()
        val count = budgetCount.coerceIn(0, MAX_POOL_SIZE)
        if (count == 0 || width <= 0f || height <= 0f) return

        rng.setSeed(System.nanoTime())

        val safeLeft = insetLeft + 4f * density
        val safeTop = insetTop + 4f * density
        val safeRight = (width - insetRight - 4f * density).coerceAtLeast(safeLeft + 10f)
        val safeBottom = (height - insetBottom - 4f * density).coerceAtLeast(safeTop + 10f)
        val minDim = min(width, height)

        for (i in 0 until count) {
            val p = pool[i]
            p.active = true
            p.ageMs = -(rng.nextFloat() * (durationMs * 0.25f)) // Staggered organic emergence
            p.lifeMs = (durationMs * (0.55f + rng.nextFloat() * 0.42f)).coerceAtLeast(650f)
            p.phase = rng.nextFloat() * (2f * PI.toFloat())
            p.curveFreq = 1.4f + rng.nextFloat() * 2.2f
            p.curveAmpPx = (6f + rng.nextFloat() * 14f) * density
            p.colorIndex = i % palette.colors.size.coerceAtLeast(1)
            p.isSparkle = (i % 4 == 0)
            p.baseAlpha = if (p.isSparkle) 0.55f + rng.nextFloat() * 0.30f else 0.32f + rng.nextFloat() * 0.36f
            p.radiusPx = ((if (p.isSparkle) 2.2f else 1.5f) + rng.nextFloat() * 2.1f) * density * sizeScale
            p.inwardMode = false

            when (type) {
                EffectType.EDGE_MIST -> {
                    val side = i % 4
                    val t = rng.nextFloat()
                    when (side) {
                        0 -> { // Top edge drifting subtly inward
                            p.x = safeLeft + t * (safeRight - safeLeft)
                            p.y = safeTop + rng.nextFloat() * 8f * density
                            p.vx = (rng.nextFloat() - 0.5f) * 26f * density * driftSpeed
                            p.vy = (12f + rng.nextFloat() * 22f) * density * driftSpeed
                        }
                        1 -> { // Bottom edge
                            p.x = safeLeft + t * (safeRight - safeLeft)
                            p.y = safeBottom - rng.nextFloat() * 8f * density
                            p.vx = (rng.nextFloat() - 0.5f) * 26f * density * driftSpeed
                            p.vy = -(12f + rng.nextFloat() * 22f) * density * driftSpeed
                        }
                        2 -> { // Left edge
                            p.x = safeLeft + rng.nextFloat() * 8f * density
                            p.y = safeTop + t * (safeBottom - safeTop)
                            p.vx = (12f + rng.nextFloat() * 22f) * density * driftSpeed
                            p.vy = (rng.nextFloat() - 0.5f) * 26f * density * driftSpeed
                        }
                        else -> { // Right edge
                            p.x = safeRight - rng.nextFloat() * 8f * density
                            p.y = safeTop + t * (safeBottom - safeTop)
                            p.vx = -(12f + rng.nextFloat() * 22f) * density * driftSpeed
                            p.vy = (rng.nextFloat() - 0.5f) * 26f * density * driftSpeed
                        }
                    }
                }
                EffectType.FLUID_ORB -> {
                    val angle = (i.toFloat() / count) * (2f * PI.toFloat()) + rng.nextFloat() * 0.45f
                    val rStart = minDim * (0.14f + rng.nextFloat() * 0.08f)
                    p.x = focusX + cos(angle) * rStart
                    p.y = focusY + sin(angle) * rStart
                    val speed = (14f + rng.nextFloat() * 24f) * density * driftSpeed
                    // Tangential + slight outward airy drift
                    p.vx = (-sin(angle) * 0.72f + cos(angle) * 0.45f) * speed
                    p.vy = (cos(angle) * 0.72f + sin(angle) * 0.45f) * speed
                }
                EffectType.CHARGING_BLOOM -> {
                    // Gently drawn inward toward charging bloom center
                    val angle = rng.nextFloat() * (2f * PI.toFloat())
                    val rStart = minDim * (0.24f + rng.nextFloat() * 0.14f)
                    p.x = focusX + cos(angle) * rStart
                    p.y = focusY + sin(angle) * rStart
                    p.inwardMode = true
                    p.inwardTargetX = focusX
                    p.inwardTargetY = focusY
                    val speed = (22f + rng.nextFloat() * 24f) * density * driftSpeed
                    p.vx = -cos(angle) * speed
                    p.vy = -sin(angle) * speed
                }
                EffectType.NOTIFICATION_CAPSULE, EffectType.TIMER_CAPSULE -> {
                    val spreadX = min(width * 0.34f, 120f * density)
                    p.x = focusX + (rng.nextFloat() - 0.5f) * spreadX * 1.5f
                    p.y = focusY + (rng.nextFloat() - 0.5f) * 18f * density
                    p.vx = (rng.nextFloat() - 0.5f) * 24f * density * driftSpeed
                    p.vy = (8f + rng.nextFloat() * 18f) * density * driftSpeed
                }
                EffectType.TOUCH_RIPPLE -> {
                    val angle = (i.toFloat() / count) * (2f * PI.toFloat()) + rng.nextFloat() * 0.3f
                    val rStart = 4f * density
                    p.x = focusX + cos(angle) * rStart
                    p.y = focusY + sin(angle) * rStart
                    val speed = (26f + rng.nextFloat() * 34f) * density * driftSpeed
                    p.vx = cos(angle) * speed
                    p.vy = sin(angle) * speed
                    p.lifeMs = (durationMs * (0.45f + rng.nextFloat() * 0.35f)).coerceAtLeast(450f)
                }
            }

            p.prevX = p.x
            p.prevY = p.y
        }
        activeCount = count
    }

    fun step(dtSeconds: Float) {
        if (activeCount == 0 || dtSeconds <= 0f) return
        val dtMs = dtSeconds * 1000f
        var alive = 0
        for (i in 0 until MAX_POOL_SIZE) {
            val p = pool[i]
            if (!p.active) continue
            p.ageMs += dtMs
            if (p.ageMs < 0f) {
                alive++
                continue
            }
            if (p.ageMs >= p.lifeMs) {
                p.active = false
                continue
            }
            p.prevX = p.x
            p.prevY = p.y

            val t = p.ageMs / p.lifeMs
            val sway = sin(t * p.curveFreq * 6.2831855f + p.phase) * p.curveAmpPx * dtSeconds

            if (p.inwardMode) {
                val dx = p.inwardTargetX - p.x
                val dy = p.inwardTargetY - p.y
                p.x += (p.vx * dtSeconds) + dx * 0.65f * dtSeconds + (-p.vy * 0.008f * sway)
                p.y += (p.vy * dtSeconds) + dy * 0.65f * dtSeconds + (p.vx * 0.008f * sway)
            } else {
                // Smooth damping for calm, airy motion (no explosive velocity)
                val damping = (1f - 0.35f * dtSeconds).coerceIn(0.85f, 1f)
                p.vx *= damping
                p.vy *= damping
                p.x += p.vx * dtSeconds + sway * 0.35f
                p.y += p.vy * dtSeconds + cos(t * p.curveFreq * 6.2831855f + p.phase) * p.curveAmpPx * dtSeconds * 0.25f
            }
            alive++
        }
        activeCount = alive
    }

    fun draw(
        canvas: Canvas,
        masterAlpha: Float,
        trailLengthFactor: Float,
        softnessBucket: Int,
        palette: AuroraPalette
    ) {
        if (activeCount == 0 || masterAlpha <= 0.005f) return
        refreshColorFilters(palette)
        val sprite = GlowSpriteCache.getSoftParticleSprite(softnessBucket)
        val trailScale = trailLengthFactor.coerceIn(0f, 1f) * 3.8f

        for (i in 0 until MAX_POOL_SIZE) {
            val p = pool[i]
            if (!p.active || p.ageMs < 0f) continue
            val t = (p.ageMs / p.lifeMs).coerceIn(0f, 1f)
            // Gentle ease-in and soft fade-out bell curve
            val env = sin(t * PI).toFloat()
            val sparkleMod = if (p.isSparkle) {
                0.72f + 0.28f * sin(t * 10.0f + p.phase)
            } else 1f

            val alpha = (p.baseAlpha * env * sparkleMod * masterAlpha).coerceIn(0f, 1f)
            val alphaInt = (alpha * 255f).toInt()
            if (alphaInt <= 2) continue

            val colorIdx = p.colorIndex % cachedPaletteCount.coerceAtLeast(1)
            val color = cachedPaletteColors[colorIdx]

            // Optional short luminous trail
            if (trailScale > 0.1f) {
                val dx = p.x - p.prevX
                val dy = p.y - p.prevY
                if (dx * dx + dy * dy > 0.04f) {
                    trailPaint.color = color
                    trailPaint.alpha = (alphaInt * 0.42f).toInt()
                    trailPaint.strokeWidth = p.radiusPx * 0.72f
                    canvas.drawLine(
                        p.x,
                        p.y,
                        p.x - dx * trailScale,
                        p.y - dy * trailScale,
                        trailPaint
                    )
                }
            }

            // Soft glowing dust / sparkle sprite
            val glowRadius = p.radiusPx * (if (p.isSparkle) 2.5f else 2.1f)
            spriteRect.set(p.x - glowRadius, p.y - glowRadius, p.x + glowRadius, p.y + glowRadius)
            spritePaint.colorFilter = colorFilters[colorIdx]
            spritePaint.alpha = alphaInt
            canvas.drawBitmap(sprite, null, spriteRect, spritePaint)
        }
    }

    private fun refreshColorFilters(palette: AuroraPalette) {
        val colors = palette.colors
        val count = colors.size.coerceAtMost(4)
        var changed = count != cachedPaletteCount
        if (!changed) {
            for (i in 0 until count) {
                if (cachedPaletteColors[i] != colors[i]) {
                    changed = true
                    break
                }
            }
        }
        if (!changed) return
        cachedPaletteCount = count
        for (i in 0 until count) {
            cachedPaletteColors[i] = colors[i]
            colorFilters[i] = PorterDuffColorFilter(colors[i], PorterDuff.Mode.SRC_IN)
        }
    }

    companion object {
        const val MAX_POOL_SIZE = 24
    }
}

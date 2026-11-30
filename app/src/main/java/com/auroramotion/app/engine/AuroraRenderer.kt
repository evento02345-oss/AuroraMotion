package com.auroramotion.app.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import com.auroramotion.app.model.AuroraPalette
import com.auroramotion.app.model.AuroraSettings
import com.auroramotion.app.model.EdgeMistStyle
import com.auroramotion.app.model.EffectPayload
import com.auroramotion.app.model.EffectType
import com.auroramotion.app.model.ResolvedPerformanceBudget
import com.auroramotion.app.model.ShaderBackend
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Single optical rendering engine shared identically between Live Preview and Real System Overlay.
 *
 * Optical structure (2-3 layers depending on performance budget):
 *   Layer C: Atmospheric Haze (20-36 dp, ultra-low alpha, strictly clipped to effect zone)
 *   Layer B: Soft Halo (8-16 dp, diffused falloff)
 *   Layer A: Luminous Core (1-2 dp, soft luminous filament)
 *
 * Zero real-time screen capture, zero full-screen blur, zero per-frame heavy allocations.
 */
class AuroraRenderer(private val density: Float) {

    private val particlePool = ParticlePool()
    private val shaderBridge = AgslShaderBridge()

    // Reusable paths & geometry objects (no allocation inside onDraw)
    private val edgeRect = RectF()
    private val outerEdgeRect = RectF()
    private val edgePath = Path()
    private val clipOuterPath = Path()
    private val clipInnerPath = Path()
    private val orbPath = Path()
    private val capsuleRect = RectF()
    private val iconRect = RectF()
    private val ringRect = RectF()
    private val shaderMatrix = Matrix()

    // Reusable paints
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val hazePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val capsuleBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(208, 12, 16, 26)
    }
    private val capsuleBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(242, 244, 249, 255)
        textSize = 14f * density
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }
    private val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(185, 200, 218, 236)
        textSize = 11.5f * density
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }
    private val bigMetricPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(245, 245, 252, 255)
        textSize = 24f * density
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    // Cached SweepGradient (rebuilt only when dimensions or palette change)
    private var cachedSweep: SweepGradient? = null
    private var cachedSweepKey: Long = 0L
    private var cachedWidth: Float = 0f
    private var cachedHeight: Float = 0f

    // Safe insets (status bar / nav bar / display cutout)
    private var insetLeft: Float = 0f
    private var insetTop: Float = 0f
    private var insetRight: Float = 0f
    private var insetBottom: Float = 0f

    // Active animation state
    private var active: Boolean = false
    private var payload: EffectPayload? = null
    private var settings: AuroraSettings = AuroraSettings()
    private var budget: ResolvedPerformanceBudget = ResolvedPerformanceBudget(
        targetFps = 30,
        glowLayers = 3,
        maxParticles = 12,
        effectiveDurationMs = 3000L,
        reduceMotionActive = false,
        allowAgsl = false,
        reasonNote = "Default"
    )
    private var palette: AuroraPalette = settings.resolvePalette()
    private var elapsedMs: Float = 0f
    private var totalDurationMs: Float = 3000f
    private var continuousPreviewMode: Boolean = false
    private var particlesSpawnedForDimensions: Boolean = false

    val isActive: Boolean get() = active

    fun activeShaderBackend(): ShaderBackend = shaderBridge.currentBackend(budget.allowAgsl)
    fun shaderDiagnostic(): String = shaderBridge.diagnosticNote()

    fun updateInsets(left: Float, top: Float, right: Float, bottom: Float) {
        insetLeft = left
        insetTop = top
        insetRight = right
        insetBottom = bottom
    }

    fun updateLiveSettings(newSettings: AuroraSettings, newBudget: ResolvedPerformanceBudget) {
        settings = newSettings
        budget = newBudget
        palette = newSettings.resolvePalette(payload?.overridePresetId)
        cachedSweepKey = 0L
    }

    fun startEffect(
        effectPayload: EffectPayload,
        currentSettings: AuroraSettings,
        resolvedBudget: ResolvedPerformanceBudget,
        width: Float,
        height: Float,
        loopForPreview: Boolean = false
    ) {
        payload = effectPayload
        settings = currentSettings
        budget = resolvedBudget
        palette = currentSettings.resolvePalette(effectPayload.overridePresetId)
        elapsedMs = 0f
        totalDurationMs = when (effectPayload.type) {
            EffectType.TOUCH_RIPPLE -> resolvedBudget.effectiveDurationMs.coerceAtMost(1100L).toFloat()
            EffectType.CHARGING_BLOOM -> resolvedBudget.effectiveDurationMs.coerceIn(2200L, 3500L).toFloat()
            else -> resolvedBudget.effectiveDurationMs.toFloat()
        }
        continuousPreviewMode = loopForPreview
        active = true
        cachedSweepKey = 0L
        particlesSpawnedForDimensions = false

        if (width > 0f && height > 0f) {
            spawnParticles(width, height)
        }
    }

    fun stop() {
        active = false
        payload = null
        particlePool.clear()
        particlesSpawnedForDimensions = false
    }

    /**
     * Advances animation clock and particles. Returns false when effect has finished cleanly.
     */
    fun step(dtSeconds: Float, width: Float, height: Float): Boolean {
        if (!active) return false
        if (!particlesSpawnedForDimensions && width > 0f && height > 0f) {
            spawnParticles(width, height)
        }

        elapsedMs += dtSeconds * 1000f
        if (!budget.reduceMotionActive) {
            particlePool.step(dtSeconds)
        }

        if (elapsedMs >= totalDurationMs) {
            if (continuousPreviewMode && payload?.type != EffectType.TOUCH_RIPPLE) {
                elapsedMs %= totalDurationMs
                if (!budget.reduceMotionActive && budget.maxParticles > 0 && width > 0f && height > 0f) {
                    spawnParticles(width, height)
                }
                return true
            }
            stop()
            return false
        }
        return true
    }

    fun draw(canvas: Canvas, width: Float, height: Float) {
        val currentPayload = payload ?: return
        if (!active || width <= 0f || height <= 0f) return

        val progress = (elapsedMs / totalDurationMs).coerceIn(0f, 1f)
        val envelopeAlpha = computeEnvelopeAlpha(elapsedMs, totalDurationMs, continuousPreviewMode)
        val masterAlpha = (envelopeAlpha * settings.glowIntensity).coerceIn(0f, 1f)
        if (masterAlpha <= 0.004f) return

        val timeSec = if (budget.reduceMotionActive) {
            0f
        } else {
            (elapsedMs / 1000f) * settings.motionSpeed
        }

        when (currentPayload.type) {
            EffectType.EDGE_MIST -> drawEdgeMist(canvas, width, height, timeSec, masterAlpha)
            EffectType.FLUID_ORB -> drawFluidOrb(canvas, width, height, timeSec, masterAlpha)
            EffectType.NOTIFICATION_CAPSULE -> drawCapsule(
                canvas, width, height, timeSec, progress, masterAlpha, currentPayload, isTimer = false
            )
            EffectType.TIMER_CAPSULE -> drawCapsule(
                canvas, width, height, timeSec, progress, masterAlpha, currentPayload, isTimer = true
            )
            EffectType.CHARGING_BLOOM -> drawChargingBloom(
                canvas, width, height, timeSec, progress, masterAlpha, currentPayload
            )
            EffectType.TOUCH_RIPPLE -> drawTouchRipple(
                canvas, width, height, progress, masterAlpha, currentPayload
            )
        }

        // Render lightweight pooled particles on top (strictly 0 in Ultra Light / Reduce Motion)
        if (!budget.reduceMotionActive && budget.maxParticles > 0) {
            val softnessBucket = when {
                settings.glowSoftness < 0.4f -> 0
                settings.glowSoftness < 0.75f -> 1
                else -> 2
            }
            particlePool.draw(
                canvas = canvas,
                masterAlpha = masterAlpha,
                trailLengthFactor = settings.particleTrailLength,
                softnessBucket = softnessBucket,
                palette = palette
            )
        }
    }

    // ---------------------------------------------------------
    // EFFECT A: AURORA EDGE MIST (PERIMETER CLIPPED, 5 STYLES)
    // ---------------------------------------------------------
    private fun drawEdgeMist(
        canvas: Canvas,
        width: Float,
        height: Float,
        timeSec: Float,
        masterAlpha: Float
    ) {
        val userOffsetPx = settings.edgeInsetOffsetDp * density
        val corePx = settings.coreThicknessDp.coerceIn(1.0f, 3.0f) * density
        val haloPx = (8f + 8f * settings.glowSoftness) * density          // 8-16 dp
        val hazePx = (20f + 16f * settings.glowSoftness) * density        // 20-36 dp

        val halfCore = corePx * 0.5f + 1f * density
        val left = insetLeft + userOffsetPx + halfCore
        val top = insetTop + userOffsetPx + halfCore
        val right = (width - insetRight - userOffsetPx - halfCore).coerceAtLeast(left + 20f)
        val bottom = (height - insetBottom - userOffsetPx - halfCore).coerceAtLeast(top + 20f)

        val cornerPx = min(settings.cornerRadiusDp * density, min(right - left, bottom - top) * 0.42f)
        edgeRect.set(left, top, right, bottom)
        edgePath.rewind()
        edgePath.addRoundRect(edgeRect, cornerPx, cornerPx, Path.Direction.CW)

        val style = settings.edgeMistStyle
        val breathing = when (style) {
            EdgeMistStyle.SOFT_BREATHING -> 0.65f + 0.35f * sin(timeSec * 2.1f)
            EdgeMistStyle.MINIMAL_NEON -> 0.85f + 0.15f * sin(timeSec * 1.4f)
            else -> 0.86f + 0.14f * sin(timeSec * 1.6f)
        }
        val effectiveAlpha = (masterAlpha * breathing).coerceIn(0f, 1f)

        // Build/reuse animated perimeter SweepGradient (asymmetric bands via organic phase)
        val sweep = getOrCreatePerimeterSweep(width, height, style)
        shaderMatrix.reset()
        val rotationDeg = when (style) {
            EdgeMistStyle.AURORA_FLOW -> timeSec * 42f
            EdgeMistStyle.MOVING_LIGHT_WAVE -> timeSec * 82f
            EdgeMistStyle.IRIDESCENT_RIBBON -> timeSec * 58f + sin(timeSec * 1.7f) * 18f
            EdgeMistStyle.SOFT_BREATHING -> timeSec * 18f
            EdgeMistStyle.MINIMAL_NEON -> timeSec * 28f
        }
        shaderMatrix.setRotate(rotationDeg, width * 0.5f, height * 0.5f)
        sweep.setLocalMatrix(shaderMatrix)

        // Clip strictly to the perimeter band so the interior screen stays 100% untouched (low GPU overdraw)
        val bandDepth = (if (budget.glowLayers >= 3) hazePx else haloPx) * 0.85f
        outerEdgeRect.set(
            (left - bandDepth * 0.25f).coerceAtLeast(0f),
            (top - bandDepth * 0.25f).coerceAtLeast(0f),
            (right + bandDepth * 0.25f).coerceAtMost(width),
            (bottom + bandDepth * 0.25f).coerceAtMost(height)
        )

        canvas.save()
        clipOuterPath.rewind()
        clipOuterPath.addRoundRect(outerEdgeRect, cornerPx, cornerPx, Path.Direction.CW)
        canvas.clipPath(clipOuterPath)

        // Layer C: Atmospheric Haze (20-36 dp, ultra soft) - only in 3-layer modes (Balanced / Smooth)
        if (budget.glowLayers >= 3 && style != EdgeMistStyle.MINIMAL_NEON) {
            hazePaint.shader = sweep
            hazePaint.strokeWidth = hazePx
            hazePaint.alpha = (effectiveAlpha * 0.15f * 255f).toInt().coerceIn(0, 255)
            canvas.drawPath(edgePath, hazePaint)
        }

        // Layer B: Soft Halo (8-16 dp, diffused edge falloff)
        haloPaint.shader = sweep
        haloPaint.strokeWidth = if (style == EdgeMistStyle.MINIMAL_NEON) haloPx * 0.65f else haloPx
        haloPaint.alpha = (effectiveAlpha * 0.38f * 255f).toInt().coerceIn(0, 255)
        canvas.drawPath(edgePath, haloPaint)

        // Layer A: Luminous Core (1-2 dp crisp-soft core)
        corePaint.shader = sweep
        corePaint.strokeWidth = if (style == EdgeMistStyle.IRIDESCENT_RIBBON) corePx * 1.45f else corePx
        corePaint.alpha = (effectiveAlpha * 0.92f * 255f).toInt().coerceIn(0, 255)
        canvas.drawPath(edgePath, corePaint)

        canvas.restore()
    }

    // ---------------------------------------------------------
    // EFFECT B: FLUID AURORA ORB (ORGANIC MATH MORPHING + AGSL/CANVAS)
    // ---------------------------------------------------------
    private fun drawFluidOrb(
        canvas: Canvas,
        width: Float,
        height: Float,
        timeSec: Float,
        masterAlpha: Float
    ) {
        val cx = width * 0.5f
        val cy = height * 0.5f
        val baseRadius = min(width, height) * 0.165f
        val breathe = if (budget.reduceMotionActive) 1f else (1f + 0.06f * sin(timeSec * 2.2f))
        val pulse = if (budget.reduceMotionActive) 1f else (1f + 0.035f * cos(timeSec * 3.8f))
        val r0 = baseRadius * breathe * pulse

        val colors = palette.colors
        val c0 = colors[0]
        val c1 = colors[1 % colors.size]
        val c2 = colors[2 % colors.size]

        // Layer C: Outer Atmospheric Haze (bounded radial glow)
        if (budget.glowLayers >= 3) {
            val hazeR = r0 + (22f + 14f * settings.glowSoftness) * density
            fillPaint.shader = RadialGradient(
                cx, cy, hazeR,
                intArrayOf(withAlpha(c0, masterAlpha * 0.24f), withAlpha(c1, masterAlpha * 0.10f), Color.TRANSPARENT),
                floatArrayOf(0.25f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
            fillPaint.alpha = 255
            canvas.drawCircle(cx, cy, hazeR, fillPaint)
        }

        // Layer B: Soft Halo around organic orb
        val haloR = r0 + (10f + 6f * settings.glowSoftness) * density
        fillPaint.shader = RadialGradient(
            cx, cy, haloR,
            intArrayOf(withAlpha(c1, masterAlpha * 0.42f), withAlpha(c2, masterAlpha * 0.16f), Color.TRANSPARENT),
            floatArrayOf(0.35f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )
        fillPaint.alpha = 255
        canvas.drawCircle(cx, cy, haloR, fillPaint)

        // Build gentle mathematical multi-harmonic organic shape (asymmetric, non-circular)
        orbPath.rewind()
        val steps = if (budget.targetFps >= 45) 48 else 36
        val morphAmp = if (budget.reduceMotionActive) 0f else r0 * 0.085f
        for (i in 0..steps) {
            val theta = (i.toFloat() / steps) * (2f * PI.toFloat())
            val deform = morphAmp * (
                0.55f * sin(2f * theta + timeSec * 1.4f) +
                0.30f * cos(3f * theta - timeSec * 1.1f) +
                0.15f * sin(5f * theta + timeSec * 1.9f)
            )
            val r = r0 + deform
            val px = cx + cos(theta) * r
            val py = cy + sin(theta) * r
            if (i == 0) orbPath.moveTo(px, py) else orbPath.lineTo(px, py)
        }
        orbPath.close()

        // Interior Iridescent Core: Try AGSL on API 33+, seamlessly fallback to layered Canvas gradient
        val usedAgsl = shaderBridge.applyOrbShaderToPaint(
            paint = fillPaint,
            allowAgsl = budget.allowAgsl,
            centerX = cx,
            centerY = cy,
            radiusPx = r0 * 1.15f,
            timeSec = timeSec,
            alpha = masterAlpha * 0.90f,
            colorA = c0,
            colorB = c1,
            colorC = c2
        )

        if (usedAgsl) {
            fillPaint.alpha = 255
            canvas.drawPath(orbPath, fillPaint)
            fillPaint.shader = null
        } else {
            // Hardware Canvas Fallback with matching ethereal character
            val shiftX = cos(timeSec * 1.2f) * r0 * 0.35f
            val shiftY = sin(timeSec * 0.9f) * r0 * 0.35f
            fillPaint.shader = RadialGradient(
                cx + shiftX, cy + shiftY, r0 * 1.25f,
                intArrayOf(
                    withAlpha(c2, masterAlpha * 0.90f),
                    withAlpha(c0, masterAlpha * 0.72f),
                    withAlpha(c1, masterAlpha * 0.38f),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.45f, 0.82f, 1f),
                Shader.TileMode.CLAMP
            )
            fillPaint.alpha = 255
            canvas.drawPath(orbPath, fillPaint)
            fillPaint.shader = null
        }

        // Layer A: Delicate Luminous Rim
        val rimSweep = getOrCreatePerimeterSweep(width, height, EdgeMistStyle.IRIDESCENT_RIBBON)
        shaderMatrix.reset()
        shaderMatrix.setRotate(timeSec * 52f, cx, cy)
        rimSweep.setLocalMatrix(shaderMatrix)
        corePaint.shader = rimSweep
        corePaint.strokeWidth = settings.coreThicknessDp.coerceIn(1.0f, 2.2f) * density
        corePaint.alpha = (masterAlpha * 0.80f * 255f).toInt().coerceIn(0, 255)
        canvas.drawPath(orbPath, corePaint)
    }

    // ---------------------------------------------------------
    // EFFECT C & F: NOTIFICATION & DYNAMIC FLOATING CAPSULE
    // ---------------------------------------------------------
    private fun drawCapsule(
        canvas: Canvas,
        width: Float,
        height: Float,
        timeSec: Float,
        progress: Float,
        masterAlpha: Float,
        payload: EffectPayload,
        isTimer: Boolean
    ) {
        // Smooth organic expand (0..0.14) and gentle collapse (0.80..1.0)
        val expandT = when {
            budget.reduceMotionActive -> 1f
            progress < 0.14f -> easeOutCubic(progress / 0.14f)
            progress > 0.80f -> 1f - easeInCubic((progress - 0.80f) / 0.20f)
            else -> 1f
        }.coerceIn(0.15f, 1f)

        val title = payload.title?.take(28) ?: if (isTimer) "AURORA Timer" else "Notification"
        val subtitle = payload.subtitle?.take(32) ?: if (isTimer) "ครบกำหนดเวลา" else "แตะที่แอปเพื่อดูรายละเอียด"

        val maxW = min(width - insetLeft - insetRight - 32f * density, 280f * density)
        val minW = 72f * density
        val capsuleW = minW + (maxW - minW) * expandT
        val capsuleH = 48f * density
        val cx = width * 0.5f
        val topY = insetTop + 14f * density
        val cy = topY + capsuleH * 0.5f

        capsuleRect.set(cx - capsuleW * 0.5f, topY, cx + capsuleW * 0.5f, topY + capsuleH)
        val corner = capsuleH * 0.5f

        val colors = palette.colors
        val c0 = colors[0]
        val c1 = colors[1 % colors.size]

        // Soft diffused halo behind capsule (tightly bounded, no blur)
        val haloSpread = (10f + 8f * settings.glowSoftness) * density
        haloPaint.shader = LinearGradient(
            capsuleRect.left, cy, capsuleRect.right, cy,
            colors, null, Shader.TileMode.CLAMP
        )
        haloPaint.strokeWidth = haloSpread
        haloPaint.alpha = (masterAlpha * 0.28f * 255f).toInt().coerceIn(0, 255)
        canvas.drawRoundRect(capsuleRect, corner, corner, haloPaint)

        // Translucent dark glass surface (no live background blur)
        capsuleBgPaint.alpha = (masterAlpha * 212f).toInt().coerceIn(0, 255)
        canvas.drawRoundRect(capsuleRect, corner, corner, capsuleBgPaint)

        // Iridescent thin luminous border
        capsuleBorderPaint.shader = LinearGradient(
            capsuleRect.left + sin(timeSec) * 28f * density,
            capsuleRect.top,
            capsuleRect.right,
            capsuleRect.bottom,
            intArrayOf(c0, c1, colors[2 % colors.size]),
            null,
            Shader.TileMode.CLAMP
        )
        capsuleBorderPaint.strokeWidth = settings.coreThicknessDp.coerceIn(1.1f, 2.0f) * density
        capsuleBorderPaint.alpha = (masterAlpha * 0.90f * 255f).toInt().coerceIn(0, 255)
        canvas.drawRoundRect(capsuleRect, corner, corner, capsuleBorderPaint)

        // Content inside capsule (app icon + app name ONLY by default)
        if (expandT > 0.55f) {
            val contentAlpha = ((expandT - 0.55f) / 0.45f * masterAlpha).coerceIn(0f, 1f)
            val iconSize = 26f * density
            val iconLeft = capsuleRect.left + 12f * density
            val iconTop = cy - iconSize * 0.5f
            iconRect.set(iconLeft, iconTop, iconLeft + iconSize, iconTop + iconSize)

            val iconBmp = payload.appIconBitmap
            if (iconBmp != null && !iconBmp.isRecycled) {
                bitmapPaint.alpha = (contentAlpha * 255f).toInt()
                canvas.drawBitmap(iconBmp, null, iconRect, bitmapPaint)
            } else {
                // Soft luminous dot accent when no app icon is provided
                fillPaint.shader = RadialGradient(
                    iconRect.centerX(), iconRect.centerY(), iconSize * 0.5f,
                    intArrayOf(withAlpha(c0, contentAlpha), withAlpha(c1, contentAlpha * 0.25f), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.65f, 1f),
                    Shader.TileMode.CLAMP
                )
                fillPaint.alpha = 255
                canvas.drawCircle(iconRect.centerX(), iconRect.centerY(), iconSize * 0.45f, fillPaint)
                fillPaint.shader = null
            }

            val textX = iconRect.right + 10f * density
            textPaint.alpha = (contentAlpha * 245f).toInt()
            subTextPaint.alpha = (contentAlpha * 185f).toInt()
            canvas.drawText(title, textX, cy - 2f * density, textPaint)
            canvas.drawText(subtitle, textX, cy + 13f * density, subTextPaint)
        }
    }

    // ---------------------------------------------------------
    // EFFECT D: CHARGING BLOOM (REAL BATTERY %, ~3 SEC THEN STOP)
    // ---------------------------------------------------------
    private fun drawChargingBloom(
        canvas: Canvas,
        width: Float,
        height: Float,
        timeSec: Float,
        progress: Float,
        masterAlpha: Float,
        payload: EffectPayload
    ) {
        val cx = width * 0.5f
        val cy = height * 0.54f
        val baseR = min(width, height) * 0.175f
        val expand = if (budget.reduceMotionActive) 1f else (0.86f + 0.14f * easeOutCubic((progress * 2.4f).coerceAtMost(1f)))
        val r = baseR * expand

        val colors = palette.colors
        val c0 = colors[0]
        val c1 = colors[1 % colors.size]

        // Soft backdrop atmospheric glow
        if (budget.glowLayers >= 3) {
            val hazeR = r + (24f + 10f * settings.glowSoftness) * density
            fillPaint.shader = RadialGradient(
                cx, cy, hazeR,
                intArrayOf(withAlpha(c0, masterAlpha * 0.22f), withAlpha(c1, masterAlpha * 0.08f), Color.TRANSPARENT),
                floatArrayOf(0.2f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
            fillPaint.alpha = 255
            canvas.drawCircle(cx, cy, hazeR, fillPaint)
            fillPaint.shader = null
        }

        // Translucent dark inner disc for clean legibility of real battery percentage
        capsuleBgPaint.alpha = (masterAlpha * 175f).toInt().coerceIn(0, 255)
        canvas.drawCircle(cx, cy, r * 0.88f, capsuleBgPaint)

        // Energy ring proportional to real OS battery level (if available)
        val sweep = getOrCreatePerimeterSweep(width, height, EdgeMistStyle.AURORA_FLOW)
        shaderMatrix.reset()
        shaderMatrix.setRotate(timeSec * 65f - 90f, cx, cy)
        sweep.setLocalMatrix(shaderMatrix)

        ringRect.set(cx - r, cy - r, cx + r, cy + r)
        val realPct = payload.batteryPercent
        val arcSweepDeg = if (realPct != null && realPct in 0..100) {
            (realPct / 100f) * 360f
        } else {
            360f
        }

        // Halo arc
        haloPaint.shader = sweep
        haloPaint.strokeWidth = (10f + 6f * settings.glowSoftness) * density
        haloPaint.alpha = (masterAlpha * 0.36f * 255f).toInt().coerceIn(0, 255)
        canvas.drawArc(ringRect, -90f, arcSweepDeg, false, haloPaint)

        // Core arc
        corePaint.shader = sweep
        corePaint.strokeWidth = (settings.coreThicknessDp + 1.0f) * density
        corePaint.alpha = (masterAlpha * 0.94f * 255f).toInt().coerceIn(0, 255)
        canvas.drawArc(ringRect, -90f, arcSweepDeg, false, corePaint)

        // Real system battery percentage (never simulated)
        val pctLabel = if (realPct != null && realPct in 0..100) "$realPct%" else "กำลังชาร์จ"
        bigMetricPaint.alpha = (masterAlpha * 248f).toInt().coerceIn(0, 255)
        canvas.drawText(pctLabel, cx, cy + 7f * density, bigMetricPaint)

        subTextPaint.textAlign = Paint.Align.CENTER
        subTextPaint.alpha = (masterAlpha * 195f).toInt().coerceIn(0, 255)
        canvas.drawText(payload.subtitle ?: "เชื่อมต่อการชาร์จ", cx, cy + 25f * density, subTextPaint)
        subTextPaint.textAlign = Paint.Align.LEFT
    }

    // ---------------------------------------------------------
    // EFFECT E: IN-APP TOUCH & GESTURE RIPPLE
    // ---------------------------------------------------------
    private fun drawTouchRipple(
        canvas: Canvas,
        width: Float,
        height: Float,
        progress: Float,
        masterAlpha: Float,
        payload: EffectPayload
    ) {
        val cx = payload.touchX.coerceIn(0f, 1f) * width
        val cy = payload.touchY.coerceIn(0f, 1f) * height
        val maxR = min(width, height) * 0.28f
        val eased = easeOutCubic(progress)
        val r = (12f * density) + maxR * eased
        val fade = (1f - progress) * masterAlpha

        val colors = palette.colors
        val c0 = colors[0]
        val c1 = colors[1 % colors.size]

        // Soft gradient pulse
        fillPaint.shader = RadialGradient(
            cx, cy, r,
            intArrayOf(Color.TRANSPARENT, withAlpha(c0, fade * 0.30f), withAlpha(c1, fade * 0.14f), Color.TRANSPARENT),
            floatArrayOf(0.45f, 0.78f, 0.92f, 1f),
            Shader.TileMode.CLAMP
        )
        fillPaint.alpha = 255
        canvas.drawCircle(cx, cy, r, fillPaint)
        fillPaint.shader = null

        // Crisp luminous ring
        corePaint.shader = null
        corePaint.color = c0
        corePaint.strokeWidth = settings.coreThicknessDp * density
        corePaint.alpha = (fade * 0.75f * 255f).toInt().coerceIn(0, 255)
        canvas.drawCircle(cx, cy, r * 0.82f, corePaint)
    }

    private fun spawnParticles(width: Float, height: Float) {
        val currentPayload = payload ?: return
        particlesSpawnedForDimensions = true
        if (budget.reduceMotionActive || budget.maxParticles <= 0) {
            particlePool.clear()
            return
        }
        val focusX = when (currentPayload.type) {
            EffectType.TOUCH_RIPPLE -> currentPayload.touchX * width
            else -> width * 0.5f
        }
        val focusY = when (currentPayload.type) {
            EffectType.NOTIFICATION_CAPSULE, EffectType.TIMER_CAPSULE -> insetTop + 38f * density
            EffectType.CHARGING_BLOOM -> height * 0.54f
            EffectType.TOUCH_RIPPLE -> currentPayload.touchY * height
            else -> height * 0.5f
        }
        particlePool.spawnForEffect(
            type = currentPayload.type,
            budgetCount = budget.maxParticles,
            width = width,
            height = height,
            density = density,
            durationMs = totalDurationMs.toLong(),
            sizeScale = settings.particleSize,
            driftSpeed = settings.particleDriftSpeed,
            palette = palette,
            focusX = focusX,
            focusY = focusY,
            insetLeft = insetLeft,
            insetTop = insetTop,
            insetRight = insetRight,
            insetBottom = insetBottom
        )
    }

    private fun getOrCreatePerimeterSweep(
        width: Float,
        height: Float,
        style: EdgeMistStyle
    ): SweepGradient {
        val key = (width.toInt().toLong() shl 32) xor
            (height.toInt().toLong() shl 16) xor
            (palette.hashCode().toLong() shl 4) xor
            style.ordinal.toLong()
        val existing = cachedSweep
        if (existing != null && cachedSweepKey == key && cachedWidth == width && cachedHeight == height) {
            return existing
        }

        val c = palette.colors
        val c0 = c[0]
        val c1 = c[1 % c.size]
        val c2 = c[2 % c.size]
        val c3 = c[3 % c.size]

        // Asymmetric organic segments (never a rigid equal rainbow)
        val gradientColors: IntArray
        val positions: FloatArray
        when (style) {
            EdgeMistStyle.MOVING_LIGHT_WAVE -> {
                gradientColors = intArrayOf(
                    Color.TRANSPARENT, c0, c1, Color.TRANSPARENT,
                    Color.TRANSPARENT, c2, c0, Color.TRANSPARENT
                )
                positions = floatArrayOf(0f, 0.14f, 0.27f, 0.40f, 0.58f, 0.72f, 0.86f, 1f)
            }
            EdgeMistStyle.MINIMAL_NEON -> {
                gradientColors = intArrayOf(
                    withAlpha(c0, 0.15f), c0, withAlpha(c1, 0.85f),
                    withAlpha(c0, 0.15f), withAlpha(c2, 0.75f), withAlpha(c0, 0.15f)
                )
                positions = floatArrayOf(0f, 0.18f, 0.36f, 0.56f, 0.79f, 1f)
            }
            else -> {
                gradientColors = intArrayOf(
                    c0, c1, withAlpha(c2, 0.30f), c2, c3, withAlpha(c0, 0.45f), c0
                )
                positions = floatArrayOf(0f, 0.19f, 0.37f, 0.54f, 0.74f, 0.89f, 1f)
            }
        }

        val sweep = SweepGradient(width * 0.5f, height * 0.5f, gradientColors, positions)
        cachedSweep = sweep
        cachedSweepKey = key
        cachedWidth = width
        cachedHeight = height
        return sweep
    }

    private fun computeEnvelopeAlpha(elapsedMs: Float, durationMs: Float, looping: Boolean): Float {
        if (looping) {
            // Smooth fade-in once at start in continuous preview
            return if (elapsedMs < FADE_IN_MS) {
                easeOutCubic((elapsedMs / FADE_IN_MS).coerceIn(0f, 1f))
            } else 1f
        }
        val fadeIn = FADE_IN_MS.coerceAtMost(durationMs * 0.28f)
        val fadeOut = FADE_OUT_MS.coerceAtMost(durationMs * 0.38f)
        return when {
            elapsedMs < fadeIn -> easeOutCubic((elapsedMs / fadeIn).coerceIn(0f, 1f))
            elapsedMs > (durationMs - fadeOut) -> {
                val t = ((durationMs - elapsedMs) / fadeOut).coerceIn(0f, 1f)
                easeOutCubic(t)
            }
            else -> 1f
        }
    }

    private fun withAlpha(color: Int, alphaFraction: Float): Int {
        val a = (alphaFraction.coerceIn(0f, 1f) * 255f).toInt()
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun easeOutCubic(t: Float): Float {
        val inv = 1f - t.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
    }

    private fun easeInCubic(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * c
    }

    companion object {
        private const val FADE_IN_MS = 280f   // Target 200-350 ms
        private const val FADE_OUT_MS = 550f  // Target 400-700 ms
    }
}

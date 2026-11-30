package com.auroramotion.app.engine

import android.content.Context
import android.graphics.Canvas
import android.os.Build
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import com.auroramotion.app.model.AuroraSettings
import com.auroramotion.app.model.EffectPayload
import com.auroramotion.app.model.EffectType
import com.auroramotion.app.model.EventOrigin
import com.auroramotion.app.model.ResolvedPerformanceBudget
import com.auroramotion.app.model.ShaderBackend

/**
 * Custom hardware-accelerated View hosting AuroraRenderer + FrameScheduler.
 * Used identically for both the in-app Live Preview AND the system WindowManager Overlay.
 */
class AuroraCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val renderer = AuroraRenderer(resources.displayMetrics.density)
    private var onFinishedCallback: (() -> Unit)? = null

    /** Only enabled on the in-app preview pad; NEVER enabled on system overlay windows. */
    var allowInAppTouchRipple: Boolean = false
    var onTouchRippleTriggered: ((nx: Float, ny: Float) -> Unit)? = null

    private val scheduler = FrameScheduler { _, dtSeconds ->
        val keepGoing = renderer.step(dtSeconds, width.toFloat(), height.toFloat())
        invalidate()
        if (!keepGoing) {
            onFinishedCallback?.invoke()
        }
        keepGoing
    }

    init {
        setWillNotDraw(false)
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    fun playEffect(
        payload: EffectPayload,
        settings: AuroraSettings,
        budget: ResolvedPerformanceBudget,
        loopForPreview: Boolean = false,
        onFinished: (() -> Unit)? = null
    ) {
        onFinishedCallback = onFinished
        renderer.startEffect(
            effectPayload = payload,
            currentSettings = settings,
            resolvedBudget = budget,
            width = width.toFloat(),
            height = height.toFloat(),
            loopForPreview = loopForPreview
        )
        scheduler.start(budget.targetFps)
        invalidate()
    }

    fun updateLiveSettings(settings: AuroraSettings, budget: ResolvedPerformanceBudget) {
        renderer.updateLiveSettings(settings, budget)
        if (scheduler.isRunning()) {
            scheduler.updateTargetFps(budget.targetFps)
            invalidate()
        }
    }

    fun stopEffect() {
        scheduler.stop()
        renderer.stop()
        onFinishedCallback = null
        invalidate()
    }

    fun isEffectRunning(): Boolean = scheduler.isRunning() && renderer.isActive

    fun currentShaderBackend(): ShaderBackend = renderer.activeShaderBackend()
    fun shaderDiagnostic(): String = renderer.shaderDiagnostic()

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val sysBars = insets.getInsets(
                WindowInsets.Type.displayCutout() or WindowInsets.Type.systemBars()
            )
            // Keep edge mist aware of cutouts while staying sleek near screen edges
            renderer.updateInsets(
                left = (sysBars.left * 0.25f),
                top = (sysBars.top * 0.25f),
                right = (sysBars.right * 0.25f),
                bottom = (sysBars.bottom * 0.25f)
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val cutout = insets.displayCutout
            if (cutout != null) {
                renderer.updateInsets(
                    left = cutout.safeInsetLeft * 0.25f,
                    top = cutout.safeInsetTop * 0.25f,
                    right = cutout.safeInsetRight * 0.25f,
                    bottom = cutout.safeInsetBottom * 0.25f
                )
            }
        }
        return super.onApplyWindowInsets(insets)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!allowInAppTouchRipple) return false
        if (event.actionMasked == MotionEvent.ACTION_DOWN && width > 0 && height > 0) {
            val nx = (event.x / width.toFloat()).coerceIn(0f, 1f)
            val ny = (event.y / height.toFloat()).coerceIn(0f, 1f)
            onTouchRippleTriggered?.invoke(nx, ny)
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        renderer.draw(canvas, width.toFloat(), height.toFloat())
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility != VISIBLE && scheduler.isRunning()) {
            stopEffect()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopEffect()
    }
}

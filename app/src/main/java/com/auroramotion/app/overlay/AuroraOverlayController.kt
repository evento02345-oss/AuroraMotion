package com.auroramotion.app.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.hardware.input.InputManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import com.auroramotion.app.engine.AuroraCanvasView
import com.auroramotion.app.model.AuroraSettings
import com.auroramotion.app.model.EffectPayload
import com.auroramotion.app.model.ResolvedPerformanceBudget

/**
 * Manages strictly ONE non-focusable, non-touchable decorative overlay window at any time.
 *
 * Touch safety & Android 12+ occlusion compliance:
 * - Uses FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL (never intercepts touches).
 * - Clamps WindowManager.LayoutParams.alpha below InputManager.maximumObscuringOpacityForTouch
 *   (on API 31+, typically 0.8f -> capped at <= 0.75f) so Android does not flag touch occlusion.
 * - Never attaches multiple stacked overlays.
 * - Immediately removes the view from WindowManager upon expiry, stop, screen-off, or error.
 */
class AuroraOverlayController(context: Context) {

    private val appContext = context.applicationContext
    private val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var activeView: AuroraCanvasView? = null
    private var isAttached: Boolean = false

    val isShowing: Boolean get() = isAttached

    fun showEffect(
        payload: EffectPayload,
        settings: AuroraSettings,
        budget: ResolvedPerformanceBudget
    ): Boolean {
        if (!Settings.canDrawOverlays(appContext)) return false

        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { showEffect(payload, settings, budget) }
            return true
        }

        // Replace any currently active overlay cleanly — never stack multiple windows
        detachImmediate()

        val overlayView = AuroraCanvasView(appContext).apply {
            allowInAppTouchRipple = false
            isClickable = false
            isFocusable = false
            importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        val params = buildSafeLayoutParams()

        return try {
            windowManager.addView(overlayView, params)
            activeView = overlayView
            isAttached = true
            overlayView.playEffect(
                payload = payload,
                settings = settings,
                budget = budget,
                loopForPreview = false,
                onFinished = {
                    mainHandler.post { detachImmediate() }
                }
            )
            true
        } catch (_: SecurityException) {
            // Overlay permission revoked mid-flight or blocked by secure screen
            detachImmediate()
            false
        } catch (_: WindowManager.BadTokenException) {
            detachImmediate()
            false
        } catch (_: Throwable) {
            detachImmediate()
            false
        }
    }

    fun detachImmediate() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { detachImmediate() }
            return
        }
        val view = activeView
        activeView = null
        if (view != null) {
            view.stopEffect()
            if (isAttached) {
                runCatching {
                    windowManager.removeViewImmediate(view)
                }
            }
        }
        isAttached = false
    }

    private fun buildSafeLayoutParams(): WindowManager.LayoutParams {
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START

        // Android 12+ touch occlusion compliance: keep window alpha strictly under OS max threshold
        params.alpha = resolveSafeWindowAlpha()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            params.layoutInDisplayCutoutMode =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
        }
        return params
    }

    private fun resolveSafeWindowAlpha(): Float {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val maxOpacity = runCatching {
                val inputManager = appContext.getSystemService(Context.INPUT_SERVICE) as InputManager
                inputManager.maximumObscuringOpacityForTouch
            }.getOrDefault(0.8f)
            return (maxOpacity - 0.05f).coerceIn(0.35f, 0.75f)
        }
        return 0.92f
    }
}

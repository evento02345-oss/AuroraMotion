package com.auroramotion.app.engine

import android.graphics.Color
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import com.auroramotion.app.model.ShaderBackend

/**
 * Optional Android 13+ (API 33+) AGSL RuntimeShader strictly for bounded regions (Fluid Orb
 * interior iridescence). Never applies full-screen shaders.
 * If compilation or uniform binding fails on any GPU driver, safely falls back to Canvas.
 */
class AgslShaderBridge {

    private var orbShader: Any? = null
    private var initAttempted: Boolean = false
    private var lastFailureReason: String? = null

    fun currentBackend(allowAgsl: Boolean): ShaderBackend {
        if (!allowAgsl || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return ShaderBackend.CANVAS_FALLBACK
        }
        ensureInitialized()
        return if (orbShader != null) ShaderBackend.AGSL_RUNTIME_SHADER else ShaderBackend.CANVAS_FALLBACK
    }

    fun diagnosticNote(): String = lastFailureReason ?: "OK"

    fun applyOrbShaderToPaint(
        paint: Paint,
        allowAgsl: Boolean,
        centerX: Float,
        centerY: Float,
        radiusPx: Float,
        timeSec: Float,
        alpha: Float,
        colorA: Int,
        colorB: Int,
        colorC: Int
    ): Boolean {
        if (!allowAgsl || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        ensureInitialized()
        val shader = orbShader as? RuntimeShader ?: return false

        return try {
            shader.setFloatUniform("uCenter", centerX, centerY)
            shader.setFloatUniform("uRadius", radiusPx.coerceAtLeast(1f))
            shader.setFloatUniform("uTime", timeSec)
            shader.setFloatUniform("uAlpha", alpha.coerceIn(0f, 1f))
            shader.setFloatUniform(
                "uColorA",
                Color.red(colorA) / 255f,
                Color.green(colorA) / 255f,
                Color.blue(colorA) / 255f
            )
            shader.setFloatUniform(
                "uColorB",
                Color.red(colorB) / 255f,
                Color.green(colorB) / 255f,
                Color.blue(colorB) / 255f
            )
            shader.setFloatUniform(
                "uColorC",
                Color.red(colorC) / 255f,
                Color.green(colorC) / 255f,
                Color.blue(colorC) / 255f
            )
            paint.shader = shader
            true
        } catch (t: Throwable) {
            lastFailureReason = "Runtime fallback: ${t.javaClass.simpleName}"
            orbShader = null
            paint.shader = null
            false
        }
    }

    private fun ensureInitialized() {
        if (initAttempted) return
        initAttempted = true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        try {
            orbShader = RuntimeShader(ORB_AGSL_SOURCE)
        } catch (t: Throwable) {
            lastFailureReason = "Compile fallback: ${t.javaClass.simpleName}"
            orbShader = null
        }
    }

    companion object {
        private const val ORB_AGSL_SOURCE = """
            uniform float2 uCenter;
            uniform float uRadius;
            uniform float uTime;
            uniform float uAlpha;
            uniform float3 uColorA;
            uniform float3 uColorB;
            uniform float3 uColorC;

            half4 main(float2 fragCoord) {
                float2 rel = (fragCoord - uCenter) / uRadius;
                float dist = length(rel);
                if (dist > 1.15) {
                    return half4(0.0);
                }
                float angle = atan(rel.y, rel.x);
                float flow1 = 0.5 + 0.5 * sin(angle * 2.0 + uTime * 1.15 + rel.x * 1.8);
                float flow2 = 0.5 + 0.5 * cos(angle * 3.0 - uTime * 0.85 + rel.y * 1.6);

                float3 col = mix(uColorA, uColorB, flow1);
                col = mix(col, uColorC, flow2 * 0.65);

                // Soft luminous core + airy diffused edge falloff
                float core = smoothstep(0.65, 0.0, dist) * 0.28;
                float edgeFade = smoothstep(1.05, 0.25, dist);
                float outAlpha = clamp(edgeFade * uAlpha, 0.0, 1.0);
                col = clamp(col + core, 0.0, 1.0);
                return half4(col * outAlpha, outAlpha);
            }
        """
    }
}

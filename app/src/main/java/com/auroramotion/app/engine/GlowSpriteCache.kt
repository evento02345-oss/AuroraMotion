package com.auroramotion.app.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader

/**
 * Bounded cache of tiny pre-rendered radial glow sprites (64x64 px) reused across particles
 * and soft accents via PorterDuffColorFilter / Paint alpha.
 * Never allocates full-screen bitmaps or performs real-time blur.
 */
object GlowSpriteCache {
    private const val SPRITE_SIZE_PX = 64
    private const val MAX_ENTRIES = 4

    private val cache = LinkedHashMap<Int, Bitmap>(MAX_ENTRIES, 0.75f, true)

    @Synchronized
    fun getSoftParticleSprite(softnessBucket: Int): Bitmap {
        val key = softnessBucket.coerceIn(0, 2)
        cache[key]?.let { existing ->
            if (!existing.isRecycled) return existing
        }

        val bmp = Bitmap.createBitmap(SPRITE_SIZE_PX, SPRITE_SIZE_PX, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val radius = SPRITE_SIZE_PX * 0.5f
        val midStop = when (key) {
            0 -> 0.28f
            1 -> 0.42f
            else -> 0.55f
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                radius,
                radius,
                radius,
                intArrayOf(
                    Color.argb(255, 255, 255, 255),
                    Color.argb(145, 255, 255, 255),
                    Color.argb(32, 255, 255, 255),
                    Color.argb(0, 255, 255, 255)
                ),
                floatArrayOf(0f, midStop, 0.78f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawCircle(radius, radius, radius, paint)

        if (cache.size >= MAX_ENTRIES) {
            val oldestKey = cache.entries.firstOrNull()?.key
            if (oldestKey != null) {
                cache.remove(oldestKey)?.recycle()
            }
        }
        cache[key] = bmp
        return bmp
    }

    @Synchronized
    fun clear() {
        cache.values.forEach { bmp ->
            if (!bmp.isRecycled) bmp.recycle()
        }
        cache.clear()
    }
}

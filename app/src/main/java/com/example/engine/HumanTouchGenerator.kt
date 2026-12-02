package com.example.engine

import android.accessibilityservice.GestureDescription
import android.graphics.Path
import com.example.data.MacroConfig
import com.example.data.NormalizedPoint
import kotlin.math.roundToLong
import kotlin.random.Random

data class HumanizedPoint(
    val xPx: Float,
    val yPx: Float
)

data class HumanizedPulseTiming(
    val onMs: Long,
    val offMs: Long
)

object HumanTouchGenerator {

    private fun symmetricRandom(): Float {
        // Triangular distribution in [-1f, +1f] centered near 0 like human motor variance
        return Random.nextFloat() + Random.nextFloat() - 1f
    }

    fun toScreenPoint(
        norm: NormalizedPoint,
        screenWidth: Int,
        screenHeight: Int,
        spatialJitterPx: Int
    ): HumanizedPoint {
        val jx = symmetricRandom() * spatialJitterPx
        val jy = symmetricRandom() * spatialJitterPx
        val x = (norm.x * screenWidth + jx).coerceIn(8f, (screenWidth - 8).coerceAtLeast(10).toFloat())
        val y = (norm.y * screenHeight + jy).coerceIn(8f, (screenHeight - 8).coerceAtLeast(10).toFloat())
        return HumanizedPoint(x, y)
    }

    fun jitterDuration(baseMs: Int, jitterMs: Int, minMs: Long = 22L): Long {
        val delta = (symmetricRandom() * jitterMs).roundToLong()
        return (baseMs.toLong() + delta).coerceAtLeast(minMs)
    }

    fun computePulseTiming(config: MacroConfig): HumanizedPulseTiming {
        // Adjust ON/OFF ratio slightly if user applies manual bias (-1 left .. +1 right)
        val bias = config.manualBias.coerceIn(-1f, 1f)
        val onFactor = 1f + (bias * 0.55f)
        val offFactor = 1f - (bias * 0.45f)

        val baseOn = (config.pulseOnMs * onFactor).toInt().coerceIn(22, 220)
        val baseOff = (config.pulseOffMs * offFactor).toInt().coerceIn(22, 220)

        return HumanizedPulseTiming(
            onMs = jitterDuration(baseOn, config.humanTimeJitterMs, minMs = 20L),
            offMs = jitterDuration(baseOff, config.humanTimeJitterMs, minMs = 20L)
        )
    }

    fun buildHumanTouchGesture(
        xPx: Float,
        yPx: Float,
        durationMs: Long
    ): GestureDescription {
        val path = Path().apply {
            moveTo(xPx, yPx)
            // Tiny organic finger micro-drift during longer presses (like holding Nate's Blade cast)
            if (durationMs >= 120L) {
                val driftX = symmetricRandom() * 2.5f
                val driftY = symmetricRandom() * 2.5f
                lineTo(
                    (xPx + driftX).coerceAtLeast(1f),
                    (yPx + driftY).coerceAtLeast(1f)
                )
            }
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(16L, 6000L))
        return GestureDescription.Builder()
            .addStroke(stroke)
            .build()
    }
}

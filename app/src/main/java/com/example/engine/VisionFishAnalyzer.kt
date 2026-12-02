package com.example.engine

import android.graphics.Bitmap
import android.graphics.Color
import com.example.data.NormalizedPoint
import com.example.data.NormalizedRect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

sealed interface ReelDecision {
    data class HoldRight(val holdMs: Long, val pauseMs: Long) : ReelDecision
    data class HoverMiddle(val onMs: Long, val offMs: Long) : ReelDecision
    data class ReleaseLeft(val waitMs: Long) : ReelDecision
}

data class VisionFrameResult(
    val barDetected: Boolean,
    val fishDetected: Boolean,
    val barCenterNorm: Float,
    val barWidthNorm: Float,
    val fishXNorm: Float,
    val shakeButtonPoint: NormalizedPoint?,
    val castButtonPoint: NormalizedPoint?
)

object VisionFishAnalyzer {

    private val fallbackBarRoi = NormalizedRect(0.20f, 0.72f, 0.80f, 0.92f)

    /**
     * Full-frame visual detector:
     * 1) Detects the Reeling Bar + White Control Bar + Golden Fish inside fishBarRoi (or wider fallback band).
     * 2) Detects the floating "Sacudir" (Shake) button anywhere in the mid playfield.
     * 3) Detects the Cast (Lanzar caña) circular button in the bottom-right action zone.
     */
    fun analyzeFrame(
        bitmap: Bitmap,
        roi: NormalizedRect,
        castRoi: NormalizedRect = NormalizedRect(0.72f, 0.50f, 0.96f, 0.85f),
        scanForShake: Boolean = true,
        scanForCast: Boolean = true
    ): VisionFrameResult {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 16 || h < 16) {
            return VisionFrameResult(false, false, 0.5f, 0.24f, 0.5f, null, null)
        }

        var barRes = analyzeBarInRoi(bitmap, roi)
        if (!barRes.barDetected) {
            // Auto-discover the reeling bar in slightly wider lower-center band if slightly offset
            val wideRes = analyzeBarInRoi(bitmap, fallbackBarRoi)
            if (wideRes.barDetected) {
                barRes = wideRes
            }
        }

        val shakePoint = if (!barRes.barDetected && scanForShake) {
            detectShakeButton(bitmap)
        } else {
            null
        }

        val castPoint = if (!barRes.barDetected && shakePoint == null && scanForCast) {
            detectCastButton(bitmap, castRoi)
        } else {
            null
        }

        return VisionFrameResult(
            barDetected = barRes.barDetected,
            fishDetected = barRes.fishDetected,
            barCenterNorm = barRes.barCenterNorm,
            barWidthNorm = barRes.barWidthNorm,
            fishXNorm = barRes.fishXNorm,
            shakeButtonPoint = shakePoint,
            castButtonPoint = castPoint
        )
    }

    private data class BarScanResult(
        val barDetected: Boolean,
        val fishDetected: Boolean,
        val barCenterNorm: Float,
        val barWidthNorm: Float,
        val fishXNorm: Float
    )

    private fun analyzeBarInRoi(bitmap: Bitmap, roi: NormalizedRect): BarScanResult {
        val w = bitmap.width
        val h = bitmap.height
        val leftPx = (roi.left * w).toInt().coerceIn(0, w - 2)
        val rightPx = (roi.right * w).toInt().coerceIn(leftPx + 1, w - 1)
        val topPx = (roi.top * h).toInt().coerceIn(0, h - 2)
        val bottomPx = (roi.bottom * h).toInt().coerceIn(topPx + 1, h - 1)

        val roiW = rightPx - leftPx + 1
        val roiH = bottomPx - topPx + 1
        val pixels = IntArray(roiW * roiH)
        bitmap.getPixels(pixels, 0, roiW, leftPx, topPx, roiW, roiH)

        var darkTrackCols = 0
        var minWhiteCol = roiW
        var maxWhiteCol = -1
        var whiteColsCount = 0

        var fishSumX = 0L
        var fishWeightSum = 0L

        val rowStep = if (roiH > 28) 2 else 1
        val colStep = if (roiW > 220) 2 else 1
        val sampledRows = (roiH + rowStep - 1) / rowStep

        for (col in 0 until roiW step colStep) {
            var colDarkCount = 0
            var colWhiteCount = 0

            for (row in 0 until roiH step rowStep) {
                val c = pixels[row * roiW + col]
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)

                val maxC = max(r, max(g, b))
                val minC = min(r, min(g, b))
                val spread = maxC - minC

                // Dark crimson / obsidian track background
                val isDarkTrack = (maxC < 78 && r >= b) || (r in 45..160 && g < 58 && b < 62 && r > g * 1.35f)
                if (isDarkTrack) {
                    colDarkCount++
                }

                // Bright white/pearl control bar (Nate's Blade expanding paddle)
                if (r > 192 && g > 192 && b > 195 && spread < 48) {
                    colWhiteCount++
                }

                // Golden / amber / warm orange fish silhouette
                if (r > 180 && g in 105..228 && b < 120 && (r - b) > 80) {
                    val weight = ((r - b) + (g / 2)).toLong()
                    fishSumX += col.toLong() * weight
                    fishWeightSum += weight
                }
            }

            if (colDarkCount >= max(2, sampledRows / 4)) {
                darkTrackCols++
            }
            if (colWhiteCount >= max(2, sampledRows / 3)) {
                whiteColsCount++
                if (col < minWhiteCol) minWhiteCol = col
                if (col > maxWhiteCol) maxWhiteCol = col
            }
        }

        val sampledCols = (roiW + colStep - 1) / colStep
        val barDetected = darkTrackCols >= max(6, sampledCols / 5) && whiteColsCount >= 3
        val fishDetected = fishWeightSum > 0L

        // Midpoint of [minWhiteCol..maxWhiteCol] avoids center skew when golden fish overlaps part of the white bar
        val barCenterNorm = if (maxWhiteCol >= minWhiteCol && whiteColsCount > 0) {
            ((minWhiteCol + maxWhiteCol) / 2f / roiW.toFloat()).coerceIn(0.05f, 0.95f)
        } else {
            0.5f
        }

        val barWidthNorm = if (maxWhiteCol >= minWhiteCol && whiteColsCount > 0) {
            ((maxWhiteCol - minWhiteCol + colStep).toFloat() / roiW.toFloat()).coerceIn(0.08f, 0.85f)
        } else {
            0.24f
        }

        val fishXNorm = if (fishWeightSum > 0L) {
            (fishSumX.toFloat() / fishWeightSum.toFloat()) / roiW.toFloat()
        } else {
            barCenterNorm
        }.coerceIn(0.02f, 0.98f)

        return BarScanResult(
            barDetected = barDetected,
            fishDetected = fishDetected,
            barCenterNorm = barCenterNorm,
            barWidthNorm = barWidthNorm,
            fishXNorm = fishXNorm
        )
    }

    /**
     * Scans the mid playfield for the circular dark translucent "Sacudir" button
     * containing a crisp white text cluster.
     */
    fun detectShakeButton(bitmap: Bitmap): NormalizedPoint? {
        val w = bitmap.width
        val h = bitmap.height
        val xStart = (w * 0.14f).toInt()
        val xEnd = (w * 0.86f).toInt()
        val yStart = (h * 0.20f).toInt()
        val yEnd = (h * 0.78f).toInt()

        val blockW = max(18, w / 20)
        val blockH = max(18, h / 13)

        var bestScore = 0
        var bestCenterX = 0f
        var bestCenterY = 0f

        var y = yStart
        while (y + blockH < yEnd) {
            var x = xStart
            while (x + blockW < xEnd) {
                var darkPixels = 0
                var brightWhitePixels = 0
                val step = 3

                var py = y
                while (py < y + blockH) {
                    var px = x
                    while (px < x + blockW) {
                        val c = bitmap.getPixel(px, py)
                        val r = Color.red(c)
                        val g = Color.green(c)
                        val b = Color.blue(c)
                        val maxC = max(r, max(g, b))
                        val minC = min(r, min(g, b))
                        if (maxC < 58 && maxC - minC < 22) {
                            darkPixels++
                        } else if (r > 224 && g > 224 && b > 224 && maxC - minC < 26) {
                            brightWhitePixels++
                        }
                        px += step
                    }
                    py += step
                }

                if (darkPixels >= 12 && brightWhitePixels in 4..48) {
                    val score = darkPixels + brightWhitePixels * 3
                    if (score > bestScore) {
                        bestScore = score
                        bestCenterX = (x + blockW / 2f) / w.toFloat()
                        bestCenterY = (y + blockH / 2f) / h.toFloat()
                    }
                }
                x += blockW / 2
            }
            y += blockH / 2
        }

        return if (bestScore >= 34) {
            NormalizedPoint(bestCenterX, bestCenterY).clamped()
        } else {
            null
        }
    }

    /**
     * Scans the bottom-right action zone for the circular dark Cast Rod button
     * with its bright white fishing-hook glyph.
     */
    fun detectCastButton(bitmap: Bitmap, castRoi: NormalizedRect): NormalizedPoint? {
        val w = bitmap.width
        val h = bitmap.height
        val xStart = (w * castRoi.left).toInt().coerceIn(0, w - 16)
        val xEnd = (w * castRoi.right).toInt().coerceIn(xStart + 16, w)
        val yStart = (h * castRoi.top).toInt().coerceIn(0, h - 16)
        val yEnd = (h * castRoi.bottom).toInt().coerceIn(yStart + 16, h)

        val blockW = max(16, (xEnd - xStart) / 4)
        val blockH = max(16, (yEnd - yStart) / 4)

        var bestScore = 0
        var bestCenterX = 0f
        var bestCenterY = 0f

        var y = yStart
        while (y + blockH <= yEnd) {
            var x = xStart
            while (x + blockW <= xEnd) {
                var darkPixels = 0
                var brightIconPixels = 0
                val step = 3

                var py = y
                while (py < y + blockH) {
                    var px = x
                    while (px < x + blockW) {
                        val c = bitmap.getPixel(px, py)
                        val r = Color.red(c)
                        val g = Color.green(c)
                        val b = Color.blue(c)
                        val maxC = max(r, max(g, b))
                        val minC = min(r, min(g, b))
                        if (maxC < 64 && maxC - minC < 24) {
                            darkPixels++
                        } else if (r > 210 && g > 210 && b > 210 && maxC - minC < 30) {
                            brightIconPixels++
                        }
                        px += step
                    }
                    py += step
                }

                if (darkPixels >= 10 && brightIconPixels in 3..55) {
                    val score = darkPixels + brightIconPixels * 3
                    if (score > bestScore) {
                        bestScore = score
                        bestCenterX = (x + blockW / 2f) / w.toFloat()
                        bestCenterY = (y + blockH / 2f) / h.toFloat()
                    }
                }
                x += max(8, blockW / 2)
            }
            y += max(8, blockH / 2)
        }

        return if (bestScore >= 30) {
            NormalizedPoint(bestCenterX, bestCenterY).clamped()
        } else {
            null
        }
    }

    /**
     * Translates the error between fishXNorm and barCenterNorm into human-like touch pulses
     * that move the bar left/right ("hacia aquí y hacia allá") or hover in the middle.
     */
    fun decideReelAction(
        fishXNorm: Float,
        barCenterNorm: Float,
        barWidthNorm: Float,
        prevFishXNorm: Float,
        baseOnMs: Int,
        baseOffMs: Int,
        deadzone: Float
    ): ReelDecision {
        val fishVelocity = fishXNorm - prevFishXNorm
        val targetX = (fishXNorm + fishVelocity * 0.45f).coerceIn(0.02f, 0.98f)
        val error = targetX - barCenterNorm
        val effectiveDeadzone = max(deadzone, barWidthNorm * 0.16f)

        return when {
            error > effectiveDeadzone -> {
                val strength = ((error - effectiveDeadzone) / 0.25f).coerceIn(0.15f, 1f)
                val holdMs = (baseOnMs + strength * 145f).toLong().coerceIn(55L, 215L)
                val pauseMs = (22L + (1f - strength) * 18f).toLong()
                ReelDecision.HoldRight(holdMs, pauseMs)
            }
            error < -effectiveDeadzone -> {
                val strength = ((abs(error) - effectiveDeadzone) / 0.25f).coerceIn(0.15f, 1f)
                val waitMs = (baseOffMs + strength * 95f).toLong().coerceIn(45L, 175L)
                ReelDecision.ReleaseLeft(waitMs)
            }
            else -> {
                ReelDecision.HoverMiddle(
                    onMs = baseOnMs.toLong().coerceIn(28L, 80L),
                    offMs = baseOffMs.toLong().coerceIn(28L, 80L)
                )
            }
        }
    }
}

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

    // Slightly wider fallback band staying strictly above the Roblox hotbar (y <= 0.87)
    private val fallbackBarRoi = NormalizedRect(0.21f, 0.75f, 0.79f, 0.87f)

    /**
     * Universal rod-agnostic frame analyzer:
     * - Detects ANY reeling bar (Nightblade dark crimson track, Aurora Rod frosted gray track, etc.)
     *   by looking for a contiguous solid white control bar paired with either a golden fish icon
     *   or flanking track background.
     * - Detects the "Sacudir" button only when present in the playfield.
     * - Detects the bottom-right Cast button when idle.
     */
    fun analyzeFrame(
        bitmap: Bitmap,
        roi: NormalizedRect,
        castRoi: NormalizedRect = NormalizedRect(0.72f, 0.52f, 0.92f, 0.83f),
        scanForShake: Boolean = true,
        scanForCast: Boolean = true
    ): VisionFrameResult {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 16 || h < 16) {
            return VisionFrameResult(false, false, 0.5f, 0.20f, 0.5f, null, null)
        }

        var barRes = analyzeBarInRoi(bitmap, roi)
        if (!barRes.barDetected) {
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

        var trackCols = 0
        var bestContiguousRun = 0
        var currentRun = 0
        var bestRunStart = -1
        var bestRunEnd = -1
        var curRunStart = 0

        var fishSumX = 0L
        var fishWeightSum = 0L
        var fishColCount = 0

        val rowStep = if (roiH > 26) 2 else 1
        val colStep = if (roiW > 220) 2 else 1
        val sampledRows = (roiH + rowStep - 1) / rowStep

        for (col in 0 until roiW step colStep) {
            var colTrackPixels = 0
            var colWhitePixels = 0
            var colFishWeight = 0L

            for (row in 0 until roiH step rowStep) {
                val c = pixels[row * roiW + col]
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)

                val maxC = max(r, max(g, b))
                val minC = min(r, min(g, b))
                val spread = maxC - minC

                // Universal track detector:
                // 1) Dark crimson/obsidian track (Nightblade, etc.)
                val isCrimsonOrDarkTrack =
                    (maxC < 84 && r >= b - 8) ||
                    (r in 45..165 && g < 62 && b < 66 && r > g * 1.3f)
                // 2) Frosted gray / neutral translucent track (Aurora Rod, standard rods)
                val isGrayTrack = spread < 32 && r in 65..175 && g in 65..178 && b in 70..185

                if (isCrimsonOrDarkTrack || isGrayTrack) {
                    colTrackPixels++
                }

                // Pure white control bar (present on ALL rods)
                if (r > 205 && g > 205 && b > 205 && spread < 40) {
                    colWhitePixels++
                }

                // Golden / amber / warm-orange fish icon + glowing fish marker
                if (r > 175 && g in 95..232 && b < 125 && (r - b) > 72) {
                    colFishWeight += ((r - b) + (g / 2)).toLong()
                }
            }

            if (colFishWeight > 0L) {
                fishSumX += col.toLong() * colFishWeight
                fishWeightSum += colFishWeight
                fishColCount++
            }

            if (colTrackPixels >= max(2, sampledRows / 4)) {
                trackCols++
            }

            // A real control bar forms a SOLID contiguous vertical block of white (not thin text)
            val isSolidWhiteCol = colWhitePixels >= max(2, (sampledRows * 4) / 10)
            if (isSolidWhiteCol) {
                if (currentRun == 0) {
                    curRunStart = col
                }
                currentRun++
                if (currentRun > bestContiguousRun) {
                    bestContiguousRun = currentRun
                    bestRunStart = curRunStart
                    bestRunEnd = col
                }
            } else {
                currentRun = 0
            }
        }

        val sampledCols = (roiW + colStep - 1) / colStep
        val minContiguousCols = max(4, sampledCols / 28)
        val hasSolidBar = bestContiguousRun >= minContiguousCols
        val hasFlankingTrack = trackCols >= max(6, sampledCols / 4)
        val fishDetected = fishColCount >= 2 && fishWeightSum > 0L

        // Reject text-only false positives by requiring BOTH a solid contiguous white bar
        // AND either the golden fish icon or substantial track flanking
        val barDetected = hasSolidBar && (fishDetected || hasFlankingTrack)

        val barCenterNorm = if (bestRunEnd >= bestRunStart && bestContiguousRun > 0) {
            ((bestRunStart + bestRunEnd) / 2f / roiW.toFloat()).coerceIn(0.04f, 0.96f)
        } else {
            0.5f
        }

        val barWidthNorm = if (bestRunEnd >= bestRunStart && bestContiguousRun > 0) {
            ((bestRunEnd - bestRunStart + colStep).toFloat() / roiW.toFloat()).coerceIn(0.06f, 0.85f)
        } else {
            0.20f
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
     * Scans strictly above the hotbar/hint text (y: 0.18..0.74) for the dark circular
     * "Sacudir" button with crisp white text inside.
     */
    fun detectShakeButton(bitmap: Bitmap): NormalizedPoint? {
        val w = bitmap.width
        val h = bitmap.height
        val xStart = (w * 0.14f).toInt()
        val xEnd = (w * 0.86f).toInt()
        val yStart = (h * 0.18f).toInt()
        val yEnd = (h * 0.74f).toInt()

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
     * Scans the bottom-right action zone (above Nivel HUD) for the circular Cast Rod button.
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
     * Adaptive PD pulse controller for both narrow (Aurora Rod) and expanding (Nightblade) bars:
     * - Far right: long continuous hold ("dejándolo pegado") to chase the fish quickly.
     * - Left: release immediately with a fast 20ms re-poll (no blind sleep!) so it catches the fish fast.
     * - Centered: quick balanced taps tailored to current bar width.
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
        val fishVelocity = (fishXNorm - prevFishXNorm).coerceIn(-0.18f, 0.18f)
        val targetX = (fishXNorm + fishVelocity * 0.55f).coerceIn(0.02f, 0.98f)
        val error = targetX - barCenterNorm

        val isNarrowBar = barWidthNorm < 0.17f
        val effectiveDeadzone = if (isNarrowBar) {
            max(deadzone * 0.70f, barWidthNorm * 0.14f)
        } else {
            max(deadzone, barWidthNorm * 0.18f)
        }

        return when {
            error > effectiveDeadzone -> {
                val strength = ((error - effectiveDeadzone) / 0.28f).coerceIn(0.15f, 1f)
                // Hold continuously ("dejándolo pegado") proportional to how far right the fish is
                val holdMs = (baseOnMs + 40 + strength * 210f).toLong().coerceIn(70L, 275L)
                val pauseMs = if (strength > 0.55f) 8L else 16L
                ReelDecision.HoldRight(holdMs, pauseMs)
            }
            error < -effectiveDeadzone -> {
                // Fast 20ms poll while released so we react immediately without overshooting left
                ReelDecision.ReleaseLeft(20L)
            }
            else -> {
                // Centered on the fish: snappier micro-pulses for narrow bars, calm pulses for wide bars
                val hoverOn = if (isNarrowBar) (baseOnMs - 6).coerceIn(28, 55) else baseOnMs.coerceIn(32, 75)
                val hoverOff = if (isNarrowBar) (baseOffMs - 6).coerceIn(26, 55) else baseOffMs.coerceIn(30, 75)
                ReelDecision.HoverMiddle(
                    onMs = hoverOn.toLong(),
                    offMs = hoverOff.toLong()
                )
            }
        }
    }
}

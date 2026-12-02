package com.example

import android.graphics.Bitmap
import android.graphics.Color
import com.example.data.MacroConfig
import com.example.data.NormalizedPoint
import com.example.data.NormalizedRect
import com.example.engine.HumanTouchGenerator
import com.example.engine.ReelDecision
import com.example.engine.VisionFishAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MacroEngineTest {

    private fun createFilledBitmap(width: Int, height: Int, bgColor: Int): Bitmap {
        val pixels = IntArray(width * height) { bgColor }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }

    private fun fillRect(bmp: Bitmap, left: Int, top: Int, right: Int, bottom: Int, color: Int) {
        val l = left.coerceIn(0, bmp.width)
        val r = right.coerceIn(l, bmp.width)
        val t = top.coerceIn(0, bmp.height)
        val b = bottom.coerceIn(t, bmp.height)
        val w = r - l
        val h = b - t
        if (w <= 0 || h <= 0) return
        val row = IntArray(w * h) { color }
        bmp.setPixels(row, 0, w, l, t, w, h)
    }

    @Test
    fun `human touch generator respects screen bounds and positive bias`() {
        val cfg = MacroConfig(pulseOnMs = 44, pulseOffMs = 44, humanTimeJitterMs = 0, manualBias = 0.8f)
        val timing = HumanTouchGenerator.computePulseTiming(cfg)
        assertTrue(timing.onMs > timing.offMs)

        val pt = HumanTouchGenerator.toScreenPoint(
            NormalizedPoint(0.99f, 0.01f),
            screenWidth = 1000,
            screenHeight = 500,
            spatialJitterPx = 10
        )
        assertTrue(pt.xPx in 8f..992f)
        assertTrue(pt.yPx in 8f..492f)
    }

    @Test
    fun `vision analyzer detects Nightblade crimson bar and golden fish`() {
        val bmp = createFilledBitmap(400, 200, Color.rgb(20, 40, 80))

        // Nightblade dark crimson track in ROI (x: 100..300, y: 156..172)
        fillRect(bmp, 100, 156, 300, 172, Color.rgb(65, 18, 24))
        // White Nate's Blade control bar on the left-center (x: 130..180)
        fillRect(bmp, 130, 157, 180, 171, Color.rgb(245, 245, 245))
        // Golden fish icon on the right side (x: 245..265)
        fillRect(bmp, 245, 158, 265, 170, Color.rgb(255, 185, 20))

        val roi = NormalizedRect(0.25f, 0.78f, 0.75f, 0.865f)
        val result = VisionFishAnalyzer.analyzeFrame(bmp, roi, scanForShake = false, scanForCast = false)
        bmp.recycle()

        assertTrue(result.barDetected)
        assertTrue(result.fishDetected)
        assertTrue("Expected fish to the right of bar", result.fishXNorm > result.barCenterNorm)

        val decision = VisionFishAnalyzer.decideReelAction(
            fishXNorm = result.fishXNorm,
            barCenterNorm = result.barCenterNorm,
            barWidthNorm = result.barWidthNorm,
            prevFishXNorm = result.fishXNorm,
            baseOnMs = 44,
            baseOffMs = 44,
            deadzone = 0.042f
        )
        assertTrue(decision is ReelDecision.HoldRight)
    }

    @Test
    fun `vision analyzer detects Aurora Rod frosted gray bar and narrow paddle`() {
        val bmp = createFilledBitmap(400, 200, Color.rgb(22, 32, 74))

        // Aurora Rod translucent gray track (x: 100..300, y: 156..172)
        fillRect(bmp, 100, 156, 300, 172, Color.rgb(122, 128, 138))
        // Narrow white Aurora control bar on right side (x: 235..260)
        fillRect(bmp, 235, 157, 260, 171, Color.rgb(250, 250, 250))
        // Golden fish on the left side (x: 140..158)
        fillRect(bmp, 140, 158, 158, 170, Color.rgb(255, 175, 25))

        val roi = NormalizedRect(0.25f, 0.78f, 0.75f, 0.865f)
        val result = VisionFishAnalyzer.analyzeFrame(bmp, roi, scanForShake = false, scanForCast = false)
        bmp.recycle()

        assertTrue("Aurora Rod gray bar should be detected", result.barDetected)
        assertTrue(result.fishDetected)
        assertTrue("Expected fish to the left of bar", result.fishXNorm < result.barCenterNorm)

        val decision = VisionFishAnalyzer.decideReelAction(
            fishXNorm = result.fishXNorm,
            barCenterNorm = result.barCenterNorm,
            barWidthNorm = result.barWidthNorm,
            prevFishXNorm = result.fishXNorm,
            baseOnMs = 44,
            baseOffMs = 44,
            deadzone = 0.042f
        )
        assertTrue(decision is ReelDecision.ReleaseLeft)
    }

    @Test
    fun `vision analyzer ignores empty water or thin text without solid bar`() {
        val bmp = createFilledBitmap(400, 200, Color.rgb(18, 42, 92))
        // Thin 2px white text-like line ("Toca para Abrir")
        fillRect(bmp, 160, 162, 240, 164, Color.WHITE)

        val roi = NormalizedRect(0.25f, 0.78f, 0.75f, 0.865f)
        val result = VisionFishAnalyzer.analyzeFrame(bmp, roi, scanForShake = false, scanForCast = false)
        bmp.recycle()

        assertFalse("Thin hint text should not trigger barDetected", result.barDetected)
    }

    @Test
    fun `vision analyzer detects shake button and cast button from pixels`() {
        val bmp = createFilledBitmap(400, 200, Color.rgb(32, 65, 115))
        // Simulated "Sacudir" circular dark button with white text cluster in mid screen
        fillRect(bmp, 140, 85, 180, 125, Color.rgb(18, 22, 28))
        fillRect(bmp, 146, 101, 174, 109, Color.WHITE)

        val shakePoint = VisionFishAnalyzer.detectShakeButton(bmp)
        assertNotNull(shakePoint)

        // Simulated bottom-right Cast button with white hook glyph
        val castBmp = createFilledBitmap(400, 200, Color.rgb(28, 56, 98))
        fillRect(castBmp, 316, 120, 356, 156, Color.rgb(20, 24, 30))
        fillRect(castBmp, 326, 134, 344, 144, Color.WHITE)

        val castPoint = VisionFishAnalyzer.detectCastButton(
            castBmp,
            NormalizedRect(0.72f, 0.52f, 0.92f, 0.83f)
        )
        assertNotNull(castPoint)

        bmp.recycle()
        castBmp.recycle()
    }

    @Test
    fun `vision analyzer recommends hover pulses when fish is centered`() {
        val decision = VisionFishAnalyzer.decideReelAction(
            fishXNorm = 0.50f,
            barCenterNorm = 0.51f,
            barWidthNorm = 0.25f,
            prevFishXNorm = 0.50f,
            baseOnMs = 44,
            baseOffMs = 44,
            deadzone = 0.042f
        )
        assertEquals(ReelDecision.HoverMiddle(44L, 44L), decision)
    }
}

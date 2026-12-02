package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import com.example.data.MacroConfig
import com.example.data.NormalizedPoint
import com.example.data.NormalizedRect
import kotlin.math.hypot

/**
 * Lightweight non-touchable overlay that renders subtle human touch ripple rings
 * wherever AutoTouchAccessibilityService dispatches a gesture.
 */
class TouchRippleView(context: Context) : View(context) {

    private data class Ripple(
        val x: Float,
        val y: Float,
        val createdAt: Long,
        val durationMs: Long
    )

    private val ripples = mutableListOf<Ripple>()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }

    fun addRipple(x: Float, y: Float, durationMs: Long) {
        ripples.add(Ripple(x, y, System.currentTimeMillis(), durationMs.coerceIn(180L, 900L)))
        if (ripples.size > 12) ripples.removeAt(0)
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = System.currentTimeMillis()
        val iterator = ripples.iterator()
        var hasActive = false
        while (iterator.hasNext()) {
            val r = iterator.next()
            val elapsed = now - r.createdAt
            val totalLife = r.durationMs + 240L
            if (elapsed >= totalLife) {
                iterator.remove()
                continue
            }
            hasActive = true
            val progress = (elapsed.toFloat() / totalLife.toFloat()).coerceIn(0f, 1f)
            val alpha = ((1f - progress) * 210f).toInt().coerceIn(0, 255)
            val radius = 16f + progress * 26f

            fillPaint.color = Color.argb((alpha * 0.45f).toInt(), 0, 229, 255)
            ringPaint.color = Color.argb(alpha, 255, 179, 0)
            canvas.drawCircle(r.x, r.y, 12f, fillPaint)
            canvas.drawCircle(r.x, r.y, radius, ringPaint)
        }
        if (hasActive) {
            postInvalidateOnAnimation()
        }
    }
}

/**
 * Interactive fullscreen calibration overlay allowing the user to drag:
 * - #1 Cast point (Caña)
 * - #2A/#2B/#2C Shake points (Sacudir)
 * - #3 Reel tap point (Pez)
 * - Fish Bar ROI box (move + resize handle)
 */
@SuppressLint("ViewConstructor")
class CalibrationCanvasView(
    context: Context,
    initialConfig: MacroConfig,
    private val onConfigChanged: (MacroConfig) -> Unit,
    private val onCloseRequested: () -> Unit
) : View(context) {

    private enum class DragTarget {
        NONE, CAST, SHAKE1, SHAKE2, SHAKE3, REEL, ROI_MOVE, ROI_RESIZE, CAST_ROI_MOVE, CAST_ROI_RESIZE
    }

    private var config: MacroConfig = initialConfig
    private var activeTarget = DragTarget.NONE
    private var lastTouchX = 0f
    private var lastTouchY = 0f

    private val density = resources.displayMetrics.density
    private val pinRadius = 22f * density
    private val buttonRect = RectF()

    private val dimPaint = Paint().apply {
        color = Color.argb(95, 7, 13, 23)
    }

    private val roiFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(40, 0, 229, 255)
        style = Paint.Style.FILL
    }

    private val roiBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0, 229, 255)
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
        pathEffect = DashPathEffect(floatArrayOf(12f * density, 8f * density), 0f)
    }

    private val pinFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val pinBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 12f * density
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(215, 14, 23, 38)
        style = Paint.Style.FILL
    }

    private val doneBtnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(16, 185, 129)
        style = Paint.Style.FILL
    }

    fun updateConfig(newConfig: MacroConfig) {
        config = newConfig
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)

        canvas.drawRect(0f, 0f, w, h, dimPaint)

        // Draw Cast Button Detection ROI rectangle
        val castRoi = config.castButtonRoi
        val castRoiRect = RectF(castRoi.left * w, castRoi.top * h, castRoi.right * w, castRoi.bottom * h)
        roiBorderPaint.color = Color.rgb(255, 179, 0)
        canvas.drawRoundRect(castRoiRect, 10f * density, 10f * density, roiBorderPaint)
        textPaint.textSize = 10.5f * density
        canvas.drawText("DETECCIÓN CAÑA", castRoiRect.centerX(), castRoiRect.top - 6f * density, textPaint)
        pinFillPaint.color = Color.rgb(255, 179, 0)
        canvas.drawCircle(castRoiRect.right, castRoiRect.bottom, 10f * density, pinFillPaint)
        canvas.drawCircle(castRoiRect.right, castRoiRect.bottom, 10f * density, pinBorderPaint)

        // Draw Fish Bar ROI rectangle
        val roi = config.fishBarRoi
        val roiRect = RectF(roi.left * w, roi.top * h, roi.right * w, roi.bottom * h)
        roiBorderPaint.color = Color.rgb(0, 229, 255)
        canvas.drawRoundRect(roiRect, 10f * density, 10f * density, roiFillPaint)
        canvas.drawRoundRect(roiRect, 10f * density, 10f * density, roiBorderPaint)

        // ROI label
        textPaint.textSize = 11f * density
        canvas.drawText("ZONA BARRA DEL PEZ (VISIÓN)", roiRect.centerX(), roiRect.top - 8f * density, textPaint)

        // ROI bottom-right resize knob
        val knobX = roiRect.right
        val knobY = roiRect.bottom
        pinFillPaint.color = Color.rgb(0, 229, 255)
        canvas.drawCircle(knobX, knobY, 12f * density, pinFillPaint)
        canvas.drawCircle(knobX, knobY, 12f * density, pinBorderPaint)

        // Draw target pins
        drawPin(canvas, config.castPoint.x * w, config.castPoint.y * h, "1·CAÑA", Color.rgb(0, 229, 255))
        drawPin(canvas, config.shakePoint1.x * w, config.shakePoint1.y * h, "2A·SACUDIR", Color.rgb(255, 179, 0))
        drawPin(canvas, config.shakePoint2.x * w, config.shakePoint2.y * h, "2B", Color.rgb(245, 158, 11))
        drawPin(canvas, config.shakePoint3.x * w, config.shakePoint3.y * h, "2C", Color.rgb(217, 119, 6))
        drawPin(canvas, config.reelTapPoint.x * w, config.reelTapPoint.y * h, "3·PEZ", Color.rgb(16, 185, 129))

        // Top-center instruction banner + Done button
        val btnW = 148f * density
        val btnH = 44f * density
        val cx = w / 2f
        val topY = 24f * density
        buttonRect.set(cx - btnW / 2f, topY, cx + btnW / 2f, topY + btnH)

        val bannerRect = RectF(cx - 190f * density, topY + btnH + 8f * density, cx + 190f * density, topY + btnH + 38f * density)
        canvas.drawRoundRect(bannerRect, 12f * density, 12f * density, badgeBgPaint)
        textPaint.textSize = 11.5f * density
        canvas.drawText("Arrastra los pines 1, 2, 3 y la barra sobre el juego", cx, bannerRect.centerY() + 4f * density, textPaint)

        canvas.drawRoundRect(buttonRect, 22f * density, 22f * density, doneBtnPaint)
        textPaint.textSize = 13f * density
        canvas.drawText("GUARDAR PUNTOS", cx, buttonRect.centerY() + 5f * density, textPaint)
    }

    private fun drawPin(canvas: Canvas, cx: Float, cy: Float, label: String, color: Int) {
        pinFillPaint.color = Color.argb(185, Color.red(color), Color.green(color), Color.blue(color))
        canvas.drawCircle(cx, cy, pinRadius, pinFillPaint)
        canvas.drawCircle(cx, cy, pinRadius, pinBorderPaint)

        // Crosshair dot
        pinFillPaint.color = Color.WHITE
        canvas.drawCircle(cx, cy, 4f * density, pinFillPaint)

        // Label pill below pin
        val textW = textPaint.measureText(label) + 16f * density
        val pillTop = cy + pinRadius + 4f * density
        val pillRect = RectF(cx - textW / 2f, pillTop, cx + textW / 2f, pillTop + 20f * density)
        canvas.drawRoundRect(pillRect, 8f * density, 8f * density, badgeBgPaint)
        textPaint.textSize = 10.5f * density
        canvas.drawText(label, cx, pillRect.centerY() + 3.5f * density, textPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        val x = event.x
        val y = event.y

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (buttonRect.contains(x, y)) {
                    onCloseRequested()
                    return true
                }
                lastTouchX = x
                lastTouchY = y
                activeTarget = pickTarget(x, y, w, h)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = (x - lastTouchX) / w
                val dy = (y - lastTouchY) / h
                lastTouchX = x
                lastTouchY = y
                applyDrag(dx, dy)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                activeTarget = DragTarget.NONE
                onConfigChanged(config)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun pickTarget(x: Float, y: Float, w: Float, h: Float): DragTarget {
        val hitR = pinRadius * 1.45f
        val roi = config.fishBarRoi
        val knobX = roi.right * w
        val knobY = roi.bottom * h
        if (hypot(x - knobX, y - knobY) <= hitR) return DragTarget.ROI_RESIZE

        val castRoi = config.castButtonRoi
        if (hypot(x - castRoi.right * w, y - castRoi.bottom * h) <= hitR) return DragTarget.CAST_ROI_RESIZE

        val candidates = listOf(
            DragTarget.CAST to config.castPoint,
            DragTarget.SHAKE1 to config.shakePoint1,
            DragTarget.SHAKE2 to config.shakePoint2,
            DragTarget.SHAKE3 to config.shakePoint3,
            DragTarget.REEL to config.reelTapPoint
        )
        for ((target, pt) in candidates) {
            if (hypot(x - pt.x * w, y - pt.y * h) <= hitR) return target
        }

        val roiRect = RectF(roi.left * w, roi.top * h, roi.right * w, roi.bottom * h)
        if (roiRect.contains(x, y)) return DragTarget.ROI_MOVE

        val castRoiRect = RectF(castRoi.left * w, castRoi.top * h, castRoi.right * w, castRoi.bottom * h)
        if (castRoiRect.contains(x, y)) return DragTarget.CAST_ROI_MOVE

        return DragTarget.NONE
    }

    private fun applyDrag(dx: Float, dy: Float) {
        when (activeTarget) {
            DragTarget.CAST -> config = config.copy(
                castPoint = NormalizedPoint(config.castPoint.x + dx, config.castPoint.y + dy).clamped()
            )
            DragTarget.SHAKE1 -> config = config.copy(
                shakePoint1 = NormalizedPoint(config.shakePoint1.x + dx, config.shakePoint1.y + dy).clamped()
            )
            DragTarget.SHAKE2 -> config = config.copy(
                shakePoint2 = NormalizedPoint(config.shakePoint2.x + dx, config.shakePoint2.y + dy).clamped()
            )
            DragTarget.SHAKE3 -> config = config.copy(
                shakePoint3 = NormalizedPoint(config.shakePoint3.x + dx, config.shakePoint3.y + dy).clamped()
            )
            DragTarget.REEL -> config = config.copy(
                reelTapPoint = NormalizedPoint(config.reelTapPoint.x + dx, config.reelTapPoint.y + dy).clamped()
            )
            DragTarget.ROI_MOVE -> {
                val r = config.fishBarRoi
                val curW = r.width
                val curH = r.height
                val newLeft = (r.left + dx).coerceIn(0.02f, 0.98f - curW)
                val newTop = (r.top + dy).coerceIn(0.05f, 0.97f - curH)
                config = config.copy(
                    fishBarRoi = NormalizedRect(newLeft, newTop, newLeft + curW, newTop + curH).clamped()
                )
            }
            DragTarget.ROI_RESIZE -> {
                val r = config.fishBarRoi
                config = config.copy(
                    fishBarRoi = NormalizedRect(
                        r.left,
                        r.top,
                        (r.right + dx).coerceIn(r.left + 0.12f, 0.98f),
                        (r.bottom + dy).coerceIn(r.top + 0.04f, 0.96f)
                    ).clamped()
                )
            }
            DragTarget.CAST_ROI_MOVE -> {
                val r = config.castButtonRoi
                val curW = r.width
                val curH = r.height
                val newLeft = (r.left + dx).coerceIn(0.02f, 0.98f - curW)
                val newTop = (r.top + dy).coerceIn(0.05f, 0.97f - curH)
                config = config.copy(
                    castButtonRoi = NormalizedRect(newLeft, newTop, newLeft + curW, newTop + curH).clamped()
                )
            }
            DragTarget.CAST_ROI_RESIZE -> {
                val r = config.castButtonRoi
                config = config.copy(
                    castButtonRoi = NormalizedRect(
                        r.left,
                        r.top,
                        (r.right + dx).coerceIn(r.left + 0.10f, 0.98f),
                        (r.bottom + dy).coerceIn(r.top + 0.08f, 0.96f)
                    ).clamped()
                )
            }
            DragTarget.NONE -> Unit
        }
        invalidate()
    }
}

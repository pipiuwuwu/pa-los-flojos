package com.example.data

import androidx.compose.runtime.Immutable

@Immutable
data class NormalizedPoint(
    val x: Float,
    val y: Float
) {
    fun clamped(): NormalizedPoint = NormalizedPoint(
        x = x.coerceIn(0.03f, 0.97f),
        y = y.coerceIn(0.05f, 0.95f)
    )
}

@Immutable
data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0.05f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.03f)
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f

    fun clamped(): NormalizedRect {
        val l = left.coerceIn(0.02f, 0.90f)
        val t = top.coerceIn(0.05f, 0.90f)
        val r = right.coerceIn(l + 0.08f, 0.98f)
        val b = bottom.coerceIn(t + 0.03f, 0.97f)
        return NormalizedRect(l, t, r, b)
    }
}

enum class AutomationMode(val title: String, val subtitle: String) {
    FULL_VISION_AUTO(
        title = "100% Detección Visual",
        subtitle = "Detecta el botón de caña, detecta Sacudir y sigue la barra/pez por imagen"
    ),
    FULL_AUTO(
        title = "Ciclo por Pines + Pulso",
        subtitle = "Usa tus pines calibrados 1→2→3 con pulsaciones humanizadas"
    ),
    SHAKE_AND_REEL(
        title = "Sacudir + Pez",
        subtitle = "Lanzas tú la caña; la app detecta/pulsa Sacudir y sigue el pez"
    ),
    REEL_ONLY(
        title = "Solo al Ver Barra y Pez",
        subtitle = "Espera sin tocar hasta detectar la barra con el pez y empieza a pulsar"
    )
}

enum class RodPreset(val title: String, val description: String) {
    NATES_BLADE(
        title = "Hoja de Nates (Nate's Blade)",
        description = "Carga media-alta, pulsos equilibrados para barra creciente"
    ),
    FAST_PULSE(
        title = "Pulso Rápido",
        description = "Toques rápidos para peces nerviosos y sacudida veloz"
    ),
    CUSTOM(
        title = "Personalizado",
        description = "Ajuste manual de tiempos y zona de visión"
    )
}

enum class MacroPhase(val label: String) {
    IDLE("En espera"),
    SCANNING("Buscando en pantalla"),
    CASTING("Lanzando caña"),
    WAITING_BITE("Esperando picada"),
    SHAKING("Pulsando Sacudir"),
    REELING("Siguiendo pez"),
    COOLDOWN("Preparando siguiente")
}

@Immutable
data class MacroConfig(
    val mode: AutomationMode = AutomationMode.FULL_VISION_AUTO,
    val preset: RodPreset = RodPreset.NATES_BLADE,
    val autoLoop: Boolean = true,
    val useVisionTracking: Boolean = true,
    val showTouchDots: Boolean = true,
    // Calibrated coordinates (normalized 0..1)
    val castPoint: NormalizedPoint = NormalizedPoint(0.84f, 0.72f),
    val shakePoint1: NormalizedPoint = NormalizedPoint(0.49f, 0.56f),
    val shakePoint2: NormalizedPoint = NormalizedPoint(0.37f, 0.62f),
    val shakePoint3: NormalizedPoint = NormalizedPoint(0.65f, 0.60f),
    val reelTapPoint: NormalizedPoint = NormalizedPoint(0.76f, 0.56f),
    val fishBarRoi: NormalizedRect = NormalizedRect(
        left = 0.25f,
        top = 0.78f,
        right = 0.75f,
        bottom = 0.865f
    ),
    val castButtonRoi: NormalizedRect = NormalizedRect(
        left = 0.72f,
        top = 0.52f,
        right = 0.92f,
        bottom = 0.83f
    ),
    // Timing parameters (milliseconds)
    val castHoldMs: Int = 680,
    val postCastWaitMs: Int = 1100,
    val shakeTapCount: Int = 12,
    val shakeIntervalMs: Int = 145,
    val pulseOnMs: Int = 44,
    val pulseOffMs: Int = 44,
    val reelMaxDurationMs: Int = 22000,
    // Humanization variance
    val humanTimeJitterMs: Int = 9,
    val humanSpatialJitterPx: Int = 5,
    // Vision sensitivity
    val visionDeadzone: Float = 0.042f,
    val manualBias: Float = 0f // -1f (drift left) .. 0f (middle) .. +1f (pull right)
)

@Immutable
data class MacroTelemetry(
    val isOverlayVisible: Boolean = false,
    val isRunning: Boolean = false,
    val isCalibratingOverlay: Boolean = false,
    val phase: MacroPhase = MacroPhase.IDLE,
    val visionActive: Boolean = false,
    val castButtonDetected: Boolean = false,
    val shakeDetected: Boolean = false,
    val barDetected: Boolean = false,
    val fishDetected: Boolean = false,
    val fishXNorm: Float = 0.5f,
    val barCenterNorm: Float = 0.5f,
    val barWidthNorm: Float = 0.24f,
    val tapCount: Long = 0L,
    val cycleCount: Int = 0,
    val lastActionLabel: String = "Listo para iniciar"
)

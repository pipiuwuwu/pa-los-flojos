package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.MacroConfig
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * Interactive practice simulator reproducing the exact "Hoja de Nates" (Nate's Blade)
 * reeling bar mechanic so users can test human touch cadence or auto-pulses right inside the app.
 */
@Composable
fun NateBladeSimulatorCard(
    config: MacroConfig,
    modifier: Modifier = Modifier
) {
    var barPos by remember { mutableFloatStateOf(0.5f) }
    var barVelocity by remember { mutableFloatStateOf(0f) }
    var barWidth by remember { mutableFloatStateOf(0.22f) }
    var fishPos by remember { mutableFloatStateOf(0.5f) }
    var fishTarget by remember { mutableFloatStateOf(0.62f) }
    var catchProgress by remember { mutableFloatStateOf(0.32f) }
    var isHolding by remember { mutableStateOf(false) }
    var autoPulseDemo by remember { mutableStateOf(false) }
    var catches by remember { mutableIntStateOf(0) }
    var simTick by remember { mutableIntStateOf(0) }

    // Optional built-in pulse test loop using the user's configured pulseOnMs / pulseOffMs
    LaunchedEffect(autoPulseDemo, config.pulseOnMs, config.pulseOffMs) {
        if (!autoPulseDemo) return@LaunchedEffect
        while (autoPulseDemo) {
            isHolding = true
            delay(config.pulseOnMs.toLong().coerceIn(20L, 180L))
            isHolding = false
            delay(config.pulseOffMs.toLong().coerceIn(20L, 180L))
        }
    }

    // Physics loop at ~60fps mimicking Fisch reeling physics + Nate's Blade bar expansion
    LaunchedEffect(Unit) {
        var fishTimer = 0f
        while (true) {
            delay(16L)
            simTick++
            fishTimer += 0.016f

            // Move fish organically along the bar
            if (fishTimer > 1.2f || abs(fishPos - fishTarget) < 0.02f) {
                fishTimer = 0f
                fishTarget = (0.14f + Random.nextFloat() * 0.72f)
            }
            val fishStep = (fishTarget - fishPos) * 0.045f + sin(simTick * 0.08f) * 0.002f
            fishPos = (fishPos + fishStep).coerceIn(0.06f, 0.94f)

            // Bar physics: holding accelerates right; releasing falls left
            val accel = if (isHolding) 0.0023f else -0.0019f
            barVelocity = (barVelocity + accel).coerceIn(-0.022f, 0.022f) * 0.92f
            barPos = (barPos + barVelocity).coerceIn(barWidth / 2f, 1f - barWidth / 2f)

            val halfBar = barWidth / 2f
            val fishInside = abs(fishPos - barPos) <= halfBar

            if (fishInside) {
                catchProgress = (catchProgress + 0.0055f).coerceAtMost(1f)
                // Nate's Blade passive: control bar expands gradually while reeling!
                barWidth = (barWidth + 0.00055f).coerceAtMost(0.46f)
            } else {
                catchProgress = (catchProgress - 0.0032f).coerceAtLeast(0f)
            }

            if (catchProgress >= 1f) {
                catches++
                catchProgress = 0.25f
                barWidth = 0.22f
            }
        }
    }

    val barSurfaceColor = MaterialTheme.colorScheme.surface
    val cyanColor = MaterialTheme.colorScheme.primary
    val goldColor = MaterialTheme.colorScheme.secondary
    val crimsonColor = MaterialTheme.colorScheme.tertiary

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Simulador Barra · Hoja de Nates",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Toca el área inferior o prueba tus pulsos (${config.pulseOnMs}ms / ${config.pulseOffMs}ms)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "Capturas: $catches",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            // Reeling Bar Visual Track (matching video colors: crimson/dark track, white Nate's Blade bar, golden fish)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0A0D14))
                    .border(1.5.dp, crimsonColor.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    val w = size.width
                    val trackH = 26.dp.toPx()
                    val trackTop = 2.dp.toPx()

                    // Dark track
                    drawRoundRect(
                        color = Color(0xFF2B0E16),
                        topLeft = Offset(0f, trackTop),
                        size = Size(w, trackH),
                        cornerRadius = CornerRadius(8.dp.toPx())
                    )

                    // White Nate's Blade control bar
                    val ctrlW = (barWidth * w).coerceAtLeast(24f)
                    val ctrlLeft = (barPos * w - ctrlW / 2f).coerceIn(0f, w - ctrlW)
                    val fishInside = abs(fishPos - barPos) <= barWidth / 2f
                    drawRoundRect(
                        color = if (fishInside) Color.White else Color(0xFFD6E4F0),
                        topLeft = Offset(ctrlLeft, trackTop + 2.dp.toPx()),
                        size = Size(ctrlW, trackH - 4.dp.toPx()),
                        cornerRadius = CornerRadius(6.dp.toPx())
                    )

                    // Golden fish icon
                    val fx = fishPos * w
                    val fy = trackTop + trackH / 2f
                    val fishPath = Path().apply {
                        moveTo(fx + 10.dp.toPx(), fy)
                        lineTo(fx - 2.dp.toPx(), fy - 7.dp.toPx())
                        lineTo(fx - 6.dp.toPx(), fy - 3.dp.toPx())
                        lineTo(fx - 12.dp.toPx(), fy - 6.dp.toPx())
                        lineTo(fx - 9.dp.toPx(), fy)
                        lineTo(fx - 12.dp.toPx(), fy + 6.dp.toPx())
                        lineTo(fx - 6.dp.toPx(), fy + 3.dp.toPx())
                        lineTo(fx - 2.dp.toPx(), fy + 7.dp.toPx())
                        close()
                    }
                    drawPath(fishPath, color = goldColor)
                    drawPath(fishPath, color = Color(0xFFFFF3C4), style = Stroke(width = 1.2.dp.toPx()))

                    // Bottom Catch Progress Bar
                    val progTop = trackTop + trackH + 7.dp.toPx()
                    val progH = 7.dp.toPx()
                    drawRoundRect(
                        color = Color(0xFF1F2937),
                        topLeft = Offset(0f, progTop),
                        size = Size(w, progH),
                        cornerRadius = CornerRadius(4.dp.toPx())
                    )
                    drawRoundRect(
                        brush = Brush.horizontalGradient(listOf(crimsonColor, goldColor)),
                        topLeft = Offset(0f, progTop),
                        size = Size(w * catchProgress, progH),
                        cornerRadius = CornerRadius(4.dp.toPx())
                    )
                }
            }

            // Touch Pad + Auto-Pulse Test Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("simulator_touch_pad")
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isHolding) cyanColor.copy(alpha = 0.25f) else barSurfaceColor
                        )
                        .border(
                            width = 1.5.dp,
                            color = if (isHolding) cyanColor else MaterialTheme.colorScheme.outline,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    autoPulseDemo = false
                                    isHolding = true
                                    tryAwaitRelease()
                                    isHolding = false
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(if (isHolding) cyanColor else MaterialTheme.colorScheme.outline)
                        )
                        Icon(
                            imageVector = Icons.Default.TouchApp,
                            contentDescription = "Zona táctil de prueba",
                            tint = if (isHolding) cyanColor else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isHolding) "PULSANDO (Derecha)" else "Toca aquí para pulsar",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isHolding) cyanColor else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                FilledTonalButton(
                    onClick = { autoPulseDemo = !autoPulseDemo },
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("simulator_auto_pulse_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = if (autoPulseDemo) Icons.Default.Refresh else Icons.Default.PlayArrow,
                        contentDescription = "Probar pulso automático"
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(if (autoPulseDemo) "Parar" else "Probar Pulso")
                }
            }
        }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.MacroConfig
import com.example.data.RodPreset
import com.example.ui.components.NateBladeSimulatorCard
import kotlin.math.roundToInt

@Composable
fun CalibrationScreen(
    config: MacroConfig,
    onUpdateConfig: ((MacroConfig) -> MacroConfig) -> Unit,
    onResetNatesBlade: () -> Unit,
    onOpenCalibrationOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Built-in interactive simulator for testing Nate's Blade pulses
            NateBladeSimulatorCard(config = config)

            // Quick launch on-screen pin editor over Roblox
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenCalibrationOverlay,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("calibrate_on_screen_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("Mover Pines en Pantalla")
                }

                OutlinedButton(
                    onClick = onResetNatesBlade,
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("reset_nates_preset_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Restore, contentDescription = "Restaurar Hoja de Nates")
                }
            }

            // Phase 1: Cast timing
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "1 · Lanzamiento (Hoja de Nates)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )

                    SliderSetting(
                        label = "Mantener pulsado para estirar caña",
                        valueText = "${config.castHoldMs} ms",
                        value = config.castHoldMs.toFloat(),
                        range = 220f..1400f,
                        testTag = "slider_cast_hold",
                        onValueChange = { v ->
                            onUpdateConfig {
                                it.copy(preset = RodPreset.CUSTOM, castHoldMs = v.roundToInt())
                            }
                        }
                    )

                    SliderSetting(
                        label = "Espera después de lanzar",
                        valueText = "${config.postCastWaitMs} ms",
                        value = config.postCastWaitMs.toFloat(),
                        range = 400f..2800f,
                        testTag = "slider_post_cast",
                        onValueChange = { v ->
                            onUpdateConfig {
                                it.copy(preset = RodPreset.CUSTOM, postCastWaitMs = v.roundToInt())
                            }
                        }
                    )
                }
            }

            // Phase 2: Shake ("Sacudir") timing
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "2 · Botón \"Sacudir\"",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )

                    SliderSetting(
                        label = "Toques máximos de Sacudir",
                        valueText = "${config.shakeTapCount} toques",
                        value = config.shakeTapCount.toFloat(),
                        range = 4f..28f,
                        testTag = "slider_shake_count",
                        onValueChange = { v ->
                            onUpdateConfig {
                                it.copy(preset = RodPreset.CUSTOM, shakeTapCount = v.roundToInt())
                            }
                        }
                    )

                    SliderSetting(
                        label = "Intervalo entre toques",
                        valueText = "${config.shakeIntervalMs} ms",
                        value = config.shakeIntervalMs.toFloat(),
                        range = 75f..320f,
                        testTag = "slider_shake_interval",
                        onValueChange = { v ->
                            onUpdateConfig {
                                it.copy(preset = RodPreset.CUSTOM, shakeIntervalMs = v.roundToInt())
                            }
                        }
                    )
                }
            }

            // Phase 3: Reeling Bar + Humanization
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "3 · Pulsaciones Barra del Pez (Humanización)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )

                    SliderSetting(
                        label = "Pulso activo (dedo tocando)",
                        valueText = "${config.pulseOnMs} ms",
                        value = config.pulseOnMs.toFloat(),
                        range = 24f..130f,
                        testTag = "slider_pulse_on",
                        onValueChange = { v ->
                            onUpdateConfig {
                                it.copy(preset = RodPreset.CUSTOM, pulseOnMs = v.roundToInt())
                            }
                        }
                    )

                    SliderSetting(
                        label = "Pausa entre pulsos (soltar)",
                        valueText = "${config.pulseOffMs} ms",
                        value = config.pulseOffMs.toFloat(),
                        range = 24f..130f,
                        testTag = "slider_pulse_off",
                        onValueChange = { v ->
                            onUpdateConfig {
                                it.copy(preset = RodPreset.CUSTOM, pulseOffMs = v.roundToInt())
                            }
                        }
                    )

                    SliderSetting(
                        label = "Variación humana en tiempo",
                        valueText = "±${config.humanTimeJitterMs} ms",
                        value = config.humanTimeJitterMs.toFloat(),
                        range = 0f..25f,
                        testTag = "slider_time_jitter",
                        onValueChange = { v ->
                            onUpdateConfig { it.copy(humanTimeJitterMs = v.roundToInt()) }
                        }
                    )

                    SliderSetting(
                        label = "Dispersión humana de dedo",
                        valueText = "±${config.humanSpatialJitterPx} px",
                        value = config.humanSpatialJitterPx.toFloat(),
                        range = 0f..14f,
                        testTag = "slider_spatial_jitter",
                        onValueChange = { v ->
                            onUpdateConfig { it.copy(humanSpatialJitterPx = v.roundToInt()) }
                        }
                    )

                    SliderSetting(
                        label = "Zona centro (Visión)",
                        valueText = "${(config.visionDeadzone * 100f).roundToInt()}%",
                        value = config.visionDeadzone * 100f,
                        range = 2f..12f,
                        testTag = "slider_vision_deadzone",
                        onValueChange = { v ->
                            onUpdateConfig { it.copy(visionDeadzone = v / 100f) }
                        }
                    )
                }
            }

            // Saved Normalized Coordinates summary
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Coordenadas calibradas", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = "Caña: (${(config.castPoint.x * 100).roundToInt()}%, ${(config.castPoint.y * 100).roundToInt()}%) · " +
                            "Sacudir 2A: (${(config.shakePoint1.x * 100).roundToInt()}%, ${(config.shakePoint1.y * 100).roundToInt()}%) · " +
                            "Pez: (${(config.reelTapPoint.x * 100).roundToInt()}%, ${(config.reelTapPoint.y * 100).roundToInt()}%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SliderSetting(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    testTag: String,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.testTag(testTag)
        )
    }
}

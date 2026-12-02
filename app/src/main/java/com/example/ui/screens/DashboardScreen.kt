package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Phishing
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AutomationMode
import com.example.data.MacroConfig
import com.example.data.MacroTelemetry
import com.example.data.RodPreset
import com.example.ui.PermissionSnapshot
import com.example.ui.theme.PulseEmerald

@Composable
fun DashboardScreen(
    config: MacroConfig,
    telemetry: MacroTelemetry,
    permissions: PermissionSnapshot,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenAppInfoSettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestVisionCapture: () -> Unit,
    onLaunchOverlay: () -> Unit,
    onOpenCalibrationOverlay: () -> Unit,
    onToggleMacro: () -> Unit,
    onStopOverlay: () -> Unit,
    onSelectMode: (AutomationMode) -> Unit,
    onSelectPreset: (RodPreset) -> Unit,
    onUpdateConfig: ((MacroConfig) -> MacroConfig) -> Unit,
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
            // Hero Status & Launch Panel
            HeroControlCard(
                telemetry = telemetry,
                permissions = permissions,
                onLaunchOverlay = onLaunchOverlay,
                onOpenCalibrationOverlay = onOpenCalibrationOverlay,
                onToggleMacro = onToggleMacro,
                onStopOverlay = onStopOverlay
            )

            // Permissions Checklist Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Permisos de Segundo Plano",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Necesarios para simular toques externos reales sobre el juego.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    PermissionRow(
                        icon = Icons.Default.AccessibilityNew,
                        title = "Accesibilidad (Toques externos)",
                        subtitle = if (permissions.accessibilityEnabled) "Permite pulsar la pantalla como un dedo humano"
                        else "Si sale restringido: abre Info App → ⋮ → Permitir configuración restringida",
                        granted = permissions.accessibilityEnabled,
                        actionLabel = if (permissions.accessibilityEnabled) "Activo" else "Activar",
                        testTag = "perm_accessibility_button",
                        onClick = onOpenAccessibilitySettings
                    )
                    if (!permissions.accessibilityEnabled) {
                        OutlinedButton(
                            onClick = onOpenAppInfoSettings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("perm_unlock_restricted_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Desbloquear configuración restringida (Info de la App)")
                        }
                    }
                    PermissionRow(
                        icon = Icons.Default.Layers,
                        title = "Mostrar sobre otras apps",
                        subtitle = "Panel flotante de control y pines de calibración",
                        granted = permissions.overlayEnabled,
                        actionLabel = if (permissions.overlayEnabled) "Activo" else "Permitir",
                        testTag = "perm_overlay_button",
                        onClick = onOpenOverlaySettings
                    )
                    PermissionRow(
                        icon = Icons.Default.NotificationsActive,
                        title = "Notificación en segundo plano",
                        subtitle = "Mantiene el servicio estable mientras juegas",
                        granted = permissions.notificationsEnabled,
                        actionLabel = if (permissions.notificationsEnabled) "Activo" else "Permitir",
                        testTag = "perm_notifications_button",
                        onClick = onRequestNotifications
                    )
                    PermissionRow(
                        icon = Icons.Default.RemoveRedEye,
                        title = "Visión de Pantalla (Detección por imagen)",
                        subtitle = "Detecta el botón de caña, Sacudir y la barra/pez en vivo",
                        granted = permissions.visionEnabled,
                        actionLabel = if (permissions.visionEnabled) "Lista" else "Conceder",
                        testTag = "perm_vision_button",
                        onClick = onRequestVisionCapture
                    )
                }
            }

            // Automation Mode Selector
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Phishing,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Secuencia de Pesca",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    AutomationMode.entries.forEach { mode ->
                        val selected = config.mode == mode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mode_${mode.name.lowercase()}")
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { onSelectMode(mode) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = if (selected) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                contentDescription = mode.title,
                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = mode.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Rod Profile & Humanization Switches
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Perfil de Caña y Opciones",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RodPreset.entries.forEach { preset ->
                            val selected = config.preset == preset
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("preset_${preset.name.lowercase()}")
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.secondaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable { onSelectPreset(preset) }
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = when (preset) {
                                        RodPreset.NATES_BLADE -> "Hoja Nates"
                                        RodPreset.FAST_PULSE -> "Rápido"
                                        RodPreset.CUSTOM -> "Manual"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    ToggleSettingRow(
                        title = "Ciclo infinito automático",
                        subtitle = "Al terminar un pez, vuelve a lanzar la caña",
                        checked = config.autoLoop,
                        testTag = "switch_auto_loop",
                        onCheckedChange = { checked -> onUpdateConfig { it.copy(autoLoop = checked) } }
                    )

                    ToggleSettingRow(
                        title = "Seguimiento visual en vivo",
                        subtitle = "Sigue la silueta dorada del pez en la barra",
                        checked = config.useVisionTracking,
                        testTag = "switch_vision_tracking",
                        onCheckedChange = { checked -> onUpdateConfig { it.copy(useVisionTracking = checked) } }
                    )

                    ToggleSettingRow(
                        title = "Mostrar indicador de toques",
                        subtitle = "Dibuja un aro visual donde pulsa el dedo virtual",
                        checked = config.showTouchDots,
                        testTag = "switch_touch_dots",
                        onCheckedChange = { checked -> onUpdateConfig { it.copy(showTouchDots = checked) } }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun HeroControlCard(
    telemetry: MacroTelemetry,
    permissions: PermissionSnapshot,
    onLaunchOverlay: () -> Unit,
    onOpenCalibrationOverlay: () -> Unit,
    onToggleMacro: () -> Unit,
    onStopOverlay: () -> Unit
) {
    val activeColor by animateColorAsState(
        targetValue = when {
            telemetry.isRunning -> PulseEmerald
            telemetry.isOverlayVisible -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.outline
        },
        label = "heroAccent"
    )

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
                .border(1.5.dp, activeColor.copy(alpha = 0.65f), RoundedCornerShape(22.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(activeColor)
                    )
                    Text(
                        text = if (telemetry.isRunning) telemetry.phase.label else if (telemetry.isOverlayVisible) "Panel flotante activo" else "Listo para segundo plano",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = "${telemetry.tapCount} toques · ${telemetry.cycleCount} ciclos",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = telemetry.lastActionLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (telemetry.visionActive || telemetry.isRunning) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DetectionPill("Caña", telemetry.castButtonDetected, Modifier.weight(1f))
                    DetectionPill("Sacudir", telemetry.shakeDetected, Modifier.weight(1f))
                    DetectionPill("Barra+Pez", telemetry.barDetected, Modifier.weight(1f))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!telemetry.isOverlayVisible) {
                    Button(
                        onClick = onLaunchOverlay,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("launch_overlay_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Layers, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text(
                            if (permissions.overlayEnabled) "Abrir Panel Flotante" else "Activar Superposición"
                        )
                    }
                } else {
                    Button(
                        onClick = onToggleMacro,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("toggle_macro_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (telemetry.isRunning) MaterialTheme.colorScheme.tertiary else PulseEmerald,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(
                            if (telemetry.isRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = null
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(if (telemetry.isRunning) "Pausar" else "Iniciar")
                    }

                    FilledTonalButton(
                        onClick = onOpenCalibrationOverlay,
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("open_calibration_pins_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.MyLocation, contentDescription = "Calibrar pines")
                        Spacer(Modifier.size(6.dp))
                        Text("Pines")
                    }

                    OutlinedButton(
                        onClick = onStopOverlay,
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("close_overlay_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar panel flotante")
                    }
                }
            }
        }
    }
}

@Composable
private fun DetectionPill(
    label: String,
    detected: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (detected) PulseEmerald.copy(alpha = 0.22f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            )
            .border(
                1.dp,
                if (detected) PulseEmerald else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                RoundedCornerShape(10.dp)
            )
            .padding(vertical = 6.dp, horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (detected) "✓ $label" else "○ $label",
            style = MaterialTheme.typography.labelSmall,
            color = if (detected) PulseEmerald else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = if (granted) PulseEmerald else MaterialTheme.colorScheme.secondary
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.labelLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        FilledTonalButton(
            onClick = onClick,
            modifier = Modifier
                .height(48.dp)
                .testTag(testTag),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(actionLabel)
        }
    }
}

@Composable
private fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.labelLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

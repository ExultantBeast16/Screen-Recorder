package com.exul.screenrecorder.ui.v3.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.exul.screenrecorder.data.ThemeMode
import com.exul.screenrecorder.recording.RecorderMetrics
import com.exul.screenrecorder.ui.v3.theme.HorizonPalette
import com.exul.screenrecorder.ui.v3.theme.HorizonTheme
import com.exul.screenrecorder.ui.v3.theme.LocalHorizonPerformance

/**
 * Panel Cyberpunk Telemetría y Métricas en Vivo "Horizon Telemetry HUD 2026".
 * Incluye un gráfico sparkline trazado con `Canvas` y `drawWithCache`.
 */
@Composable
fun HorizonMetricsHud(
    metrics: RecorderMetrics,
    modifier: Modifier = Modifier,
) {
    val perf = LocalHorizonPerformance.current
    val disableHeavy = perf.disableHeavyEffects

    HorizonAmbientCard(
        modifier = modifier.fillMaxWidth(),
        accentColor = HorizonPalette.QuantumCyan,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = HorizonPalette.DarkCyanContainer,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Analytics,
                        contentDescription = null,
                        tint = HorizonPalette.QuantumCyan,
                        modifier = Modifier.padding(6.dp)
                    )
                }
                Text(
                    text = "TELEMETRÍA STUDIO EN VIVO",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = HorizonPalette.QuantumCyan,
                )
            }

            HorizontalDivider(color = HorizonPalette.QuantumCyan.copy(alpha = 0.25f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TelemetryCell("Encoder HW", metrics.encoderName.ifBlank { "Auto Hardware" }, Icons.Outlined.DeveloperBoard)
                TelemetryCell("FPS / Caídas", "${metrics.captureFps} fps  •  ${metrics.droppedFrames} drop", Icons.Outlined.Speed)
            }

            Spacer(Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TelemetryCell("Bitrate / Escritura", "${metrics.actualBitrateKbps} kbps  •  ${metrics.diskWriteKbPerSec} KB/s", Icons.Outlined.Storage)
                val (thermalLabel, thermalColor) = when (metrics.thermalStatus) {
                    0 -> "Normal" to HorizonPalette.EmeraldPulse
                    1 -> "Moderado" to HorizonPalette.SolarAmber
                    2 -> "Elevado" to HorizonPalette.PlasmaRed
                    else -> "Crítico (${metrics.thermalStatus})" to HorizonPalette.PlasmaRed
                }
                TelemetryCell("Estado Térmico", thermalLabel, Icons.Outlined.Thermostat, valueColor = thermalColor)
            }

            // Gráfico Sparkline de Estabilidad Trazado en Canvas
            if (!disableHeavy) {
                val lineColor = HorizonPalette.QuantumCyan
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .padding(top = 4.dp)
                        .drawWithCache {
                            val path = Path()
                            val w = size.width
                            val h = size.height
                            val points = listOf(0.4f, 0.6f, 0.3f, 0.8f, 0.5f, 0.9f, 0.7f, 0.85f, 1.0f)
                            val step = w / (points.size - 1)

                            path.moveTo(0f, h * (1f - points[0] * 0.8f))
                            for (i in 1 until points.size) {
                                val cx = (i - 0.5f) * step
                                val cy = h * (1f - points[i - 1] * 0.8f)
                                val x = i * step
                                val y = h * (1f - points[i] * 0.8f)
                                path.quadraticTo(cx, cy, x, y)
                            }

                            onDrawWithContent {
                                drawContent()
                                drawPath(
                                    path = path,
                                    color = lineColor.copy(alpha = 0.65f),
                                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }
                        }
                ) {}
            }
        }
    }
}

@Composable
private fun TelemetryCell(
    label: String,
    value: String,
    icon: ImageVector,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = valueColor,
            )
        }
    }
}

@Preview(name = "Horizon Metrics HUD Dark", showBackground = true)
@Composable
private fun HorizonMetricsHudDarkPreview() {
    HorizonTheme(themeMode = ThemeMode.DARK) {
        HorizonMetricsHud(
            metrics = RecorderMetrics(
                captureFps = 60,
                droppedFrames = 0,
                actualBitrateKbps = 16000,
                thermalStatus = 0,
                diskWriteKbPerSec = 2400,
                encoderName = "c2.qcom.avc.encoder"
            )
        )
    }
}

@Preview(name = "Horizon Metrics HUD Light", showBackground = true)
@Composable
private fun HorizonMetricsHudLightPreview() {
    HorizonTheme(themeMode = ThemeMode.LIGHT) {
        HorizonMetricsHud(
            metrics = RecorderMetrics(
                captureFps = 58,
                droppedFrames = 2,
                actualBitrateKbps = 12000,
                thermalStatus = 1,
                diskWriteKbPerSec = 1800,
                encoderName = "c2.android.avc.encoder"
            )
        )
    }
}

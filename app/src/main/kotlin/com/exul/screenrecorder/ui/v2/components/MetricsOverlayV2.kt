package com.exul.screenrecorder.ui.v2.components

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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.exul.screenrecorder.recording.RecorderMetrics
import com.exul.screenrecorder.ui.v2.theme.CyberPalette

/**
 * Panel de Telemetría y Métricas en vivo "HUD 2026".
 */
@Composable
fun LiveMetricsHud(
    metrics: RecorderMetrics,
    modifier: Modifier = Modifier,
) {
    AmbientHighlightCard(
        modifier = modifier.fillMaxWidth(),
        accentColor = CyberPalette.ElectricCyan,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = CyberPalette.DarkCyanContainer,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Analytics,
                        contentDescription = null,
                        tint = CyberPalette.ElectricCyan,
                        modifier = Modifier.padding(6.dp)
                    )
                }
                Text(
                    text = "TELEMETRÍA DE RENDIMIENTO EN VIVO",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = CyberPalette.ElectricCyan,
                )
            }

            HorizontalDivider(color = CyberPalette.ElectricCyan.copy(alpha = 0.2f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                HudItem("Encoder HW", metrics.encoderName.ifBlank { "Auto Codec" }, Icons.Outlined.DeveloperBoard)
                HudItem("FPS / Caídas", "${metrics.captureFps} fps  •  ${metrics.droppedFrames} drop", Icons.Outlined.Speed)
            }

            Spacer(Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                HudItem("Bitrate / Disco", "${metrics.actualBitrateKbps} kbps  •  ${metrics.diskWriteKbPerSec} KB/s", Icons.Outlined.Storage)
                val (thermalLabel, thermalColor) = when (metrics.thermalStatus) {
                    0 -> "Normal" to CyberPalette.EmeraldGreen
                    1 -> "Moderado" to CyberPalette.AmberSpark
                    2 -> "Elevado" to CyberPalette.NeonRed
                    else -> "Crítico (${metrics.thermalStatus})" to CyberPalette.NeonRed
                }
                HudItem("Térmico", thermalLabel, Icons.Outlined.Thermostat, valueColor = thermalColor)
            }
        }
    }
}

@Composable
private fun HudItem(
    label: String,
    value: String,
    icon: ImageVector,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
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

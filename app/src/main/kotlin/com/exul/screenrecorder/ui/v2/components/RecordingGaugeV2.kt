package com.exul.screenrecorder.ui.v2.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.exul.screenrecorder.recording.ScreenRecorder
import com.exul.screenrecorder.ui.v2.theme.CyberPalette

/**
 * Medidor y Botón Principal "Hero 2026" para la grabación de pantalla.
 * Incluye anillos concéntricos con pulso neón animado, cronómetro de alta resolución y controles reactivos.
 */
@Composable
fun HeroRecordingGauge(
    recordingState: ScreenRecorder.State,
    countdown: Int,
    enabled: Boolean = true,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onCancelCountdown: () -> Unit,
) {
    val isRecording = recordingState is ScreenRecorder.State.Recording
    val isPaused = (recordingState as? ScreenRecorder.State.Recording)?.paused == true
    val isSaving = recordingState is ScreenRecorder.State.Saving
    val isCountdown = countdown > 0

    // Animaciones de pulso neón
    val transition = rememberInfiniteTransition(label = "hero_pulse")
    val pulseScale1 by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (isRecording && !isPaused) 1.25f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale1"
    )
    val pulseAlpha1 by transition.animateFloat(
        initialValue = 0.5f,
        targetValue = if (isRecording && !isPaused) 0.05f else 0.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha1"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Cronómetro y pill meter
        AnimatedContent(
            targetState = recordingState,
            transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(200)) },
            label = "gauge_time",
        ) { state ->
            when (state) {
                is ScreenRecorder.State.Recording -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = formatElapsed(state.elapsedMs),
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Black,
                            color = if (state.paused) CyberPalette.AmberSpark else MaterialTheme.colorScheme.primary,
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (state.paused) CyberPalette.DarkAmberContainer else MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = if (state.paused) Icons.Default.Pause else Icons.Default.Videocam,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = if (state.paused) CyberPalette.OnAmberContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    text = if (state.paused) "Grabación en Pausa" else "${formatSize(state.sizeBytes)}  •  ${state.bitrateKbps} kbps",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (state.paused) CyberPalette.OnAmberContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                }
                is ScreenRecorder.State.Saving -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Guardando...",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        Text(
                            text = "Finalizando contenedor de video",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                else -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (isCountdown) "Preparando..." else "Listo",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (isCountdown) "Cuenta atrás activa" else "Toca para iniciar la grabación",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Hero Button con Anillos Neón Concéntricos
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(160.dp)
        ) {
            // Anillo 1 Aura Exterior
            if (isRecording && !isPaused) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(pulseScale1)
                        .clip(CircleShape)
                        .background(CyberPalette.NeonRedGlow.copy(alpha = pulseAlpha1))
                )
            }

            // Anillo 2 Borde Ligeramente Más Amplio
            Surface(
                modifier = Modifier.size(136.dp),
                shape = CircleShape,
                color = when {
                    isRecording -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    isCountdown -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                },
                tonalElevation = 2.dp,
            ) { }

            // Botón Central Táctil 2026
            Surface(
                onClick = {
                    when {
                        isSaving -> Unit
                        isCountdown -> onCancelCountdown()
                        isRecording -> onStopRecording()
                        else -> onStartRecording()
                    }
                },
                enabled = enabled && !isSaving,
                modifier = Modifier.size(112.dp),
                shape = CircleShape,
                color = when {
                    isSaving -> MaterialTheme.colorScheme.surfaceVariant
                    isRecording -> CyberPalette.NeonRed
                    isCountdown -> MaterialTheme.colorScheme.secondaryContainer
                    else -> MaterialTheme.colorScheme.primary
                },
                tonalElevation = 10.dp,
                shadowElevation = 16.dp,
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(44.dp),
                            color = MaterialTheme.colorScheme.secondary,
                            strokeWidth = 4.dp
                        )
                    } else {
                        Icon(
                            imageVector = when {
                                isCountdown -> Icons.Default.Close
                                isRecording -> Icons.Default.Stop
                                else -> Icons.Default.RadioButtonChecked
                            },
                            contentDescription = when {
                                isCountdown -> "Cancelar"
                                isRecording -> "Detener"
                                else -> "Grabar"
                            },
                            modifier = Modifier.size(54.dp),
                            tint = when {
                                isRecording -> Color.White
                                isCountdown -> MaterialTheme.colorScheme.onSecondaryContainer
                                else -> MaterialTheme.colorScheme.onPrimary
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun formatElapsed(ms: Long): String {
    val s = ms / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%02d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

private fun formatSize(bytes: Long) = when {
    bytes < 1_024 -> "$bytes B"
    bytes < 1_024 * 1_024 -> "%.1f KB".format(bytes / 1024f)
    else -> "%.1f MB".format(bytes / (1024f * 1024f))
}

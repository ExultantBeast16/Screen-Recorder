package com.exul.screenrecorder.ui.v3.components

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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.exul.screenrecorder.data.ThemeMode
import com.exul.screenrecorder.recording.ScreenRecorder
import com.exul.screenrecorder.ui.v3.theme.HorizonPalette
import com.exul.screenrecorder.ui.v3.theme.HorizonTheme
import com.exul.screenrecorder.ui.v3.theme.LocalHorizonPerformance

/**
 * Medidor Orbital de Grabación "Horizon Gauge 2026".
 * Dispone de anillos concéntricos con física de pulso neón, display cronómetro digital de alta precisión y controles hápticos.
 */
@Composable
fun HorizonStudioGauge(
    recordingState: ScreenRecorder.State,
    countdown: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onCancelCountdown: () -> Unit,
) {
    val perf = LocalHorizonPerformance.current
    val disableHeavy = perf.disableHeavyEffects

    val isRecording = recordingState is ScreenRecorder.State.Recording
    val isPaused = (recordingState as? ScreenRecorder.State.Recording)?.paused == true
    val isSaving = recordingState is ScreenRecorder.State.Saving
    val isCountdown = countdown > 0

    // Animación de halo neón orbital (omitida automáticamente en modo de bajo rendimiento / ahorro de batería)
    val transition = rememberInfiniteTransition(label = "horizon_gauge_pulse")
    val auraScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (isRecording && !isPaused && !disableHeavy) 1.28f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "auraScale"
    )
    val auraAlpha by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = if (isRecording && !isPaused && !disableHeavy) 0.08f else 0.55f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "auraAlpha"
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Display digital de tiempo y píldora de telemetría rápida
        AnimatedContent(
            targetState = recordingState,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
            label = "horizon_time_display",
        ) { state ->
            when (state) {
                is ScreenRecorder.State.Recording -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = formatDurationMs(state.elapsedMs),
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontSize = 48.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Black,
                            ),
                            color = if (state.paused) HorizonPalette.SolarAmber else MaterialTheme.colorScheme.primary,
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (state.paused) HorizonPalette.DarkAmberContainer else MaterialTheme.colorScheme.primaryContainer,
                            tonalElevation = 4.dp,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = if (state.paused) Icons.Default.Pause else Icons.Default.Videocam,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = if (state.paused) HorizonPalette.OnAmberContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    text = if (state.paused) "Grabación en Pausa" else "${formatBytes(state.sizeBytes)}  •  ${state.bitrateKbps} kbps",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (state.paused) HorizonPalette.OnAmberContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                }
                is ScreenRecorder.State.Saving -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Guardando Video...",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        Text(
                            text = "Escribiendo contenedores MP4/WEBM en disco",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                else -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (isCountdown) "Iniciando Estudio..." else "Estudio Listo",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (isCountdown) "Cuenta atrás activa" else "Toca la esfera para iniciar la captura de pantalla",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Esfera Botón Orbital Principal
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(170.dp)
        ) {
            // Anillo Exterior Pulsante
            if (isRecording && !isPaused && !disableHeavy) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(auraScale)
                        .clip(CircleShape)
                        .background(HorizonPalette.PlasmaRedGlow.copy(alpha = auraAlpha))
                )
            }

            // Anillo Intermedio Estructurado
            Surface(
                modifier = Modifier.size(142.dp),
                shape = CircleShape,
                color = when {
                    isRecording -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    isCountdown -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                },
                tonalElevation = 4.dp,
            ) { }

            // Esfera de Activación Central (118.dp)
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
                modifier = Modifier.size(118.dp),
                shape = CircleShape,
                color = when {
                    isSaving -> MaterialTheme.colorScheme.surfaceVariant
                    isRecording -> HorizonPalette.PlasmaRed
                    isCountdown -> MaterialTheme.colorScheme.secondaryContainer
                    else -> MaterialTheme.colorScheme.primary
                },
                tonalElevation = if (disableHeavy) 4.dp else 12.dp,
                shadowElevation = if (disableHeavy) 2.dp else 18.dp,
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(46.dp),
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
                                isCountdown -> "Cancelar cuenta atrás"
                                isRecording -> "Detener grabación de pantalla"
                                else -> "Iniciar grabación de pantalla"
                            },
                            modifier = Modifier.size(56.dp),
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

private fun formatDurationMs(ms: Long): String {
    val secTotal = ms / 1000
    val h = secTotal / 3600
    val m = (secTotal % 3600) / 60
    val s = secTotal % 60
    return if (h > 0) "%02d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

private fun formatBytes(bytes: Long) = when {
    bytes < 1_024 -> "$bytes B"
    bytes < 1_024 * 1_024 -> "%.1f KB".format(bytes / 1024f)
    else -> "%.1f MB".format(bytes / (1024f * 1024f))
}

@Preview(name = "Horizon Studio Gauge Dark", showBackground = true)
@Composable
private fun HorizonStudioGaugeDarkPreview() {
    HorizonTheme(themeMode = ThemeMode.DARK) {
        HorizonStudioGauge(
            recordingState = ScreenRecorder.State.Idle,
            countdown = 0,
            onStartRecording = {},
            onStopRecording = {},
            onCancelCountdown = {}
        )
    }
}

@Preview(name = "Horizon Studio Gauge Light", showBackground = true)
@Composable
private fun HorizonStudioGaugeLightPreview() {
    HorizonTheme(themeMode = ThemeMode.LIGHT) {
        HorizonStudioGauge(
            recordingState = ScreenRecorder.State.Recording(
                elapsedMs = 125000L,
                sizeBytes = 45000000L,
                bitrateKbps = 16000,
                paused = false,
            ),
            countdown = 0,
            onStartRecording = {},
            onStopRecording = {},
            onCancelCountdown = {}
        )
    }
}

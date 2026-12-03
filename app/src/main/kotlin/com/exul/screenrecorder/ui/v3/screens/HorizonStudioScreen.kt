package com.exul.screenrecorder.ui.v3.screens

import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShutterSpeed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.exul.screenrecorder.data.RecordingConfig
import com.exul.screenrecorder.data.RecordingItem
import com.exul.screenrecorder.data.VIDEO_BITRATE_OPTIONS
import com.exul.screenrecorder.recording.ScreenRecorder
import com.exul.screenrecorder.ui.v3.components.HorizonAnimatedBackground
import com.exul.screenrecorder.ui.v3.components.HorizonEmptyState
import com.exul.screenrecorder.ui.v3.components.HorizonGlassCard
import com.exul.screenrecorder.ui.v3.components.HorizonMetricsHud
import com.exul.screenrecorder.ui.v3.components.HorizonStudioGauge
import com.exul.screenrecorder.ui.v3.theme.HorizonPalette
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pantalla Principal "Horizon Studio 2026".
 * Adaptable a teléfonos y tablets/plegables, con microinteracciones táctiles, haptics y swipe gestures.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HorizonStudioScreen(
    config: RecordingConfig,
    recordingState: () -> ScreenRecorder.State,
    countdown: Int,
    recentRecordings: List<RecordingItem>,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onPauseRecording: () -> Unit,
    onResumeRecording: () -> Unit,
    onCancelCountdown: () -> Unit,
    onOpenRecording: (RecordingItem) -> Unit,
    onShareRecording: (RecordingItem) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val hasOverlay = remember(countdown) { Settings.canDrawOverlays(context) }
    val currentState = recordingState()

    val isRecording by remember { derivedStateOf { recordingState() is ScreenRecorder.State.Recording } }
    val isSaving by remember { derivedStateOf { recordingState() is ScreenRecorder.State.Saving } }
    val isPaused by remember { derivedStateOf { (recordingState() as? ScreenRecorder.State.Recording)?.paused == true } }
    val isCountdown = countdown > 0
    val isActive by remember { derivedStateOf { isRecording || isCountdown || isSaving } }

    HorizonAnimatedBackground(
        modifier = modifier.fillMaxSize(),
        isRecording = isRecording,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideScreen = maxWidth >= 600.dp

            if (isWideScreen) {
                // Layout Adaptativo en 2 Columnas para Tablets, Plegables y Horizontal
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    // Columna Izquierda
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .animateContentSize(),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        item {
                            HorizonStatusBanner(
                                recordingState = currentState,
                                onOpenRecording = { path ->
                                    val matched = recentRecordings.firstOrNull {
                                        it.uri.toString() == path || it.uri.path == path || it.id == path
                                    } ?: RecordingItem(
                                        id = path,
                                        uri = if (path.startsWith("content://")) Uri.parse(path) else Uri.fromFile(File(path)),
                                        name = path.substringAfterLast('/'),
                                        sizeBytes = 0L,
                                        dateModifiedMs = System.currentTimeMillis()
                                    )
                                    onOpenRecording(matched)
                                },
                                onShareRecording = { path ->
                                    val matched = recentRecordings.firstOrNull {
                                        it.uri.toString() == path || it.uri.path == path || it.id == path
                                    } ?: RecordingItem(
                                        id = path,
                                        uri = if (path.startsWith("content://")) Uri.parse(path) else Uri.fromFile(File(path)),
                                        name = path.substringAfterLast('/'),
                                        sizeBytes = 0L,
                                        dateModifiedMs = System.currentTimeMillis()
                                    )
                                    onShareRecording(matched)
                                }
                            )
                        }

                        item {
                            HorizonStudioGauge(
                                recordingState = currentState,
                                countdown = countdown,
                                enabled = !isSaving,
                                onStartRecording = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onStartRecording()
                                },
                                onStopRecording = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onStopRecording()
                                },
                                onCancelCountdown = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onCancelCountdown()
                                },
                            )
                        }

                        if (isRecording) {
                            item {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ElevatedButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (isPaused) onResumeRecording() else onPauseRecording()
                                        },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.elevatedButtonColors(
                                            containerColor = if (isPaused) HorizonPalette.DarkAmberContainer else MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = if (isPaused) HorizonPalette.OnAmberContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                                        ),
                                        contentPadding = PaddingValues(horizontal = 26.dp, vertical = 14.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(if (isPaused) "Reanudar" else "Pausar", fontWeight = FontWeight.Bold)
                                    }

                                    FilledTonalButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onStopRecording()
                                        },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = MaterialTheme.colorScheme.errorContainer,
                                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                        ),
                                        contentPadding = PaddingValues(horizontal = 26.dp, vertical = 14.dp),
                                    ) {
                                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Finalizar", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        if (!isActive) {
                            item {
                                HorizonCockpitSummary(
                                    config = config,
                                    onClick = onOpenSettings,
                                )
                            }
                        }
                    }

                    // Columna Derecha
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .animateContentSize(),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        if (config.showMetricsPanel && currentState is ScreenRecorder.State.Recording) {
                            item {
                                HorizonMetricsHud(metrics = currentState.metrics)
                            }
                        }

                        if (!isActive) {
                            if (recentRecordings.isNotEmpty()) {
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Folder,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(22.dp)
                                            )
                                            Text(
                                                text = "Grabaciones Recientes",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Text(
                                            text = "${recentRecordings.size} archivos",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                items(recentRecordings, key = { it.id }) { item ->
                                    SwipeableRecordingItem(
                                        item = item,
                                        onOpen = { onOpenRecording(item) },
                                        onShare = { onShareRecording(item) }
                                    )
                                }
                            } else {
                                item {
                                    HorizonEmptyState(onStartAction = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onStartRecording()
                                    })
                                }
                            }
                        }
                    }
                }
            } else {
                // Layout Estándar Teléfono
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .animateContentSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    item {
                        HorizonStatusBanner(
                            recordingState = currentState,
                            onOpenRecording = { path ->
                                val matched = recentRecordings.firstOrNull {
                                    it.uri.toString() == path || it.uri.path == path || it.id == path
                                } ?: RecordingItem(
                                    id = path,
                                    uri = if (path.startsWith("content://")) Uri.parse(path) else Uri.fromFile(File(path)),
                                    name = path.substringAfterLast('/'),
                                    sizeBytes = 0L,
                                    dateModifiedMs = System.currentTimeMillis()
                                )
                                onOpenRecording(matched)
                            },
                            onShareRecording = { path ->
                                val matched = recentRecordings.firstOrNull {
                                    it.uri.toString() == path || it.uri.path == path || it.id == path
                                } ?: RecordingItem(
                                    id = path,
                                    uri = if (path.startsWith("content://")) Uri.parse(path) else Uri.fromFile(File(path)),
                                    name = path.substringAfterLast('/'),
                                    sizeBytes = 0L,
                                    dateModifiedMs = System.currentTimeMillis()
                                )
                                onShareRecording(matched)
                            }
                        )
                    }

                    item {
                        HorizonStudioGauge(
                            recordingState = currentState,
                            countdown = countdown,
                            enabled = !isSaving,
                            onStartRecording = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onStartRecording()
                            },
                            onStopRecording = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onStopRecording()
                            },
                            onCancelCountdown = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCancelCountdown()
                            },
                        )
                    }

                    if (isRecording) {
                        item {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ElevatedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (isPaused) onResumeRecording() else onPauseRecording()
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.elevatedButtonColors(
                                        containerColor = if (isPaused) HorizonPalette.DarkAmberContainer else MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = if (isPaused) HorizonPalette.OnAmberContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 26.dp, vertical = 14.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (isPaused) "Reanudar" else "Pausar", fontWeight = FontWeight.Bold)
                                }

                                FilledTonalButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onStopRecording()
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 26.dp, vertical = 14.dp),
                                ) {
                                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Finalizar", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (config.showMetricsPanel && currentState is ScreenRecorder.State.Recording) {
                        item {
                            HorizonMetricsHud(metrics = currentState.metrics)
                        }
                    }

                    if (!isActive) {
                        item {
                            HorizonCockpitSummary(
                                config = config,
                                onClick = onOpenSettings,
                            )
                        }
                    }

                    if (!isActive) {
                        if (recentRecordings.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Folder,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Text(
                                            text = "Grabaciones Recientes",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Text(
                                        text = "${recentRecordings.size} archivos",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            items(recentRecordings, key = { it.id }) { item ->
                                SwipeableRecordingItem(
                                    item = item,
                                    onOpen = { onOpenRecording(item) },
                                    onShare = { onShareRecording(item) }
                                )
                            }
                        } else {
                            item {
                                HorizonEmptyState(onStartAction = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onStartRecording()
                                })
                            }
                        }
                    }

                    item { Spacer(Modifier.height(36.dp)) }
                }
            }

            // Cortina In-App de Cuenta Atrás
            AnimatedVisibility(
                visible = isCountdown && !hasOverlay,
                enter = fadeIn(tween(250)),
                exit = fadeOut(tween(300)),
                modifier = Modifier.fillMaxSize(),
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.88f),
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val scale by animateFloatAsState(
                                targetValue = 1.15f,
                                animationSpec = tween(400, easing = FastOutSlowInEasing),
                                label = "countdown_pulse",
                            )
                            Text(
                                text = countdown.toString(),
                                style = TextStyle(
                                    fontSize = 160.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White,
                                    shadow = Shadow(
                                        color = HorizonPalette.PlasmaRed,
                                        offset = Offset.Zero,
                                        blurRadius = 45f,
                                    ),
                                ),
                                modifier = Modifier.scale(scale),
                            )
                            Spacer(Modifier.height(28.dp))
                            FilledTonalButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onCancelCountdown()
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Cancelar Cuenta Atrás", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableRecordingItem(
    item: RecordingItem,
    onOpen: () -> Unit,
    onShare: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.StartToEnd) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onOpen()
                false
            } else if (value == SwipeToDismissBoxValue.EndToStart) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onShare()
                false
            } else false
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val color = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.primaryContainer
                SwipeToDismissBoxValue.EndToStart -> HorizonPalette.DarkCyanContainer
                else -> Color.Transparent
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(MaterialTheme.shapes.medium)
                    .background(color)
                    .padding(horizontal = 20.dp),
                contentAlignment = if (direction == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                if (direction == SwipeToDismissBoxValue.StartToEnd) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Reproducir", tint = MaterialTheme.colorScheme.onPrimaryContainer)
                } else if (direction == SwipeToDismissBoxValue.EndToStart) {
                    Icon(Icons.Default.Share, contentDescription = "Compartir", tint = HorizonPalette.OnCyanContainer)
                }
            }
        },
        content = {
            HorizonRecordingCard(
                item = item,
                onOpen = onOpen,
                onShare = onShare
            )
        }
    )
}

@Composable
private fun HorizonStatusBanner(
    recordingState: ScreenRecorder.State,
    onOpenRecording: (String) -> Unit,
    onShareRecording: (String) -> Unit,
) {
    when (recordingState) {
        is ScreenRecorder.State.Saved -> {
            HorizonGlassCard(
                modifier = Modifier.fillMaxWidth(),
                glowColor = HorizonPalette.EmeraldPulse,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = HorizonPalette.DarkEmeraldContainer,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = HorizonPalette.EmeraldPulse,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "¡Grabación Guardada!",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = HorizonPalette.EmeraldPulse,
                        )
                        recordingState.notice?.let { notice ->
                            Text(
                                text = notice,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = recordingState.displayName.ifBlank { recordingState.path },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row {
                        IconButton(onClick = { onShareRecording(recordingState.path) }) {
                            Icon(Icons.Default.Share, contentDescription = "Compartir video", tint = HorizonPalette.EmeraldPulse)
                        }
                        IconButton(onClick = { onOpenRecording(recordingState.path) }) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Reproducir video", tint = HorizonPalette.EmeraldPulse)
                        }
                    }
                }
            }
        }
        is ScreenRecorder.State.Saving -> {
            HorizonGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 3.dp,
                    )
                    Column {
                        Text(
                            text = "Escribiendo archivo de video...",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Guardando pistas multimedia y cerrando archivo",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        is ScreenRecorder.State.Error -> {
            HorizonGlassCard(
                modifier = Modifier.fillMaxWidth(),
                glowColor = MaterialTheme.colorScheme.error,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(
                        Icons.Default.Error,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(28.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Error en la Captura",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = recordingState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        else -> Unit
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HorizonCockpitSummary(
    config: RecordingConfig,
    onClick: () -> Unit,
) {
    val bitrateLabel = when {
        config.videoBitrateKbps <= 0 -> "Bitrate Automático"
        else -> VIDEO_BITRATE_OPTIONS.firstOrNull { it.first == config.videoBitrateKbps }?.second
            ?: "${config.videoBitrateKbps / 1_000} Mbps"
    }

    HorizonGlassCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Default.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Cockpit del Estudio",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Configurar",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CockpitBadge(config.resolution.label, Icons.Default.AspectRatio)
                CockpitBadge("${config.fps} FPS", Icons.Default.ShutterSpeed)
                CockpitBadge(config.videoCodec.label, Icons.Default.Movie)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    text = "Audio: ${config.audioSource.label} (${config.audioCodec.label})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Bitrate: $bitrateLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CockpitBadge(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun HorizonRecordingCard(
    item: RecordingItem,
    onOpen: () -> Unit,
    onShare: () -> Unit,
) {
    HorizonGlassCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpen,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = "Reproducir video",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Column(Modifier.weight(1f)) {
                val metaParts = buildList {
                    add(formatDate(item.dateModifiedMs))
                    if (item.durationMs > 0L) add(formatDuration(item.durationMs))
                    add(formatSize(item.sizeBytes))
                }
                Text(
                    text = metaParts.joinToString("  •  "),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(onClick = onShare) {
                Icon(
                    Icons.Default.Share,
                    contentDescription = "Compartir video",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private fun formatDuration(ms: Long): String {
    val totalSec = ms / 1000L
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

private fun formatSize(bytes: Long) = when {
    bytes < 1_024 -> "$bytes B"
    bytes < 1_024 * 1_024 -> "%.1f KB".format(bytes / 1024f)
    else -> "%.1f MB".format(bytes / (1024f * 1024f))
}

private fun formatDate(ms: Long): String =
    SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(ms))

@androidx.compose.ui.tooling.preview.Preview(name = "Horizon Studio Screen Dark", showBackground = true)
@Composable
private fun HorizonStudioScreenDarkPreview() {
    com.exul.screenrecorder.ui.v3.theme.HorizonTheme(themeMode = com.exul.screenrecorder.data.ThemeMode.DARK) {
        HorizonStudioScreen(
            config = RecordingConfig(),
            recordingState = { ScreenRecorder.State.Idle },
            countdown = 0,
            recentRecordings = emptyList(),
            onStartRecording = {},
            onStopRecording = {},
            onPauseRecording = {},
            onResumeRecording = {},
            onCancelCountdown = {},
            onOpenRecording = {},
            onShareRecording = {},
            onOpenSettings = {}
        )
    }
}

@androidx.compose.ui.tooling.preview.Preview(name = "Horizon Studio Screen Light", showBackground = true)
@Composable
private fun HorizonStudioScreenLightPreview() {
    com.exul.screenrecorder.ui.v3.theme.HorizonTheme(themeMode = com.exul.screenrecorder.data.ThemeMode.LIGHT) {
        HorizonStudioScreen(
            config = RecordingConfig(),
            recordingState = { ScreenRecorder.State.Idle },
            countdown = 0,
            recentRecordings = emptyList(),
            onStartRecording = {},
            onStopRecording = {},
            onPauseRecording = {},
            onResumeRecording = {},
            onCancelCountdown = {},
            onOpenRecording = {},
            onShareRecording = {},
            onOpenSettings = {}
        )
    }
}

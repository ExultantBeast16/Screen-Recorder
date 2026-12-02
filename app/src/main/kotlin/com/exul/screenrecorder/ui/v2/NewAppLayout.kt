package com.exul.screenrecorder.ui.v2

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.exul.screenrecorder.Screen
import com.exul.screenrecorder.codec.CodecProbeState
import com.exul.screenrecorder.data.RecordingConfig
import com.exul.screenrecorder.data.RecordingItem
import com.exul.screenrecorder.recording.ScreenRecorder
import com.exul.screenrecorder.ui.v2.screens.HardwareDiagnosticScreen
import com.exul.screenrecorder.ui.v2.screens.SettingsHubScreen
import com.exul.screenrecorder.ui.v2.screens.StudioScreen
import com.exul.screenrecorder.ui.v2.theme.CyberPalette
import com.exul.screenrecorder.ui.v2.theme.NewAppTheme

sealed class NavDeckDestination(val screen: Screen, val label: String, val icon: ImageVector) {
    object Studio : NavDeckDestination(Screen.MAIN, "Studio", Icons.Default.RadioButtonChecked)
    object SettingsHub : NavDeckDestination(Screen.SETTINGS, "Ajustes", Icons.Default.Settings)
    object Hardware : NavDeckDestination(Screen.COMPATIBILITY, "Motor HW", Icons.Default.Memory)
}

val NAV_DESTINATIONS = listOf(
    NavDeckDestination.Studio,
    NavDeckDestination.SettingsHub,
    NavDeckDestination.Hardware,
)

/**
 * Layout principal "App UI 2026" con barra de navegación Deck futurista y contenedor fluído.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewAppLayout(
    config: RecordingConfig,
    recordingState: () -> ScreenRecorder.State,
    countdown: Int,
    currentScreen: Screen,
    codecProbeState: CodecProbeState,
    lastCompatReport: String?,
    recentRecordings: List<RecordingItem>,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onPauseRecording: () -> Unit,
    onResumeRecording: () -> Unit,
    onCancelCountdown: () -> Unit,
    onOpenRecording: (RecordingItem) -> Unit,
    onShareRecording: (RecordingItem) -> Unit,
    onConfigChange: (RecordingConfig.() -> RecordingConfig) -> Unit,
    onRefreshCompatReport: () -> Unit,
    onNavigateTo: (Screen) -> Unit,
) {
    NewAppTheme(themeMode = config.themeMode) {
        val currentState = recordingState()
        val isRecording by remember { derivedStateOf { recordingState() is ScreenRecorder.State.Recording } }
        val isSaving by remember { derivedStateOf { recordingState() is ScreenRecorder.State.Saving } }
        val isCountdown = countdown > 0

        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "SCREEN RECORDER",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Black,
                                letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified
                            )
                            val statusLabel = when {
                                isSaving -> "Guardando video..."
                                isRecording -> "Grabando pantalla"
                                isCountdown -> "Iniciando..."
                                else -> "Pro 2026 Edition"
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (isRecording) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.padding(top = 2.dp)
                            ) {
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isRecording) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    },
                    actions = {
                        if (currentScreen != Screen.COMPATIBILITY) {
                            FilledTonalIconButton(
                                onClick = { onNavigateTo(Screen.COMPATIBILITY) },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                            ) {
                                Icon(Icons.Default.Info, contentDescription = "Diagnóstico HW")
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    )
                )
            },
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 8.dp,
                ) {
                    NAV_DESTINATIONS.forEach { dest ->
                        val selected = currentScreen == dest.screen
                        NavigationBarItem(
                            selected = selected,
                            onClick = { onNavigateTo(dest.screen) },
                            icon = {
                                Icon(
                                    imageVector = dest.icon,
                                    contentDescription = dest.label,
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = dest.label,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = if (dest.screen == Screen.MAIN && isRecording) CyberPalette.DarkRedContainer else MaterialTheme.colorScheme.primaryContainer,
                                selectedIconColor = if (dest.screen == Screen.MAIN && isRecording) CyberPalette.NeonRed else MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                AnimatedContent(
                    targetState = currentScreen,
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                    label = "main_screen_nav",
                ) { screen ->
                    when (screen) {
                        Screen.MAIN -> StudioScreen(
                            config = config,
                            recordingState = { currentState },
                            countdown = countdown,
                            recentRecordings = recentRecordings,
                            onStartRecording = onStartRecording,
                            onStopRecording = onStopRecording,
                            onPauseRecording = onPauseRecording,
                            onResumeRecording = onResumeRecording,
                            onCancelCountdown = onCancelCountdown,
                            onOpenRecording = onOpenRecording,
                            onShareRecording = onShareRecording,
                            onOpenSettings = { onNavigateTo(Screen.SETTINGS) },
                        )
                        Screen.SETTINGS -> SettingsHubScreen(
                            config = config,
                            codecProbeState = codecProbeState,
                            onConfigChange = onConfigChange,
                        )
                        Screen.COMPATIBILITY -> HardwareDiagnosticScreen(
                            lastReport = lastCompatReport,
                            onRefresh = onRefreshCompatReport,
                        )
                    }
                }
            }
        }
    }
}

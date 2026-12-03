package com.exul.screenrecorder.ui.v3

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.exul.screenrecorder.Screen
import com.exul.screenrecorder.codec.CodecProbeState
import com.exul.screenrecorder.data.RecordingConfig
import com.exul.screenrecorder.data.RecordingItem
import com.exul.screenrecorder.data.ThemeMode
import com.exul.screenrecorder.recording.ScreenRecorder
import com.exul.screenrecorder.ui.v3.components.HorizonNavigationDock
import com.exul.screenrecorder.ui.v3.components.HorizonNavigationRail
import com.exul.screenrecorder.ui.v3.screens.HorizonDiagnosticScreen
import com.exul.screenrecorder.ui.v3.screens.HorizonSettingsScreen
import com.exul.screenrecorder.ui.v3.screens.HorizonStudioScreen
import com.exul.screenrecorder.ui.v3.theme.HorizonPalette
import com.exul.screenrecorder.ui.v3.theme.HorizonTheme

/**
 * Layout Principal Adaptativo "Horizon UI 2026".
 * Se adapta fluidamente entre teléfonos (Bottom Navigation Dock) y tablets/plegables (Side Navigation Rail),
 * con comportamiento de desplazamiento TopAppBar y manejo completo de insets Edge-to-Edge.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HorizonAppLayout(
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
    HorizonTheme(themeMode = config.themeMode) {
        val currentState = recordingState()
        val isRecording by remember { derivedStateOf { recordingState() is ScreenRecorder.State.Recording } }
        val isSaving by remember { derivedStateOf { recordingState() is ScreenRecorder.State.Saving } }
        val isCountdown = countdown > 0

        val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideScreen = maxWidth >= 600.dp

            Scaffold(
                modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                contentWindowInsets = WindowInsets.systemBars,
                topBar = {
                    CenterAlignedTopAppBar(
                        scrollBehavior = scrollBehavior,
                        title = {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "SCREEN RECORDER",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                )
                                val statusLabel = when {
                                    isSaving -> "Guardando video..."
                                    isRecording -> "Grabando pantalla"
                                    isCountdown -> "Iniciando..."
                                    else -> "Horizon Edition 2026"
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = if (isRecording) HorizonPalette.DarkPlasmaContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.padding(top = 2.dp)
                                ) {
                                    Text(
                                        text = statusLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isRecording) HorizonPalette.PlasmaRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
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
                    if (!isWideScreen) {
                        HorizonNavigationDock(
                            currentScreen = currentScreen,
                            isRecording = isRecording,
                            onNavigateTo = onNavigateTo,
                        )
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isWideScreen) {
                        HorizonNavigationRail(
                            currentScreen = currentScreen,
                            isRecording = isRecording,
                            onNavigateTo = onNavigateTo,
                        )
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        AnimatedContent(
                            targetState = currentScreen,
                            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                            label = "horizon_main_screen_nav",
                        ) { screen ->
                            when (screen) {
                                Screen.MAIN -> HorizonStudioScreen(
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
                                Screen.SETTINGS -> HorizonSettingsScreen(
                                    config = config,
                                    codecProbeState = codecProbeState,
                                    onConfigChange = onConfigChange,
                                )
                                Screen.COMPATIBILITY -> HorizonDiagnosticScreen(
                                    lastReport = lastCompatReport,
                                    onRefresh = onRefreshCompatReport,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "Horizon Layout Dark", showBackground = true)
@Composable
private fun HorizonAppLayoutDarkPreview() {
    HorizonTheme(themeMode = ThemeMode.DARK) {
        HorizonAppLayout(
            config = RecordingConfig(),
            recordingState = { ScreenRecorder.State.Idle },
            countdown = 0,
            currentScreen = Screen.MAIN,
            codecProbeState = CodecProbeState.Loading,
            lastCompatReport = null,
            recentRecordings = emptyList(),
            onStartRecording = {},
            onStopRecording = {},
            onPauseRecording = {},
            onResumeRecording = {},
            onCancelCountdown = {},
            onOpenRecording = {},
            onShareRecording = {},
            onConfigChange = {},
            onRefreshCompatReport = {},
            onNavigateTo = {}
        )
    }
}

@Preview(name = "Horizon Layout Light", showBackground = true)
@Composable
private fun HorizonAppLayoutLightPreview() {
    HorizonTheme(themeMode = ThemeMode.LIGHT) {
        HorizonAppLayout(
            config = RecordingConfig(),
            recordingState = { ScreenRecorder.State.Idle },
            countdown = 0,
            currentScreen = Screen.SETTINGS,
            codecProbeState = CodecProbeState.Loading,
            lastCompatReport = null,
            recentRecordings = emptyList(),
            onStartRecording = {},
            onStopRecording = {},
            onPauseRecording = {},
            onResumeRecording = {},
            onCancelCountdown = {},
            onOpenRecording = {},
            onShareRecording = {},
            onConfigChange = {},
            onRefreshCompatReport = {},
            onNavigateTo = {}
        )
    }
}

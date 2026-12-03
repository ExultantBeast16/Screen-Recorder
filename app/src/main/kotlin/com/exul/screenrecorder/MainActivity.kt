package com.exul.screenrecorder

import android.Manifest
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.exul.screenrecorder.data.AudioSourceOption
import com.exul.screenrecorder.recording.ScreenRecorder
import com.exul.screenrecorder.service.PermissionCoordinator
import com.exul.screenrecorder.service.RecordingService
import com.exul.screenrecorder.ui.v3.HorizonAppLayout

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()
    private val permissionCoordinator by lazy { PermissionCoordinator(this) }
    private var isRecordingFlow = false

    // ── Sequential Permission Launchers ───────────────────────────────────────

    private val audioPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (isRecordingFlow) {
            if (granted) proceedRecordingFlow()
            else {
                isRecordingFlow = false
                Toast.makeText(this, "Se necesita permiso de micrófono para grabar audio", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        if (isRecordingFlow) proceedRecordingFlow()
    }

    private val overlayPermLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (isRecordingFlow) proceedRecordingFlow()
    }

    // ── MediaProjection ───────────────────────────────────────────────────────

    private val projLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            vm.initiateRecording(result.resultCode, result.data!!)
        } else {
            Toast.makeText(this, "Permiso de captura denegado", Toast.LENGTH_SHORT).show()
        }
    }

    // ── Lifecycle ─────────────────────────────────────────────────────────────

    override fun onResume() {
        super.onResume()
        vm.checkStaleRecording()
        if (vm.recordingState.value is ScreenRecorder.State.Recording || vm.countdown.value > 0) {
            vm.startHeartbeatMonitor()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        checkNotificationPermission()

        setContent {
            val config by vm.config.collectAsStateWithLifecycle()
            val recordingState by vm.recordingState.collectAsStateWithLifecycle()
            val countdown by vm.countdown.collectAsStateWithLifecycle()
            val currentScreen by vm.currentScreen.collectAsStateWithLifecycle()
            val codecProbeState by vm.codecProbeState.collectAsStateWithLifecycle()
            val recentRecordings by vm.recentRecordings.collectAsStateWithLifecycle()
            val lastReport by vm.lastCompatReport.collectAsStateWithLifecycle()

            LaunchedEffect(recordingState) {
                val state = recordingState
                if (state is ScreenRecorder.State.Error) {
                    Toast.makeText(
                        this@MainActivity,
                        "Error en la grabación: ${state.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }

            BackHandler(enabled = currentScreen != Screen.MAIN) {
                vm.navigateBack()
            }

            HorizonAppLayout(
                config = config,
                recordingState = { recordingState },
                countdown = countdown,
                currentScreen = currentScreen,
                codecProbeState = codecProbeState,
                lastCompatReport = lastReport,
                recentRecordings = recentRecordings,
                onStartRecording = { checkAndRecord() },
                onStopRecording = { vm.stopRecording() },
                onPauseRecording = { vm.pauseRecording() },
                onResumeRecording = { vm.resumeRecording() },
                onCancelCountdown = { vm.cancelCountdown() },
                onOpenRecording = { item -> vm.openRecording(this@MainActivity, item) },
                onShareRecording = { item -> vm.shareRecording(this@MainActivity, item) },
                onConfigChange = { vm.updateConfig(it) },
                onRefreshCompatReport = { vm.refreshCompatReport() },
                onNavigateTo = { screen -> vm.setScreen(screen) },
            )
        }
    }

    override fun onStart() {
        super.onStart()
        if (!RecordingService.isRecordingActive(this)) {
            vm.showIdleNotification()
        }
    }

    override fun onStop() {
        super.onStop()
        if (!RecordingService.isRecordingActive(this)) {
            vm.showIdleNotification()
        }
    }

    // ── Sequential Permission flow ───────────────────────────────────────────

    private fun checkAndRecord() {
        isRecordingFlow = true
        proceedRecordingFlow()
    }

    private fun proceedRecordingFlow() {
        if (!isRecordingFlow) return
        val needsAudio = vm.config.value.audioSource != AudioSourceOption.NONE

        when {
            needsAudio && !permissionCoordinator.hasAudioPermission() -> {
                audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
            !permissionCoordinator.hasNotificationPermission() -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    checkOverlayOrProject()
                }
            }
            else -> {
                checkOverlayOrProject()
            }
        }
    }

    private fun checkOverlayOrProject() {
        if (!isRecordingFlow) return

        if (permissionCoordinator.needsOverlayPermission(vm.config.value.countdownSec)) {
            Toast.makeText(this, "Permite mostrar sobre otras apps para ver la cuenta regresiva", Toast.LENGTH_LONG).show()
            overlayPermLauncher.launch(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        } else {
            isRecordingFlow = false
            requestProjection()
        }
    }

    private fun requestProjection() {
        val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projLauncher.launch(mgr.createScreenCaptureIntent())
    }

    private fun checkNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !permissionCoordinator.hasNotificationPermission()) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

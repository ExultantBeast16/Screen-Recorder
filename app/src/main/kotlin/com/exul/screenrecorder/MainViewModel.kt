package com.exul.screenrecorder

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.exul.screenrecorder.codec.CodecCapabilitiesProbe
import com.exul.screenrecorder.codec.CodecProbeState
import com.exul.screenrecorder.codec.EncoderSelector
import com.exul.screenrecorder.data.ConfigPreferences
import com.exul.screenrecorder.data.RecentRecordingsRepository
import com.exul.screenrecorder.data.RecordingConfig
import com.exul.screenrecorder.data.RecordingItem
import com.exul.screenrecorder.recording.RecorderMetrics
import com.exul.screenrecorder.recording.ScreenRecorder
import com.exul.screenrecorder.service.RecordingService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

enum class Screen { MAIN, SETTINGS, COMPATIBILITY }

/**
 * ViewModel principal que gestiona el estado UI de la aplicación, la navegación liviana por enum `Screen` y la configuración del usuario.
 * Sincroniza el estado del servicio en el proceso `:recorder` mediante broadcasts multiproceso, actualiza métricas y gestiona las grabaciones recientes.
 */
class MainViewModel(
    app: Application,
    private val savedStateHandle: SavedStateHandle,
) : AndroidViewModel(app) {

    // ── Config (DataStore) & Repositories ─────────────────────────────────────

    private val prefs = ConfigPreferences(app)
    private val recentRecordingsRepo = RecentRecordingsRepository(app)

    private val _config = MutableStateFlow(RecordingConfig())
    val config: StateFlow<RecordingConfig> = _config.asStateFlow()

    // ── Codec availability (via CodecCapabilitiesProbe) ───────────────────────

    private val _codecProbeState = MutableStateFlow<CodecProbeState>(CodecProbeState.Loading)
    val codecProbeState: StateFlow<CodecProbeState> = _codecProbeState.asStateFlow()

    private val _lastCompatReport = MutableStateFlow<String?>(EncoderSelector.getLastReportText(app))
    val lastCompatReport: StateFlow<String?> = _lastCompatReport.asStateFlow()

    // ── Countdown & Recording state (vía Broadcast desde :recorder) ───────────

    private val _countdown = MutableStateFlow(0)
    val countdown: StateFlow<Int> = _countdown.asStateFlow()

    private val _recordingState = MutableStateFlow<ScreenRecorder.State>(ScreenRecorder.State.Idle)
    val recordingState: StateFlow<ScreenRecorder.State> = _recordingState.asStateFlow()

    private val _recentRecordings = MutableStateFlow<List<RecordingItem>>(emptyList())
    val recentRecordings: StateFlow<List<RecordingItem>> = _recentRecordings.asStateFlow()

    // ── Navigation ────────────────────────────────────────────────────────────

    private val _currentScreenName = savedStateHandle.getStateFlow(KEY_CURRENT_SCREEN, Screen.MAIN.name)
    val currentScreen: StateFlow<Screen> = _currentScreenName
        .map { name -> runCatching { Screen.valueOf(name) }.getOrDefault(Screen.MAIN) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, Screen.MAIN)

    // ── Broadcast receiver para :recorder ─────────────────────────────────────

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != RecordingService.ACTION_STATE_BROADCAST) return
            if (intent.hasExtra(RecordingService.EXTRA_COUNTDOWN)) {
                _countdown.value = intent.getIntExtra(RecordingService.EXTRA_COUNTDOWN, 0)
                if (_countdown.value > 0) startHeartbeatMonitor()
                return
            }
            when (intent.getStringExtra(RecordingService.EXTRA_STATE_KIND)) {
                RecordingService.STATE_RECORDING -> {
                    val metrics = RecorderMetrics(
                        captureFps = intent.getIntExtra(RecordingService.EXTRA_METRIC_FPS, 0),
                        droppedFrames = intent.getIntExtra(RecordingService.EXTRA_METRIC_DROPPED, 0),
                        actualBitrateKbps = intent.getIntExtra(RecordingService.EXTRA_METRIC_BITRATE, 0),
                        thermalStatus = intent.getIntExtra(RecordingService.EXTRA_METRIC_THERMAL, 0),
                        diskWriteKbPerSec = intent.getIntExtra(RecordingService.EXTRA_METRIC_DISK, 0),
                        encoderName = intent.getStringExtra(RecordingService.EXTRA_METRIC_ENCODER).orEmpty(),
                    )
                    _recordingState.value = ScreenRecorder.State.Recording(
                        elapsedMs = intent.getLongExtra(RecordingService.EXTRA_ELAPSED_MS, 0L),
                        sizeBytes = intent.getLongExtra(RecordingService.EXTRA_SIZE_BYTES, 0L),
                        bitrateKbps = intent.getIntExtra(RecordingService.EXTRA_BITRATE_KBPS, 0),
                        paused = intent.getBooleanExtra(RecordingService.EXTRA_PAUSED, false),
                        metrics = metrics,
                    )
                    startHeartbeatMonitor()
                }
                RecordingService.STATE_SAVING -> {
                    _recordingState.value = ScreenRecorder.State.Saving
                }
                RecordingService.STATE_IDLE -> _recordingState.value = ScreenRecorder.State.Idle
                RecordingService.STATE_SAVED -> {
                    val path = intent.getStringExtra(RecordingService.EXTRA_SAVED_PATH).orEmpty()
                    val displayName = intent.getStringExtra(RecordingService.EXTRA_SAVED_NAME).orEmpty()
                    val notice = intent.getStringExtra(RecordingService.EXTRA_NOTICE)
                    _recordingState.value = ScreenRecorder.State.Saved(path, displayName, notice)
                }
                RecordingService.STATE_ERROR -> {
                    val msg = intent.getStringExtra(RecordingService.EXTRA_ERROR_MSG) ?: "Error"
                    _recordingState.value = ScreenRecorder.State.Error(msg)
                }
            }
        }
    }

    private val compatReportReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshCompatReport()
        }
    }

    fun refreshCompatReport() {
        _lastCompatReport.value = EncoderSelector.getLastReportText(getApplication())
    }

    private var heartbeatJob: Job? = null

    fun checkStaleRecording() {
        if (!RecordingService.isRecordingActive(getApplication())) {
            if (_recordingState.value is ScreenRecorder.State.Recording || _countdown.value > 0) {
                _recordingState.value = ScreenRecorder.State.Idle
                _countdown.value = 0
            }
        }
    }

    fun startHeartbeatMonitor() {
        if (heartbeatJob?.isActive == true) return
        heartbeatJob = viewModelScope.launch {
            while (isActive) {
                delay(3000L)
                if (_recordingState.value is ScreenRecorder.State.Recording || _countdown.value > 0) {
                    checkStaleRecording()
                } else {
                    break
                }
            }
        }
    }

    init {
        viewModelScope.launch {
            _codecProbeState.value = CodecProbeState.Success(CodecCapabilitiesProbe.probe())
        }
        if (!savedStateHandle.contains(KEY_CURRENT_SCREEN)) {
            val isCompat = savedStateHandle.get<Boolean>(KEY_SHOW_COMPATIBILITY) == true
            val isSettings = savedStateHandle.get<Boolean>(KEY_SHOW_SETTINGS) == true
            savedStateHandle[KEY_CURRENT_SCREEN] = when {
                isCompat   -> Screen.COMPATIBILITY.name
                isSettings -> Screen.SETTINGS.name
                else       -> Screen.MAIN.name
            }
        }
        if (!RecordingService.isRecordingActive(app)) {
            _recordingState.value = ScreenRecorder.State.Idle
            _countdown.value = 0
        }
        ContextCompat.registerReceiver(
            app,
            stateReceiver,
            IntentFilter(RecordingService.ACTION_STATE_BROADCAST),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        ContextCompat.registerReceiver(
            app,
            compatReportReceiver,
            IntentFilter(EncoderSelector.ACTION_COMPAT_REPORT_UPDATED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        viewModelScope.launch {
            prefs.configFlow.collect { _config.value = it }
        }
        viewModelScope.launch {
            _config.map { it.outputDirPath }.distinctUntilChanged().collect {
                refreshRecent()
            }
        }
        viewModelScope.launch {
            recordingState.collect { state ->
                if (state is ScreenRecorder.State.Saved ||
                    state is ScreenRecorder.State.Idle) refreshRecent()
            }
        }
        refreshRecent()
    }

    // ── Config ────────────────────────────────────────────────────────────────

    fun updateConfig(block: RecordingConfig.() -> RecordingConfig) {
        viewModelScope.launch {
            val updated = _config.value.block()
            _config.value = updated
            prefs.save(updated)
        }
    }

    // ── Recording control ─────────────────────────────────────────────────────

    fun initiateRecording(resultCode: Int, data: Intent) {
        val ctx = getApplication<Application>()
        ctx.startForegroundService(RecordingService.startIntent(ctx, resultCode, data, _config.value))
    }

    fun cancelCountdown() { stopRecording() }

    fun stopRecording() {
        val ctx = getApplication<Application>()
        ctx.startService(RecordingService.stopIntent(ctx))
    }

    fun pauseRecording() {
        val ctx = getApplication<Application>()
        ctx.startService(RecordingService.pauseIntent(ctx))
    }

    fun resumeRecording() {
        val ctx = getApplication<Application>()
        ctx.startService(RecordingService.resumeIntent(ctx))
    }

    fun showIdleNotification() {
        RecordingService.showIdleNotification(getApplication())
    }

    // ── Grabaciones recientes ─────────────────────────────────────────────────

    private fun refreshRecent() {
        viewModelScope.launch {
            val items = recentRecordingsRepo.getRecentRecordings(_config.value.outputDirPath)
            _recentRecordings.value = items
        }
    }

    private fun shareableUriFor(context: Context, item: RecordingItem) =
        if (item.uri.scheme == "file") {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                File(item.uri.path!!),
            )
        } else {
            item.uri
        }

    fun openRecording(context: Context, item: RecordingItem) {
        runCatching {
            val uri = shareableUriFor(context, item)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, item.mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, "No se pudo abrir el archivo de vídeo", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareRecording(context: Context, item: RecordingItem) {
        runCatching {
            val uri = shareableUriFor(context, item)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = item.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Compartir grabación"))
        }.onFailure {
            Toast.makeText(context, "No se pudo compartir el archivo de vídeo", Toast.LENGTH_SHORT).show()
        }
    }

    // ── Navigation ────────────────────────────────────────────────────────────

    fun setScreen(screen: Screen) {
        savedStateHandle[KEY_CURRENT_SCREEN] = screen.name
    }

    fun openSettings()       { setScreen(Screen.SETTINGS) }
    fun openCompatibility()  { setScreen(Screen.COMPATIBILITY) }

    fun navigateBack() {
        when (currentScreen.value) {
            Screen.COMPATIBILITY -> setScreen(Screen.SETTINGS)
            Screen.SETTINGS      -> setScreen(Screen.MAIN)
            Screen.MAIN          -> Unit
        }
    }

    override fun onCleared() {
        super.onCleared()
        runCatching { getApplication<Application>().unregisterReceiver(stateReceiver) }
        runCatching { getApplication<Application>().unregisterReceiver(compatReportReceiver) }
    }

    companion object {
        private const val KEY_CURRENT_SCREEN = "current_screen"
        private const val KEY_SHOW_SETTINGS = "show_settings"
        private const val KEY_SHOW_COMPATIBILITY = "show_compatibility"
    }
}

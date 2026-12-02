package com.exul.screenrecorder.service

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.service.quicksettings.TileService
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.exul.screenrecorder.MainActivity
import com.exul.screenrecorder.ProjectionRequestActivity
import com.exul.screenrecorder.R
import com.exul.screenrecorder.data.RecordingConfig
import com.exul.screenrecorder.recording.RecorderMetrics
import com.exul.screenrecorder.recording.ScreenRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/**
 * Foreground Service persistente que ejecuta la grabación en el proceso aislado `:recorder` para resistir cierres de UI por parte del sistema.
 * Administra la notificación con controles de pausa/detener, sincroniza el estado IPC vía broadcasts y mantiene el archivo de latido cardíaco `rec.lock`.
 */
class RecordingService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    private var recorder: ScreenRecorder? = null
    private var activeProjection: MediaProjection? = null
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var countdownJob: Job? = null
    private var observerJob: Job? = null
    private var batteryRegistered = false

    // ── Countdown overlay ─────────────────────────────────────────────────────

    private var overlayView: TextView? = null
    private val overlayHandler = android.os.Handler(android.os.Looper.getMainLooper())

    // ── Battery & screen-off receiver ─────────────────────────────────────────

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            if (!isRecordingActive(this@RecordingService)) return
            val cfg = recorder?.config ?: return
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    if (cfg.stopOnScreenOff) stopRecording()
                }
                Intent.ACTION_BATTERY_CHANGED -> {
                    if (!cfg.stopOnLowBattery) return
                    val level = intent.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100)
                    if (scale <= 0 || level < 0) return
                    if (level * 100 / scale < cfg.lowBatteryThreshold) stopRecording()
                }
            }
        }
    }

    // ── Lifecycle ─────────────────────────────────────────────────────────────

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP   -> stopRecording()
            ACTION_PAUSE  -> { recorder?.pause();  updateRecNotification(paused = true)  }
            ACTION_RESUME -> { recorder?.resume(); updateRecNotification(paused = false) }
            ACTION_START  -> handleStart(intent)
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Finalizar el muxer de forma segura para no perder el índice del MP4
        if (isRecordingActive(this) || recorder != null) {
            stopRecording()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        super.onDestroy()
        countdownJob?.cancel()
        observerJob?.cancel()
        setLockFile(this, false)
        hideCountdownOverlay()
        requestTileRefresh()
        recorder?.stop()
        scope.cancel()
        unregisterBattery()
    }

    // ── Start ─────────────────────────────────────────────────────────────────

    private fun handleStart(intent: Intent) {
        countdownJob?.cancel()
        observerJob?.cancel()
        cancelIdleNotification(this)

        // Obligatorio antes de getMediaProjection (Android 14+)
        startForeground(
            NOTIF_REC_ID,
            buildRecNotification(paused = false),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
        )

        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_DATA)
        }
        val config = RecordingConfig.fromJson(intent.getStringExtra(EXTRA_CONFIG_JSON))

        if (data == null || resultCode != Activity.RESULT_OK) {
            broadcastState(STATE_ERROR, errorMsg = "Permiso de captura denegado")
            doCleanup(); return
        }

        val projection = (getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager)
            .getMediaProjection(resultCode, data)
            ?: run {
                broadcastState(STATE_ERROR, errorMsg = "No se pudo obtener MediaProjection")
                doCleanup(); return
            }
        activeProjection = projection

        setLockFile(this, true)
        requestTileRefresh()

        countdownJob = scope.launch {
            val sec = config.countdownSec
            if (sec > 0) {
                showCountdownOverlay(sec)
                for (i in sec downTo 1) {
                    broadcastCountdown(i)
                    updateCountdownOverlay(i)
                    delay(1_000L)
                }
                hideCountdownOverlay()
            }
            broadcastCountdown(0)

            val metrics = resources.displayMetrics
            recorder = ScreenRecorder(
                context      = applicationContext,
                config       = config,
                projection   = projection,
                screenWidth  = metrics.widthPixels,
                screenHeight = metrics.heightPixels,
                screenDpi    = metrics.densityDpi,
            )

            var lastNotifiedPaused: Boolean? = null
            observerJob = scope.launch {
                recorder!!.state.collect { state ->
                    when (state) {
                        is ScreenRecorder.State.Recording -> {
                            if (lastNotifiedPaused != state.paused) {
                                lastNotifiedPaused = state.paused
                                updateRecNotification(paused = state.paused)
                            }
                            broadcastState(
                                kind = STATE_RECORDING,
                                elapsedMs = state.elapsedMs,
                                sizeBytes = state.sizeBytes,
                                bitrateKbps = state.bitrateKbps,
                                paused = state.paused,
                                metrics = state.metrics,
                            )
                        }
                        is ScreenRecorder.State.Saving -> {
                            updateNotificationSaving()
                            broadcastState(STATE_SAVING)
                        }
                        is ScreenRecorder.State.Idle -> {
                            broadcastState(STATE_IDLE)
                        }
                        is ScreenRecorder.State.Saved -> {
                            showSavedNotification(state.path, state.displayName)
                            broadcastState(
                                kind = STATE_SAVED,
                                savedPath = state.path,
                                savedName = state.displayName,
                                notice = state.notice,
                            )
                            doCleanup()
                        }
                        is ScreenRecorder.State.Error -> {
                            showErrorNotification(state.message)
                            broadcastState(STATE_ERROR, errorMsg = state.message)
                            doCleanup()
                        }
                    }
                }
            }

            recorder!!.start()

            registerReceiver(batteryReceiver, IntentFilter().apply {
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(Intent.ACTION_SCREEN_OFF)
            })
            batteryRegistered = true
        }
    }

    // ── Stop / Pause / Resume ─────────────────────────────────────────────────

    private fun stopRecording() {
        setLockFile(this, false)
        requestTileRefresh()

        if (countdownJob?.isActive == true && recorder == null) {
            countdownJob?.cancel()
            broadcastCountdown(0)
            broadcastState(STATE_IDLE)
            hideCountdownOverlay()
            runCatching { activeProjection?.stop() }
            activeProjection = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            NotificationManagerCompat.from(this).cancel(NOTIF_REC_ID)
            stopSelf()
            return
        }

        updateNotificationSaving()
        recorder?.stop()
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun updateNotificationSaving() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val notif = NotificationCompat.Builder(this, CHANNEL_REC)
            .setContentTitle("Screen Recorder")
            .setContentText("Guardando grabación…")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
        runCatching {
            NotificationManagerCompat.from(this).notify(NOTIF_REC_ID, notif)
        }
    }

    // ── Broadcast hacia el proceso principal ──────────────────────────────────

    private fun broadcastCountdown(sec: Int) {
        touchLockFile(this)
        sendBroadcast(Intent(ACTION_STATE_BROADCAST).apply {
            setPackage(packageName)
            putExtra(EXTRA_COUNTDOWN, sec)
        })
    }

    private fun broadcastState(
        kind: String,
        elapsedMs: Long = 0L,
        sizeBytes: Long = 0L,
        bitrateKbps: Int = 0,
        paused: Boolean = false,
        savedPath: String? = null,
        savedName: String? = null,
        notice: String? = null,
        errorMsg: String? = null,
        metrics: RecorderMetrics? = null,
    ) {
        if (kind == STATE_RECORDING) {
            touchLockFile(this)
        }
        sendBroadcast(Intent(ACTION_STATE_BROADCAST).apply {
            setPackage(packageName)
            putExtra(EXTRA_STATE_KIND, kind)
            putExtra(EXTRA_ELAPSED_MS, elapsedMs)
            putExtra(EXTRA_SIZE_BYTES, sizeBytes)
            putExtra(EXTRA_BITRATE_KBPS, bitrateKbps)
            putExtra(EXTRA_PAUSED, paused)
            savedPath?.let { putExtra(EXTRA_SAVED_PATH, it) }
            savedName?.let { putExtra(EXTRA_SAVED_NAME, it) }
            notice?.let { putExtra(EXTRA_NOTICE, it) }
            errorMsg?.let { putExtra(EXTRA_ERROR_MSG, it) }
            metrics?.let {
                putExtra(EXTRA_METRIC_FPS, it.captureFps)
                putExtra(EXTRA_METRIC_DROPPED, it.droppedFrames)
                putExtra(EXTRA_METRIC_BITRATE, it.actualBitrateKbps)
                putExtra(EXTRA_METRIC_THERMAL, it.thermalStatus)
                putExtra(EXTRA_METRIC_DISK, it.diskWriteKbPerSec)
                putExtra(EXTRA_METRIC_ENCODER, it.encoderName)
            }
        })
    }

    // ── Countdown overlay (mínimo y estático, sin fondo oscuro) ───────────────

    private fun showCountdownOverlay(seconds: Int) {
        if (!Settings.canDrawOverlays(this)) return
        overlayHandler.post {
            val wm = getSystemService(WINDOW_SERVICE) as WindowManager
            overlayView?.let { old -> runCatching { wm.removeView(old) } }
            val tv = TextView(this).apply {
                text = seconds.toString()
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 150f)
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setShadowLayer(20f, 0f, 0f, Color.BLACK)
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            )
            runCatching { wm.addView(tv, params); overlayView = tv }
        }
    }

    private fun updateCountdownOverlay(seconds: Int) {
        overlayHandler.post { overlayView?.text = seconds.toString() }
    }

    private fun hideCountdownOverlay() {
        overlayHandler.post {
            overlayView?.let { view ->
                val wm = getSystemService(WINDOW_SERVICE) as WindowManager
                runCatching { wm.removeView(view) }
                overlayView = null
            }
        }
    }

    // ── Cleanup ───────────────────────────────────────────────────────────────

    private fun doCleanup() {
        setLockFile(this, false)
        activeProjection = null
        recorder = null
        hideCountdownOverlay()
        requestTileRefresh()
        unregisterBattery()
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        NotificationManagerCompat.from(this).cancel(NOTIF_REC_ID)
        stopSelf()
    }

    private fun requestTileRefresh() {
        runCatching {
            TileService.requestListeningState(
                this,
                ComponentName(this, RecordingTileService::class.java),
            )
        }
    }

    private fun unregisterBattery() {
        if (batteryRegistered) {
            runCatching { unregisterReceiver(batteryReceiver) }
            batteryRegistered = false
        }
    }

    // ── Notificación de grabación (Foreground) ────────────────────────────────

    private fun buildRecNotification(paused: Boolean): Notification {
        val openPi = mainActivityPendingIntent(this, 0)

        val pauseResumePi = PendingIntent.getService(this, 1,
            Intent(this, RecordingService::class.java).apply {
                action = if (paused) ACTION_RESUME else ACTION_PAUSE
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        val stopPi = PendingIntent.getService(this, 2,
            Intent(this, RecordingService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        return NotificationCompat.Builder(this, CHANNEL_REC)
            .setContentTitle(
                if (paused) getString(R.string.notif_paused)
                else        getString(R.string.notif_recording)
            )
            .setContentText(
                if (paused) getString(R.string.notif_paused_hint)
                else        getString(R.string.notif_recording_hint)
            )
            .setSmallIcon(
                if (paused) android.R.drawable.ic_media_pause
                else        android.R.drawable.ic_media_play
            )
            .setContentIntent(openPi)
            .addAction(
                if (paused) android.R.drawable.ic_media_play
                else        android.R.drawable.ic_media_pause,
                if (paused) getString(R.string.notif_resume)
                else        getString(R.string.notif_pause),
                pauseResumePi
            )
            .addAction(android.R.drawable.ic_delete,
                getString(R.string.notif_stop), stopPi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setShowWhen(!paused)
            .setUsesChronometer(!paused)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun updateRecNotification(paused: Boolean) {
        notifyIfPermitted(this, NOTIF_REC_ID, buildRecNotification(paused))
    }

    // ── Notificación de guardado ──────────────────────────────────────────────

    private fun showSavedNotification(pathOrUri: String, displayNameParam: String? = null) {
        val uri: Uri? = if (pathOrUri.startsWith("content://")) {
            Uri.parse(pathOrUri)
        } else {
            runCatching {
                FileProvider.getUriForFile(this, "$packageName.provider", File(pathOrUri))
            }.getOrNull()
        }

        val displayName = displayNameParam ?: if (pathOrUri.startsWith("content://")) {
            getString(R.string.notif_saved_ready)
        } else {
            File(pathOrUri).name
        }

        val openPi = if (uri != null) {
            PendingIntent.getActivity(this, 20,
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "video/*")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        } else {
            mainActivityPendingIntent(this, 20)
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_SAVED)
            .setContentTitle(getString(R.string.notif_saved_title))
            .setContentText(displayName)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentIntent(openPi)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)

        if (uri != null) {
            val sharePi = PendingIntent.getActivity(this, 21,
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = "video/*"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    },
                    getString(R.string.notif_share)
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

            builder
                .addAction(android.R.drawable.ic_media_play,
                    getString(R.string.notif_open), openPi)
                .addAction(android.R.drawable.ic_menu_share,
                    getString(R.string.notif_share), sharePi)
        }

        notifyIfPermitted(this, NOTIF_SAVED_ID, builder.build())
    }

    private fun showErrorNotification(errorMsg: String) {
        val openPi = mainActivityPendingIntent(this, 30)
        val notif = NotificationCompat.Builder(this, CHANNEL_SAVED)
            .setContentTitle("Error en la grabación")
            .setContentText(errorMsg)
            .setStyle(NotificationCompat.BigTextStyle().bigText(errorMsg))
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentIntent(openPi)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        notifyIfPermitted(this, NOTIF_SAVED_ID, notif)
    }

    companion object {
        const val CHANNEL_REC       = "rec_channel_v3"
        const val CHANNEL_IDLE      = "idle_channel_v2"
        const val CHANNEL_SAVED     = "saved_channel_v2"
        const val NOTIF_REC_ID      = 42
        const val NOTIF_IDLE_ID     = 43
        const val NOTIF_SAVED_ID    = 44
        const val ACTION_START      = "com.exul.screenrecorder.START"
        const val ACTION_STOP       = "com.exul.screenrecorder.STOP"
        const val ACTION_PAUSE      = "com.exul.screenrecorder.PAUSE"
        const val ACTION_RESUME     = "com.exul.screenrecorder.RESUME"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA        = "projection_data"
        const val EXTRA_CONFIG_JSON = "config_json"

        // Broadcast de estado entre :recorder y proceso principal
        const val ACTION_STATE_BROADCAST = "com.exul.screenrecorder.STATE_BROADCAST"
        const val EXTRA_COUNTDOWN        = "countdown"
        const val EXTRA_STATE_KIND       = "state_kind"
        const val EXTRA_ELAPSED_MS       = "elapsed_ms"
        const val EXTRA_SIZE_BYTES       = "size_bytes"
        const val EXTRA_BITRATE_KBPS     = "bitrate_kbps"
        const val EXTRA_PAUSED           = "paused"
        const val EXTRA_SAVED_PATH       = "saved_path"
        const val EXTRA_SAVED_NAME       = "saved_name"
        const val EXTRA_NOTICE           = "notice"
        const val EXTRA_ERROR_MSG        = "error_msg"
        const val EXTRA_METRIC_FPS       = "m_fps"
        const val EXTRA_METRIC_DROPPED   = "m_dropped"
        const val EXTRA_METRIC_BITRATE   = "m_bitrate"
        const val EXTRA_METRIC_THERMAL   = "m_thermal"
        const val EXTRA_METRIC_DISK      = "m_disk"
        const val EXTRA_METRIC_ENCODER   = "m_encoder"

        const val STATE_IDLE      = "idle"
        const val STATE_RECORDING = "recording"
        const val STATE_SAVING    = "saving"
        const val STATE_SAVED     = "saved"
        const val STATE_ERROR     = "error"

        fun isRecordingActive(ctx: Context): Boolean {
            val f = File(ctx.filesDir, "rec.lock")
            if (!f.exists()) return false
            val contentTime = runCatching { f.readText().toLongOrNull() }.getOrNull()
            val time = contentTime ?: f.lastModified()
            val age = System.currentTimeMillis() - time
            if (age > 20_000L) {
                runCatching { f.delete() }
                return false
            }
            return true
        }

        fun touchLockFile(ctx: Context) {
            val f = File(ctx.filesDir, "rec.lock")
            runCatching {
                val now = System.currentTimeMillis()
                f.writeText(now.toString())
                f.setLastModified(now)
            }
        }

        private fun setLockFile(ctx: Context, active: Boolean) {
            val f = File(ctx.filesDir, "rec.lock")
            if (active) touchLockFile(ctx)
            else runCatching { f.delete() }
        }

        fun startIntent(ctx: Context, resultCode: Int, data: Intent, config: RecordingConfig) =
            Intent(ctx, RecordingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_DATA, data)
                putExtra(EXTRA_CONFIG_JSON, config.toJson())
            }

        fun stopIntent(ctx: Context) =
            Intent(ctx, RecordingService::class.java).apply { action = ACTION_STOP }

        fun pauseIntent(ctx: Context) =
            Intent(ctx, RecordingService::class.java).apply { action = ACTION_PAUSE }

        fun resumeIntent(ctx: Context) =
            Intent(ctx, RecordingService::class.java).apply { action = ACTION_RESUME }

        fun mainActivityPendingIntent(ctx: Context, requestCode: Int): PendingIntent =
            PendingIntent.getActivity(
                ctx,
                requestCode,
                Intent(ctx, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

        fun notifyIfPermitted(ctx: Context, id: Int, notification: Notification) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) return
            NotificationManagerCompat.from(ctx).notify(id, notification)
        }

        fun createNotificationChannels(ctx: Context) {
            val nm = ctx.getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            val recChannel = NotificationChannel(
                CHANNEL_REC,
                ctx.getString(R.string.channel_name_rec),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val idleChannel = NotificationChannel(
                CHANNEL_IDLE,
                ctx.getString(R.string.channel_name_idle),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            listOf(
                recChannel,
                idleChannel,
                NotificationChannel(
                    CHANNEL_SAVED,
                    ctx.getString(R.string.channel_name_saved),
                    NotificationManager.IMPORTANCE_HIGH,
                ),
            ).forEach { nm.createNotificationChannel(it) }
        }

        fun showIdleNotification(ctx: Context) {
            createNotificationChannels(ctx)
            val openPi = mainActivityPendingIntent(ctx, 10)
            val recordPi = PendingIntent.getActivity(
                ctx,
                11,
                Intent(ctx, ProjectionRequestActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

            val notif = NotificationCompat.Builder(ctx, CHANNEL_IDLE)
                .setContentTitle(ctx.getString(R.string.notif_idle_title))
                .setContentText(ctx.getString(R.string.notif_idle_body))
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentIntent(openPi)
                .addAction(android.R.drawable.ic_media_play,
                    ctx.getString(R.string.notif_record), recordPi)
                .setAutoCancel(false)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()

            notifyIfPermitted(ctx, NOTIF_IDLE_ID, notif)
        }

        fun cancelIdleNotification(ctx: Context) {
            NotificationManagerCompat.from(ctx).cancel(NOTIF_IDLE_ID)
        }
    }
}

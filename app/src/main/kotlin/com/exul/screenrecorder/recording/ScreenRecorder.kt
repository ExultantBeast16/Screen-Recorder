package com.exul.screenrecorder.recording

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.*
import android.media.projection.MediaProjection
import android.net.Uri
import android.os.*
import android.provider.MediaStore
import android.util.Log
import android.view.Surface
import com.exul.screenrecorder.codec.*
import com.exul.screenrecorder.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import android.os.ParcelFileDescriptor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class RecorderMetrics(
    val captureFps: Int = 0,
    val droppedFrames: Int = 0,
    val actualBitrateKbps: Int = 0,
    val thermalStatus: Int = 0,
    val diskWriteKbPerSec: Int = 0,
    val encoderName: String = "",
)

/**
 * Orquestador central de la captura de pantalla y audio mediante MediaProjection, MediaCodec y MediaMuxer.
 * Escribe directamente al destino final mediante FileDescriptor / MediaStore, eliminando retardos de copia,
 * muestras truncadas y archivos corruptos .pending.
 */
class ScreenRecorder(
    private val context: Context,
    val config: RecordingConfig,
    private val projection: MediaProjection,
    private val screenWidth: Int,
    private val screenHeight: Int,
    private val screenDpi: Int,
) {
    sealed class State {
        object Idle : State()
        data class Recording(
            val elapsedMs: Long,
            val sizeBytes: Long,
            val bitrateKbps: Int,
            val paused: Boolean = false,
            val metrics: RecorderMetrics = RecorderMetrics(),
        ) : State()
        object Saving : State()
        data class Saved(
            val path: String,
            val displayName: String,
            val notice: String? = null,
        ) : State()
        data class Error(val message: String) : State()
    }

    private data class MuxerSample(
        val isVideo: Boolean,
        val buffer: ByteBuffer,
        val info: MediaCodec.BufferInfo,
    )

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state

    private val scope   = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val noAudio = config.audioSource == AudioSourceOption.NONE

    @Volatile private var running = false
    @Volatile private var paused = false

    @Volatile private var pauseStartNanos = 0L
    private val totalPausedUs = AtomicLong(0L)

    // Codecs / muxer / threads
    private var videoCodec: MediaCodec?      = null
    private var audioCodec: MediaCodec?      = null
    private var systemAudioRec: AudioRecord? = null
    private var micAudioRec: AudioRecord?    = null
    private var muxer: MediaMuxer?           = null
    private var virtualDisplay: VirtualDisplay? = null
    private var encoderSurface: Surface?     = null
    private var videoThread: HandlerThread?  = null
    private var hintSession: PerformanceHintManager.Session? = null

    private var targetUri: Uri? = null
    private var targetFile: File? = null
    private var targetPfd: ParcelFileDescriptor? = null
    private var targetPath: String = ""
    private var targetFileName: String = ""

    private var activeChoice: EncoderChoice? = null
    private var activeRequest: CompatRequest? = null
    private val selector by lazy { EncoderSelector(context) }
    private var fallbackNotice: String? = null

    private val muxLock = Any()
    @Volatile private var muxStarted = false
    private var videoTrack = -1
    private var audioTrack = -1
    private var pendingVideoFmt: MediaFormat? = null
    private var pendingAudioFmt: MediaFormat? = null
    private var recordingStartWallMs = 0L
    private val writtenVideoSamples = AtomicInteger(0)
    private val muxedBytes = AtomicLong(0L)

    private val sampleQueue = ConcurrentLinkedQueue<MuxerSample>()
    private var muxerJob: Job? = null

    @Volatile private var videoBasePts = Long.MIN_VALUE
    @Volatile private var videoStartNanos = 0L
    private var audioFrames = 0L

    private val dequeueAudioInfo = MediaCodec.BufferInfo()

    // Métricas en vivo (sin asignaciones en el hot path)
    private val encodedVideoFrames = AtomicInteger(0)
    private val droppedVideoFrames = AtomicInteger(0)
    @Volatile private var currentBitrateBps = 0
    @Volatile private var currentThermalStatus = 0
    @Volatile private var micActive = true

    private val powerManager by lazy {
        context.getSystemService(Context.POWER_SERVICE) as PowerManager
    }
    private val thermalListener = PowerManager.OnThermalStatusChangedListener { status ->
        currentThermalStatus = status
        adaptQualityIfNeeded(status)
    }
    private var thermalRegistered = false

    private val videoEosDone = CompletableDeferred<Unit>()
    private var audioLoopJob: Job? = null

    private val recW: Int; private val recH: Int
    init { val (w, h) = resolveResolution(); recW = w; recH = h }

    private val projCallback = object : MediaProjection.Callback() {
        override fun onStop() { if (running) scope.launch { stop() } }
        override fun onCapturedContentResize(width: Int, height: Int) {
            if (!running) return
            val w = width and 1.inv()
            val h = height and 1.inv()
            if (w > 0 && h > 0) {
                virtualDisplay?.resize(w, h, screenDpi)
            }
        }
    }

    // ── API pública ───────────────────────────────────────────────────────────

    fun start() {
        scope.launch {
            try {
                recordingStartWallMs = System.currentTimeMillis()
                // Verificar espacio libre
                val freeBytes = runCatching { StatFs(context.filesDir.absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)
                val minRequired = if (config.videoCodec == VideoCodec.APV) MIN_FREE_APV_BYTES else MIN_FREE_BYTES
                if (freeBytes < minRequired) {
                    _state.value = State.Error("Espacio insuficiente (${freeBytes / 1_048_576} MB disponibles)")
                    releaseAll()
                    return@launch
                }

                prepareMuxerTarget()
                setupVideoCodec()
                if (!noAudio) setupAudioCodec()
                beginEncoding()
            } catch (e: Exception) {
                Log.e(TAG, "start", e)
                _state.value = State.Error(e.message ?: "Error al iniciar grabación")
                releaseAll()
            }
        }
    }

    fun stop() {
        if (!running) return
        running = false; paused = false
        _state.value = State.Idle

        scope.launch(Dispatchers.IO) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
                    runCatching {
                        videoCodec?.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_SUSPEND, 0) })
                    }
                }
                virtualDisplay?.setSurface(null)

                // 1) Enviar señal EOS al codificador de video
                runCatching { videoCodec?.signalEndOfInputStream() }

                // 2) Esperar a que el codificador termine de procesar fotogramas en cola
                withTimeoutOrNull(10_000L) { videoEosDone.await() }

                // 3) Esperar a que el hilo de audio termine de enviar su EOS
                withTimeoutOrNull(5_000L) { audioLoopJob?.join() }
                audioLoopJob?.cancel()

                // 4) Esperar a que el hilo del Muxer vacíe todas las muestras acumuladas
                withTimeoutOrNull(5_000L) { muxerJob?.join() }
            } finally {
                releaseAll()
                val (finalPath, displayName) = publishFinalFile()
                _state.value = State.Saved(finalPath, displayName, fallbackNotice)
            }
        }
    }

    fun pause() {
        if (!running || paused) return
        paused = true
        pauseStartNanos = System.nanoTime()
        runCatching {
            videoCodec?.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_SUSPEND, 1) })
        }
    }

    fun resume() {
        if (!running || !paused) return
        totalPausedUs.addAndGet((System.nanoTime() - pauseStartNanos) / 1_000L)
        runCatching {
            videoCodec?.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_SUSPEND, 0) })
        }
        paused = false
    }

    // ── Preparación directa del Muxer sin copia posterior ───────────────────

    private fun prepareMuxerTarget() {
        val fileName = finalFileName()
        targetFileName = fileName
        val mimeType = mimeForFormat(config.outputFormat)

        // 1) Si se especificó carpeta personalizada
        if (config.outputDirPath.isNotBlank()) {
            val targetDir = File(config.outputDirPath)
            if (targetDir.canWrite() || targetDir.mkdirs()) {
                val dest = File(targetDir, fileName)
                targetFile = dest
                targetPath = dest.absolutePath
                muxer = MediaMuxer(dest.absolutePath, config.outputFormat.muxerFormat)
                return
            }
        }

        // 2) De lo contrario, registrar directamente en MediaStore (Movies/ScreenRecorder)
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Video.Media.MIME_TYPE, mimeType)
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/ScreenRecorder")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }

        val uri = runCatching { resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) }.getOrNull()
        if (uri != null) {
            val pfd = runCatching { resolver.openFileDescriptor(uri, "rw") }.getOrNull()
            if (pfd != null) {
                targetUri = uri
                targetPath = uri.toString()
                targetPfd = pfd
                muxer = MediaMuxer(pfd.fileDescriptor, config.outputFormat.muxerFormat)
                return
            }
        }

        // 3) Respaldo: escribir directamente en la carpeta pública Movies o filesDir
        val fallbackDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        val dest = File(fallbackDir, fileName)
        targetFile = dest
        targetPath = dest.absolutePath
        muxer = MediaMuxer(dest.absolutePath, config.outputFormat.muxerFormat)
    }

    private fun publishFinalFile(): Pair<String, String> {
        runCatching { targetPfd?.close() }
        targetPfd = null

        val displayName = targetFileName.ifBlank { finalFileName() }

        val uri = targetUri
        if (uri != null) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.IS_PENDING, 0)
            }
            runCatching { resolver.update(uri, values, null, null) }
            runCatching {
                MediaScannerConnection.scanFile(context, arrayOf(uri.toString()), arrayOf(mimeForFormat(config.outputFormat)), null)
            }
            return uri.toString() to displayName
        }

        val file = targetFile
        if (file != null && file.exists()) {
            runCatching {
                MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf(mimeForFormat(config.outputFormat)), null)
            }
            return file.absolutePath to displayName
        }

        return targetPath to displayName
    }

    // ── Video setup con CodecCompat ───────────────────────────────────────────

    private fun buildVideoCallback() = object : MediaCodec.Callback() {
        override fun onInputBufferAvailable(c: MediaCodec, i: Int) {}

        override fun onOutputBufferAvailable(
            c: MediaCodec, idx: Int, info: MediaCodec.BufferInfo
        ) {
            val buf = c.getOutputBuffer(idx)
            if (buf == null) {
                c.releaseOutputBuffer(idx, false)
                return
            }
            val isConf = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
            val isEos  = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0

            if (!isConf && info.size > 0) {
                if (videoBasePts == Long.MIN_VALUE) {
                    videoBasePts = info.presentationTimeUs
                    videoStartNanos = System.nanoTime()
                }
                val pts = (info.presentationTimeUs - videoBasePts - totalPausedUs.get()).coerceAtLeast(0L)
                encodedVideoFrames.incrementAndGet()

                val copy = copyBuffer(buf, info.offset, info.size)
                val sampleInfo = MediaCodec.BufferInfo().apply {
                    set(0, info.size, pts, info.flags)
                }
                sampleQueue.offer(MuxerSample(isVideo = true, buffer = copy, info = sampleInfo))
            }
            c.releaseOutputBuffer(idx, false)
            if (isEos) videoEosDone.complete(Unit)
        }

        override fun onOutputFormatChanged(c: MediaCodec, fmt: MediaFormat) {
            synchronized(muxLock) { pendingVideoFmt = fmt; tryStart() }
        }

        override fun onError(c: MediaCodec, e: MediaCodec.CodecException) {
            droppedVideoFrames.incrementAndGet()
            if (e.isRecoverable && running) {
                runCatching {
                    c.reset()
                    activeChoice?.let { ch ->
                        c.configure(EncoderSelector.buildFormat(ch), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                        encoderSurface = c.createInputSurface()
                        virtualDisplay?.setSurface(encoderSurface)
                        c.start()
                    }
                    return
                }
            }
            videoEosDone.complete(Unit)
            _state.value = State.Error("Video: ${e.diagnosticInfo}")
            scope.launch { stop() }
        }
    }

    private fun setupVideoCodec() {
        val manualMime = when (config.videoCodec) {
            VideoCodec.AUTO -> null
            else -> config.videoCodec.mimeType
        }
        val preferredProfile = when (config.videoCodec) {
            VideoCodec.H264 -> config.h264Profile.takeIf { it != H264Profile.AUTO }?.value
            VideoCodec.H265 -> config.h265Profile.takeIf { it != H265Profile.AUTO }?.value
            VideoCodec.AV1  -> config.av1Profile.takeIf { it != AV1Profile.AUTO }?.value
            VideoCodec.APV  -> config.apvProfile.takeIf { it != APVProfile.AUTO }?.value
            else -> null
        }

        var req = CompatRequest(
            width = recW,
            height = recH,
            fps = config.fps,
            bitrate = config.videoBitrateKbps.takeIf { it > 0 }?.times(1_000),
            manualMime = manualMime,
            preferredBitrateMode = config.bitrateMode.value,
            preferredProfile = preferredProfile,
            iframeIntervalSec = config.iframeInterval,
            variableFps = config.variableFps,
        )

        var report = selector.select(req)
        if (report.choice == null && manualMime == Mime.APV) {
            fallbackNotice = "APV no disponible en este dispositivo; usando modo automático"
            req = req.copy(manualMime = null, preferredProfile = null)
            report = selector.select(req)
        }

        var choice = report.choice
            ?: throw IllegalStateException("Ningún encoder hardware compatible: ${report.toText()}")

        val ht = HandlerThread("VideoEncThread", Process.THREAD_PRIORITY_DEFAULT).apply { start() }
        videoThread = ht
        val handler = Handler(ht.looper)

        var attempts = 0
        while (true) {
            attempts++
            var codec: MediaCodec? = null
            try {
                codec = MediaCodec.createByCodecName(choice.codecName)
                val caps = codec.codecInfo.getCapabilitiesForType(choice.mime)
                if (caps.maxSupportedInstances <= 0) {
                    throw IllegalStateException("Sin instancias disponibles para ${choice.codecName}")
                }
                codec.setCallback(buildVideoCallback(), handler)
                codec.configure(EncoderSelector.buildFormat(choice), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                encoderSurface = codec.createInputSurface()
                codec.start()
                runCatching {
                    codec.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) })
                }
                videoCodec = codec
                activeChoice = choice
                activeRequest = req
                currentBitrateBps = choice.bitrate
                return
            } catch (e: Exception) {
                runCatching { codec?.release() }
                runCatching { encoderSurface?.release(); encoderSurface = null }
                selector.reportRuntimeFailure(choice, req)
                if (attempts >= 3) throw e
                val retry = selector.select(req)
                choice = retry.choice ?: throw e
            }
        }
    }

    // ── Audio Setup ───────────────────────────────────────────────────────────

    private fun setupAudioCodec() {
        val opt = config.audioCodec
        val fmt = MediaFormat.createAudioFormat(opt.mimeType, config.sampleRate, config.audioChannels.count).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, config.audioBitrateKbps * 1_000)
            setInteger(MediaFormat.KEY_CHANNEL_MASK, config.audioChannels.mask)
            if (opt == AudioCodecOption.AAC || opt == AudioCodecOption.AAC_HE) {
                setInteger(MediaFormat.KEY_AAC_PROFILE, opt.aacProfile)
            }
        }

        val codec = MediaCodec.createEncoderByType(opt.mimeType)
        try {
            codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            audioCodec = codec
        } catch (e: Exception) {
            codec.release()
            throw e
        }

        if (config.audioSource == AudioSourceOption.SYSTEM || config.audioSource == AudioSourceOption.BOTH) {
            systemAudioRec = buildAudioRecord(config.audioSource, config.sampleRate, config.audioChannels.mask)
        }
        if (config.audioSource == AudioSourceOption.MIC || config.audioSource == AudioSourceOption.BOTH) {
            micAudioRec = buildAudioRecord(AudioSourceOption.MIC, config.sampleRate, config.audioChannels.mask)
        }
    }

    @SuppressLint("MissingPermission")
    private fun buildAudioRecord(source: AudioSourceOption, sampleRate: Int, channelMask: Int): AudioRecord? {
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelMask, AudioFormat.ENCODING_PCM_16BIT)
            .coerceAtLeast(4096)
        return when (source) {
            AudioSourceOption.SYSTEM, AudioSourceOption.BOTH -> {
                val cfg = AudioPlaybackCaptureConfiguration.Builder(projection)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .build()
                AudioRecord.Builder()
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(channelMask)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setAudioPlaybackCaptureConfig(cfg)
                    .build()
            }
            AudioSourceOption.MIC -> AudioRecord(
                MediaRecorder.AudioSource.MIC, sampleRate, channelMask,
                AudioFormat.ENCODING_PCM_16BIT, minBuf * 2
            )
            AudioSourceOption.NONE -> null
        }
    }

    // ── Hilo del Muxer asíncrono y sanitizador de marcas de tiempo ─────────────

    private suspend fun runMuxerLoop() = withContext(Dispatchers.IO) {
        var lastVideoPtsUs = -1L
        var lastAudioPtsUs = -1L
        val startupSamples = ArrayList<MuxerSample>(32)

        while (running || !sampleQueue.isEmpty()) {
            val sample = sampleQueue.poll()
            if (sample == null) {
                delay(5)
                continue
            }

            synchronized(muxLock) {
                if (!muxStarted) {
                    if (startupSamples.size < 300) {
                        startupSamples.add(sample)
                    }
                    return@synchronized
                }

                // Drenar muestras acumuladas garantizando que el video inicie en Keyframe
                if (startupSamples.isNotEmpty()) {
                    val firstKeyIdx = startupSamples.indexOfFirst {
                        it.isVideo && (it.info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0)
                    }
                    val validStartIdx = if (firstKeyIdx >= 0) firstKeyIdx else 0
                    for (i in validStartIdx until startupSamples.size) {
                        val pending = startupSamples[i]
                        val track = if (pending.isVideo) videoTrack else audioTrack
                        if (track >= 0 && muxer != null) {
                            val pts = if (pending.isVideo) {
                                val p = maxOf(pending.info.presentationTimeUs, lastVideoPtsUs + 1000L)
                                lastVideoPtsUs = p; p
                            } else {
                                val p = maxOf(pending.info.presentationTimeUs, lastAudioPtsUs + 1000L)
                                lastAudioPtsUs = p; p
                            }
                            pending.info.presentationTimeUs = pts
                            runCatching {
                                muxer?.writeSampleData(track, pending.buffer, pending.info)
                                if (pending.isVideo) writtenVideoSamples.incrementAndGet()
                                muxedBytes.addAndGet(pending.info.size.toLong())
                            }
                        }
                    }
                    startupSamples.clear()
                }

                val track = if (sample.isVideo) videoTrack else audioTrack
                if (track < 0 || muxer == null) return@synchronized

                val pts = if (sample.isVideo) {
                    val p = maxOf(sample.info.presentationTimeUs, lastVideoPtsUs + 1000L)
                    lastVideoPtsUs = p; p
                } else {
                    val p = maxOf(sample.info.presentationTimeUs, lastAudioPtsUs + 1000L)
                    lastAudioPtsUs = p; p
                }
                sample.info.presentationTimeUs = pts

                runCatching {
                    muxer?.writeSampleData(track, sample.buffer, sample.info)
                    if (sample.isVideo) writtenVideoSamples.incrementAndGet()
                    muxedBytes.addAndGet(sample.info.size.toLong())
                }
            }
        }
    }

    // ── Codificación y grabación ──────────────────────────────────────────────

    private fun beginEncoding() {
        running = true; paused = false
        videoBasePts = Long.MIN_VALUE
        writtenVideoSamples.set(0)
        muxedBytes.set(0L)
        encodedVideoFrames.set(0)
        droppedVideoFrames.set(0)

        if (Build.VERSION.SDK_INT >= 29) {
            runCatching {
                powerManager.addThermalStatusListener(thermalListener)
                thermalRegistered = true
                currentThermalStatus = powerManager.currentThermalStatus
            }
        }

        if (Build.VERSION.SDK_INT >= 31) {
            runCatching {
                val phm = context.getSystemService(PerformanceHintManager::class.java)
                hintSession = phm?.createHintSession(intArrayOf(Process.myPid()), 1_000_000_000L / config.fps)
            }
        }

        // Registrar callback obligatoriamente antes de crear el VirtualDisplay (Android 14+)
        projection.registerCallback(projCallback, Handler(Looper.getMainLooper()))

        virtualDisplay = projection.createVirtualDisplay(
            "ScreenRecorderVD", recW, recH, screenDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            encoderSurface, null, null
        )

        muxerJob = scope.launch { runMuxerLoop() }

        if (!noAudio) {
            audioLoopJob = scope.launch { audioRecordLoop() }
        }

        scope.launch { statsLoop() }
    }

    private suspend fun audioRecordLoop() = withContext(Dispatchers.IO) {
        try {
            val channelCount = config.audioChannels.count.coerceAtLeast(1)
            val chunkSize = 1024 * channelCount
            val b1  = ShortArray(chunkSize)
            val b2  = ShortArray(chunkSize)
            val mix = ShortArray(chunkSize)
            val bb  = ByteBuffer.allocateDirect(chunkSize * 2).order(ByteOrder.nativeOrder())

            systemAudioRec?.startRecording()
            micAudioRec?.startRecording()

            var audioOffsetUs = -1L

            while (running) {
                if (paused) { delay(50); continue }
                val chunk = readChunk(b1, b2, mix, chunkSize) ?: run { delay(5); continue }
                val (shorts, count) = chunk
                val bytes = count * 2
                if (bytes <= 0) continue

                if (audioOffsetUs < 0L) {
                    audioOffsetUs = computeAudioOffsetUs(count / channelCount)
                }

                bb.clear()
                bb.asShortBuffer().put(shorts, 0, count)
                bb.rewind(); bb.limit(bytes)

                val codec = audioCodec ?: break
                drainAudio(codec, eos = false)

                var offset = 0
                while (offset < bytes && running) {
                    val inIdx = codec.dequeueInputBuffer(5_000)
                    if (inIdx < 0) {
                        drainAudio(codec, eos = false)
                        continue
                    }
                    val inputBuf = codec.getInputBuffer(inIdx) ?: break
                    inputBuf.clear()
                    val sliceLen = minOf(bytes - offset, inputBuf.capacity())
                    bb.position(offset)
                    bb.limit(offset + sliceLen)
                    inputBuf.put(bb)

                    val chunkFrames = (sliceLen / 2) / channelCount
                    val chunkPts = audioOffsetUs + (audioFrames * 1_000_000L / config.sampleRate)
                    codec.queueInputBuffer(inIdx, 0, sliceLen, chunkPts, 0)
                    audioFrames += chunkFrames
                    offset += sliceLen
                    drainAudio(codec, eos = false)
                }
            }

            val codec = audioCodec ?: return@withContext
            drainAudio(codec, eos = false)
            val baseOffset = if (audioOffsetUs >= 0L) audioOffsetUs else 0L
            val pts = baseOffset + audioFrames * 1_000_000L / config.sampleRate
            val inIdx = codec.dequeueInputBuffer(200_000)
            if (inIdx >= 0) {
                codec.queueInputBuffer(inIdx, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            }
            drainAudio(codec, eos = true)
        } catch (e: Exception) {
            Log.e(TAG, "audioRecordLoop error", e)
            _state.value = State.Error("Audio: ${e.message ?: e.javaClass.simpleName}")
            scope.launch { stop() }
        }
    }

    private fun computeAudioOffsetUs(samplesInFirstChunk: Int): Long {
        val nowUs = System.nanoTime() / 1_000L
        val videoBaseUs = if (kotlin.math.abs(videoBasePts - nowUs) < 5_000_000L) {
            videoBasePts
        } else {
            videoStartNanos / 1_000L
        }
        val chunkDurationUs = samplesInFirstChunk * 1_000_000L / config.sampleRate
        val ts = AudioTimestamp()
        val rec = systemAudioRec ?: micAudioRec
        return if (
            rec != null &&
            rec.getTimestamp(ts, AudioTimestamp.TIMEBASE_MONOTONIC) == AudioRecord.SUCCESS &&
            ts.nanoTime > 0L
        ) {
            val firstFrameUs = (ts.nanoTime / 1_000L) -
                (ts.framePosition * 1_000_000L / config.sampleRate)
            (firstFrameUs - videoBaseUs).coerceAtLeast(0L)
        } else {
            (nowUs - chunkDurationUs - videoBaseUs).coerceAtLeast(0L)
        }
    }

    private fun readChunk(b1: ShortArray, b2: ShortArray, mix: ShortArray, n: Int): Pair<ShortArray, Int>? {
        return when (config.audioSource) {
            AudioSourceOption.SYSTEM -> systemAudioRec?.read(b1, 0, n)
                .takeIf { it != null && it > 0 }?.let { b1 to it }
            AudioSourceOption.MIC -> {
                if (!micActive) return null
                val r = micAudioRec?.read(b1, 0, n) ?: -1
                if (r < 0) { micActive = false; return null }
                if (r > 0) b1 to r else null
            }
            AudioSourceOption.BOTH -> {
                val r1 = systemAudioRec?.read(b1, 0, n) ?: 0
                val r2 = if (micActive) (micAudioRec?.read(b2, 0, n) ?: -1) else 0
                if (r2 < 0) micActive = false
                val validR2 = if (r2 > 0) r2 else 0
                val r = maxOf(r1, validR2).takeIf { it > 0 } ?: return null
                repeat(r) { i ->
                    val s1 = if (i < r1) b1[i].toInt() else 0
                    val s2 = if (i < validR2) b2[i].toInt() else 0
                    mix[i] = ((s1 + s2).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())).toShort()
                }
                mix to r
            }
            AudioSourceOption.NONE -> null
        }
    }

    private fun drainAudio(codec: MediaCodec, eos: Boolean) {
        val info = dequeueAudioInfo
        val deadline = System.currentTimeMillis() + if (eos) 5_000L else 0L

        while (true) {
            if (eos && System.currentTimeMillis() > deadline) return

            val idx = try {
                codec.dequeueOutputBuffer(info, if (eos) 500L else 0L)
            } catch (_: Exception) { return }

            when (idx) {
                MediaCodec.INFO_TRY_AGAIN_LATER -> return
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> synchronized(muxLock) {
                    pendingAudioFmt = codec.outputFormat; tryStart()
                }
                else -> if (idx >= 0) {
                    val buf = codec.getOutputBuffer(idx)!!
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0) {
                        val copy = copyBuffer(buf, info.offset, info.size)
                        val sampleInfo = MediaCodec.BufferInfo().apply {
                            set(0, info.size, info.presentationTimeUs, info.flags)
                        }
                        sampleQueue.offer(MuxerSample(isVideo = false, buffer = copy, info = sampleInfo))
                    }
                    codec.releaseOutputBuffer(idx, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }
    }

    // ── Muxer ─────────────────────────────────────────────────────────────────

    private fun tryStart() {
        if (muxStarted) return
        val vFmt = pendingVideoFmt ?: return
        val elapsed = System.currentTimeMillis() - recordingStartWallMs
        if (!noAudio && pendingAudioFmt == null && elapsed < 3_000L) return

        videoTrack = muxer!!.addTrack(vFmt)
        pendingAudioFmt?.let { audioTrack = muxer!!.addTrack(it) }
        muxer!!.start()
        muxStarted = true
    }

    // ── Adaptación en vivo y métricas ─────────────────────────────────────────

    private fun adaptQualityIfNeeded(thermalStatus: Int) {
        val baseBitrate = activeChoice?.bitrate ?: return
        val factor = when {
            thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE -> 0.50f
            thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE || powerManager.isPowerSaveMode -> 0.75f
            else -> 1.0f
        }
        val target = (baseBitrate * factor).toInt().coerceAtLeast(500_000)
        if (target != currentBitrateBps) {
            currentBitrateBps = target
            runCatching {
                videoCodec?.setParameters(Bundle().apply {
                    putInt(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE, target)
                })
            }
        }
    }

    private suspend fun statsLoop() {
        val t0 = System.currentTimeMillis()
        var prevSize = 0L; var prevMs = t0; var activeMs = 0L
        while (running) {
            delay(1000)
            if (!running) break
            val now = System.currentTimeMillis(); val dt = now - prevMs
            if (!paused) activeMs += dt; prevMs = now
            val currentSize = targetPfd?.statSize?.takeIf { it > 0 }
                ?: targetFile?.length()?.takeIf { it > 0 }
                ?: muxedBytes.get()
            val deltaBytes = (currentSize - prevSize).coerceAtLeast(0L)
            val kbps = if (!paused && dt > 0) (deltaBytes * 8 / dt).toInt() else 0
            val diskKbPerSec = if (!paused && dt > 0) (deltaBytes / dt).toInt() else 0
            prevSize = currentSize

            val fpsNow = if (!paused) encodedVideoFrames.getAndSet(0) else { encodedVideoFrames.set(0); 0 }

            val freeBytes = runCatching { StatFs(context.filesDir.absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)
            if (freeBytes < MIN_FREE_BYTES) {
                stop(); break
            }

            val metrics = RecorderMetrics(
                captureFps = fpsNow,
                droppedFrames = droppedVideoFrames.get(),
                actualBitrateKbps = kbps,
                thermalStatus = currentThermalStatus,
                diskWriteKbPerSec = diskKbPerSec,
                encoderName = activeChoice?.codecName.orEmpty(),
            )
            _state.value = State.Recording(activeMs, currentSize, kbps, paused, metrics)

            val maxMs    = config.maxDurationSec * 1_000L
            val maxBytes = config.maxFileSizeMb  * 1_048_576L
            if ((maxMs > 0 && activeMs >= maxMs) || (maxBytes > 0 && currentSize >= maxBytes)) {
                stop(); break
            }
        }
    }

    private fun finalFileName(): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault()).format(Date())
        return "${config.fileNameTemplate}_$stamp.${config.outputFormat.ext}"
    }

    private fun mimeForFormat(fmt: OutputFormat): String = when (fmt) {
        OutputFormat.MP4  -> "video/mp4"
        OutputFormat.WEBM -> "video/webm"
        OutputFormat.OGG  -> "video/ogg"
        OutputFormat.GP3  -> "video/3gpp"
    }

    // ── Release ───────────────────────────────────────────────────────────────

    private fun releaseAll() {
        if (thermalRegistered) {
            runCatching { powerManager.removeThermalStatusListener(thermalListener) }
            thermalRegistered = false
        }
        if (Build.VERSION.SDK_INT >= 31) {
            runCatching { hintSession?.close() }
        }
        hintSession = null
        runCatching { projection.unregisterCallback(projCallback) }
        virtualDisplay?.release(); virtualDisplay = null

        // 1) Finalizar Muxer PRIMERO para que la cabecera e índices MP4/WebM queden completamente asentados
        synchronized(muxLock) {
            if (muxStarted) {
                runCatching { muxer?.stop() }
                runCatching { muxer?.release() }
                muxer = null
                muxStarted = false
            }
        }
        runCatching { targetPfd?.close() }
        targetPfd = null

        // 2) Liberar codecs de video y audio
        videoCodec?.runCatching { stop(); release() };           videoCodec = null
        encoderSurface?.release();                               encoderSurface = null
        videoThread?.quitSafely();                               videoThread = null
        audioCodec?.runCatching { stop(); release() };           audioCodec = null
        systemAudioRec?.runCatching { stop(); release() };       systemAudioRec = null
        micAudioRec?.runCatching { stop(); release() };          micAudioRec = null
        runCatching { projection.stop() }

        // Si falló la grabación antes de guardar, eliminar la entrada de MediaStore si aún está pendiente
        if (_state.value is State.Error && targetUri != null) {
            runCatching { context.contentResolver.delete(targetUri!!, null, null) }
            targetUri = null
        }
    }

    // ── Utilidades ────────────────────────────────────────────────────────────

    private fun copyBuffer(src: ByteBuffer, offset: Int, size: Int): ByteBuffer {
        val dest = ByteBuffer.allocateDirect(size)
        val oldPos = src.position()
        val oldLim = src.limit()
        src.position(offset)
        src.limit(offset + size)
        dest.put(src)
        src.position(oldPos)
        src.limit(oldLim)
        dest.rewind()
        return dest
    }

    private fun resolveResolution(): Pair<Int, Int> = when (config.resolution) {
        Resolution.ORIGINAL -> align2(screenWidth) to align2(screenHeight)
        Resolution.P4K      -> scaleToMax(3840, 2160)
        Resolution.P2K      -> scaleToMax(2560, 1440)
        Resolution.P1080   -> scaleToMax(1920, 1080)
        Resolution.P720    -> scaleToMax(1280, 720)
        Resolution.P480    -> scaleToMax(854, 480)
        Resolution.CUSTOM   -> align2(config.customWidth) to align2(config.customHeight)
    }

    private fun scaleToMax(maxW: Int, maxH: Int): Pair<Int, Int> {
        val isPortrait = screenHeight > screenWidth
        val targetMaxW = if (isPortrait) minOf(maxW, maxH) else maxOf(maxW, maxH)
        val targetMaxH = if (isPortrait) maxOf(maxW, maxH) else minOf(maxW, maxH)

        val scaleW = targetMaxW.toFloat() / screenWidth
        val scaleH = targetMaxH.toFloat() / screenHeight
        val scale = minOf(scaleW, scaleH, 1.0f)

        return align2((screenWidth * scale).toInt()) to align2((screenHeight * scale).toInt())
    }

    private fun align2(v: Int) = maxOf(2, (v / 2) * 2)

    companion object {
        private const val TAG = "ScreenRecorder"
        private const val MIN_FREE_BYTES = 100L * 1024 * 1024       // 100 MB libres mínimo
        private const val MIN_FREE_APV_BYTES = 500L * 1024 * 1024   // 500 MB para APV
    }
}

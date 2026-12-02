package com.exul.screenrecorder.data

import android.media.AudioFormat
import android.media.MediaCodecInfo
import android.media.MediaMuxer
import org.json.JSONObject

// ── Config principal ──────────────────────────────────────────────────────────

/**
 * Modelo de datos inmutable que encapsula las opciones de configuración de video, audio, formato de salida y límites de grabación.
 * Persiste la configuración del usuario en DataStore y proporciona valores por defecto compatibles con la amplia variedad de hardware Android.
 */
data class RecordingConfig(
    // Video
    val videoCodec: VideoCodec          = VideoCodec.AUTO,
    val videoBitrateKbps: Int           = 0,             // 0 = automático según resolución/fps/códec
    val bitrateMode: BitrateMode        = BitrateMode.VBR,
    val fps: Int                        = 30,
    val resolution: Resolution          = Resolution.ORIGINAL,
    val customWidth: Int                = 1080,
    val customHeight: Int               = 1920,
    val iframeInterval: Int             = 2,
    val h264Profile: H264Profile        = H264Profile.HIGH,
    val h265Profile: H265Profile        = H265Profile.MAIN,
    val av1Profile: AV1Profile          = AV1Profile.AUTO,
    val apvProfile: APVProfile          = APVProfile.AUTO,
    val variableFps: Boolean            = false,

    // Audio
    val audioSource: AudioSourceOption  = AudioSourceOption.SYSTEM,
    val audioCodec: AudioCodecOption    = AudioCodecOption.AAC,
    val audioBitrateKbps: Int           = 128,
    val sampleRate: Int                 = 48000,
    val audioChannels: AudioChannels    = AudioChannels.STEREO,

    // Output
    val outputFormat: OutputFormat      = OutputFormat.MP4,
    val outputDirPath: String           = "",            // vacío = Movies público vía MediaStore
    val fileNameTemplate: String        = "Grabacion",
    val maxDurationSec: Int             = 0,   // 0 = ilimitado
    val maxFileSizeMb: Int              = 0,   // 0 = ilimitado

    // Comportamiento
    val countdownSec: Int               = 3,
    val stopOnScreenOff: Boolean        = false,
    val stopOnLowBattery: Boolean       = true,
    val lowBatteryThreshold: Int        = 15,
    val showMetricsPanel: Boolean       = false,
    val themeMode: ThemeMode            = ThemeMode.SYSTEM,
) {
    fun toJson(): String = JSONObject()
        .put("vc", videoCodec.name)
        .put("vb", videoBitrateKbps)
        .put("bm", bitrateMode.name)
        .put("fps", fps)
        .put("res", resolution.name)
        .put("cw", customWidth)
        .put("ch", customHeight)
        .put("ifr", iframeInterval)
        .put("h264", h264Profile.name)
        .put("h265", h265Profile.name)
        .put("vfps", variableFps)
        .put("asrc", audioSource.name)
        .put("acod", audioCodec.name)
        .put("ab", audioBitrateKbps)
        .put("sr", sampleRate)
        .put("ach", audioChannels.name)
        .put("fmt", outputFormat.name)
        .put("dir", outputDirPath)
        .put("tpl", fileNameTemplate)
        .put("md", maxDurationSec)
        .put("ms", maxFileSizeMb)
        .put("cd", countdownSec)
        .put("soff", stopOnScreenOff)
        .put("slow", stopOnLowBattery)
        .put("lbt", lowBatteryThreshold)
        .put("met", showMetricsPanel)
        .put("thm", themeMode.name)
        .toString()

    companion object {
        fun fromJson(raw: String?): RecordingConfig {
            if (raw.isNullOrBlank()) return RecordingConfig()
            return runCatching {
                val j = JSONObject(raw)
                val def = RecordingConfig()
                RecordingConfig(
                    videoCodec = enumValueOr(j.optString("vc"), def.videoCodec),
                    videoBitrateKbps = j.optInt("vb", def.videoBitrateKbps),
                    bitrateMode = enumValueOr(j.optString("bm"), def.bitrateMode),
                    fps = j.optInt("fps", def.fps),
                    resolution = enumValueOr(j.optString("res"), def.resolution),
                    customWidth = j.optInt("cw", def.customWidth),
                    customHeight = j.optInt("ch", def.customHeight),
                    iframeInterval = j.optInt("ifr", def.iframeInterval),
                    h264Profile = enumValueOr(j.optString("h264"), def.h264Profile),
                    h265Profile = enumValueOr(j.optString("h265"), def.h265Profile),
                    variableFps = j.optBoolean("vfps", def.variableFps),
                    audioSource = enumValueOr(j.optString("asrc"), def.audioSource),
                    audioCodec = enumValueOr(j.optString("acod"), def.audioCodec),
                    audioBitrateKbps = j.optInt("ab", def.audioBitrateKbps),
                    sampleRate = j.optInt("sr", def.sampleRate),
                    audioChannels = enumValueOr(j.optString("ach"), def.audioChannels),
                    outputFormat = enumValueOr(j.optString("fmt"), def.outputFormat),
                    outputDirPath = j.optString("dir", def.outputDirPath),
                    fileNameTemplate = j.optString("tpl", def.fileNameTemplate),
                    maxDurationSec = j.optInt("md", def.maxDurationSec),
                    maxFileSizeMb = j.optInt("ms", def.maxFileSizeMb),
                    countdownSec = j.optInt("cd", def.countdownSec),
                    stopOnScreenOff = j.optBoolean("soff", def.stopOnScreenOff),
                    stopOnLowBattery = j.optBoolean("slow", def.stopOnLowBattery),
                    lowBatteryThreshold = j.optInt("lbt", def.lowBatteryThreshold),
                    showMetricsPanel = j.optBoolean("met", def.showMetricsPanel),
                    themeMode = enumValueOr(j.optString("thm"), def.themeMode),
                )
            }.getOrElse { RecordingConfig() }
        }

        private inline fun <reified T : Enum<T>> enumValueOr(name: String?, fallback: T): T =
            if (name.isNullOrBlank()) fallback else runCatching { enumValueOf<T>(name) }.getOrDefault(fallback)
    }
}

// ── Video ─────────────────────────────────────────────────────────────────────

enum class VideoCodec(val mimeType: String, val label: String) {
    AUTO("",           "Automático"),
    H265("video/hevc", "H.265 / HEVC"),
    H264("video/avc",  "H.264 / AVC"),
    AV1("video/av01",  "AV1"),
    APV("video/apv",   "APV · Profesional (edición)"),
}

enum class SupportLevel { SUPPORTED, PARTIAL, UNSUPPORTED }

data class VideoCodecCapabilities(
    val videoCodecSupport: Map<VideoCodec, SupportLevel> = emptyMap(),
    val supportedBitrateModes: Map<VideoCodec, Map<BitrateMode, SupportLevel>> = emptyMap(),
    val h264ProfileSupport: Map<H264Profile, SupportLevel> = mapOf(H264Profile.AUTO to SupportLevel.SUPPORTED),
    val h265ProfileSupport: Map<H265Profile, SupportLevel> = mapOf(H265Profile.AUTO to SupportLevel.SUPPORTED),
    val av1ProfileSupport: Map<AV1Profile, SupportLevel> = mapOf(AV1Profile.AUTO to SupportLevel.SUPPORTED),
    val apvProfileSupport: Map<APVProfile, SupportLevel> = mapOf(APVProfile.AUTO to SupportLevel.SUPPORTED),
    val detectedEncoderVendor: String = "",
)

enum class BitrateMode(val value: Int, val label: String) {
    CBR(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR, "CBR · Constante"),
    VBR(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR, "VBR · Variable"),
    CQ(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CQ,   "CQ · Calidad"),
}

enum class Resolution(val label: String) {
    ORIGINAL("Original"),
    P4K("4K · 2160p"),
    P2K("2K · 1440p"),
    P1080("FHD · 1080p"),
    P720("HD · 720p"),
    P480("SD · 480p"),
    CUSTOM("Personalizado"),
}

// MediaCodecInfo.CodecProfileLevel constants
// AVCProfileBaseline=1  AVCProfileMain=2  AVCProfileHigh=8
enum class H264Profile(val value: Int, val label: String) {
    AUTO(-1, "Auto"),
    BASELINE(MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline, "Baseline"),
    MAIN(MediaCodecInfo.CodecProfileLevel.AVCProfileMain,         "Main"),
    HIGH(MediaCodecInfo.CodecProfileLevel.AVCProfileHigh,         "High"),
    HIGH10(MediaCodecInfo.CodecProfileLevel.AVCProfileHigh10,     "High 10"),
    HIGH422(MediaCodecInfo.CodecProfileLevel.AVCProfileHigh422,   "High 4:2:2"),
    HIGH444(MediaCodecInfo.CodecProfileLevel.AVCProfileHigh444,   "High 4:4:4"),
    CONSTRAINED_BASELINE(65536,                                    "Constrained Baseline"),
    CONSTRAINED_HIGH(524288,                                       "Constrained High");

    val compatibleValues: List<Int> get() = when (this) {
        AUTO                 -> emptyList()
        BASELINE             -> listOf(value, 65536)
        MAIN                 -> listOf(value)
        HIGH                 -> listOf(value, 524288)
        HIGH10               -> listOf(value)
        HIGH422              -> listOf(value)
        HIGH444              -> listOf(value)
        CONSTRAINED_BASELINE -> listOf(value, MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline)
        CONSTRAINED_HIGH     -> listOf(value, MediaCodecInfo.CodecProfileLevel.AVCProfileHigh)
    }
}

enum class H265Profile(val value: Int, val label: String) {
    AUTO(-1, "Auto"),
    MAIN(MediaCodecInfo.CodecProfileLevel.HEVCProfileMain,          "Main"),
    MAIN10(MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10,       "Main 10"),
    MAIN_STILL(4,                                                    "Main Still"),
    MAIN10_HDR10(4096,                                               "Main 10 HDR10"),
    MAIN10_HDR10_PLUS(8192,                                          "Main 10 HDR10+");

    val compatibleValues: List<Int> get() = when (this) {
        AUTO              -> emptyList()
        MAIN              -> listOf(value)
        MAIN10            -> listOf(value, 4096, 8192)
        MAIN_STILL        -> listOf(value)
        MAIN10_HDR10      -> listOf(value, 8192)
        MAIN10_HDR10_PLUS -> listOf(value)
    }
}

enum class AV1Profile(val value: Int, val label: String) {
    AUTO(-1, "Auto"),
    MAIN8(1,                 "Main 8"),
    MAIN10(2,                "Main 10"),
    MAIN10_HDR10(4096,       "Main 10 HDR10"),
    MAIN10_HDR10_PLUS(8192,  "Main 10 HDR10+");

    val compatibleValues: List<Int> get() = when (this) {
        AUTO              -> emptyList()
        MAIN8             -> listOf(value)
        MAIN10            -> listOf(value, 4096, 8192)
        MAIN10_HDR10      -> listOf(value, 8192)
        MAIN10_HDR10_PLUS -> listOf(value)
    }
}

enum class APVProfile(val value: Int, val label: String) {
    AUTO(-1, "Auto"),
    P422_10(1,               "422-10"),
    P444_10(2,               "444-10"),
    P422_12(4,               "422-12"),
    P422_10_HDR10(4096,      "422-10 HDR10"),
    P422_10_HDR10_PLUS(8192, "422-10 HDR10+");

    val compatibleValues: List<Int> get() = when (this) {
        AUTO               -> emptyList()
        P422_10            -> listOf(value, 4096, 8192)
        P444_10            -> listOf(value)
        P422_12            -> listOf(value)
        P422_10_HDR10      -> listOf(value, 8192)
        P422_10_HDR10_PLUS -> listOf(value)
    }
}

// ── Audio ─────────────────────────────────────────────────────────────────────

enum class AudioSourceOption(val label: String, val desc: String) {
    SYSTEM("Sistema interno",  "Audio de otras apps"),
    MIC("Micrófono",           "Entrada del micro"),
    BOTH("Sistema + Mic",      "Mezcla ambas fuentes"),
    NONE("Sin audio",          "Solo video"),
}

enum class ThemeMode(val label: String) {
    SYSTEM("Sistema"),
    LIGHT("Blanco"),
    DARK("Negro")
}

enum class AudioCodecOption(val mimeType: String, val label: String, val aacProfile: Int) {
    AAC("audio/mp4a-latm",     "AAC-LC",   2),
    AAC_HE("audio/mp4a-latm",  "AAC-HE",   5),
    OPUS("audio/opus",         "Opus",      0);
}

enum class AudioChannels(val mask: Int, val count: Int, val label: String) {
    MONO(AudioFormat.CHANNEL_IN_MONO,   1, "Mono"),
    STEREO(AudioFormat.CHANNEL_IN_STEREO, 2, "Estéreo"),
}

// ── Output ────────────────────────────────────────────────────────────────────

enum class OutputFormat(val label: String, val ext: String, val muxerFormat: Int) {
    MP4("MP4",   "mp4",  MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4),
    WEBM("WebM", "webm", MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM),
    OGG("OGG",   "ogg",  MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG),
    GP3("3GP",   "3gp",  MediaMuxer.OutputFormat.MUXER_OUTPUT_3GPP);

    /** Codecs de audio compatibles con este formato */
    val compatibleAudioCodecs: Set<AudioCodecOption> get() = when (this) {
        MP4, GP3   -> setOf(AudioCodecOption.AAC, AudioCodecOption.AAC_HE)
        WEBM, OGG  -> setOf(AudioCodecOption.OPUS)
    }
}

// ── Listas de opciones ────────────────────────────────────────────────────────

val FPS_OPTIONS = listOf(24, 30, 48, 60, 90, 120)

val VIDEO_BITRATE_OPTIONS = listOf(
    0       to "Automático",
    500     to "500 Kbps",
    1_000   to "1 Mbps",
    2_000   to "2 Mbps",
    3_000   to "3 Mbps",
    4_000   to "4 Mbps",
    5_000   to "5 Mbps",
    6_000   to "6 Mbps",
    8_000   to "8 Mbps",
    10_000  to "10 Mbps",
    12_000  to "12 Mbps",
    15_000  to "15 Mbps",
    20_000  to "20 Mbps",
    25_000  to "25 Mbps",
    30_000  to "30 Mbps",
    40_000  to "40 Mbps",
    50_000  to "50 Mbps",
    60_000  to "60 Mbps",
    80_000  to "80 Mbps",
    100_000 to "100 Mbps",
    120_000 to "120 Mbps",
    150_000 to "150 Mbps",
    200_000 to "200 Mbps",
)

val AUDIO_BITRATE_OPTIONS = listOf(
    32  to "32 kbps · Voz",
    64  to "64 kbps",
    96  to "96 kbps",
    128 to "128 kbps",
    192 to "192 kbps",
    256 to "256 kbps",
    320 to "320 kbps · Alta",
)

val SAMPLE_RATE_OPTIONS = listOf(
    44100 to "44.1 kHz",
    48000 to "48 kHz",
)

val IFRAME_OPTIONS = listOf(1, 2, 5, 10, 15, 30)

val COUNTDOWN_OPTIONS = listOf(
    0  to "Sin cuenta",
    3  to "3 segundos",
    5  to "5 segundos",
    10 to "10 segundos",
)

val MAX_DURATION_OPTIONS = listOf(
    0      to "Ilimitado",
    120    to "2 min",
    300    to "5 min",
    600    to "10 min",
    1800   to "30 min",
    3600   to "1 hora",
    7200   to "2 horas",
)

val MAX_SIZE_OPTIONS = listOf(
    0    to "Ilimitado",
    100  to "100 MB",
    500  to "500 MB",
    1000 to "1 GB",
    2000 to "2 GB",
    4000 to "4 GB",
)

val BATTERY_THRESHOLD_OPTIONS = listOf(5, 10, 15, 20, 30)

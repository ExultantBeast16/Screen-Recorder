package com.exul.screenrecorder.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore("recording_config")

class ConfigPreferences(context: Context) {

    private val ds = context.applicationContext.dataStore

    // ── Keys ──────────────────────────────────────────────────────────────────

    companion object {
        // Video
        private val K_VIDEO_CODEC_NAME   = stringPreferencesKey("video_codec_name")
        private val K_VIDEO_BITRATE      = intPreferencesKey("video_bitrate")
        private val K_BITRATE_MODE       = intPreferencesKey("bitrate_mode")
        private val K_FPS                = intPreferencesKey("fps")
        private val K_RESOLUTION         = intPreferencesKey("resolution")
        private val K_CUSTOM_W           = intPreferencesKey("custom_w")
        private val K_CUSTOM_H           = intPreferencesKey("custom_h")
        private val K_IFRAME             = intPreferencesKey("iframe")
        private val K_H264_PROFILE       = intPreferencesKey("h264_profile")
        private val K_H265_PROFILE       = intPreferencesKey("h265_profile")
        private val K_VARIABLE_FPS       = booleanPreferencesKey("variable_fps")
        // Audio
        private val K_AUDIO_SOURCE       = intPreferencesKey("audio_source")
        private val K_AUDIO_CODEC        = intPreferencesKey("audio_codec")
        private val K_AUDIO_BITRATE      = intPreferencesKey("audio_bitrate")
        private val K_SAMPLE_RATE        = intPreferencesKey("sample_rate")
        private val K_AUDIO_CHANNELS     = intPreferencesKey("audio_channels")
        // Output
        private val K_OUTPUT_FORMAT      = intPreferencesKey("output_format")
        private val K_OUTPUT_DIR         = stringPreferencesKey("output_dir")
        private val K_FILENAME_TPL       = stringPreferencesKey("filename_tpl")
        private val K_MAX_DURATION       = intPreferencesKey("max_duration")
        private val K_MAX_SIZE           = intPreferencesKey("max_size")
        // Behavior
        private val K_COUNTDOWN          = intPreferencesKey("countdown")
        private val K_STOP_SCREEN_OFF    = booleanPreferencesKey("stop_screen_off")
        private val K_STOP_LOW_BATTERY   = booleanPreferencesKey("stop_low_battery")
        private val K_BATTERY_THRESHOLD  = intPreferencesKey("battery_threshold")
        private val K_SHOW_METRICS       = booleanPreferencesKey("show_metrics")
        private val K_THEME_MODE         = intPreferencesKey("theme_mode")
    }

    // ── Flow ──────────────────────────────────────────────────────────────────

    val configFlow: Flow<RecordingConfig> = ds.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { p ->
            val def = RecordingConfig()
            val codecName = p[K_VIDEO_CODEC_NAME]
            val parsedCodec = if (!codecName.isNullOrBlank()) {
                runCatching { VideoCodec.valueOf(codecName) }.getOrDefault(def.videoCodec)
            } else def.videoCodec
            val raw = RecordingConfig(
                videoCodec          = parsedCodec,
                videoBitrateKbps    = p[K_VIDEO_BITRATE] ?: def.videoBitrateKbps,
                bitrateMode         = BitrateMode.entries.getOrElse(p[K_BITRATE_MODE] ?: 1) { def.bitrateMode },
                fps                 = p[K_FPS] ?: def.fps,
                resolution          = Resolution.entries.getOrElse(p[K_RESOLUTION] ?: 0) { def.resolution },
                customWidth         = p[K_CUSTOM_W] ?: def.customWidth,
                customHeight        = p[K_CUSTOM_H] ?: def.customHeight,
                iframeInterval      = p[K_IFRAME] ?: def.iframeInterval,
                h264Profile         = H264Profile.entries.getOrElse(p[K_H264_PROFILE] ?: 3) { def.h264Profile },
                h265Profile         = H265Profile.entries.getOrElse(p[K_H265_PROFILE] ?: 1) { def.h265Profile },
                variableFps         = p[K_VARIABLE_FPS] ?: def.variableFps,
                audioSource         = AudioSourceOption.entries.getOrElse(p[K_AUDIO_SOURCE] ?: 0) { def.audioSource },
                audioCodec          = AudioCodecOption.entries.getOrElse(p[K_AUDIO_CODEC] ?: 0) { def.audioCodec },
                audioBitrateKbps    = p[K_AUDIO_BITRATE] ?: def.audioBitrateKbps,
                sampleRate          = p[K_SAMPLE_RATE] ?: def.sampleRate,
                audioChannels       = AudioChannels.entries.getOrElse(p[K_AUDIO_CHANNELS] ?: 1) { def.audioChannels },
                outputFormat        = OutputFormat.entries.getOrElse(p[K_OUTPUT_FORMAT] ?: 0) { def.outputFormat },
                outputDirPath       = p[K_OUTPUT_DIR] ?: def.outputDirPath,
                fileNameTemplate    = p[K_FILENAME_TPL] ?: def.fileNameTemplate,
                maxDurationSec      = p[K_MAX_DURATION] ?: def.maxDurationSec,
                maxFileSizeMb       = p[K_MAX_SIZE] ?: def.maxFileSizeMb,
                countdownSec        = p[K_COUNTDOWN] ?: def.countdownSec,
                stopOnScreenOff     = p[K_STOP_SCREEN_OFF] ?: def.stopOnScreenOff,
                stopOnLowBattery    = p[K_STOP_LOW_BATTERY] ?: def.stopOnLowBattery,
                lowBatteryThreshold = p[K_BATTERY_THRESHOLD] ?: def.lowBatteryThreshold,
                showMetricsPanel    = p[K_SHOW_METRICS] ?: def.showMetricsPanel,
                themeMode           = ThemeMode.entries.getOrElse(p[K_THEME_MODE] ?: 0) { def.themeMode },
            )
            // Validar compatibilidad codec↔formato (protege contra migraciones de enum)
            if (raw.audioCodec !in raw.outputFormat.compatibleAudioCodecs) {
                raw.copy(audioCodec = raw.outputFormat.compatibleAudioCodecs.first())
            } else raw
        }

    // ── Save ──────────────────────────────────────────────────────────────────

    suspend fun save(c: RecordingConfig) {
        ds.edit { p ->
            p[K_VIDEO_CODEC_NAME]  = c.videoCodec.name
            p[K_VIDEO_BITRATE]     = c.videoBitrateKbps
            p[K_BITRATE_MODE]      = c.bitrateMode.ordinal
            p[K_FPS]               = c.fps
            p[K_RESOLUTION]        = c.resolution.ordinal
            p[K_CUSTOM_W]          = c.customWidth
            p[K_CUSTOM_H]          = c.customHeight
            p[K_IFRAME]            = c.iframeInterval
            p[K_H264_PROFILE]      = c.h264Profile.ordinal
            p[K_H265_PROFILE]      = c.h265Profile.ordinal
            p[K_VARIABLE_FPS]      = c.variableFps
            p[K_AUDIO_SOURCE]      = c.audioSource.ordinal
            p[K_AUDIO_CODEC]       = c.audioCodec.ordinal
            p[K_AUDIO_BITRATE]     = c.audioBitrateKbps
            p[K_SAMPLE_RATE]       = c.sampleRate
            p[K_AUDIO_CHANNELS]    = c.audioChannels.ordinal
            p[K_OUTPUT_FORMAT]     = c.outputFormat.ordinal
            p[K_OUTPUT_DIR]        = c.outputDirPath
            p[K_FILENAME_TPL]      = c.fileNameTemplate
            p[K_MAX_DURATION]      = c.maxDurationSec
            p[K_MAX_SIZE]          = c.maxFileSizeMb
            p[K_COUNTDOWN]         = c.countdownSec
            p[K_STOP_SCREEN_OFF]   = c.stopOnScreenOff
            p[K_STOP_LOW_BATTERY]  = c.stopOnLowBattery
            p[K_BATTERY_THRESHOLD] = c.lowBatteryThreshold
            p[K_SHOW_METRICS]      = c.showMetricsPanel
            p[K_THEME_MODE]        = c.themeMode.ordinal
        }
    }
}

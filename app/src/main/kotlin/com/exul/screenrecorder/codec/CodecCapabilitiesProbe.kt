package com.exul.screenrecorder.codec

import android.media.MediaCodecInfo.EncoderCapabilities
import android.media.MediaCodecList
import android.os.Build
import com.exul.screenrecorder.data.APVProfile
import com.exul.screenrecorder.data.AV1Profile
import com.exul.screenrecorder.data.BitrateMode
import com.exul.screenrecorder.data.H264Profile
import com.exul.screenrecorder.data.H265Profile
import com.exul.screenrecorder.data.SupportLevel
import com.exul.screenrecorder.data.VideoCodec
import com.exul.screenrecorder.data.VideoCodecCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface CodecProbeState {
    object Loading : CodecProbeState
    data class Success(val capabilities: VideoCodecCapabilities) : CodecProbeState
}

object CodecCapabilitiesProbe {

    suspend fun probe(): VideoCodecCapabilities = withContext(Dispatchers.Default) {
        val dumps = CapabilityDump.dump()
        val hwNames = dumps.filter { it.hardware }.map { it.name }
        val chip = ChipDetector.refine(ChipDetector.detect(), hwNames)
        val allEncoders = MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos
            .filter { it.isEncoder }

        val codecSupport = mutableMapOf<VideoCodec, SupportLevel>()
        val bitrateModes = mutableMapOf<VideoCodec, Map<BitrateMode, SupportLevel>>()
        val h264Support = mutableMapOf(H264Profile.AUTO to SupportLevel.SUPPORTED)
        val h265Support = mutableMapOf(H265Profile.AUTO to SupportLevel.SUPPORTED)
        val av1Support  = mutableMapOf(AV1Profile.AUTO to SupportLevel.SUPPORTED)
        val apvSupport  = mutableMapOf(APVProfile.AUTO to SupportLevel.SUPPORTED)

        val anyHwCore = dumps.any { it.hardware && it.surfaceInput && it.mime in setOf(Mime.HEVC, Mime.AVC, Mime.AV1) }
        codecSupport[VideoCodec.AUTO] = if (anyHwCore) SupportLevel.SUPPORTED else SupportLevel.PARTIAL

        for (vc in VideoCodec.entries) {
            if (vc == VideoCodec.AUTO) continue
            if (vc == VideoCodec.APV && Build.VERSION.SDK_INT < 36) {
                codecSupport[vc] = SupportLevel.UNSUPPORTED
                continue
            }
            val vcDumps = dumps.filter { it.mime.equals(vc.mimeType, ignoreCase = true) }
            if (vcDumps.isEmpty()) {
                codecSupport[vc] = SupportLevel.UNSUPPORTED
                continue
            }
            val hasHwSurface = vcDumps.any { it.hardware && it.surfaceInput }
            codecSupport[vc] = if (hasHwSurface) SupportLevel.SUPPORTED else SupportLevel.PARTIAL

            val matchingInfos = allEncoders.filter { info ->
                info.supportedTypes.any { it.equals(vc.mimeType, ignoreCase = true) }
            }
            val hwInfo = matchingInfos.firstOrNull { info ->
                if (Build.VERSION.SDK_INT >= 29) info.isHardwareAccelerated && !info.isSoftwareOnly
                else !info.name.lowercase().let { it.startsWith("omx.google.") || it.startsWith("c2.android.") }
            } ?: matchingInfos.firstOrNull()

            val primaryCaps = hwInfo?.let { runCatching { it.getCapabilitiesForType(vc.mimeType) }.getOrNull() }
            val otherCaps = matchingInfos
                .filter { it.name != hwInfo?.name }
                .mapNotNull { runCatching { it.getCapabilitiesForType(vc.mimeType) }.getOrNull() }

            if (primaryCaps != null) {
                bitrateModes[vc] = BitrateMode.entries.associateWith { mode ->
                    when {
                        primaryCaps.encoderCapabilities?.isBitrateModeSupported(mode.value) == true ->
                            SupportLevel.SUPPORTED
                        otherCaps.any { it.encoderCapabilities?.isBitrateModeSupported(mode.value) == true } ->
                            SupportLevel.PARTIAL
                        else -> SupportLevel.UNSUPPORTED
                    }
                }

                when (vc) {
                    VideoCodec.H264 -> H264Profile.entries.filter { it != H264Profile.AUTO }.forEach { p ->
                        h264Support[p] = detectProfileSupport(p.value, p.compatibleValues, primaryCaps, otherCaps)
                    }
                    VideoCodec.H265 -> H265Profile.entries.filter { it != H265Profile.AUTO }.forEach { p ->
                        h265Support[p] = detectProfileSupport(p.value, p.compatibleValues, primaryCaps, otherCaps)
                    }
                    VideoCodec.AV1 -> AV1Profile.entries.filter { it != AV1Profile.AUTO }.forEach { p ->
                        av1Support[p] = detectProfileSupport(p.value, p.compatibleValues, primaryCaps, otherCaps)
                    }
                    VideoCodec.APV -> APVProfile.entries.filter { it != APVProfile.AUTO }.forEach { p ->
                        apvSupport[p] = detectProfileSupport(p.value, p.compatibleValues, primaryCaps, otherCaps)
                    }
                    else -> Unit
                }
            }
        }

        // Para modo Automático, combinar modos soportados de los códecs hardware
        bitrateModes[VideoCodec.AUTO] = BitrateMode.entries.associateWith { mode ->
            val anySupported = listOf(VideoCodec.H265, VideoCodec.H264, VideoCodec.AV1).any {
                bitrateModes[it]?.get(mode) == SupportLevel.SUPPORTED
            }
            if (anySupported) SupportLevel.SUPPORTED else SupportLevel.PARTIAL
        }

        val vendorLabel = when (chip.family) {
            ChipFamily.QUALCOMM     -> "Snapdragon"
            ChipFamily.MEDIATEK     -> "MediaTek"
            ChipFamily.EXYNOS       -> "Exynos"
            ChipFamily.TENSOR       -> "Google Tensor"
            ChipFamily.UNISOC       -> "Unisoc"
            ChipFamily.KIRIN        -> "Kirin"
            ChipFamily.XIAOMI_XRING -> "Xiaomi XRING"
            ChipFamily.UNKNOWN      -> if (anyHwCore) "Hardware" else "Software"
        }

        VideoCodecCapabilities(
            videoCodecSupport = codecSupport,
            supportedBitrateModes = bitrateModes,
            h264ProfileSupport = h264Support,
            h265ProfileSupport = h265Support,
            av1ProfileSupport = av1Support,
            apvProfileSupport = apvSupport,
            detectedEncoderVendor = vendorLabel
        )
    }

    private fun detectProfileSupport(
        exactValue: Int,
        compatibleValues: List<Int>,
        primary: android.media.MediaCodecInfo.CodecCapabilities,
        others: List<android.media.MediaCodecInfo.CodecCapabilities>,
    ): SupportLevel = when {
        primary.profileLevels.any { it.profile == exactValue } -> SupportLevel.SUPPORTED
        primary.profileLevels.any { it.profile in compatibleValues } -> SupportLevel.PARTIAL
        others.any { caps -> caps.profileLevels.any { it.profile in compatibleValues } } -> SupportLevel.PARTIAL
        else -> SupportLevel.UNSUPPORTED
    }
}

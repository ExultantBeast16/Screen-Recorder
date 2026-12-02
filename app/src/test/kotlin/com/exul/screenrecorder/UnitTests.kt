package com.exul.screenrecorder

import com.exul.screenrecorder.codec.ChipDetector
import com.exul.screenrecorder.codec.ChipFamily
import com.exul.screenrecorder.data.*
import org.junit.Assert.*
import org.junit.Test

class UnitTests {

    @Test
    fun testOutputFormatAudioCodecs() {
        val mp4Codecs = OutputFormat.MP4.compatibleAudioCodecs
        assertTrue(mp4Codecs.contains(AudioCodecOption.AAC))
        assertTrue(mp4Codecs.contains(AudioCodecOption.AAC_HE))
        assertFalse(mp4Codecs.contains(AudioCodecOption.OPUS))

        val webmCodecs = OutputFormat.WEBM.compatibleAudioCodecs
        assertTrue(webmCodecs.contains(AudioCodecOption.OPUS))
        assertFalse(webmCodecs.contains(AudioCodecOption.AAC))

        val oggCodecs = OutputFormat.OGG.compatibleAudioCodecs
        assertTrue(oggCodecs.contains(AudioCodecOption.OPUS))
    }

    @Test
    fun testRecordingConfigDefaults() {
        val defaultConfig = RecordingConfig()

        assertEquals(VideoCodec.AUTO, defaultConfig.videoCodec)
        assertEquals(0, defaultConfig.videoBitrateKbps)
        assertEquals(BitrateMode.VBR, defaultConfig.bitrateMode)
        assertEquals(30, defaultConfig.fps)
        assertEquals(Resolution.ORIGINAL, defaultConfig.resolution)
        assertEquals(AudioSourceOption.SYSTEM, defaultConfig.audioSource)
        assertEquals(AudioCodecOption.AAC, defaultConfig.audioCodec)
        assertEquals(OutputFormat.MP4, defaultConfig.outputFormat)
    }

    @Test
    fun testVendorPrefixesMatching() {
        val qcomPrefixes = ChipDetector.vendorPrefixes(ChipFamily.QUALCOMM)
        assertTrue(qcomPrefixes.contains("c2.qti."))
        assertTrue(qcomPrefixes.contains("omx.qcom."))

        val mtkPrefixes = ChipDetector.vendorPrefixes(ChipFamily.MEDIATEK)
        assertTrue(mtkPrefixes.contains("c2.mtk."))
        assertTrue(mtkPrefixes.contains("omx.mtk."))

        val unisocPrefixes = ChipDetector.vendorPrefixes(ChipFamily.UNISOC)
        assertTrue(unisocPrefixes.contains("c2.unisoc."))
        assertTrue(unisocPrefixes.contains("c2.sprd."))
    }

    @Test
    fun testH264ProfilesMatching() {
        val high10Values = H264Profile.HIGH10.compatibleValues
        assertTrue(high10Values.contains(H264Profile.HIGH10.value))

        val highValues = H264Profile.HIGH.compatibleValues
        assertTrue(highValues.contains(H264Profile.HIGH.value))
    }

    @Test
    fun testAudioChannelsCount() {
        assertEquals(1, AudioChannels.MONO.count)
        assertEquals(2, AudioChannels.STEREO.count)
    }
}

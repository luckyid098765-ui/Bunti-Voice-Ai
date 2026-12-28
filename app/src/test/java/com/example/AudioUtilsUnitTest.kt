package com.example

import com.example.model.SpeechLanguage
import com.example.model.VoiceGenderPreference
import com.example.model.VoicePreset
import com.example.util.FileExportManager
import com.example.util.LanguageDetector
import com.example.util.Mp3Encoder
import com.example.util.WaveformSampler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sin

class AudioUtilsUnitTest {

    @Test
    fun allThreeVoiceStyles_haveDistinctGenderAndTuningAndPreviews() {
        assertEquals(3, VoicePreset.entries.size)

        val horror = VoicePreset.HORROR
        assertEquals("HORROR FEMALE", horror.buttonLabel)
        assertEquals(VoiceGenderPreference.FEMALE, horror.genderPreference)
        assertTrue(horror.defaultPitch < 0.9f)
        assertTrue(horror.defaultRate < 0.9f)

        val funny = VoicePreset.FUNNY
        assertEquals("FUNNY MALE", funny.buttonLabel)
        assertEquals(VoiceGenderPreference.MALE, funny.genderPreference)
        assertTrue(funny.defaultPitch > 1.15f)
        assertTrue(funny.defaultRate > 1.0f)

        val normal = VoicePreset.NORMAL
        assertEquals("NORMAL MALE", normal.buttonLabel)
        assertEquals(VoiceGenderPreference.MALE, normal.genderPreference)

        for (preset in VoicePreset.entries) {
            for (lang in SpeechLanguage.entries) {
                assertTrue(preset.previewScript(lang).isNotBlank())
            }
        }
    }

    @Test
    fun speechLanguages_containHindiDefaultEnglishAndBengali() {
        val entries = SpeechLanguage.entries
        assertEquals(3, entries.size)
        assertEquals(SpeechLanguage.HINDI, entries.first())
        assertEquals("hi-IN", SpeechLanguage.HINDI.code)
        assertEquals("en-IN", SpeechLanguage.ENGLISH.code)
        assertEquals("bn-IN", SpeechLanguage.BENGALI.code)
    }

    @Test
    fun languageDetector_accuratelyIdentifiesHindiEnglishBengali() {
        assertEquals(
            SpeechLanguage.HINDI,
            LanguageDetector.detectLanguage("नमस्ते दोस्तों, मैं बंटी हूँ!"),
        )
        assertEquals(
            SpeechLanguage.BENGALI,
            LanguageDetector.detectLanguage("নমস্কার বন্ধুরা, আমি বন্টি!"),
        )
        assertEquals(
            SpeechLanguage.ENGLISH,
            LanguageDetector.detectLanguage("Hello creators, welcome to Bunty AI Voice!"),
        )
        assertNull(LanguageDetector.detectLanguage("12345 !!! ..."))
    }

    @Test
    fun mp3Encoder_producesRealValidMpegLayer3FileFromPcmWav() {
        val wavFile = File.createTempFile("bunty_src_", ".wav")
        val mp3File = File.createTempFile("bunty_out_", ".mp3")
        try {
            val sampleRate = 22_050
            val sampleCount = sampleRate // 1 second of 440Hz tone
            val pcmBytes = ByteArray(sampleCount * 2)
            val shortBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            for (i in 0 until sampleCount) {
                val sample = (sin(2.0 * Math.PI * 440.0 * i / sampleRate) * 18000.0).toInt().toShort()
                shortBuf.put(sample)
            }
            wavFile.writeBytes(buildWavBytes(sampleRate, 1, 16, pcmBytes))

            var sawProgress = false
            val result = Mp3Encoder.encodeWavToMp3(
                wavFile = wavFile,
                outputMp3File = mp3File,
                title = "Test Tone",
                bitrateKbps = 96,
                onProgress = { pct -> if (pct > 0f) sawProgress = true },
            )
            assertTrue("Expected MP3 encode success but got: ${result.exceptionOrNull()}", result.isSuccess)
            assertTrue("Expected progress callback", sawProgress)
            assertTrue("MP3 file must exist", mp3File.exists())
            assertTrue("MP3 must be valid MPEG stream", Mp3Encoder.isValidMp3File(mp3File))
            assertTrue("MP3 should compress smaller than raw WAV", mp3File.length() < wavFile.length())
        } finally {
            wavFile.delete()
            mp3File.delete()
        }
    }

    @Test
    fun waveformSampler_parsesValidPcm16WavAndExtractsPeaks() {
        val tempFile = File.createTempFile("bunty_test_", ".wav")
        try {
            val sampleRate = 16_000
            val sampleCount = sampleRate
            val pcmBytes = ByteArray(sampleCount * 2)
            val shortBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            for (i in 0 until sampleCount) {
                val sample = (sin(2.0 * Math.PI * 440.0 * i / sampleRate) * 20000.0).toInt().toShort()
                shortBuf.put(sample)
            }
            tempFile.writeBytes(buildWavBytes(sampleRate, 1, 16, pcmBytes))

            val info = WaveformSampler.parseWavHeader(tempFile)
            assertNotNull(info)
            assertEquals(16_000, info!!.sampleRate)
            assertEquals(1, info.channels)
            assertEquals(16, info.bitsPerSample)
            assertEquals(1000L, info.durationMs)

            val peaks = WaveformSampler.extractPeaks(tempFile, barCount = 24)
            assertEquals(24, peaks.size)
            assertTrue(peaks.all { it in 0.1f..1.0f })
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun waveformSampler_rejectsEmptyOrInvalidFile() {
        val emptyFile = File.createTempFile("bunty_empty_", ".wav")
        try {
            emptyFile.writeBytes(ByteArray(12))
            assertNull(WaveformSampler.parseWavHeader(emptyFile))
        } finally {
            emptyFile.delete()
        }
    }

    @Test
    fun formattingHelpers_produceCleanReadouts() {
        assertEquals("0:00", FileExportManager.formatDuration(0L))
        assertEquals("1:05", FileExportManager.formatDuration(65_000L))
        assertEquals("512 B", FileExportManager.formatFileSize(512L))
        assertEquals("1.5 KB", FileExportManager.formatFileSize(1536L))
    }

    private fun buildWavBytes(
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int,
        pcmData: ByteArray,
    ): ByteArray {
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        val out = ByteArrayOutputStream(44 + pcmData.size)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + pcmData.size)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1)
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(blockAlign.toShort())
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(pcmData.size)
        out.write(header.array())
        out.write(pcmData)
        return out.toByteArray()
    }
}

package com.example

import com.example.model.SpeechLanguage
import com.example.model.VoiceGenderPreference
import com.example.model.VoicePreset
import com.example.util.ChunkMood
import com.example.util.FileExportManager
import com.example.util.LanguageDetector
import com.example.util.Mp3Encoder
import com.example.util.SpeechScriptProcessor
import com.example.util.WavChunkPart
import com.example.util.WavStitcher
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
import kotlin.math.abs
import kotlin.math.sin

class AudioUtilsUnitTest {

    @Test
    fun buntyOriginalAndOtherVoices_haveConsistentIdentityAndPreviews() {
        assertEquals(4, VoicePreset.entries.size)

        val original = VoicePreset.BUNTY_ORIGINAL
        assertEquals("Bunty Original Hindi Voice", original.title)
        assertEquals("BUNTY ORIGINAL", original.buttonLabel)
        assertEquals(VoiceGenderPreference.MALE, original.genderPreference)
        assertTrue(original.usesExpressiveModulation)
        assertTrue(original.defaultPitch in 1.0f..1.15f)
        assertTrue(original.defaultRate in 0.98f..1.10f)

        val horror = VoicePreset.HORROR
        assertEquals("HORROR FEMALE", horror.buttonLabel)
        assertEquals(VoiceGenderPreference.FEMALE, horror.genderPreference)

        val funny = VoicePreset.FUNNY
        assertEquals("FUNNY MALE", funny.buttonLabel)
        assertEquals(VoiceGenderPreference.MALE, funny.genderPreference)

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
    fun speechScriptProcessor_splitsHindiDandaAndAssignsExpressivePauses() {
        val script = "नमस्ते दोस्तों! आज एक बड़ी कहानी सुनते हैं... क्या आप तैयार हैं? चलो शुरू करते हैं।"
        val chunks = SpeechScriptProcessor.buildExpressiveChunks(script, VoicePreset.BUNTY_ORIGINAL)
        assertEquals(4, chunks.size)
        assertEquals(ChunkMood.EXCITED, chunks[0].mood)
        assertEquals(ChunkMood.SUSPENSE, chunks[1].mood)
        assertEquals(ChunkMood.QUESTION, chunks[2].mood)
        assertEquals(ChunkMood.NORMAL, chunks[3].mood)
        // Bounded modulation keeps the locked Bunty voice identity consistent
        assertTrue(chunks.all { abs(it.pitchOffset) <= 0.06f })
        assertTrue(chunks.all { it.pauseAfterMs >= 100 })
    }

    @Test
    fun wavStitcherAndMp3Encoder_masterMultiChunkAudioIntoValidMp3() {
        val c1 = File.createTempFile("bunty_c1_", ".wav")
        val c2 = File.createTempFile("bunty_c2_", ".wav")
        val stitched = File.createTempFile("bunty_master_", ".wav")
        val mp3Out = File.createTempFile("bunty_master_", ".mp3")
        try {
            val sr = 22_050
            c1.writeBytes(buildToneWav(sr, 440.0, durationMs = 400, amplitude = 8000.0))
            c2.writeBytes(buildToneWav(sr, 520.0, durationMs = 400, amplitude = 8000.0))

            val stitchResult = WavStitcher.stitchAndMaster(
                parts = listOf(
                    WavChunkPart(c1, pauseAfterMs = 250),
                    WavChunkPart(c2, pauseAfterMs = 150),
                ),
                outputFile = stitched,
            )
            assertTrue("Stitch failed: ${stitchResult.exceptionOrNull()}", stitchResult.isSuccess)
            val info = WaveformSampler.parseWavHeader(stitched)
            assertNotNull(info)
            // Expected ~400 + 250 + 400 + 150 = 1200ms
            assertTrue("Duration should be ~1200ms, got ${info!!.durationMs}", info.durationMs in 1150L..1260L)

            val mp3Result = Mp3Encoder.encodeWavToMp3(
                wavFile = stitched,
                outputMp3File = mp3Out,
                title = "Bunty Original Hindi Voice",
                bitrateKbps = 128,
            )
            assertTrue("MP3 failed: ${mp3Result.exceptionOrNull()}", mp3Result.isSuccess)
            assertTrue("Invalid MP3 stream", Mp3Encoder.isValidMp3File(mp3Out))
            assertTrue("MP3 should be smaller than WAV", mp3Out.length() < stitched.length())
        } finally {
            c1.delete()
            c2.delete()
            stitched.delete()
            mp3Out.delete()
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
        assertEquals(SpeechLanguage.HINDI, LanguageDetector.detectLanguage("नमस्ते दोस्तों, मैं बंटी हूँ!"))
        assertEquals(SpeechLanguage.BENGALI, LanguageDetector.detectLanguage("নমস্কার বন্ধুরা, আমি বন্টি!"))
        assertEquals(SpeechLanguage.ENGLISH, LanguageDetector.detectLanguage("Hello creators!"))
        assertNull(LanguageDetector.detectLanguage("12345 !!! ..."))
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

    private fun buildToneWav(
        sampleRate: Int,
        freqHz: Double,
        durationMs: Int,
        amplitude: Double,
    ): ByteArray {
        val sampleCount = (sampleRate * durationMs) / 1000
        val pcmBytes = ByteArray(sampleCount * 2)
        val shortBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        for (i in 0 until sampleCount) {
            val s = (sin(2.0 * Math.PI * freqHz * i / sampleRate) * amplitude).toInt().toShort()
            shortBuf.put(s)
        }
        val byteRate = sampleRate * 2
        val out = ByteArrayOutputStream(44 + pcmBytes.size)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + pcmBytes.size)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1)
        header.putShort(1)
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(2)
        header.putShort(16)
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(pcmBytes.size)
        out.write(header.array())
        out.write(pcmBytes)
        return out.toByteArray()
    }
}

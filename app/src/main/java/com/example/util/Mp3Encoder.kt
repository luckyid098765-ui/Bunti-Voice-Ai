package com.example.util

import android.util.Log
import de.sciss.jump3r.mp3.BitStream
import de.sciss.jump3r.mp3.GainAnalysis
import de.sciss.jump3r.mp3.ID3Tag
import de.sciss.jump3r.mp3.Lame
import de.sciss.jump3r.mp3.MPEGMode
import de.sciss.jump3r.mp3.Presets
import de.sciss.jump3r.mp3.PsyModel
import de.sciss.jump3r.mp3.Quantize
import de.sciss.jump3r.mp3.QuantizePVT
import de.sciss.jump3r.mp3.Reservoir
import de.sciss.jump3r.mp3.Takehiro
import de.sciss.jump3r.mp3.VBRTag
import de.sciss.jump3r.mp3.VbrMode
import de.sciss.jump3r.mp3.Version
import de.sciss.jump3r.mpg.Common
import de.sciss.jump3r.mpg.Interface
import de.sciss.jump3r.mpg.MPGLib
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object Mp3Encoder {
    private const val TAG = "Mp3Encoder"
    private const val CHUNK_SAMPLES = 4096

    /**
     * Encodes a real 16-bit PCM WAV file into a genuine, universally playable
     * MPEG Audio Layer III (.mp3) file using pure-Java open-source LAME (jump3r).
     * Requires zero paid APIs, zero network, and zero native .so binaries.
     */
    fun encodeWavToMp3(
        wavFile: File,
        outputMp3File: File,
        title: String = "Bunty AI Voice",
        bitrateKbps: Int = 128,
        onProgress: (Float) -> Unit = {},
    ): Result<File> = runCatching {
        val wavInfo = WaveformSampler.parseWavHeader(wavFile)
            ?: error("Source WAV audio is unreadable or empty. Please regenerate the voice first.")
        if (wavInfo.bitsPerSample != 16) {
            error("Unsupported WAV bit depth (${wavInfo.bitsPerSample}-bit). Expected 16-bit PCM.")
        }
        if (wavInfo.dataSize <= 0L) {
            error("Source WAV contains no audio samples.")
        }

        if (outputMp3File.exists()) outputMp3File.delete()
        outputMp3File.parentFile?.mkdirs()

        val (lame, id3) = createWiredLame()
        val gfp = lame.lame_init()
        try {
            id3.id3tag_init(gfp)
            id3.id3tag_set_title(gfp, title)
            id3.id3tag_set_artist(gfp, "Bunty AI Voice")
            val outRate = selectValidMp3SampleRate(wavInfo.sampleRate)
            gfp.num_channels = wavInfo.channels.coerceIn(1, 2)
            gfp.in_samplerate = wavInfo.sampleRate
            gfp.out_samplerate = outRate
            gfp.mode = if (gfp.num_channels == 1) MPEGMode.MONO else MPEGMode.JOINT_STEREO
            gfp.VBR = VbrMode.vbr_off
            gfp.brate = selectValidBitrate(outRate, bitrateKbps)
            gfp.quality = 5 // fast & crisp speech quality on mobile CPUs
            gfp.bWriteVbrTag = false

            val initRc = lame.lame_init_params(gfp)
            if (initRc < 0) {
                error("Could not initialize MP3 encoder (code $initRc).")
            }

            val bytesPerSample = 2
            val frameBytes = gfp.num_channels * bytesPerSample
            val readBuffer = ByteArray(CHUNK_SAMPLES * frameBytes)
            val leftSamples = IntArray(CHUNK_SAMPLES)
            val rightSamples = IntArray(CHUNK_SAMPLES)
            val mp3BufferSize = (1.25 * CHUNK_SAMPLES + 7200).toInt()
            val mp3Buffer = ByteArray(mp3BufferSize)

            FileInputStream(wavFile).use { fis ->
                FileOutputStream(outputMp3File).use { fos ->
                    // Skip WAV header cleanly to reach raw PCM data chunk
                    var skipped = 0L
                    while (skipped < wavInfo.dataOffset) {
                        val s = fis.skip(wavInfo.dataOffset - skipped)
                        if (s <= 0) break
                        skipped += s
                    }

                    var remaining = wavInfo.dataSize
                    var processed = 0L

                    while (remaining > 0L) {
                        val maxRead = remaining.coerceAtMost(readBuffer.size.toLong()).toInt()
                        val bytesRead = fis.read(readBuffer, 0, maxRead)
                        if (bytesRead <= 0) break

                        val sampleFrames = bytesRead / frameBytes
                        if (sampleFrames <= 0) break

                        var offset = 0
                        if (gfp.num_channels == 1) {
                            for (i in 0 until sampleFrames) {
                                val lo = readBuffer[offset].toInt() and 0xFF
                                val hi = readBuffer[offset + 1].toInt()
                                val sample16 = ((hi shl 8) or lo).toShort().toInt()
                                val scaled32 = sample16 shl 16
                                leftSamples[i] = scaled32
                                rightSamples[i] = scaled32
                                offset += 2
                            }
                        } else {
                            for (i in 0 until sampleFrames) {
                                val lLo = readBuffer[offset].toInt() and 0xFF
                                val lHi = readBuffer[offset + 1].toInt()
                                val l16 = ((lHi shl 8) or lLo).toShort().toInt()
                                leftSamples[i] = l16 shl 16

                                val rLo = readBuffer[offset + 2].toInt() and 0xFF
                                val rHi = readBuffer[offset + 3].toInt()
                                val r16 = ((rHi shl 8) or rLo).toShort().toInt()
                                rightSamples[i] = r16 shl 16
                                offset += 4
                            }
                        }

                        val encoded = lame.lame_encode_buffer_int(
                            gfp,
                            leftSamples,
                            rightSamples,
                            sampleFrames,
                            mp3Buffer,
                            0,
                            mp3BufferSize,
                        )
                        if (encoded < 0) {
                            error("MP3 encoding failed (code $encoded).")
                        }
                        if (encoded > 0) {
                            fos.write(mp3Buffer, 0, encoded)
                        }

                        val consumed = (sampleFrames * frameBytes).toLong()
                        remaining -= consumed
                        processed += consumed
                        onProgress((processed.toFloat() / wavInfo.dataSize.toFloat()).coerceIn(0f, 0.95f))
                    }

                    val flushed = lame.lame_encode_flush(gfp, mp3Buffer, 0, mp3BufferSize)
                    if (flushed > 0) {
                        fos.write(mp3Buffer, 0, flushed)
                    }
                    fos.flush()
                }
            }
        } finally {
            runCatching { lame.lame_close(gfp) }
        }

        if (!isValidMp3File(outputMp3File)) {
            runCatching { outputMp3File.delete() }
            error("Generated MP3 failed verification (missing valid MPEG audio frame).")
        }
        onProgress(1f)
        outputMp3File
    }.onFailure { err ->
        runCatching { Log.e(TAG, "MP3 encoding failed for title=$title", err) }
    }

    /**
     * Checks that a file exists, is non-trivial, and begins with either an ID3 header
     * or a genuine MPEG audio frame sync marker (0xFF followed by 0xE0 mask).
     */
    fun isValidMp3File(file: File): Boolean {
        if (!file.exists() || file.length() < 256L) return false
        return runCatching {
            FileInputStream(file).use { fis ->
                val header = ByteArray(16)
                val read = fis.read(header)
                if (read < 4) return@use false
                // Check for ID3v2 header
                if (header[0] == 'I'.code.toByte() &&
                    header[1] == 'D'.code.toByte() &&
                    header[2] == '3'.code.toByte()
                ) {
                    return@use true
                }
                // Check for MPEG frame sync (11 set bits: 0xFF and (byte & 0xE0) == 0xE0)
                for (i in 0 until read - 1) {
                    val b0 = header[i].toInt() and 0xFF
                    val b1 = header[i + 1].toInt() and 0xFF
                    if (b0 == 0xFF && (b1 and 0xE0) == 0xE0) {
                        return@use true
                    }
                }
                false
            }
        }.getOrDefault(false)
    }

    private fun selectValidMp3SampleRate(inputRate: Int): Int = when {
        inputRate >= 44_100 -> 44_100
        inputRate >= 32_000 -> 32_000
        inputRate >= 24_000 -> 24_000
        inputRate >= 22_050 -> 22_050
        inputRate >= 16_000 -> 16_000
        inputRate >= 12_000 -> 12_000
        inputRate >= 11_025 -> 11_025
        else -> 8_000
    }

    private fun selectValidBitrate(sampleRate: Int, desiredKbps: Int): Int = when {
        sampleRate >= 32_000 -> desiredKbps.coerceIn(64, 192)
        sampleRate >= 16_000 -> desiredKbps.coerceIn(48, 128)
        else -> 64
    }

    private fun createWiredLame(): Pair<Lame, ID3Tag> {
        val lame = Lame()
        val ga = GainAnalysis()
        val bs = BitStream()
        val p = Presets()
        val qupvt = QuantizePVT()
        val qu = Quantize()
        val vbr = VBRTag()
        val ver = Version()
        val id3 = ID3Tag()
        val rv = Reservoir()
        val tak = Takehiro()
        val mpg = MPGLib()
        val psy = PsyModel()

        lame.setModules(ga, bs, p, qupvt, qu, vbr, ver, id3, mpg)
        bs.setModules(ga, mpg, ver, vbr)
        id3.setModules(bs, ver)
        p.setModules(lame)
        qu.setModules(bs, rv, qupvt, tak)
        qupvt.setModules(tak, rv, psy)
        rv.setModules(bs)
        tak.setModules(qupvt)
        vbr.setModules(lame, bs, ver)
        mpg.setModules(Interface(), Common())
        return lame to id3
    }
}

package com.example.util

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt

data class WavChunkPart(
    val file: File,
    val pauseAfterMs: Int,
)

object WavStitcher {
    /**
     * Merges one or more synthesized PCM16 WAV segments into a single broadcast-ready
     * WAV file with natural silence pauses, 6ms anti-click boundary fades, and gentle
     * peak normalization (-1.5 dBFS) so the audio sounds powerful and consistent.
     */
    fun stitchAndMaster(
        parts: List<WavChunkPart>,
        outputFile: File,
    ): Result<File> = runCatching {
        require(parts.isNotEmpty()) { "No audio chunks to stitch." }
        val firstInfo = WaveformSampler.parseWavHeader(parts.first().file)
            ?: error("First audio segment could not be read.")
        if (firstInfo.bitsPerSample != 16) {
            error("Unsupported audio bit depth (${firstInfo.bitsPerSample}-bit).")
        }

        val targetRate = firstInfo.sampleRate
        val targetChannels = firstInfo.channels.coerceIn(1, 2)
        val decodedSegments = mutableListOf<Pair<ShortArray, Int>>()
        var globalPeak = 1

        for (part in parts) {
            val info = WaveformSampler.parseWavHeader(part.file) ?: continue
            if (info.bitsPerSample != 16 || info.dataSize <= 0L) continue
            val rawSamples = readPcm16Data(part.file, info.dataOffset, info.dataSize)
            val monoOrMatched = matchChannels(rawSamples, info.channels, targetChannels)
            val resampled = if (info.sampleRate != targetRate) {
                resampleFrames(monoOrMatched, targetChannels, info.sampleRate, targetRate)
            } else {
                monoOrMatched
            }
            applyEdgeFade(resampled, targetChannels, targetRate, fadeMs = 6)
            for (s in resampled) {
                val amp = abs(s.toInt())
                if (amp > globalPeak) globalPeak = amp
            }
            decodedSegments.add(resampled to part.pauseAfterMs.coerceIn(0, 1200))
        }

        if (decodedSegments.isEmpty()) {
            error("No valid PCM audio samples were generated.")
        }

        // Gentle studio loudness leveling to ~84% full-scale (-1.5 dBFS) without clipping
        val desiredPeak = 27_500.0
        val gain = if (globalPeak in 100..26_000) {
            (desiredPeak / globalPeak.toDouble()).coerceIn(1.0, 2.2)
        } else if (globalPeak > 31_000) {
            desiredPeak / globalPeak.toDouble()
        } else {
            1.0
        }

        var totalSamples = 0L
        decodedSegments.forEachIndexed { idx, (samples, pauseMs) ->
            totalSamples += samples.size
            if (idx < decodedSegments.lastIndex || pauseMs > 0) {
                val pauseFrames = (targetRate.toLong() * pauseMs) / 1000L
                totalSamples += pauseFrames * targetChannels
            }
        }
        val totalDataBytes = totalSamples * 2L
        if (totalDataBytes <= 0L) {
            error("Stitched audio buffer was empty.")
        }

        outputFile.parentFile?.mkdirs()
        if (outputFile.exists()) outputFile.delete()

        FileOutputStream(outputFile).use { fos ->
            fos.write(buildWavHeader(targetRate, targetChannels, 16, totalDataBytes))
            decodedSegments.forEachIndexed { idx, (samples, pauseMs) ->
                if (gain != 1.0) {
                    for (i in samples.indices) {
                        samples[i] = (samples[i] * gain).roundToInt()
                            .coerceIn(-32767, 32767)
                            .toShort()
                    }
                }
                fos.write(shortsToLittleEndianBytes(samples))
                if (idx < decodedSegments.lastIndex || pauseMs > 0) {
                    val pauseFrames = (targetRate.toLong() * pauseMs) / 1000L
                    val silenceBytes = (pauseFrames * targetChannels * 2L).toInt()
                    if (silenceBytes > 0) {
                        writeSilence(fos, silenceBytes)
                    }
                }
            }
            fos.flush()
        }

        if (!outputFile.exists() || outputFile.length() <= 44L) {
            error("Mastered WAV verification failed.")
        }
        outputFile
    }

    private fun readPcm16Data(file: File, dataOffset: Long, dataSize: Long): ShortArray {
        val bytes = ByteArray(dataSize.toInt())
        FileInputStream(file).use { fis ->
            var skipped = 0L
            while (skipped < dataOffset) {
                val s = fis.skip(dataOffset - skipped)
                if (s <= 0) break
                skipped += s
            }
            var offset = 0
            while (offset < bytes.size) {
                val read = fis.read(bytes, offset, bytes.size - offset)
                if (read <= 0) break
                offset += read
            }
        }
        val shorts = ShortArray(bytes.size / 2)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
        return shorts
    }

    private fun matchChannels(input: ShortArray, srcChannels: Int, dstChannels: Int): ShortArray {
        if (srcChannels == dstChannels) return input
        if (srcChannels == 1 && dstChannels == 2) {
            val out = ShortArray(input.size * 2)
            for (i in input.indices) {
                out[i * 2] = input[i]
                out[i * 2 + 1] = input[i]
            }
            return out
        }
        // Stereo -> Mono
        val frames = input.size / srcChannels.coerceAtLeast(1)
        val out = ShortArray(frames)
        for (f in 0 until frames) {
            var sum = 0
            for (c in 0 until srcChannels) {
                sum += input[f * srcChannels + c]
            }
            out[f] = (sum / srcChannels).toShort()
        }
        return out
    }

    private fun resampleFrames(
        input: ShortArray,
        channels: Int,
        srcRate: Int,
        dstRate: Int,
    ): ShortArray {
        if (srcRate <= 0 || srcRate == dstRate || input.isEmpty()) return input
        val srcFrames = input.size / channels
        val dstFrames = ((srcFrames.toLong() * dstRate) / srcRate).toInt().coerceAtLeast(1)
        val out = ShortArray(dstFrames * channels)
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        for (f in 0 until dstFrames) {
            val pos = f * ratio
            val i0 = pos.toInt().coerceIn(0, srcFrames - 1)
            val i1 = (i0 + 1).coerceIn(0, srcFrames - 1)
            val frac = pos - i0
            for (c in 0 until channels) {
                val s0 = input[i0 * channels + c].toDouble()
                val s1 = input[i1 * channels + c].toDouble()
                out[f * channels + c] = (s0 + (s1 - s0) * frac)
                    .roundToInt()
                    .coerceIn(-32767, 32767)
                    .toShort()
            }
        }
        return out
    }

    private fun applyEdgeFade(samples: ShortArray, channels: Int, sampleRate: Int, fadeMs: Int) {
        val totalFrames = samples.size / channels
        val fadeFrames = ((sampleRate * fadeMs) / 1000).coerceAtMost(totalFrames / 4)
        if (fadeFrames <= 1) return
        for (f in 0 until fadeFrames) {
            val gainIn = f.toFloat() / fadeFrames.toFloat()
            val gainOut = (fadeFrames - f).toFloat() / fadeFrames.toFloat()
            val tailFrame = totalFrames - fadeFrames + f
            for (c in 0 until channels) {
                val headIdx = f * channels + c
                val tailIdx = tailFrame * channels + c
                samples[headIdx] = (samples[headIdx] * gainIn).roundToInt().toShort()
                samples[tailIdx] = (samples[tailIdx] * gainOut).roundToInt().toShort()
            }
        }
    }

    private fun shortsToLittleEndianBytes(shorts: ShortArray): ByteArray {
        val bytes = ByteArray(shorts.size * 2)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(shorts)
        return bytes
    }

    private fun writeSilence(fos: FileOutputStream, byteCount: Int) {
        val zeros = ByteArray(4096)
        var remaining = byteCount
        while (remaining > 0) {
            val writeLen = remaining.coerceAtMost(zeros.size)
            fos.write(zeros, 0, writeLen)
            remaining -= writeLen
        }
    }

    private fun buildWavHeader(
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int,
        dataSizeBytes: Long,
    ): ByteArray {
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt((36L + dataSizeBytes).toInt())
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1) // PCM
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(blockAlign.toShort())
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataSizeBytes.toInt())
        return header.array()
    }
}

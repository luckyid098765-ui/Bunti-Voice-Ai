package com.example.util

import java.io.File
import java.io.RandomAccessFile
import kotlin.math.abs
import kotlin.math.max

data class WavInfo(
    val sampleRate: Int,
    val channels: Int,
    val bitsPerSample: Int,
    val dataOffset: Long,
    val dataSize: Long,
    val durationMs: Long,
)

object WaveformSampler {
    fun parseWavHeader(file: File): WavInfo? {
        if (!file.exists() || file.length() <= 44L) return null
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val riff = ByteArray(4)
                if (raf.read(riff) != 4 || String(riff) != "RIFF") return null
                raf.skipBytes(4) // file size
                val wave = ByteArray(4)
                if (raf.read(wave) != 4 || String(wave) != "WAVE") return null

                var sampleRate = 22050
                var channels = 1
                var bitsPerSample = 16
                var dataOffset = -1L
                var dataSize = -1L
                var foundFmt = false

                while (raf.filePointer + 8 <= raf.length()) {
                    val chunkIdBytes = ByteArray(4)
                    if (raf.read(chunkIdBytes) != 4) break
                    val chunkId = String(chunkIdBytes)
                    val chunkSize = readUInt32LE(raf)
                    if (chunkSize < 0L) break

                    when (chunkId) {
                        "fmt " -> {
                            if (chunkSize >= 16) {
                                val fmtStart = raf.filePointer
                                raf.skipBytes(2) // audio format
                                channels = readUInt16LE(raf)
                                sampleRate = readUInt32LE(raf).toInt()
                                raf.skipBytes(6) // byteRate + blockAlign
                                bitsPerSample = readUInt16LE(raf)
                                foundFmt = true
                                raf.seek(fmtStart + chunkSize + (chunkSize and 1L))
                            } else {
                                raf.skipBytes(chunkSize.toInt())
                            }
                        }
                        "data" -> {
                            dataOffset = raf.filePointer
                            dataSize = chunkSize.coerceAtMost(raf.length() - dataOffset)
                            break
                        }
                        else -> {
                            val skip = chunkSize + (chunkSize and 1L)
                            if (raf.filePointer + skip > raf.length()) break
                            raf.seek(raf.filePointer + skip)
                        }
                    }
                }

                if (!foundFmt || dataOffset < 0L || dataSize <= 0L || sampleRate <= 0 || channels <= 0) {
                    return null
                }
                val bytesPerSample = max(1, bitsPerSample / 8)
                val bytesPerSecond = sampleRate.toLong() * channels * bytesPerSample
                val durationMs = if (bytesPerSecond > 0L) {
                    (dataSize * 1000L) / bytesPerSecond
                } else {
                    0L
                }
                WavInfo(
                    sampleRate = sampleRate,
                    channels = channels,
                    bitsPerSample = bitsPerSample,
                    dataOffset = dataOffset,
                    dataSize = dataSize,
                    durationMs = durationMs,
                )
            }
        }.getOrNull()
    }

    fun extractPeaks(file: File, barCount: Int = 44): List<Float> {
        val info = parseWavHeader(file) ?: return List(barCount) { 0.18f }
        if (info.bitsPerSample != 16 || info.dataSize <= 2L) {
            return List(barCount) { 0.25f }
        }
        return runCatching {
            val totalSamples = (info.dataSize / 2L).coerceAtLeast(1L)
            val samplesPerBar = (totalSamples / barCount).coerceAtLeast(1L)
            val rawPeaks = FloatArray(barCount)
            RandomAccessFile(file, "r").use { raf ->
                val step = max(1L, samplesPerBar / 64L)
                val buf = ByteArray(2)
                for (bar in 0 until barCount) {
                    val startSample = bar * samplesPerBar
                    val endSample = ((bar + 1) * samplesPerBar).coerceAtMost(totalSamples)
                    var peak = 0
                    var s = startSample
                    while (s < endSample) {
                        val pos = info.dataOffset + s * 2L
                        if (pos + 2L > raf.length()) break
                        raf.seek(pos)
                        if (raf.read(buf) == 2) {
                            val sample = ((buf[1].toInt() shl 8) or (buf[0].toInt() and 0xFF)).toShort().toInt()
                            val amp = abs(sample)
                            if (amp > peak) peak = amp
                        }
                        s += step
                    }
                    rawPeaks[bar] = peak / 32768f
                }
            }
            val maxPeak = rawPeaks.maxOrNull()?.coerceAtLeast(0.05f) ?: 1f
            rawPeaks.map { value -> (value / maxPeak).coerceIn(0.10f, 1.0f) }
        }.getOrElse { List(barCount) { 0.25f } }
    }

    private fun readUInt16LE(raf: RandomAccessFile): Int {
        val b0 = raf.read() and 0xFF
        val b1 = raf.read() and 0xFF
        return b0 or (b1 shl 8)
    }

    private fun readUInt32LE(raf: RandomAccessFile): Long {
        val b0 = (raf.read() and 0xFF).toLong()
        val b1 = (raf.read() and 0xFF).toLong()
        val b2 = (raf.read() and 0xFF).toLong()
        val b3 = (raf.read() and 0xFF).toLong()
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }
}

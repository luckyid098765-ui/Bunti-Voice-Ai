package com.example.util

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

object AudioTranscoder {
    private const val TAG = "AudioTranscoder"
    private const val TIMEOUT_US = 10_000L

    /**
     * Converts a real PCM16 WAV file produced by TextToSpeech into a compact,
     * widely compatible AAC/M4A file using Android's built-in MediaCodec + MediaMuxer.
     */
    fun wavToM4a(wavFile: File, outputM4aFile: File): Result<File> = runCatching {
        val wavInfo = WaveformSampler.parseWavHeader(wavFile)
            ?: error("Generated WAV file is unreadable or incomplete.")
        if (wavInfo.bitsPerSample != 16) {
            error("Unsupported WAV bit depth (${wavInfo.bitsPerSample}-bit). Please export WAV instead.")
        }

        if (outputM4aFile.exists()) outputM4aFile.delete()

        val format = MediaFormat.createAudioFormat(
            MediaFormat.MIMETYPE_AUDIO_AAC,
            wavInfo.sampleRate,
            wavInfo.channels,
        ).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, if (wavInfo.sampleRate >= 22050) 128_000 else 64_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
        }

        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        val muxer = MediaMuxer(outputM4aFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false

        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            FileInputStream(wavFile).use { fis ->
                var skipped = 0L
                while (skipped < wavInfo.dataOffset) {
                    val s = fis.skip(wavInfo.dataOffset - skipped)
                    if (s <= 0) break
                    skipped += s
                }

                val bufferInfo = MediaCodec.BufferInfo()
                val readChunk = ByteArray(4096)
                val bytesPerFrame = wavInfo.channels * 2
                var totalBytesRead = 0L
                var inputDone = false
                var outputDone = false
                var presentationTimeUs = 0L

                while (!outputDone) {
                    if (!inputDone) {
                        val inIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                        if (inIndex >= 0) {
                            val inputBuffer = codec.getInputBuffer(inIndex) ?: continue
                            inputBuffer.clear()
                            val remaining = (wavInfo.dataSize - totalBytesRead).coerceAtLeast(0L)
                            val maxRead = min(
                                min(inputBuffer.capacity().toLong(), readChunk.size.toLong()),
                                remaining,
                            ).toInt()
                            val read = if (maxRead > 0) fis.read(readChunk, 0, maxRead) else -1
                            if (read <= 0) {
                                codec.queueInputBuffer(
                                    inIndex,
                                    0,
                                    0,
                                    presentationTimeUs,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                )
                                inputDone = true
                            } else {
                                inputBuffer.put(readChunk, 0, read)
                                val frames = read / bytesPerFrame
                                codec.queueInputBuffer(inIndex, 0, read, presentationTimeUs, 0)
                                presentationTimeUs += (frames * 1_000_000L) / wavInfo.sampleRate
                                totalBytesRead += read
                            }
                        }
                    }

                    val outIndex = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                    when {
                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            check(!muxerStarted) { "Muxer format changed twice." }
                            trackIndex = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                        outIndex >= 0 -> {
                            val encodedData = codec.getOutputBuffer(outIndex)
                            if (encodedData != null && bufferInfo.size > 0 && muxerStarted) {
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                    encodedData.position(bufferInfo.offset)
                                    encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                    muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                                }
                            }
                            codec.releaseOutputBuffer(outIndex, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                    }
                }
            }
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            if (muxerStarted) {
                runCatching { muxer.stop() }
            }
            runCatching { muxer.release() }
        }

        if (!outputM4aFile.exists() || outputM4aFile.length() < 128L) {
            error("Encoded M4A file was empty. Try exporting as WAV.")
        }
        outputM4aFile
    }.onFailure { Log.e(TAG, "WAV to M4A transcode failed", it) }

    /**
     * Decodes a picked audio file (WAV, M4A, MP3, OGG, etc.) into 16kHz mono 16-bit PCM
     * and writes it to [pcmOutputStream] for API 33+ SpeechRecognizer EXTRA_AUDIO_SOURCE.
     */
    fun decodeUriTo16kMonoPcm(
        context: Context,
        sourceUri: Uri,
        pcmOutputStream: OutputStream,
        maxDurationMs: Long = 120_000L,
    ): Result<Int> = runCatching {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var totalBytesWritten = 0
        try {
            extractor.setDataSource(context, sourceUri, null)
            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val trackFormat = extractor.getTrackFormat(i)
                val mime = trackFormat.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputFormat = trackFormat
                    break
                }
            }
            if (audioTrackIndex < 0 || inputFormat == null) {
                error("No audio track found in the selected file.")
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!
            var srcSampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                16_000
            }
            var srcChannels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else {
                1
            }

            val decoder = MediaCodec.createDecoderByType(mime)
            codec = decoder
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()

            val targetSampleRate = 16_000
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var resamplePos = 0.0
            val maxBytes = ((maxDurationMs / 1000L) * targetSampleRate * 2L).toInt()

            while (!outputDone && totalBytesWritten < maxBytes) {
                if (!inputDone) {
                    val inIndex = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIndex >= 0) {
                        val inBuf = decoder.getInputBuffer(inIndex) ?: continue
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(
                                inIndex,
                                0,
                                0,
                                0,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                            )
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inIndex, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIndex = decoder.dequeueOutputBuffer(info, TIMEOUT_US)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = decoder.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            srcSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            srcChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    }
                    outIndex >= 0 -> {
                        val outBuf = decoder.getOutputBuffer(outIndex)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val chunk = ByteArray(info.size)
                            outBuf.get(chunk)
                            val monoShorts = downmixToMono(chunk, srcChannels)
                            val (resampled, nextPos) = resampleLinear(
                                input = monoShorts,
                                srcRate = srcSampleRate,
                                dstRate = targetSampleRate,
                                startPos = resamplePos,
                            )
                            resamplePos = nextPos
                            if (resampled.isNotEmpty()) {
                                val outBytes = ByteArray(resampled.size * 2)
                                ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN)
                                    .asShortBuffer()
                                    .put(resampled)
                                pcmOutputStream.write(outBytes)
                                totalBytesWritten += outBytes.size
                            }
                        }
                        decoder.releaseOutputBuffer(outIndex, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
            pcmOutputStream.flush()
            totalBytesWritten
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
            runCatching { pcmOutputStream.close() }
        }
    }.onFailure { Log.e(TAG, "Audio decode to PCM failed", it) }

    private fun downmixToMono(pcmBytes: ByteArray, channels: Int): ShortArray {
        val sampleCount = pcmBytes.size / 2
        if (channels <= 1) {
            val out = ShortArray(sampleCount)
            ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(out)
            return out
        }
        val frameCount = sampleCount / channels
        val out = ShortArray(frameCount)
        val shorts = ShortArray(sampleCount)
        ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
        for (frame in 0 until frameCount) {
            var sum = 0
            val base = frame * channels
            for (ch in 0 until channels) {
                sum += shorts[base + ch]
            }
            out[frame] = (sum / channels).toShort()
        }
        return out
    }

    private fun resampleLinear(
        input: ShortArray,
        srcRate: Int,
        dstRate: Int,
        startPos: Double,
    ): Pair<ShortArray, Double> {
        if (input.isEmpty() || srcRate <= 0 || srcRate == dstRate) {
            return input to 0.0
        }
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val estimatedSize = ((input.size - startPos) / ratio).toInt().coerceAtLeast(0)
        val output = ShortArray(estimatedSize)
        var pos = startPos
        var idx = 0
        while (idx < output.size && pos < input.size - 1) {
            val i0 = pos.toInt()
            val frac = pos - i0
            val s0 = input[i0].toDouble()
            val s1 = input[i0 + 1].toDouble()
            output[idx++] = (s0 + (s1 - s0) * frac).toInt().coerceIn(-32768, 32767).toShort()
            pos += ratio
        }
        val nextPos = (pos - input.size).coerceAtLeast(0.0)
        return (if (idx == output.size) output else output.copyOf(idx)) to nextPos
    }
}

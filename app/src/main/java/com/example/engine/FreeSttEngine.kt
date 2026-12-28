package com.example.engine

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.example.model.SpeechLanguage
import com.example.util.AudioTranscoder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

data class SttCallbacks(
    val onReadyForSpeech: () -> Unit,
    val onBeginningOfSpeech: () -> Unit,
    val onRmsChanged: (Float) -> Unit,
    val onPartialResult: (String) -> Unit,
    val onFinalResult: (String) -> Unit,
    val onEndOfSpeech: () -> Unit,
    val onError: (String, Boolean) -> Unit,
)

class FreeSttEngine(private val context: Context) {
    private var recognizer: SpeechRecognizer? = null
    private var readPipe: ParcelFileDescriptor? = null
    private var isListening = false

    fun isMicRecognitionAvailable(): Boolean =
        runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)

    fun isOnDeviceRecognitionAvailable(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
        } else {
            false
        }

    fun supportsAudioFileTranscription(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            (isOnDeviceRecognitionAvailable() || isMicRecognitionAvailable())

    fun startMicrophoneListening(
        language: SpeechLanguage,
        preferOffline: Boolean,
        callbacks: SttCallbacks,
    ) {
        stopAndDestroy()
        if (!isMicRecognitionAvailable() && !isOnDeviceRecognitionAvailable()) {
            callbacks.onError(
                "No free Speech Recognition service found on this device. Install or enable Google Speech Services and retry.",
                false,
            )
            return
        }

        val sr = createRecognizer(preferOffline = preferOffline && isOnDeviceRecognitionAvailable())
            ?: run {
                callbacks.onError(
                    "Could not start Speech Recognizer. Make sure microphone permission is granted and retry.",
                    true,
                )
                return
            }

        recognizer = sr
        sr.setRecognitionListener(buildListener(callbacks))

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.code)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language.code)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
        }

        runCatching {
            sr.startListening(intent)
            isListening = true
        }.onFailure { err ->
            Log.e(TAG, "Failed to start microphone listening", err)
            callbacks.onError(
                "Could not start listening (${err.localizedMessage ?: "unknown error"}). Please retry.",
                true,
            )
        }
    }

    /**
     * Transcribes an uploaded audio file completely free using Android 13+ (API 33+)
     * SpeechRecognizer EXTRA_AUDIO_SOURCE fed by our MediaExtractor/MediaCodec PCM pipe.
     */
    fun transcribeAudioFile(
        uri: Uri,
        language: SpeechLanguage,
        preferOffline: Boolean,
        scope: CoroutineScope,
        callbacks: SttCallbacks,
    ) {
        stopAndDestroy()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            callbacks.onError(
                "Direct audio-file transcription uses a free Android 13+ system API. You can still play the file below or record via microphone on this Android version.",
                false,
            )
            return
        }
        if (!isOnDeviceRecognitionAvailable() && !isMicRecognitionAvailable()) {
            callbacks.onError(
                "No free speech recognition engine is available on this device.",
                false,
            )
            return
        }

        val pipe = runCatching { ParcelFileDescriptor.createPipe() }.getOrElse { err ->
            callbacks.onError("Could not prepare audio stream (${err.localizedMessage}).", true)
            return
        }
        readPipe = pipe[0]
        val writePipe = pipe[1]

        val sr = createRecognizer(preferOffline = preferOffline && isOnDeviceRecognitionAvailable())
            ?: run {
                runCatching { writePipe.close() }
                closeReadPipe()
                callbacks.onError("Could not initialize speech recognizer for audio file.", true)
                return
            }

        recognizer = sr
        sr.setRecognitionListener(buildListener(callbacks))

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.code)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, readPipe)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, 16_000)
        }

        // Decode audio into the pipe on IO thread
        scope.launch(Dispatchers.IO) {
            val outStream = ParcelFileDescriptor.AutoCloseOutputStream(writePipe)
            val result = AudioTranscoder.decodeUriTo16kMonoPcm(context, uri, outStream)
            result.onFailure { err ->
                scope.launch(Dispatchers.Main) {
                    callbacks.onError(
                        "Could not read this audio file (${err.localizedMessage ?: "unsupported format"}). Try WAV, M4A, or MP3.",
                        true,
                    )
                    stopAndDestroy()
                }
            }
        }

        runCatching {
            sr.startListening(intent)
            isListening = true
        }.onFailure { err ->
            Log.e(TAG, "Failed to start audio file recognition", err)
            callbacks.onError(
                "Audio file recognition could not start on this device (${err.localizedMessage ?: "error"}).",
                true,
            )
            stopAndDestroy()
        }
    }

    fun stopListening() {
        if (isListening) {
            runCatching { recognizer?.stopListening() }
            isListening = false
        }
    }

    fun stopAndDestroy() {
        isListening = false
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
        closeReadPipe()
    }

    private fun closeReadPipe() {
        runCatching { readPipe?.close() }
        readPipe = null
    }

    private fun createRecognizer(preferOffline: Boolean): SpeechRecognizer? {
        return runCatching {
            if (preferOffline && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
        }.getOrElse { err ->
            Log.e(TAG, "Failed to create SpeechRecognizer", err)
            null
        }
    }

    private fun buildListener(callbacks: SttCallbacks) = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = callbacks.onReadyForSpeech()
        override fun onBeginningOfSpeech() = callbacks.onBeginningOfSpeech()
        override fun onRmsChanged(rmsdB: Float) = callbacks.onRmsChanged(rmsdB)
        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            isListening = false
            callbacks.onEndOfSpeech()
        }

        override fun onError(error: Int) {
            isListening = false
            closeReadPipe()
            val (message, canRetry) = mapError(error)
            callbacks.onError(message, canRetry)
        }

        override fun onResults(results: Bundle?) {
            isListening = false
            closeReadPipe()
            val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (best.isNotEmpty()) {
                callbacks.onFinalResult(best)
            } else {
                callbacks.onError("No speech detected. Speak clearly closer to the mic and retry.", true)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (partial.isNotEmpty()) {
                callbacks.onPartialResult(partial)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun mapError(code: Int): Pair<String, Boolean> = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error. Close other recording apps and retry." to true
        SpeechRecognizer.ERROR_CLIENT -> "Recognition cancelled. Tap Start Recording to try again." to true
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required. Please allow mic access." to false
        SpeechRecognizer.ERROR_NETWORK -> "Network error. Turn on Offline Mode if language packs are downloaded, or check your internet." to true
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timed out. Retry or switch to Offline Mode." to true
        SpeechRecognizer.ERROR_NO_MATCH -> "Could not hear clear speech. Please speak a little louder and retry." to true
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy. Wait a moment and tap Retry." to true
        SpeechRecognizer.ERROR_SERVER -> "Speech service temporarily unavailable. Please retry." to true
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech heard before timeout. Tap Start Recording when ready." to true
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "Selected language is not supported by this device's speech engine." to false
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "Selected language pack is not downloaded yet. Connect to internet or install it in Google Speech Services." to true
        SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT -> "Could not verify speech language support on this device." to true
        SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "Too many rapid attempts. Please wait a few seconds and retry." to true
        else -> "Speech recognition stopped (code $code). Please retry." to true
    }

    companion object {
        private const val TAG = "FreeSttEngine"
    }
}

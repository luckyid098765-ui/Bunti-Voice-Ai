package com.example.engine

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.model.EngineVoiceInfo
import com.example.model.SpeechLanguage
import com.example.model.VoiceGenderPreference
import com.example.model.VoicePreset
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume

sealed interface TtsInitStatus {
    data object Initializing : TtsInitStatus
    data class Ready(val engineName: String) : TtsInitStatus
    data class Error(val message: String) : TtsInitStatus
}

sealed interface LanguageAvailability {
    data object ReadyOffline : LanguageAvailability
    data object ReadyOnlineOnly : LanguageAvailability
    data object MissingData : LanguageAvailability
    data object NotSupported : LanguageAvailability
}

class FreeTtsEngine(private val context: Context) {
    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var cachedVoices: List<Voice> = emptyList()

    @Volatile
    private var activeContinuation: Pair<String, CancellableContinuation<Result<File>>>? = null

    @Volatile
    private var pendingOutputFile: File? = null

    suspend fun initialize(): TtsInitStatus = withContext(Dispatchers.Main) {
        if (isInitialized && tts != null) {
            return@withContext TtsInitStatus.Ready(tts?.defaultEngine.orEmpty().ifBlank { "Android TTS" })
        }
        shutdown()
        suspendCancellableCoroutine<TtsInitStatus> { cont ->
            var engineRef: TextToSpeech? = null
            engineRef = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts = engineRef
                    isInitialized = true
                    cachedVoices = runCatching { engineRef?.voices?.toList().orEmpty() }.getOrDefault(emptyList())
                    attachProgressListener(engineRef)
                    val enginePkg = runCatching { engineRef?.defaultEngine }.getOrNull().orEmpty()
                    val friendly = when {
                        enginePkg.contains("google", ignoreCase = true) -> "Google Speech Services (Free)"
                        enginePkg.contains("espeak", ignoreCase = true) -> "eSpeak NG (Open Source)"
                        enginePkg.contains("samsung", ignoreCase = true) -> "Samsung TTS (Free)"
                        enginePkg.isNotBlank() -> enginePkg.substringAfterLast('.')
                        else -> "Android System TTS"
                    }
                    if (cont.isActive) cont.resume(TtsInitStatus.Ready(friendly))
                } else {
                    isInitialized = false
                    Log.e(TAG, "TextToSpeech init failed with status=$status")
                    if (cont.isActive) {
                        cont.resume(
                            TtsInitStatus.Error(
                                "No free Text-to-Speech engine is ready on this device. Install Google Speech Services or eSpeak NG and retry."
                            )
                        )
                    }
                }
            }
            cont.invokeOnCancellation {
                if (!isInitialized) {
                    runCatching { engineRef?.shutdown() }
                }
            }
        }
    }

    private fun attachProgressListener(engine: TextToSpeech?) {
        engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                val active = activeContinuation ?: return
                if (active.first == utteranceId) {
                    activeContinuation = null
                    val file = pendingOutputFile
                    pendingOutputFile = null
                    if (file != null && file.exists() && file.length() > 44L) {
                        if (active.second.isActive) active.second.resume(Result.success(file))
                    } else {
                        if (active.second.isActive) {
                            active.second.resume(
                                Result.failure(
                                    IllegalStateException(
                                        "Audio generation finished with an empty file. Check that voice data is installed and try again."
                                    )
                                )
                            )
                        }
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                failActive(utteranceId, TextToSpeech.ERROR)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                failActive(utteranceId, errorCode)
            }
        })
    }

    private fun failActive(utteranceId: String?, errorCode: Int) {
        val active = activeContinuation ?: return
        if (utteranceId == null || active.first == utteranceId) {
            activeContinuation = null
            pendingOutputFile = null
            val reason = when (errorCode) {
                TextToSpeech.ERROR_NETWORK -> "Network connection needed for this online voice. Switch to an offline voice or reconnect."
                TextToSpeech.ERROR_NETWORK_TIMEOUT -> "Voice download timed out. Try an offline voice or check your internet."
                TextToSpeech.ERROR_NOT_INSTALLED_YET -> "Language voice pack is not installed yet. Tap Install Voice Data."
                TextToSpeech.ERROR_OUTPUT -> "Device could not write the audio file. Check available storage space."
                TextToSpeech.ERROR_SYNTHESIS -> "Speech engine could not synthesize this text. Check language data or try shorter text."
                TextToSpeech.ERROR_INVALID_REQUEST -> "Invalid speech request. Please check your text and language."
                else -> "Speech synthesis failed (code $errorCode). Please retry or check TTS settings."
            }
            if (active.second.isActive) {
                active.second.resume(Result.failure(IllegalStateException(reason)))
            }
        }
    }

    fun refreshVoices() {
        cachedVoices = runCatching { tts?.voices?.toList().orEmpty() }.getOrDefault(emptyList())
    }

    fun getLanguageAvailability(language: SpeechLanguage): LanguageAvailability {
        val engine = tts ?: return LanguageAvailability.NotSupported
        refreshVoices()
        val matching = getMatchingVoices(language)
        if (matching.any { !it.isNetworkConnectionRequired }) {
            return LanguageAvailability.ReadyOffline
        }
        val status = runCatching { engine.isLanguageAvailable(language.locale) }
            .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        return when {
            status >= TextToSpeech.LANG_AVAILABLE -> {
                if (matching.isNotEmpty() && matching.all { it.isNetworkConnectionRequired }) {
                    LanguageAvailability.ReadyOnlineOnly
                } else {
                    LanguageAvailability.ReadyOffline
                }
            }
            status == TextToSpeech.LANG_MISSING_DATA -> LanguageAvailability.MissingData
            else -> LanguageAvailability.NotSupported
        }
    }

    fun getVoiceInfosForLanguage(language: SpeechLanguage, preset: VoicePreset): List<EngineVoiceInfo> {
        val matched = sortVoicesForPreset(getMatchingVoices(language), language, preset)
        return matched.mapIndexed { index, voice ->
            val mode = if (voice.isNetworkConnectionRequired) "Online" else "Offline"
            val tag = voice.locale.toLanguageTag()
            val cleanSuffix = voice.name
                .substringAfterLast('-')
                .uppercase()
                .take(4)
            val genderGuess = when {
                isLikelyFemale(voice.name) -> "F"
                isLikelyMale(voice.name) -> "M"
                else -> "V"
            }
            val label = "Voice ${index + 1} ($genderGuess-$cleanSuffix • $mode)"
            EngineVoiceInfo(
                name = voice.name,
                displayLabel = label,
                localeTag = tag,
                isOffline = !voice.isNetworkConnectionRequired,
                qualityScore = voice.quality,
            )
        }
    }

    fun selectBestVoiceName(language: SpeechLanguage, preset: VoicePreset): String? {
        return sortVoicesForPreset(getMatchingVoices(language), language, preset).firstOrNull()?.name
    }

    private fun getMatchingVoices(language: SpeechLanguage): List<Voice> {
        return cachedVoices.filter { voice ->
            val lang = voice.locale.language
            when (language) {
                SpeechLanguage.HINDI -> lang.equals("hi", true) || lang.equals("hin", true)
                SpeechLanguage.ENGLISH -> lang.equals("en", true) || lang.equals("eng", true)
                SpeechLanguage.BENGALI -> lang.equals("bn", true) || lang.equals("ben", true)
            }
        }
    }

    private fun sortVoicesForPreset(
        voices: List<Voice>,
        language: SpeechLanguage,
        preset: VoicePreset,
    ): List<Voice> {
        return voices.sortedByDescending { voice ->
            var score = 0
            // Strongly prefer offline voices so creators stay free & reliable
            if (!voice.isNetworkConnectionRequired) score += 100
            // Prefer exact regional locale (hi-IN, en-IN, bn-IN)
            if (voice.locale.country.equals(language.locale.country, ignoreCase = true)) {
                score += 30
            } else if (language == SpeechLanguage.ENGLISH &&
                (voice.locale.country.equals("US", true) || voice.locale.country.equals("GB", true))
            ) {
                score += 18
            } else if (language == SpeechLanguage.BENGALI && voice.locale.country.equals("BD", true)) {
                score += 20
            }
            // Quality bonus
            score += (voice.quality / 100) * 6

            // Smart gender preference matching for Horror (Female), Funny (Male), Normal (Male)
            val female = isLikelyFemale(voice.name)
            val male = isLikelyMale(voice.name)
            when (preset.genderPreference) {
                VoiceGenderPreference.FEMALE -> {
                    if (female) score += 45
                    if (male) score -= 20
                }
                VoiceGenderPreference.MALE -> {
                    if (male) score += 45
                    if (female) score -= 15
                }
            }
            score
        }
    }

    private fun isLikelyFemale(name: String): Boolean {
        val lower = name.lowercase()
        return FEMALE_VOICE_HINTS.any { hint -> lower.contains(hint) }
    }

    private fun isLikelyMale(name: String): Boolean {
        val lower = name.lowercase()
        return MALE_VOICE_HINTS.any { hint -> lower.contains(hint) }
    }

    suspend fun synthesizeToWav(
        text: String,
        language: SpeechLanguage,
        preset: VoicePreset,
        voiceName: String?,
        pitch: Float,
        rate: Float,
        outputFile: File,
    ): Result<File> = withContext(Dispatchers.IO) {
        val engine = tts
            ?: return@withContext Result.failure(
                IllegalStateException("TTS engine is not initialized yet. Tap Retry to connect.")
            )

        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Text cannot be empty."))
        }

        val timeoutMs = (35_000L + trimmed.length * 40L).coerceAtMost(120_000L)

        withContext(Dispatchers.Main) {
            runCatching {
                outputFile.parentFile?.mkdirs()
                if (outputFile.exists()) outputFile.delete()

                val chosenVoice = cachedVoices.firstOrNull { it.name == voiceName }
                    ?: sortVoicesForPreset(getMatchingVoices(language), language, preset).firstOrNull()

                if (chosenVoice != null) {
                    engine.voice = chosenVoice
                } else {
                    val langResult = engine.setLanguage(language.locale)
                    if (langResult == TextToSpeech.LANG_MISSING_DATA) {
                        error("Voice pack for ${language.displayName} is missing. Tap Install Voice Data.")
                    }
                    if (langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                        error("${language.displayName} is not supported by your current TTS engine. Open TTS Settings to install Google Speech Services or eSpeak NG.")
                    }
                }

                engine.setPitch(pitch.coerceIn(0.6f, 1.8f))
                engine.setSpeechRate(rate.coerceIn(0.55f, 1.75f))

                val utteranceId = "bunty_${UUID.randomUUID()}"
                val params = Bundle().apply {
                    putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
                }

                withTimeout(timeoutMs) {
                    suspendCancellableCoroutine<Result<File>> { cont ->
                        activeContinuation = utteranceId to cont
                        pendingOutputFile = outputFile
                        val queueStatus = engine.synthesizeToFile(trimmed, params, outputFile, utteranceId)
                        if (queueStatus != TextToSpeech.SUCCESS) {
                            activeContinuation = null
                            pendingOutputFile = null
                            if (cont.isActive) {
                                cont.resume(
                                    Result.failure(
                                        IllegalStateException(
                                            "Could not start audio generation (code $queueStatus). Check TTS engine settings and retry."
                                        )
                                    )
                                )
                            }
                        }
                        cont.invokeOnCancellation {
                            if (activeContinuation?.first == utteranceId) {
                                activeContinuation = null
                                pendingOutputFile = null
                                runCatching { engine.stop() }
                            }
                        }
                    }
                }.getOrThrow()
            }
        }
    }

    fun cancelActiveSynthesis() {
        val active = activeContinuation
        activeContinuation = null
        pendingOutputFile = null
        runCatching { tts?.stop() }
        active?.second?.cancel()
    }

    fun buildInstallVoiceDataIntent(): Intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)

    fun buildTtsSettingsIntent(): Intent = Intent("com.android.settings.TTS_SETTINGS")

    fun shutdown() {
        cancelActiveSynthesis()
        runCatching { tts?.shutdown() }
        tts = null
        isInitialized = false
        cachedVoices = emptyList()
    }

    companion object {
        private const val TAG = "FreeTtsEngine"

        // Known Google Speech Services / Android TTS voice name markers
        private val FEMALE_VOICE_HINTS = listOf(
            "hia", "hib", "hic", "hi-in-x-hia", "hi-in-x-hib", "hi-in-x-hic",
            "bna", "bnb", "bn-in-x-bna", "bn-in-x-bnb", "bn-bd-x-bna",
            "ena", "enb", "enc-local", "en-in-x-ena", "en-in-x-enb",
            "en-us-x-sfg", "en-us-x-tpf", "en-us-x-iob", "en-us-x-iog",
            "en-gb-x-gba", "en-gb-x-gbc", "female", "woman", "girl",
        )
        private val MALE_VOICE_HINTS = listOf(
            "hid", "hie", "hi-in-x-hid", "hi-in-x-hie", "hin-ind-x-hid", "hin-ind-x-hie",
            "bnc", "bnd", "bn-in-x-bnc", "bn-in-x-bnd",
            "ene", "end", "en-in-x-ene", "en-in-x-end",
            "en-us-x-tpd", "en-us-x-iol", "en-us-x-iom",
            "en-gb-x-gbb", "en-gb-x-gbd", "male", "man", "rjs",
        )
    }
}

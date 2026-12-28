package com.example.viewmodel

import android.app.Application
import android.media.MediaPlayer
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.engine.FreeTtsEngine
import com.example.engine.LanguageAvailability
import com.example.engine.TtsInitStatus
import com.example.model.AudioExportFormat
import com.example.model.EngineVoiceInfo
import com.example.model.GeneratedAudio
import com.example.model.SavedExport
import com.example.model.SpeechLanguage
import com.example.model.VoicePreset
import com.example.util.ConnectivityHelper
import com.example.util.FileExportManager
import com.example.util.LanguageDetector
import com.example.util.WaveformSampler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class TtsUiState(
    val inputText: String = "",
    val selectedLanguage: SpeechLanguage = SpeechLanguage.HINDI,
    val autoDetectLanguage: Boolean = true,
    val detectedLanguage: SpeechLanguage? = null,
    val selectedPreset: VoicePreset = VoicePreset.FUNNY,
    val availableVoices: List<EngineVoiceInfo> = emptyList(),
    val selectedVoiceName: String? = null,
    val pitch: Float = VoicePreset.FUNNY.defaultPitch,
    val speechRate: Float = VoicePreset.FUNNY.defaultRate,
    val exportFormat: AudioExportFormat = AudioExportFormat.MP3,
    val initStatus: TtsInitStatus = TtsInitStatus.Initializing,
    val languageAvailability: LanguageAvailability = LanguageAvailability.ReadyOffline,
    val isOnline: Boolean = true,
    val isGenerating: Boolean = false,
    val previewingPreset: VoicePreset? = null,
    val isPreviewLoading: Boolean = false,
    val isExporting: Boolean = false,
    val exportProgress: Float = 0f,
    val generatedAudio: GeneratedAudio? = null,
    val isPlaying: Boolean = false,
    val playbackPositionMs: Long = 0L,
    val playbackDurationMs: Long = 0L,
    val savedExport: SavedExport? = null,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
)

class TtsViewModel(application: Application) : AndroidViewModel(application) {
    private val ttsEngine = FreeTtsEngine(application.applicationContext)
    private var mediaPlayer: MediaPlayer? = null
    private var previewPlayer: MediaPlayer? = null
    private var progressJob: Job? = null
    private var synthesisJob: Job? = null
    private var previewJob: Job? = null
    private var exportJob: Job? = null

    private val _uiState = MutableStateFlow(TtsUiState())
    val uiState: StateFlow<TtsUiState> = _uiState.asStateFlow()

    init {
        initEngine()
    }

    fun initEngine() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    initStatus = TtsInitStatus.Initializing,
                    isOnline = ConnectivityHelper.isOnline(getApplication()),
                    errorMessage = null,
                )
            }
            val status = ttsEngine.initialize()
            _uiState.update { it.copy(initStatus = status) }
            if (status is TtsInitStatus.Ready) {
                refreshLanguageAndVoices()
            }
        }
    }

    fun refreshLanguageAndVoices() {
        val state = _uiState.value
        val availability = ttsEngine.getLanguageAvailability(state.selectedLanguage)
        val voices = ttsEngine.getVoiceInfosForLanguage(state.selectedLanguage, state.selectedPreset)
        val bestVoice = voices.firstOrNull { it.name == state.selectedVoiceName }?.name
            ?: voices.firstOrNull()?.name
        _uiState.update {
            it.copy(
                languageAvailability = availability,
                availableVoices = voices,
                selectedVoiceName = bestVoice,
                isOnline = ConnectivityHelper.isOnline(getApplication()),
            )
        }
    }

    fun toggleAutoDetect(enabled: Boolean) {
        _uiState.update { it.copy(autoDetectLanguage = enabled) }
        if (enabled) {
            val detected = LanguageDetector.detectLanguage(_uiState.value.inputText)
            if (detected != null && detected != _uiState.value.selectedLanguage) {
                selectLanguageInternal(detected, detectedFromText = detected)
            }
        }
    }

    fun onTextChanged(newText: String) {
        val trimmedText = newText.take(MAX_CHAR_COUNT)
        val detected = LanguageDetector.detectLanguage(trimmedText)
        val shouldSwitch = _uiState.value.autoDetectLanguage &&
            detected != null &&
            detected != _uiState.value.selectedLanguage

        _uiState.update {
            it.copy(
                inputText = trimmedText,
                detectedLanguage = detected,
                errorMessage = if (it.errorMessage == EMPTY_TEXT_ERROR && trimmedText.isNotBlank()) null else it.errorMessage,
                infoMessage = null,
            )
        }
        if (shouldSwitch && detected != null) {
            selectLanguageInternal(detected, detectedFromText = detected)
        }
    }

    fun applySampleText(sample: String) {
        _uiState.update {
            it.copy(
                inputText = sample,
                detectedLanguage = LanguageDetector.detectLanguage(sample),
                errorMessage = null,
                infoMessage = null,
            )
        }
    }

    fun clearText() {
        stopPlayback()
        _uiState.update {
            it.copy(
                inputText = "",
                detectedLanguage = null,
                generatedAudio = null,
                savedExport = null,
                errorMessage = null,
                infoMessage = null,
            )
        }
    }

    fun selectLanguage(language: SpeechLanguage) {
        selectLanguageInternal(language, detectedFromText = null)
    }

    private fun selectLanguageInternal(language: SpeechLanguage, detectedFromText: SpeechLanguage?) {
        stopPreviewVoice()
        _uiState.update {
            it.copy(
                selectedLanguage = language,
                selectedVoiceName = null,
                detectedLanguage = detectedFromText ?: it.detectedLanguage,
                errorMessage = null,
            )
        }
        if (_uiState.value.initStatus is TtsInitStatus.Ready) {
            refreshLanguageAndVoices()
        }
    }

    fun selectPreset(preset: VoicePreset) {
        val bestVoice = if (_uiState.value.initStatus is TtsInitStatus.Ready) {
            ttsEngine.selectBestVoiceName(_uiState.value.selectedLanguage, preset)
        } else {
            null
        }
        val voices = if (_uiState.value.initStatus is TtsInitStatus.Ready) {
            ttsEngine.getVoiceInfosForLanguage(_uiState.value.selectedLanguage, preset)
        } else {
            emptyList()
        }
        _uiState.update {
            it.copy(
                selectedPreset = preset,
                pitch = preset.defaultPitch,
                speechRate = preset.defaultRate,
                availableVoices = voices,
                selectedVoiceName = bestVoice ?: it.selectedVoiceName,
                savedExport = null,
                infoMessage = null,
            )
        }
    }

    fun selectVoice(voiceName: String) {
        _uiState.update { it.copy(selectedVoiceName = voiceName, savedExport = null) }
    }

    fun onPitchChanged(pitch: Float) {
        _uiState.update { it.copy(pitch = pitch.coerceIn(0.65f, 1.65f), savedExport = null) }
    }

    fun onSpeechRateChanged(rate: Float) {
        _uiState.update { it.copy(speechRate = rate.coerceIn(0.6f, 1.6f), savedExport = null) }
    }

    fun selectExportFormat(format: AudioExportFormat) {
        _uiState.update { it.copy(exportFormat = format, savedExport = null) }
    }

    fun dismissMessages() {
        _uiState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    /**
     * Synthesizes and plays a short real voice preview for the tapped voice style
     * without overwriting the user's main generated script audio.
     */
    fun previewVoice(preset: VoicePreset) {
        val current = _uiState.value
        if (current.previewingPreset == preset) {
            stopPreviewVoice()
            return
        }
        if (current.isGenerating) return

        stopPlayback()
        stopPreviewVoice()
        selectPreset(preset)

        previewJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    previewingPreset = preset,
                    isPreviewLoading = true,
                    errorMessage = null,
                    infoMessage = null,
                )
            }
            try {
                if (_uiState.value.initStatus !is TtsInitStatus.Ready) {
                    val initResult = ttsEngine.initialize()
                    _uiState.update { it.copy(initStatus = initResult) }
                    if (initResult is TtsInitStatus.Error) {
                        _uiState.update {
                            it.copy(
                                previewingPreset = null,
                                isPreviewLoading = false,
                                errorMessage = initResult.message,
                            )
                        }
                        return@launch
                    }
                    refreshLanguageAndVoices()
                }

                val latest = _uiState.value
                val cacheDir = File(getApplication<Application>().cacheDir, "tts").apply { mkdirs() }
                val previewFile = File(cacheDir, "preview_${preset.id}_${latest.selectedLanguage.shortLabel.lowercase()}.wav")
                val sampleText = preset.previewScript(latest.selectedLanguage)

                val synthResult = ttsEngine.synthesizeToWav(
                    text = sampleText,
                    language = latest.selectedLanguage,
                    preset = preset,
                    voiceName = latest.selectedVoiceName,
                    pitch = preset.defaultPitch,
                    rate = preset.defaultRate,
                    outputFile = previewFile,
                )
                val verifiedFile = synthResult.getOrThrow()
                if (!verifiedFile.exists() || verifiedFile.length() <= 44L) {
                    error("Preview audio was empty. Check language voice data and retry.")
                }

                _uiState.update { it.copy(isPreviewLoading = false) }
                playPreviewFile(verifiedFile, preset)
            } catch (e: CancellationException) {
                _uiState.update { it.copy(previewingPreset = null, isPreviewLoading = false) }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice preview failed", e)
                _uiState.update {
                    it.copy(
                        previewingPreset = null,
                        isPreviewLoading = false,
                        errorMessage = e.localizedMessage ?: "Voice preview failed. Check TTS settings and retry.",
                    )
                }
            }
        }
    }

    private fun playPreviewFile(file: File, preset: VoicePreset) {
        releasePreviewPlayer()
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnPreparedListener { player ->
                    player.start()
                }
                setOnCompletionListener {
                    stopPreviewVoice()
                }
                setOnErrorListener { _, what, _ ->
                    stopPreviewVoice()
                    _uiState.update {
                        it.copy(errorMessage = "Preview playback failed for ${preset.title} (code $what).")
                    }
                    true
                }
                prepareAsync()
            }
            previewPlayer = mp
        }.onFailure { err ->
            stopPreviewVoice()
            _uiState.update {
                it.copy(errorMessage = "Could not play preview: ${err.localizedMessage}")
            }
        }
    }

    fun stopPreviewVoice() {
        previewJob?.cancel()
        previewJob = null
        releasePreviewPlayer()
        _uiState.update { it.copy(previewingPreset = null, isPreviewLoading = false) }
    }

    private fun releasePreviewPlayer() {
        runCatching { previewPlayer?.stop() }
        runCatching { previewPlayer?.release() }
        previewPlayer = null
    }

    fun generateVoice() {
        val current = _uiState.value
        if (current.isGenerating) return

        val cleanText = current.inputText.trim()
        if (cleanText.isEmpty()) {
            _uiState.update { it.copy(errorMessage = EMPTY_TEXT_ERROR, infoMessage = null) }
            return
        }

        stopPreviewVoice()
        stopPlayback()
        synthesisJob?.cancel()
        synthesisJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isGenerating = true,
                    generatedAudio = null,
                    savedExport = null,
                    exportProgress = 0f,
                    errorMessage = null,
                    infoMessage = null,
                    isOnline = ConnectivityHelper.isOnline(getApplication()),
                )
            }
            try {
                if (current.initStatus !is TtsInitStatus.Ready) {
                    val initResult = ttsEngine.initialize()
                    _uiState.update { it.copy(initStatus = initResult) }
                    if (initResult is TtsInitStatus.Error) {
                        _uiState.update {
                            it.copy(isGenerating = false, errorMessage = initResult.message)
                        }
                        return@launch
                    }
                    refreshLanguageAndVoices()
                }

                val latest = _uiState.value
                val cacheDir = File(getApplication<Application>().cacheDir, "tts").apply { mkdirs() }
                val fileName = "bunty_${latest.selectedPreset.id}_${latest.selectedLanguage.shortLabel.lowercase()}_${FileExportManager.timestampSlug()}.wav"
                val outputFile = File(cacheDir, fileName)

                val result = ttsEngine.synthesizeToWav(
                    text = cleanText,
                    language = latest.selectedLanguage,
                    preset = latest.selectedPreset,
                    voiceName = latest.selectedVoiceName,
                    pitch = latest.pitch,
                    rate = latest.speechRate,
                    outputFile = outputFile,
                )

                val verifiedFile = result.getOrThrow()
                if (!verifiedFile.exists() || verifiedFile.length() <= 44L) {
                    error("Audio verification failed: no audio samples were generated.")
                }

                val (wavInfo, peaks) = withContext(Dispatchers.IO) {
                    val info = WaveformSampler.parseWavHeader(verifiedFile)
                    val sampled = WaveformSampler.extractPeaks(verifiedFile, barCount = 46)
                    info to sampled
                }

                if (wavInfo == null || wavInfo.dataSize <= 0L) {
                    error("Generated audio file was invalid. Please check installed voice data and retry.")
                }

                val generated = GeneratedAudio(
                    filePath = verifiedFile.absolutePath,
                    fileName = verifiedFile.name,
                    durationMs = wavInfo.durationMs,
                    sizeBytes = verifiedFile.length(),
                    sampleRate = wavInfo.sampleRate,
                    language = latest.selectedLanguage,
                    preset = latest.selectedPreset,
                    waveformPeaks = peaks,
                    previewText = cleanText.take(120),
                )

                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        generatedAudio = generated,
                        playbackDurationMs = generated.durationMs,
                        playbackPositionMs = 0L,
                        infoMessage = "${generated.preset.title} ready! Play preview or tap Download MP3.",
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isGenerating = false) }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "TTS generation error", e)
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        generatedAudio = null,
                        errorMessage = e.localizedMessage
                            ?: "Could not generate voice. Please check TTS voice data and retry.",
                    )
                }
            }
        }
    }

    fun regenerateVoice() {
        generateVoice()
    }

    fun togglePlayPause() {
        val audio = _uiState.value.generatedAudio ?: return
        val file = File(audio.filePath)
        if (!file.exists() || file.length() <= 44L) {
            _uiState.update {
                it.copy(
                    generatedAudio = null,
                    isPlaying = false,
                    errorMessage = "Audio file is missing. Please tap Generate Voice again.",
                )
            }
            return
        }

        stopPreviewVoice()

        val currentPlayer = mediaPlayer
        if (currentPlayer != null && currentPlayer.isPlaying) {
            currentPlayer.pause()
            stopProgressUpdates()
            _uiState.update { it.copy(isPlaying = false) }
            return
        }

        if (currentPlayer != null && _uiState.value.playbackPositionMs > 0L &&
            _uiState.value.playbackPositionMs < _uiState.value.playbackDurationMs
        ) {
            currentPlayer.start()
            _uiState.update { it.copy(isPlaying = true) }
            startProgressUpdates()
            return
        }

        startFreshPlayback(file)
    }

    private fun startFreshPlayback(file: File) {
        releasePlayer()
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnPreparedListener { player ->
                    _uiState.update {
                        it.copy(
                            isPlaying = true,
                            playbackDurationMs = player.duration.toLong().coerceAtLeast(it.playbackDurationMs),
                            playbackPositionMs = 0L,
                            errorMessage = null,
                        )
                    }
                    player.start()
                    startProgressUpdates()
                }
                setOnCompletionListener {
                    stopProgressUpdates()
                    _uiState.update { it.copy(isPlaying = false, playbackPositionMs = 0L) }
                }
                setOnErrorListener { _, what, extra ->
                    Log.e(TAG, "MediaPlayer error what=$what extra=$extra")
                    stopProgressUpdates()
                    _uiState.update {
                        it.copy(
                            isPlaying = false,
                            errorMessage = "Audio playback failed (code $what). Try regenerating.",
                        )
                    }
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        }.onFailure { err ->
            Log.e(TAG, "Could not start playback", err)
            _uiState.update {
                it.copy(
                    isPlaying = false,
                    errorMessage = "Unable to play audio: ${err.localizedMessage ?: "unknown error"}.",
                )
            }
        }
    }

    fun seekToFraction(fraction: Float) {
        val player = mediaPlayer ?: return
        val duration = runCatching { player.duration }.getOrDefault(0)
        if (duration <= 0) return
        val targetMs = (fraction.coerceIn(0f, 1f) * duration).toInt()
        runCatching {
            player.seekTo(targetMs)
            _uiState.update { it.copy(playbackPositionMs = targetMs.toLong()) }
        }
    }

    fun stopPlayback() {
        stopProgressUpdates()
        releasePlayer()
        _uiState.update { it.copy(isPlaying = false, playbackPositionMs = 0L) }
    }

    fun downloadGeneratedAudio(formatOverride: AudioExportFormat? = null) {
        val current = _uiState.value
        val audio = current.generatedAudio ?: return
        if (current.isExporting) return

        val targetFormat = formatOverride ?: current.exportFormat
        val wavFile = File(audio.filePath)
        if (!wavFile.exists() || wavFile.length() <= 44L) {
            _uiState.update {
                it.copy(
                    generatedAudio = null,
                    errorMessage = "Audio file missing. Please regenerate before downloading.",
                )
            }
            return
        }

        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    exportFormat = targetFormat,
                    isExporting = true,
                    exportProgress = 0.05f,
                    savedExport = null,
                    errorMessage = null,
                    infoMessage = null,
                )
            }
            val result = FileExportManager.saveAudioToDownloads(
                context = getApplication(),
                sourceWavFile = wavFile,
                format = targetFormat,
                languageTag = audio.language.shortLabel.lowercase(),
                presetId = audio.preset.id,
                onProgress = { pct ->
                    _uiState.update { it.copy(exportProgress = pct) }
                },
            )
            result.onSuccess { saved ->
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        exportProgress = 1f,
                        savedExport = saved,
                        infoMessage = "Verified ${saved.formatLabel} saved: ${saved.displayLocation} (${FileExportManager.formatFileSize(saved.sizeBytes)})",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        exportProgress = 0f,
                        savedExport = null,
                        errorMessage = err.localizedMessage ?: "Failed to save ${targetFormat.label} file.",
                    )
                }
            }
        }
    }

    fun shareCurrentAudio() {
        val current = _uiState.value
        val exported = current.savedExport
        if (exported != null) {
            runCatching {
                FileExportManager.shareFile(
                    context = getApplication(),
                    uriString = exported.uriString,
                    mimeType = exported.format.mimeType,
                    title = "Share Bunty AI Voice ${exported.formatLabel}",
                )
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = "Could not open share menu: ${err.localizedMessage}")
                }
            }
            return
        }
        val audio = current.generatedAudio ?: return
        val wavFile = File(audio.filePath)
        if (!wavFile.exists() || wavFile.length() <= 44L) {
            _uiState.update { it.copy(errorMessage = "Audio file is not ready yet.") }
            return
        }
        runCatching {
            FileExportManager.shareLocalFile(
                context = getApplication(),
                file = wavFile,
                mimeType = "audio/wav",
                title = "Share Bunty AI Voice Audio",
            )
        }.onFailure { err ->
            _uiState.update {
                it.copy(errorMessage = "Could not share audio: ${err.localizedMessage}")
            }
        }
    }

    fun buildInstallVoiceDataIntent() = ttsEngine.buildInstallVoiceDataIntent()
    fun buildTtsSettingsIntent() = ttsEngine.buildTtsSettingsIntent()

    private fun startProgressUpdates() {
        stopProgressUpdates()
        progressJob = viewModelScope.launch {
            while (isActive) {
                val player = mediaPlayer ?: break
                val playing = runCatching { player.isPlaying }.getOrDefault(false)
                if (!playing) break
                val pos = runCatching { player.currentPosition.toLong() }.getOrDefault(0L)
                _uiState.update { it.copy(playbackPositionMs = pos) }
                delay(100L)
            }
        }
    }

    private fun stopProgressUpdates() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun releasePlayer() {
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
    }

    override fun onCleared() {
        super.onCleared()
        stopProgressUpdates()
        releasePlayer()
        stopPreviewVoice()
        ttsEngine.shutdown()
    }

    companion object {
        private const val TAG = "TtsViewModel"
        const val MAX_CHAR_COUNT = 2500
        const val EMPTY_TEXT_ERROR = "Please enter or paste some text before generating voice."
    }
}

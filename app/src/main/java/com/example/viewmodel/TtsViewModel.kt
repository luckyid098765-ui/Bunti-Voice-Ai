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
import com.example.util.SpeechScriptProcessor
import com.example.util.VoiceIdentityStore
import com.example.util.WavChunkPart
import com.example.util.WavStitcher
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
    val selectedPreset: VoicePreset = VoicePreset.BUNTY_ORIGINAL,
    val availableVoices: List<EngineVoiceInfo> = emptyList(),
    val selectedVoiceName: String? = null,
    val isVoiceIdentityLocked: Boolean = false,
    val pitch: Float = VoicePreset.BUNTY_ORIGINAL.defaultPitch,
    val speechRate: Float = VoicePreset.BUNTY_ORIGINAL.defaultRate,
    val exportFormat: AudioExportFormat = AudioExportFormat.MP3,
    val initStatus: TtsInitStatus = TtsInitStatus.Initializing,
    val languageAvailability: LanguageAvailability = LanguageAvailability.ReadyOffline,
    val isOnline: Boolean = true,
    val isGenerating: Boolean = false,
    val generationProgress: Float = 0f,
    val generationStatusLabel: String = "",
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
    private val identityStore = VoiceIdentityStore(application.applicationContext)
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

        // Strictly respect previously locked voice identity if still installed on device
        val lockedSaved = identityStore.getLockedVoiceName(state.selectedPreset, state.selectedLanguage)
        val matchedLocked = lockedSaved?.takeIf { saved -> voices.any { it.name == saved } }
        val resolvedVoice = matchedLocked ?: voices.firstOrNull()?.name

        if (resolvedVoice != null && matchedLocked == null) {
            identityStore.lockVoiceName(state.selectedPreset, state.selectedLanguage, resolvedVoice)
        }

        _uiState.update {
            it.copy(
                languageAvailability = availability,
                availableVoices = voices,
                selectedVoiceName = resolvedVoice,
                isVoiceIdentityLocked = resolvedVoice != null,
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
        val language = _uiState.value.selectedLanguage
        val voices = if (_uiState.value.initStatus is TtsInitStatus.Ready) {
            ttsEngine.getVoiceInfosForLanguage(language, preset)
        } else {
            emptyList()
        }
        val lockedSaved = identityStore.getLockedVoiceName(preset, language)
        val matchedLocked = lockedSaved?.takeIf { saved -> voices.any { it.name == saved } }
        val resolved = matchedLocked ?: voices.firstOrNull()?.name
        if (resolved != null && matchedLocked == null) {
            identityStore.lockVoiceName(preset, language, resolved)
        }
        _uiState.update {
            it.copy(
                selectedPreset = preset,
                pitch = preset.defaultPitch,
                speechRate = preset.defaultRate,
                availableVoices = voices,
                selectedVoiceName = resolved,
                isVoiceIdentityLocked = resolved != null,
                savedExport = null,
                infoMessage = null,
            )
        }
    }

    fun selectVoice(voiceName: String) {
        val current = _uiState.value
        identityStore.lockVoiceName(current.selectedPreset, current.selectedLanguage, voiceName)
        _uiState.update {
            it.copy(
                selectedVoiceName = voiceName,
                isVoiceIdentityLocked = true,
                savedExport = null,
                infoMessage = "Locked this voice identity for ${current.selectedPreset.title}.",
            )
        }
    }

    fun resetLockedVoiceIdentity() {
        val current = _uiState.value
        identityStore.clearLockedVoice(current.selectedPreset, current.selectedLanguage)
        refreshLanguageAndVoices()
        _uiState.update {
            it.copy(infoMessage = "Voice identity refreshed to best match for ${current.selectedPreset.title}.")
        }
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
     * Expressively previews any voice style using the exact same locked voice
     * identity and prosody chunking pipeline as full generation.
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
            val tempChunks = mutableListOf<File>()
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

                val synthesized = synthesizeExpressiveMasterWav(
                    rawScript = sampleText,
                    language = latest.selectedLanguage,
                    preset = preset,
                    voiceName = latest.selectedVoiceName,
                    basePitch = preset.defaultPitch,
                    baseRate = preset.defaultRate,
                    outputFile = previewFile,
                    cacheDir = cacheDir,
                    tempTracker = tempChunks,
                    onProgress = { _, _ -> },
                )

                if (!synthesized.exists() || synthesized.length() <= 44L) {
                    error("Preview audio was empty. Check language voice data and retry.")
                }

                _uiState.update { it.copy(isPreviewLoading = false) }
                playPreviewFile(synthesized, preset)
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
            } finally {
                tempChunks.forEach { runCatching { it.delete() } }
            }
        }
    }

    private fun playPreviewFile(file: File, preset: VoicePreset) {
        releasePreviewPlayer()
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnPreparedListener { player -> player.start() }
                setOnCompletionListener { stopPreviewVoice() }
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
                    generationProgress = 0.04f,
                    generationStatusLabel = "Preparing script…",
                    generatedAudio = null,
                    savedExport = null,
                    exportProgress = 0f,
                    errorMessage = null,
                    infoMessage = null,
                    isOnline = ConnectivityHelper.isOnline(getApplication()),
                )
            }
            val tempChunks = mutableListOf<File>()
            try {
                if (current.initStatus !is TtsInitStatus.Ready) {
                    val initResult = ttsEngine.initialize()
                    _uiState.update { it.copy(initStatus = initResult) }
                    if (initResult is TtsInitStatus.Error) {
                        _uiState.update {
                            it.copy(
                                isGenerating = false,
                                generationProgress = 0f,
                                generationStatusLabel = "",
                                errorMessage = initResult.message,
                            )
                        }
                        return@launch
                    }
                    refreshLanguageAndVoices()
                }

                val latest = _uiState.value
                val cacheDir = File(getApplication<Application>().cacheDir, "tts").apply { mkdirs() }
                val fileName = "bunty_${latest.selectedPreset.id}_${latest.selectedLanguage.shortLabel.lowercase()}_${FileExportManager.timestampSlug()}.wav"
                val outputFile = File(cacheDir, fileName)

                val chunks = SpeechScriptProcessor.buildExpressiveChunks(cleanText, latest.selectedPreset)
                if (chunks.isEmpty()) {
                    error(EMPTY_TEXT_ERROR)
                }

                val masteredFile = synthesizeExpressiveMasterWav(
                    rawScript = cleanText,
                    language = latest.selectedLanguage,
                    preset = latest.selectedPreset,
                    voiceName = latest.selectedVoiceName,
                    basePitch = latest.pitch,
                    baseRate = latest.speechRate,
                    outputFile = outputFile,
                    cacheDir = cacheDir,
                    tempTracker = tempChunks,
                    onProgress = { pct, label ->
                        _uiState.update {
                            it.copy(generationProgress = pct, generationStatusLabel = label)
                        }
                    },
                )

                val (wavInfo, peaks) = withContext(Dispatchers.IO) {
                    val info = WaveformSampler.parseWavHeader(masteredFile)
                    val sampled = WaveformSampler.extractPeaks(masteredFile, barCount = 46)
                    info to sampled
                }

                if (wavInfo == null || wavInfo.dataSize <= 0L) {
                    error("Generated audio file was invalid. Please check installed voice data and retry.")
                }

                val voiceLabel = latest.availableVoices
                    .firstOrNull { it.name == latest.selectedVoiceName }
                    ?.displayLabel
                    ?: "${latest.selectedPreset.title} (Locked)"

                val generated = GeneratedAudio(
                    filePath = masteredFile.absolutePath,
                    fileName = masteredFile.name,
                    durationMs = wavInfo.durationMs,
                    sizeBytes = masteredFile.length(),
                    sampleRate = wavInfo.sampleRate,
                    language = latest.selectedLanguage,
                    preset = latest.selectedPreset,
                    lockedVoiceLabel = voiceLabel,
                    chunkCount = chunks.size,
                    waveformPeaks = peaks,
                    previewText = cleanText.take(120),
                )

                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        generationProgress = 1f,
                        generationStatusLabel = "",
                        generatedAudio = generated,
                        playbackDurationMs = generated.durationMs,
                        playbackPositionMs = 0L,
                        infoMessage = "${generated.preset.title} ready (${chunks.size} ${if (chunks.size == 1) "part" else "parts"} mastered)! Play or tap DOWNLOAD MP3.",
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update {
                    it.copy(isGenerating = false, generationProgress = 0f, generationStatusLabel = "")
                }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "TTS generation error", e)
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        generationProgress = 0f,
                        generationStatusLabel = "",
                        generatedAudio = null,
                        errorMessage = e.localizedMessage
                            ?: "Could not generate voice. Please check TTS voice data and retry.",
                    )
                }
            } finally {
                tempChunks.forEach { runCatching { it.delete() } }
            }
        }
    }

    /**
     * Synthesizes a short or long script chunk-by-chunk with the EXACT SAME locked voice
     * identity, applies subtle expressive modulation & natural breathing pauses, and
     * masters the output into a single smooth PCM16 WAV file.
     */
    private suspend fun synthesizeExpressiveMasterWav(
        rawScript: String,
        language: SpeechLanguage,
        preset: VoicePreset,
        voiceName: String?,
        basePitch: Float,
        baseRate: Float,
        outputFile: File,
        cacheDir: File,
        tempTracker: MutableList<File>,
        onProgress: (Float, String) -> Unit,
    ): File {
        val chunks = SpeechScriptProcessor.buildExpressiveChunks(rawScript, preset)
        if (chunks.isEmpty()) error(EMPTY_TEXT_ERROR)

        val parts = mutableListOf<WavChunkPart>()
        chunks.forEachIndexed { idx, chunk ->
            val label = if (chunks.size > 1) {
                "Synthesizing part ${idx + 1} of ${chunks.size}…"
            } else {
                "Generating ${preset.title}…"
            }
            onProgress(0.08f + (idx.toFloat() / chunks.size.toFloat()) * 0.72f, label)

            val chunkFile = File(cacheDir, "chunk_${System.nanoTime()}_$idx.wav")
            tempTracker.add(chunkFile)

            val pitch = (basePitch + chunk.pitchOffset).coerceIn(0.65f, 1.65f)
            val rate = (baseRate + chunk.rateOffset).coerceIn(0.60f, 1.60f)

            val result = ttsEngine.synthesizeToWav(
                text = chunk.text,
                language = language,
                preset = preset,
                voiceName = voiceName,
                pitch = pitch,
                rate = rate,
                outputFile = chunkFile,
            )
            val verifiedChunk = result.getOrThrow()
            if (!verifiedChunk.exists() || verifiedChunk.length() <= 44L) {
                error("Audio segment ${idx + 1} was empty. Check voice pack installation and retry.")
            }
            parts.add(WavChunkPart(file = verifiedChunk, pauseAfterMs = chunk.pauseAfterMs))
        }

        onProgress(0.88f, "Mastering smooth audio & pauses…")
        return withContext(Dispatchers.IO) {
            WavStitcher.stitchAndMaster(parts, outputFile).getOrThrow()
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
        const val MAX_CHAR_COUNT = 10_000
        const val EMPTY_TEXT_ERROR = "Please enter or paste some text before generating voice."
    }
}

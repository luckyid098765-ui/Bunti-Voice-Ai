package com.example.viewmodel

import android.app.Application
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.engine.FreeSttEngine
import com.example.engine.SttCallbacks
import com.example.model.SavedExport
import com.example.model.SelectedAudioFile
import com.example.model.SpeechLanguage
import com.example.util.ConnectivityHelper
import com.example.util.FileExportManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SttUiState(
    val selectedLanguage: SpeechLanguage = SpeechLanguage.HINDI,
    val preferOffline: Boolean = true,
    val isListening: Boolean = false,
    val isProcessingFile: Boolean = false,
    val isReadyForSpeech: Boolean = false,
    val rmsLevel: Float = 0f,
    val partialTranscript: String = "",
    val transcriptText: String = "",
    val selectedAudioFile: SelectedAudioFile? = null,
    val isPreviewPlaying: Boolean = false,
    val savedExport: SavedExport? = null,
    val isExporting: Boolean = false,
    val isOnline: Boolean = true,
    val isOnDeviceSupported: Boolean = false,
    val supportsAudioFileTranscription: Boolean = false,
    val micRecognitionAvailable: Boolean = true,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val canRetry: Boolean = false,
)

class SttViewModel(application: Application) : AndroidViewModel(application) {
    private val sttEngine = FreeSttEngine(application.applicationContext)
    private var previewPlayer: MediaPlayer? = null

    private val _uiState = MutableStateFlow(SttUiState())
    val uiState: StateFlow<SttUiState> = _uiState.asStateFlow()

    init {
        refreshCapabilities()
    }

    fun refreshCapabilities() {
        _uiState.update {
            it.copy(
                isOnline = ConnectivityHelper.isOnline(getApplication()),
                isOnDeviceSupported = sttEngine.isOnDeviceRecognitionAvailable(),
                supportsAudioFileTranscription = sttEngine.supportsAudioFileTranscription(),
                micRecognitionAvailable = sttEngine.isMicRecognitionAvailable() ||
                    sttEngine.isOnDeviceRecognitionAvailable(),
            )
        }
    }

    fun selectLanguage(language: SpeechLanguage) {
        _uiState.update { it.copy(selectedLanguage = language, errorMessage = null) }
    }

    fun togglePreferOffline(enabled: Boolean) {
        _uiState.update { it.copy(preferOffline = enabled, errorMessage = null) }
    }

    fun onTranscriptChanged(text: String) {
        _uiState.update { it.copy(transcriptText = text, savedExport = null) }
    }

    fun clearTranscript() {
        _uiState.update {
            it.copy(
                transcriptText = "",
                partialTranscript = "",
                savedExport = null,
                errorMessage = null,
                infoMessage = null,
            )
        }
    }

    fun dismissMessages() {
        _uiState.update { it.copy(errorMessage = null, infoMessage = null, canRetry = false) }
    }

    fun startRecording() {
        val current = _uiState.value
        if (current.isListening || current.isProcessingFile) return
        stopPreviewPlayback()

        _uiState.update {
            it.copy(
                isListening = true,
                isReadyForSpeech = false,
                rmsLevel = 0.08f,
                partialTranscript = "",
                errorMessage = null,
                infoMessage = "Starting free speech recognizer…",
                canRetry = false,
                isOnline = ConnectivityHelper.isOnline(getApplication()),
            )
        }

        sttEngine.startMicrophoneListening(
            language = current.selectedLanguage,
            preferOffline = current.preferOffline && current.isOnDeviceSupported,
            callbacks = buildCallbacks(isFileMode = false),
        )
    }

    fun stopRecording() {
        sttEngine.stopListening()
        _uiState.update {
            it.copy(
                isListening = false,
                isReadyForSpeech = false,
                rmsLevel = 0f,
                infoMessage = if (it.partialTranscript.isNotBlank()) "Finalizing transcript…" else null,
            )
        }
    }

    fun onAudioFilePicked(uri: Uri) {
        stopRecording()
        stopPreviewPlayback()
        val resolver = getApplication<Application>().contentResolver
        var displayName = "selected_audio"
        var sizeBytes = 0L
        val mimeType = resolver.getType(uri).orEmpty().ifBlank { "audio/*" }

        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                        if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
        }

        val picked = SelectedAudioFile(
            uriString = uri.toString(),
            displayName = displayName,
            sizeBytes = sizeBytes,
            mimeType = mimeType,
        )

        _uiState.update {
            it.copy(
                selectedAudioFile = picked,
                errorMessage = null,
                infoMessage = null,
                canRetry = false,
            )
        }

        if (sttEngine.supportsAudioFileTranscription()) {
            transcribeSelectedAudioFile()
        } else {
            _uiState.update {
                it.copy(
                    infoMessage = "Audio file loaded for playback. Automatic file transcription requires Android 13+ on-device speech support, or tap Start Recording to dictate live for free.",
                )
            }
        }
    }

    fun transcribeSelectedAudioFile() {
        val current = _uiState.value
        val file = current.selectedAudioFile ?: return
        if (current.isProcessingFile || current.isListening) return
        stopPreviewPlayback()

        _uiState.update {
            it.copy(
                isProcessingFile = true,
                partialTranscript = "",
                errorMessage = null,
                infoMessage = "Transcribing audio file locally…",
                canRetry = false,
            )
        }

        sttEngine.transcribeAudioFile(
            uri = Uri.parse(file.uriString),
            language = current.selectedLanguage,
            preferOffline = current.preferOffline && current.isOnDeviceSupported,
            scope = viewModelScope,
            callbacks = buildCallbacks(isFileMode = true),
        )
    }

    fun togglePreviewAudio() {
        val file = _uiState.value.selectedAudioFile ?: return
        val currentPlayer = previewPlayer
        if (currentPlayer != null && currentPlayer.isPlaying) {
            stopPreviewPlayback()
            return
        }
        stopPreviewPlayback()
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(getApplication<Application>(), Uri.parse(file.uriString))
                setOnPreparedListener {
                    it.start()
                    _uiState.update { state -> state.copy(isPreviewPlaying = true, errorMessage = null) }
                }
                setOnCompletionListener {
                    stopPreviewPlayback()
                }
                setOnErrorListener { _, what, _ ->
                    stopPreviewPlayback()
                    _uiState.update { state ->
                        state.copy(errorMessage = "Could not preview this audio file (code $what).")
                    }
                    true
                }
                prepareAsync()
            }
            previewPlayer = mp
        }.onFailure { err ->
            Log.e(TAG, "Audio preview failed", err)
            _uiState.update {
                it.copy(
                    isPreviewPlaying = false,
                    errorMessage = "Could not play selected audio: ${err.localizedMessage}",
                )
            }
        }
    }

    fun stopPreviewPlayback() {
        runCatching { previewPlayer?.stop() }
        runCatching { previewPlayer?.release() }
        previewPlayer = null
        _uiState.update { it.copy(isPreviewPlaying = false) }
    }

    fun clearSelectedAudioFile() {
        stopPreviewPlayback()
        _uiState.update { it.copy(selectedAudioFile = null, isProcessingFile = false) }
    }

    fun downloadTranscriptTxt() {
        val current = _uiState.value
        if (current.isExporting) return
        val clean = current.transcriptText.trim()
        if (clean.isEmpty()) {
            _uiState.update {
                it.copy(errorMessage = "Nothing to download yet. Record speech or type text first.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true, errorMessage = null, infoMessage = null) }
            val result = FileExportManager.saveTranscriptTxtToDownloads(
                context = getApplication(),
                transcript = clean,
                languageTag = current.selectedLanguage.shortLabel.lowercase(),
            )
            result.onSuccess { saved ->
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        savedExport = saved,
                        infoMessage = "Verified & saved: ${saved.displayLocation} (${FileExportManager.formatFileSize(saved.sizeBytes)})",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        savedExport = null,
                        errorMessage = err.localizedMessage ?: "Failed to save TXT file.",
                    )
                }
            }
        }
    }

    fun shareTranscript() {
        val current = _uiState.value
        val exported = current.savedExport
        if (exported != null) {
            runCatching {
                FileExportManager.shareFile(
                    context = getApplication(),
                    uriString = exported.uriString,
                    mimeType = "text/plain",
                    title = "Share Bunty AI Voice Transcript",
                )
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = "Share failed: ${err.localizedMessage}") }
            }
            return
        }
        val text = current.transcriptText.trim()
        if (text.isEmpty()) return
        runCatching {
            FileExportManager.sharePlainText(
                context = getApplication(),
                text = text,
                title = "Share Transcript",
            )
        }.onFailure { err ->
            _uiState.update { it.copy(errorMessage = "Share failed: ${err.localizedMessage}") }
        }
    }

    private fun buildCallbacks(isFileMode: Boolean) = SttCallbacks(
        onReadyForSpeech = {
            _uiState.update {
                it.copy(
                    isReadyForSpeech = true,
                    infoMessage = if (isFileMode) "Listening to audio file…" else "Listening… Speak now!",
                )
            }
        },
        onBeginningOfSpeech = {
            _uiState.update { it.copy(isReadyForSpeech = true) }
        },
        onRmsChanged = { rmsDb ->
            val normalized = ((rmsDb + 2f) / 12f).coerceIn(0.05f, 1f)
            _uiState.update { it.copy(rmsLevel = normalized) }
        },
        onPartialResult = { partial ->
            _uiState.update { it.copy(partialTranscript = partial) }
        },
        onFinalResult = { finalText ->
            _uiState.update { current ->
                val combined = if (current.transcriptText.isBlank()) {
                    finalText
                } else {
                    "${current.transcriptText.trimEnd()} $finalText"
                }
                current.copy(
                    isListening = false,
                    isProcessingFile = false,
                    isReadyForSpeech = false,
                    rmsLevel = 0f,
                    partialTranscript = "",
                    transcriptText = combined,
                    savedExport = null,
                    errorMessage = null,
                    infoMessage = "Speech converted to text! Edit, copy, or download as TXT.",
                    canRetry = false,
                )
            }
        },
        onEndOfSpeech = {
            _uiState.update {
                it.copy(
                    isListening = false,
                    isReadyForSpeech = false,
                    rmsLevel = 0f,
                )
            }
        },
        onError = { message, canRetry ->
            _uiState.update {
                it.copy(
                    isListening = false,
                    isProcessingFile = false,
                    isReadyForSpeech = false,
                    rmsLevel = 0f,
                    partialTranscript = "",
                    errorMessage = message,
                    infoMessage = null,
                    canRetry = canRetry,
                )
            }
        },
    )

    override fun onCleared() {
        super.onCleared()
        stopPreviewPlayback()
        sttEngine.stopAndDestroy()
    }

    companion object {
        private const val TAG = "SttViewModel"
    }
}

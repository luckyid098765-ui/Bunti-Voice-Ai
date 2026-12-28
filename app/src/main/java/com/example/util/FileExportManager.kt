package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.model.AudioExportFormat
import com.example.model.SavedExport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FileExportManager {
    private const val FOLDER_NAME = "BuntyAIVoice"

    fun timestampSlug(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    suspend fun saveAudioToDownloads(
        context: Context,
        sourceWavFile: File,
        format: AudioExportFormat,
        languageTag: String,
        presetId: String,
        onProgress: (Float) -> Unit = {},
    ): Result<SavedExport> = withContext(Dispatchers.IO) {
        runCatching {
            if (!sourceWavFile.exists() || sourceWavFile.length() <= 44L) {
                error("Audio file is not ready or empty. Please regenerate the voice first.")
            }

            onProgress(0.05f)
            val fileName = "bunty_${presetId}_${languageTag}_${timestampSlug()}.${format.extension}"
            val tempDir = File(context.cacheDir, "tts").apply { mkdirs() }

            val readySourceFile: File = when (format) {
                AudioExportFormat.WAV -> {
                    onProgress(0.65f)
                    sourceWavFile
                }
                AudioExportFormat.MP3 -> {
                    val mp3File = File(tempDir, fileName)
                    Mp3Encoder.encodeWavToMp3(
                        wavFile = sourceWavFile,
                        outputMp3File = mp3File,
                        title = "Bunty $presetId ($languageTag)",
                        bitrateKbps = 128,
                        onProgress = { encodePct ->
                            onProgress(0.08f + encodePct * 0.72f)
                        },
                    ).getOrElse { err ->
                        throw IllegalStateException(
                            "MP3 conversion failed (${err.localizedMessage ?: "encoder error"}). You can retry or download WAV."
                        )
                    }
                }
            }

            val verifiedSourceBytes = readySourceFile.length()
            if (!readySourceFile.exists() || verifiedSourceBytes <= 44L) {
                error("Export verification failed: generated file was empty.")
            }
            if (format == AudioExportFormat.MP3 && !Mp3Encoder.isValidMp3File(readySourceFile)) {
                error("MP3 verification failed: invalid MPEG audio header.")
            }

            onProgress(0.85f)

            val savedExport = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, format.mimeType)
                    put(
                        MediaStore.Downloads.RELATIVE_PATH,
                        "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER_NAME",
                    )
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("Unable to create file in Downloads folder.")

                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(readySourceFile).use { input ->
                            input.copyTo(out)
                        }
                        out.flush()
                    } ?: error("Unable to open Downloads output stream.")

                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)

                    // Strictly verify saved bytes exist in Downloads before reporting success
                    val actualSize = verifyUriSize(context, uri)
                    if (actualSize <= 44L) {
                        resolver.delete(uri, null, null)
                        error("Saved ${format.label} verification failed (0 bytes written).")
                    }

                    SavedExport(
                        fileName = fileName,
                        displayLocation = "Downloads/$FOLDER_NAME/$fileName",
                        uriString = uri.toString(),
                        sizeBytes = actualSize,
                        formatLabel = format.label,
                        format = format,
                    )
                } catch (e: Exception) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw e
                }
            } else {
                val downloadsDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    FOLDER_NAME,
                ).apply { mkdirs() }
                val targetDir = if (downloadsDir.canWrite()) {
                    downloadsDir
                } else {
                    File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), FOLDER_NAME)
                        .apply { mkdirs() }
                }
                val targetFile = File(targetDir, fileName)
                FileInputStream(readySourceFile).use { input ->
                    FileOutputStream(targetFile).use { output ->
                        input.copyTo(output)
                        output.flush()
                    }
                }
                if (!targetFile.exists() || targetFile.length() <= 44L) {
                    error("Saved ${format.label} file verification failed.")
                }
                val shareUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    readySourceFile,
                )
                SavedExport(
                    fileName = fileName,
                    displayLocation = "Downloads/$FOLDER_NAME/$fileName",
                    uriString = shareUri.toString(),
                    sizeBytes = targetFile.length(),
                    formatLabel = format.label,
                    format = format,
                )
            }
            onProgress(1f)
            savedExport
        }
    }

    suspend fun saveTranscriptTxtToDownloads(
        context: Context,
        transcript: String,
        languageTag: String,
    ): Result<SavedExport> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanText = transcript.trim()
            if (cleanText.isEmpty()) {
                error("Transcript is empty. Record speech or type text before downloading.")
            }
            val bytes = cleanText.toByteArray(Charsets.UTF_8)
            val fileName = "bunty_transcript_${languageTag}_${timestampSlug()}.txt"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                    put(
                        MediaStore.Downloads.RELATIVE_PATH,
                        "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER_NAME",
                    )
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("Unable to create TXT file in Downloads folder.")
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                        out.flush()
                    } ?: error("Unable to open Downloads output stream.")
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)

                    val actualSize = verifyUriSize(context, uri)
                    if (actualSize <= 0L) {
                        resolver.delete(uri, null, null)
                        error("TXT verification failed (empty file).")
                    }
                    SavedExport(
                        fileName = fileName,
                        displayLocation = "Downloads/$FOLDER_NAME/$fileName",
                        uriString = uri.toString(),
                        sizeBytes = actualSize,
                        formatLabel = "TXT (UTF-8)",
                        format = AudioExportFormat.WAV,
                    )
                } catch (e: Exception) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw e
                }
            } else {
                val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
                val file = File(exportsDir, fileName)
                file.writeBytes(bytes)
                val downloadsDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    FOLDER_NAME,
                ).apply { mkdirs() }
                val savedLocation = if (downloadsDir.canWrite()) {
                    val publicFile = File(downloadsDir, fileName)
                    publicFile.writeBytes(bytes)
                    if (!publicFile.exists() || publicFile.length() == 0L) {
                        error("TXT verification failed.")
                    }
                    "Downloads/$FOLDER_NAME/$fileName"
                } else {
                    "App Storage/exports/$fileName"
                }
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file,
                )
                SavedExport(
                    fileName = fileName,
                    displayLocation = savedLocation,
                    uriString = uri.toString(),
                    sizeBytes = bytes.size.toLong(),
                    formatLabel = "TXT (UTF-8)",
                    format = AudioExportFormat.WAV,
                )
            }
        }
    }

    fun shareFile(context: Context, uriString: String, mimeType: String, title: String) {
        val uri = Uri.parse(uriString)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun shareLocalFile(context: Context, file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        shareFile(context, uri.toString(), mimeType, title)
    }

    fun sharePlainText(context: Context, text: String, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.2f MB", mb)
    }

    fun formatDuration(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return String.format(Locale.US, "%d:%02d", mins, secs)
    }

    private fun verifyUriSize(context: Context, uri: Uri): Long {
        var total = 0L
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val buf = ByteArray(8192)
            while (true) {
                val read = stream.read(buf)
                if (read <= 0) break
                total += read
            }
        }
        return total
    }
}

package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicNone
import androidx.compose.material.icons.rounded.OfflineBolt
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.ConnectionStatusChip
import com.example.ui.components.FreeBadgePill
import com.example.ui.components.LanguageSelectorRow
import com.example.ui.components.RgbAmbientBackground
import com.example.ui.components.StudioBannerMessage
import com.example.ui.theme.CyanMuted
import com.example.ui.theme.DeepSlate
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HotMagenta
import com.example.ui.theme.MagentaMuted
import com.example.ui.theme.MintMuted
import com.example.ui.theme.NeonMint
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioCardElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VoidObsidian
import com.example.util.FileExportManager
import com.example.viewmodel.SttViewModel
import kotlinx.coroutines.delay

@Composable
fun SttScreen(
    viewModel: SttViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDeniedOnce by remember { mutableStateOf(false) }
    var copiedRecently by remember { mutableStateOf(false) }

    LaunchedEffect(copiedRecently) {
        if (copiedRecently) {
            delay(1800L)
            copiedRecently = false
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            permissionDeniedOnce = false
            viewModel.startRecording()
        } else {
            permissionDeniedOnce = true
        }
    }

    // Zero-permission SAF Audio File Picker (Google Play policy compliant!)
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.onAudioFilePicked(uri)
        }
    }

    val copyToClipboard: (String) -> Unit = { text ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Bunty AI Voice Transcript", text))
        copiedRecently = true
    }

    val openAppSettings: () -> Unit = {
        runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        RgbAmbientBackground(modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding(),
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        viewModel.stopRecording()
                        viewModel.stopPreviewPlayback()
                        onBack()
                    },
                    modifier = Modifier.testTag("stt_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back_cd),
                        tint = TextPrimary,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.stt_screen_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                    Text(
                        text = if (state.isOnDeviceSupported) {
                            "Free Android + On-Device STT"
                        } else {
                            "Free Android Speech Recognition"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                ConnectionStatusChip(isOnline = state.isOnline)
                Spacer(modifier = Modifier.width(10.dp))
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 8.dp)
                    .widthIn(max = 640.dp)
                    .align(Alignment.CenterHorizontally)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Spoken Language",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                    )
                    FreeBadgePill(text = "100% FREE")
                }

                LanguageSelectorRow(
                    selected = state.selectedLanguage,
                    onSelect = viewModel::selectLanguage,
                )

                // Offline Preference Toggle
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = StudioCard,
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OfflineBolt,
                                contentDescription = null,
                                tint = if (state.preferOffline) NeonMint else TextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                            Column {
                                Text(
                                    text = "Prefer Offline Recognition",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                )
                                Text(
                                    text = if (state.isOnDeviceSupported) {
                                        "On-device packs supported on this phone"
                                    } else {
                                        "Uses best free engine available on device"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextTertiary,
                                )
                            }
                        }
                        Switch(
                            checked = state.preferOffline,
                            onCheckedChange = viewModel::togglePreferOffline,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = VoidObsidian,
                                checkedTrackColor = NeonMint,
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = DeepSlate,
                            ),
                            modifier = Modifier.testTag("stt_offline_switch"),
                        )
                    }
                }

                // Microphone Permission Card
                AnimatedVisibility(visible = !hasMicPermission) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MagentaMuted.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, HotMagenta.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MicNone,
                                    contentDescription = null,
                                    tint = HotMagenta,
                                )
                                Text(
                                    text = stringResource(R.string.stt_perm_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                )
                            }
                            Text(
                                text = stringResource(R.string.stt_perm_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = HotMagenta,
                                        contentColor = TextPrimary,
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("stt_grant_permission_button"),
                                ) {
                                    Text(stringResource(R.string.stt_grant_perm))
                                }
                                if (permissionDeniedOnce) {
                                    OutlinedButton(
                                        onClick = openAppSettings,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, StudioBorder),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("stt_open_settings_button"),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.stt_open_app_settings),
                                            color = TextPrimary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Glowing Live Microphone Control Center
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = StudioCard,
                    border = BorderStroke(
                        width = if (state.isListening) 1.5.dp else 1.dp,
                        color = if (state.isListening) HotMagenta.copy(alpha = 0.85f) else StudioBorder,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        GlowingMicButton(
                            isListening = state.isListening,
                            isProcessing = state.isProcessingFile,
                            rmsLevel = state.rmsLevel,
                            onClick = {
                                if (state.isListening) {
                                    viewModel.stopRecording()
                                } else if (!hasMicPermission) {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                } else {
                                    viewModel.startRecording()
                                }
                            },
                        )

                        Text(
                            text = when {
                                state.isProcessingFile -> "Transcribing audio file…"
                                state.isListening && state.isReadyForSpeech -> "Listening… Speak clearly now"
                                state.isListening -> "Connecting microphone…"
                                else -> "Tap Mic to Start Recording"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = if (state.isListening) HotMagenta else TextPrimary,
                            textAlign = TextAlign.Center,
                        )

                        if (state.partialTranscript.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = DeepSlate,
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "“${state.partialTranscript}”",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ElectricCyan,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }

                        // Upload Audio File Button (zero-permission SAF picker)
                        OutlinedButton(
                            onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                            enabled = !state.isListening && !state.isProcessingFile,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("stt_upload_audio_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.UploadFile,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.stt_upload_audio),
                                style = MaterialTheme.typography.labelLarge,
                                color = ElectricCyan,
                            )
                        }
                    }
                }

                // Selected Audio File Card
                AnimatedVisibility(visible = state.selectedAudioFile != null, enter = fadeIn()) {
                    val file = state.selectedAudioFile ?: return@AnimatedVisibility
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = StudioCardElevated,
                        border = BorderStroke(1.dp, NeonViolet.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stt_selected_audio_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Surface(
                                    onClick = viewModel::togglePreviewAudio,
                                    shape = CircleShape,
                                    color = CyanMuted,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("stt_preview_audio_button"),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (state.isPreviewPlaying) {
                                                Icons.Rounded.Pause
                                            } else {
                                                Icons.Rounded.PlayArrow
                                            },
                                            contentDescription = "Preview uploaded audio",
                                            tint = ElectricCyan,
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = file.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (file.sizeBytes > 0L) {
                                            FileExportManager.formatFileSize(file.sizeBytes)
                                        } else {
                                            "Audio file loaded"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                    )
                                }
                                IconButton(
                                    onClick = viewModel::clearSelectedAudioFile,
                                    modifier = Modifier.testTag("stt_remove_audio_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove audio file",
                                        tint = TextSecondary,
                                    )
                                }
                            }
                            if (state.supportsAudioFileTranscription) {
                                Button(
                                    onClick = viewModel::transcribeSelectedAudioFile,
                                    enabled = !state.isProcessingFile && !state.isListening,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = NeonViolet,
                                        contentColor = TextPrimary,
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("stt_retranscribe_file_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AudioFile,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Transcribe Audio File")
                                }
                            }
                        }
                    }
                }

                // Error / Info Feedback Banners
                state.errorMessage?.let { error ->
                    StudioBannerMessage(
                        message = error,
                        isError = true,
                        onRetry = if (state.canRetry) {
                            {
                                if (state.selectedAudioFile != null && state.supportsAudioFileTranscription) {
                                    viewModel.transcribeSelectedAudioFile()
                                } else {
                                    viewModel.startRecording()
                                }
                            }
                        } else {
                            null
                        },
                        onDismiss = viewModel::dismissMessages,
                    )
                }

                state.infoMessage?.let { info ->
                    StudioBannerMessage(
                        message = info,
                        isError = false,
                        onDismiss = viewModel::dismissMessages,
                    )
                }

                // Editable Transcript Card
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = StudioCard,
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.stt_transcript_label),
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                            )
                            if (state.transcriptText.isNotEmpty()) {
                                IconButton(
                                    onClick = viewModel::clearTranscript,
                                    modifier = Modifier.testTag("stt_clear_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.stt_clear_text),
                                        tint = TextSecondary,
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = state.transcriptText,
                            onValueChange = viewModel::onTranscriptChanged,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.stt_transcript_placeholder),
                                    color = TextTertiary,
                                )
                            },
                            minLines = 6,
                            maxLines = 14,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = HotMagenta,
                                unfocusedBorderColor = StudioBorder,
                                focusedContainerColor = DeepSlate,
                                unfocusedContainerColor = DeepSlate,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                cursorColor = HotMagenta,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("stt_transcript_input"),
                        )

                        // Copy / Download TXT / Share actions — Download & Share shown ONLY when text exists!
                        if (state.transcriptText.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { copyToClipboard(state.transcriptText) },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (copiedRecently) NeonMint else ElectricCyan.copy(alpha = 0.65f),
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 50.dp)
                                        .testTag("stt_copy_button"),
                                ) {
                                    Icon(
                                        imageVector = if (copiedRecently) {
                                            Icons.Rounded.Check
                                        } else {
                                            Icons.Rounded.ContentCopy
                                        },
                                        contentDescription = null,
                                        tint = if (copiedRecently) NeonMint else ElectricCyan,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (copiedRecently) "Copied!" else stringResource(R.string.stt_copy_text),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (copiedRecently) NeonMint else ElectricCyan,
                                        maxLines = 1,
                                    )
                                }

                                Button(
                                    onClick = viewModel::downloadTranscriptTxt,
                                    enabled = !state.isExporting,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = NeonMint,
                                        contentColor = VoidObsidian,
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 50.dp)
                                        .testTag("stt_download_txt_button"),
                                ) {
                                    if (state.isExporting) {
                                        CircularProgressIndicator(
                                            color = VoidObsidian,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (state.savedExport != null) {
                                                Icons.Rounded.DownloadDone
                                            } else {
                                                Icons.Rounded.Download
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (state.savedExport != null) {
                                            "Saved ✓"
                                        } else {
                                            stringResource(R.string.stt_download_txt)
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = viewModel::shareTranscript,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, StudioBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("stt_share_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = null,
                                    tint = TextPrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.stt_share_text),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextPrimary,
                                )
                            }
                        } else {
                            Text(
                                text = "Copy & TXT download buttons appear automatically once text is ready.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextTertiary,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun GlowingMicButton(
    isListening: Boolean,
    isProcessing: Boolean,
    rmsLevel: Float,
    onClick: () -> Unit,
) {
    val idleTransition = rememberInfiniteTransition(label = "mic_pulse")
    val idleScale by idleTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "idle_scale",
    )

    val rmsScale by animateFloatAsState(
        targetValue = if (isListening) (1.06f + rmsLevel * 0.24f) else idleScale,
        animationSpec = tween(120),
        label = "rms_scale",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(136.dp),
    ) {
        // Outer RGB halo ring
        Box(
            modifier = Modifier
                .size(122.dp)
                .scale(rmsScale)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = if (isListening) {
                            listOf(
                                HotMagenta.copy(alpha = 0.45f),
                                NeonViolet.copy(alpha = 0.20f),
                                ElectricCyan.copy(alpha = 0.0f),
                            )
                        } else {
                            listOf(
                                ElectricCyan.copy(alpha = 0.26f),
                                NeonViolet.copy(alpha = 0.14f),
                                HotMagenta.copy(alpha = 0.0f),
                            )
                        }
                    )
                ),
        )

        Surface(
            shape = CircleShape,
            color = VoidObsidian,
            border = BorderStroke(
                width = 3.dp,
                brush = Brush.sweepGradient(
                    colors = if (isListening) {
                        listOf(HotMagenta, ElectricCyan, NeonViolet, HotMagenta)
                    } else {
                        listOf(ElectricCyan, NeonViolet, HotMagenta, NeonMint, ElectricCyan)
                    }
                ),
            ),
            modifier = Modifier
                .size(92.dp)
                .clip(CircleShape)
                .clickable(enabled = !isProcessing, onClick = onClick)
                .testTag("stt_mic_button"),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.background(
                    if (isListening) MagentaMuted else MintMuted.copy(alpha = 0.25f)
                ),
            ) {
                if (isProcessing) {
                    CircularProgressIndicator(
                        color = ElectricCyan,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(34.dp),
                    )
                } else {
                    Icon(
                        imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = if (isListening) {
                            stringResource(R.string.stt_stop_button)
                        } else {
                            stringResource(R.string.stt_record_button)
                        },
                        tint = if (isListening) HotMagenta else ElectricCyan,
                        modifier = Modifier.size(40.dp),
                    )
                }
            }
        }
    }
}

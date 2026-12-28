package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.engine.LanguageAvailability
import com.example.engine.TtsInitStatus
import com.example.model.AudioExportFormat
import com.example.model.SpeechLanguage
import com.example.model.VoicePreset
import com.example.ui.components.AudioWaveformBar
import com.example.ui.components.ConnectionStatusChip
import com.example.ui.components.FreeBadgePill
import com.example.ui.components.LanguageSelectorRow
import com.example.ui.components.RgbAmbientBackground
import com.example.ui.components.RgbGradientButton
import com.example.ui.components.StudioBannerMessage
import com.example.ui.components.rememberAnimatedRgbBrush
import com.example.ui.components.rgbGlowBorder
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.CyanMuted
import com.example.ui.theme.DeepSlate
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HotMagenta
import com.example.ui.theme.InkOnCyan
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
import com.example.ui.theme.VioletMuted
import com.example.ui.theme.VoidObsidian
import com.example.util.FileExportManager
import com.example.viewmodel.TtsViewModel
import java.util.Locale

@Composable
fun TtsScreen(
    viewModel: TtsViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showFineTune by remember { mutableStateOf(false) }

    val playerBorderBrush = rememberAnimatedRgbBrush(
        colors = listOf(ElectricCyan, NeonViolet, HotMagenta, ElectricCyan),
        durationMs = 5000,
    )

    val safeLaunchIntent: (Intent) -> Unit = { intent ->
        runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }.onFailure {
            runCatching {
                context.startActivity(
                    viewModel.buildTtsSettingsIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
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
                        viewModel.stopPreviewVoice()
                        viewModel.stopPlayback()
                        onBack()
                    },
                    modifier = Modifier.testTag("tts_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back_cd),
                        tint = TextPrimary,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.tts_screen_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                    val engineText = when (val s = state.initStatus) {
                        is TtsInitStatus.Initializing -> "Starting free voice engine…"
                        is TtsInitStatus.Ready -> s.engineName
                        is TtsInitStatus.Error -> "Engine unavailable"
                    }
                    Text(
                        text = engineText,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                ConnectionStatusChip(isOnline = state.isOnline)
                Spacer(modifier = Modifier.width(4.dp))
                IconButton(
                    onClick = { safeLaunchIntent(viewModel.buildTtsSettingsIntent()) },
                    modifier = Modifier.testTag("tts_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.tts_open_settings),
                        tint = TextSecondary,
                    )
                }
            }

            // Scrollable Studio Body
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
                // Language Selector Header + Auto-Detect toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "Select Language",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                        )
                        val hint = if (state.autoDetectLanguage && state.detectedLanguage != null) {
                            "Auto-detected: ${state.detectedLanguage?.displayName}"
                        } else {
                            "Hindi is default • Free & offline-ready"
                        }
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.bodySmall,
                            color = NeonMint,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Auto",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                        Switch(
                            checked = state.autoDetectLanguage,
                            onCheckedChange = viewModel::toggleAutoDetect,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = VoidObsidian,
                                checkedTrackColor = NeonMint,
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = DeepSlate,
                            ),
                            modifier = Modifier.testTag("tts_auto_detect_switch"),
                        )
                    }
                }

                LanguageSelectorRow(
                    selected = state.selectedLanguage,
                    onSelect = viewModel::selectLanguage,
                )

                // Missing Language Data / Engine Error card
                if (state.initStatus is TtsInitStatus.Error) {
                    StudioBannerMessage(
                        message = (state.initStatus as TtsInitStatus.Error).message,
                        isError = true,
                        onRetry = viewModel::initEngine,
                    )
                } else if (
                    state.languageAvailability == LanguageAvailability.MissingData ||
                    state.languageAvailability == LanguageAvailability.NotSupported
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = StudioCard,
                        border = BorderStroke(1.dp, AmberPulse.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = if (state.languageAvailability == LanguageAvailability.MissingData) {
                                    "${state.selectedLanguage.displayName} voice data is not downloaded yet. Install it free once for offline speech."
                                } else {
                                    "${state.selectedLanguage.displayName} isn't enabled in your current TTS engine. Open TTS Settings to install Google Speech Services or eSpeak NG."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { safeLaunchIntent(viewModel.buildInstallVoiceDataIntent()) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AmberPulse,
                                        contentColor = VoidObsidian,
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("install_voice_data_button"),
                                ) {
                                    Text(
                                        text = stringResource(R.string.tts_install_voice_data),
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                                OutlinedButton(
                                    onClick = { viewModel.refreshLanguageAndVoices() },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, StudioBorder),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("refresh_voices_button"),
                                ) {
                                    Text("Refresh", color = TextPrimary)
                                }
                            }
                        }
                    }
                }

                // 3 AI Voice Styles with Separate Selection + Preview Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Select AI Voice Style",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                    )
                    OutlinedButton(
                        onClick = { showFineTune = !showFineTune },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (showFineTune) ElectricCyan else StudioBorder),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("toggle_fine_tune_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = if (showFineTune) ElectricCyan else TextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Tune",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (showFineTune) ElectricCyan else TextSecondary,
                        )
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    VoicePreset.entries.forEach { preset ->
                        VoiceStyleCard(
                            preset = preset,
                            selected = preset == state.selectedPreset,
                            isLocked = preset == state.selectedPreset && state.isVoiceIdentityLocked,
                            isPreviewing = state.previewingPreset == preset,
                            isPreviewLoading = state.previewingPreset == preset && state.isPreviewLoading,
                            onSelect = { viewModel.selectPreset(preset) },
                            onPreviewToggle = { viewModel.previewVoice(preset) },
                        )
                    }
                }

                // Installed engine voice picker (when device exposes multiple Hindi/English/Bengali voices)
                if (state.availableVoices.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.availableVoices.take(8).forEach { voice ->
                            val isSelected = voice.name == state.selectedVoiceName
                            Surface(
                                onClick = { viewModel.selectVoice(voice.name) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) StudioCardElevated else StudioCard,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) NeonMint else StudioBorder,
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("engine_voice_chip"),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = voice.displayLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSelected) NeonMint else TextSecondary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                // Fine-tune Pitch & Speed Sliders
                AnimatedVisibility(visible = showFineTune) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = StudioCard,
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Voice Pitch",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                )
                                Text(
                                    text = String.format(Locale.US, "%.2fx", state.pitch),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ElectricCyan,
                                )
                            }
                            Slider(
                                value = state.pitch,
                                onValueChange = viewModel::onPitchChanged,
                                valueRange = 0.65f..1.65f,
                                colors = SliderDefaults.colors(
                                    thumbColor = ElectricCyan,
                                    activeTrackColor = ElectricCyan,
                                    inactiveTrackColor = StudioBorder,
                                ),
                                modifier = Modifier.testTag("tts_pitch_slider"),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Speech Speed",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                )
                                Text(
                                    text = String.format(Locale.US, "%.2fx", state.speechRate),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NeonViolet,
                                )
                            }
                            Slider(
                                value = state.speechRate,
                                onValueChange = viewModel::onSpeechRateChanged,
                                valueRange = 0.60f..1.60f,
                                colors = SliderDefaults.colors(
                                    thumbColor = NeonViolet,
                                    activeTrackColor = NeonViolet,
                                    inactiveTrackColor = StudioBorder,
                                ),
                                modifier = Modifier.testTag("tts_rate_slider"),
                            )
                            OutlinedButton(
                                onClick = { viewModel.selectPreset(state.selectedPreset) },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, StudioBorder),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("reset_voice_tuning"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RestartAlt,
                                    contentDescription = null,
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Reset to ${state.selectedPreset.title}", color = TextPrimary)
                            }
                        }
                    }
                }

                // Script Input Card
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = StudioCard,
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.tts_input_label),
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Surface(
                                    onClick = {
                                        viewModel.applySampleText(
                                            state.selectedPreset.previewScript(state.selectedLanguage)
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = CyanMuted,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("tts_sample_button"),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                    ) {
                                        Text(
                                            text = "Try Sample",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = ElectricCyan,
                                        )
                                    }
                                }
                                if (state.inputText.isNotEmpty()) {
                                    IconButton(
                                        onClick = viewModel::clearText,
                                        modifier = Modifier.testTag("tts_clear_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Clear script",
                                            tint = TextSecondary,
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = state.inputText,
                            onValueChange = viewModel::onTextChanged,
                            placeholder = {
                                Text(
                                    text = when (state.selectedLanguage) {
                                        SpeechLanguage.HINDI -> "हिंदी में स्क्रिप्ट लिखें या पेस्ट करें…"
                                        SpeechLanguage.ENGLISH -> "Type or paste English script here…"
                                        SpeechLanguage.BENGALI -> "বাংলায় স্ক্রিপ্ট লিখুন বা পেস্ট করুন…"
                                    },
                                    color = TextTertiary,
                                )
                            },
                            minLines = 5,
                            maxLines = 10,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricCyan,
                                unfocusedBorderColor = StudioBorder,
                                focusedContainerColor = DeepSlate,
                                unfocusedContainerColor = DeepSlate,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                cursorColor = ElectricCyan,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tts_text_input"),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Free unlimited • Real MP3 export",
                                style = MaterialTheme.typography.bodySmall,
                                color = NeonMint,
                            )
                            Text(
                                text = "${state.inputText.length} / ${TtsViewModel.MAX_CHAR_COUNT}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextTertiary,
                            )
                        }
                    }
                }

                // Primary Generate Voice Button
                RgbGradientButton(
                    text = if (state.isGenerating) {
                        state.generationStatusLabel.ifBlank { stringResource(R.string.tts_generating) }
                    } else {
                        "Generate ${state.selectedPreset.title}"
                    },
                    onClick = viewModel::generateVoice,
                    enabled = !state.isGenerating,
                    loading = state.isGenerating,
                    icon = {
                        if (state.isGenerating) {
                            CircularProgressIndicator(
                                color = VoidObsidian,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(20.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = VoidObsidian,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    },
                    testTag = "tts_generate_button",
                )

                AnimatedVisibility(visible = state.isGenerating) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = state.generationStatusLabel.ifBlank { "Generating smooth audio…" },
                                style = MaterialTheme.typography.bodySmall,
                                color = ElectricCyan,
                            )
                            Text(
                                text = "${(state.generationProgress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { state.generationProgress.coerceIn(0f, 1f) },
                            color = ElectricCyan,
                            trackColor = StudioBorder,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                        )
                    }
                }

                // Error & Info Banners
                state.errorMessage?.let { error ->
                    StudioBannerMessage(
                        message = error,
                        isError = true,
                        onRetry = {
                            if (state.inputText.isNotBlank()) viewModel.generateVoice()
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

                // Verified Audio Player & DOWNLOAD MP3 Card
                AnimatedVisibility(
                    visible = state.generatedAudio != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    val audio = state.generatedAudio ?: return@AnimatedVisibility
                    val progress = if (state.playbackDurationMs > 0L) {
                        (state.playbackPositionMs.toFloat() / state.playbackDurationMs.toFloat())
                            .coerceIn(0f, 1f)
                    } else {
                        0f
                    }

                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = StudioCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .rgbGlowBorder(brush = playerBorderBrush, cornerRadius = 22.dp, borderWidth = 1.5.dp)
                            .testTag("tts_audio_player_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${audio.preset.title} • ${audio.language.buttonLabel}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                    )
                                    Text(
                                        text = "Verified • ${audio.chunkCount} ${if (audio.chunkCount == 1) "part" else "parts"} mastered • ${FileExportManager.formatFileSize(audio.sizeBytes)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NeonMint,
                                    )
                                }
                                FreeBadgePill(text = "READY")
                            }

                            AudioWaveformBar(
                                peaks = audio.waveformPeaks,
                                progress = progress,
                                isPlaying = state.isPlaying,
                                onSeek = viewModel::seekToFraction,
                            )

                            // Playback + Regenerate Controls
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Surface(
                                        onClick = viewModel::togglePlayPause,
                                        shape = CircleShape,
                                        color = ElectricCyan,
                                        modifier = Modifier
                                            .size(52.dp)
                                            .testTag("tts_play_pause_button"),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (state.isPlaying) {
                                                    Icons.Rounded.Pause
                                                } else {
                                                    Icons.Rounded.PlayArrow
                                                },
                                                contentDescription = if (state.isPlaying) {
                                                    stringResource(R.string.tts_pause_cd)
                                                } else {
                                                    stringResource(R.string.tts_play_cd)
                                                },
                                                tint = InkOnCyan,
                                                modifier = Modifier.size(28.dp),
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = viewModel::stopPlayback,
                                        shape = CircleShape,
                                        color = StudioCardElevated,
                                        border = BorderStroke(1.dp, StudioBorder),
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("tts_stop_button"),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Stop,
                                                contentDescription = stringResource(R.string.tts_stop_cd),
                                                tint = TextPrimary,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = viewModel::regenerateVoice,
                                        enabled = !state.isGenerating,
                                        shape = CircleShape,
                                        color = StudioCardElevated,
                                        border = BorderStroke(1.dp, NeonViolet.copy(alpha = 0.6f)),
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("tts_regenerate_button"),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = "Regenerate audio",
                                                tint = NeonViolet,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = "${FileExportManager.formatDuration(state.playbackPositionMs)} / ${FileExportManager.formatDuration(state.playbackDurationMs)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ElectricCyan,
                                )
                            }

                            // Progress bar during MP3 encoding & save
                            AnimatedVisibility(visible = state.isExporting) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = if (state.exportFormat == AudioExportFormat.MP3) {
                                                "Converting to MP3 & verifying…"
                                            } else {
                                                "Saving WAV & verifying…"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ElectricCyan,
                                        )
                                        Text(
                                            text = "${(state.exportProgress * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ElectricCyan,
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { state.exportProgress.coerceIn(0f, 1f) },
                                        color = ElectricCyan,
                                        trackColor = StudioBorder,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(999.dp)),
                                    )
                                }
                            }

                            // Prominent DOWNLOAD MP3 Button
                            Button(
                                onClick = { viewModel.downloadGeneratedAudio(AudioExportFormat.MP3) },
                                enabled = !state.isExporting,
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NeonMint,
                                    contentColor = VoidObsidian,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .testTag("tts_download_mp3_button"),
                            ) {
                                if (state.isExporting && state.exportFormat == AudioExportFormat.MP3) {
                                    CircularProgressIndicator(
                                        color = VoidObsidian,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(20.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (state.savedExport?.format == AudioExportFormat.MP3) {
                                            Icons.Rounded.DownloadDone
                                        } else {
                                            Icons.Rounded.Download
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        state.isExporting && state.exportFormat == AudioExportFormat.MP3 ->
                                            "ENCODING MP3…"
                                        state.savedExport?.format == AudioExportFormat.MP3 ->
                                            "MP3 SAVED ✓"
                                        else ->
                                            "DOWNLOAD MP3"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }

                            // Secondary Share & Lossless WAV Backup Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.downloadGeneratedAudio(AudioExportFormat.WAV) },
                                    enabled = !state.isExporting,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, StudioBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("tts_download_wav_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = null,
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (state.savedExport?.format == AudioExportFormat.WAV) {
                                            "WAV Saved ✓"
                                        } else {
                                            "Save WAV"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary,
                                    )
                                }

                                OutlinedButton(
                                    onClick = viewModel::shareCurrentAudio,
                                    enabled = !state.isExporting,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("tts_share_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = null,
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Share Audio",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = ElectricCyan,
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun VoiceStyleCard(
    preset: VoicePreset,
    selected: Boolean,
    isLocked: Boolean,
    isPreviewing: Boolean,
    isPreviewLoading: Boolean,
    onSelect: () -> Unit,
    onPreviewToggle: () -> Unit,
) {
    val accent: Color
    val accentBg: Color
    val icon = when (preset) {
        VoicePreset.BUNTY_ORIGINAL -> {
            accent = AmberPulse
            accentBg = VioletMuted
            Icons.Rounded.AutoAwesome
        }
        VoicePreset.HORROR -> {
            accent = HotMagenta
            accentBg = MagentaMuted
            Icons.Rounded.NightsStay
        }
        VoicePreset.FUNNY -> {
            accent = ElectricCyan
            accentBg = CyanMuted
            Icons.Rounded.Mood
        }
        VoicePreset.NORMAL -> {
            accent = NeonMint
            accentBg = MintMuted
            Icons.Rounded.RecordVoiceOver
        }
    }

    Surface(
        onClick = onSelect,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) accentBg.copy(alpha = 0.78f) else StudioCard,
        border = BorderStroke(
            width = if (selected) 1.8.dp else 1.dp,
            color = if (selected) accent else if (preset == VoicePreset.BUNTY_ORIGINAL) accent.copy(alpha = 0.4f) else StudioBorder,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("voice_preset_${preset.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (selected) accent.copy(alpha = 0.22f) else DeepSlate,
                border = BorderStroke(1.dp, accent.copy(alpha = if (selected) 0.85f else 0.35f)),
                modifier = Modifier.size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = preset.buttonLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "• ${preset.badgeText}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiary,
                    )
                    if (isLocked) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Voice identity locked",
                            tint = NeonMint,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
                Text(
                    text = preset.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = preset.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Separate Preview button for every voice style
            Surface(
                onClick = onPreviewToggle,
                shape = RoundedCornerShape(12.dp),
                color = if (isPreviewing) accent else DeepSlate,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("preview_voice_${preset.id}"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    when {
                        isPreviewLoading -> CircularProgressIndicator(
                            color = VoidObsidian,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                        isPreviewing -> Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "Stop preview",
                            tint = VoidObsidian,
                            modifier = Modifier.size(18.dp),
                        )
                        else -> Icon(
                            imageVector = Icons.Rounded.VolumeUp,
                            contentDescription = "Preview ${preset.title}",
                            tint = accent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = if (isPreviewing) "Stop" else "Preview",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isPreviewing) VoidObsidian else accent,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

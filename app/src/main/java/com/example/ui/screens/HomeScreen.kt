package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.components.FreeBadgePill
import com.example.ui.components.RgbAmbientBackground
import com.example.ui.components.rememberAnimatedRgbBrush
import com.example.ui.components.rgbGlowBorder
import com.example.ui.theme.CyanMuted
import com.example.ui.theme.DeepSlate
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HotMagenta
import com.example.ui.theme.MagentaMuted
import com.example.ui.theme.NeonMint
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.StudioCard
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VoidObsidian

@Composable
fun HomeScreen(
    onOpenTts: () -> Unit,
    onOpenStt: () -> Unit,
) {
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { revealed = true }

    val ttsBorderBrush = rememberAnimatedRgbBrush(
        colors = listOf(ElectricCyan, NeonViolet, ElectricCyan, NeonMint, ElectricCyan),
        durationMs = 5200,
    )
    val sttBorderBrush = rememberAnimatedRgbBrush(
        colors = listOf(HotMagenta, NeonViolet, NeonMint, HotMagenta),
        durationMs = 5800,
    )

    Box(modifier = Modifier.fillMaxSize()) {
        RgbAmbientBackground(modifier = Modifier.fillMaxSize())

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            val isWide = maxWidth >= 700.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp)
                    .widthIn(max = if (isWide) 880.dp else 600.dp)
                    .align(Alignment.TopCenter),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val logoPreview = if (LocalInspectionMode.current) {
                            painterResource(R.drawable.app_icon_bunty_1798448292596)
                        } else {
                            null
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = DeepSlate,
                            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                            modifier = Modifier.size(46.dp),
                        ) {
                            AsyncImage(
                                model = R.drawable.app_icon_bunty_1798448292596,
                                contentDescription = stringResource(R.string.cd_app_logo),
                                placeholder = logoPreview,
                                error = logoPreview,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary,
                            )
                            Text(
                                text = stringResource(R.string.tagline_free_studio),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                    }

                    FreeBadgePill(text = stringResource(R.string.badge_free_forever))
                }

                // Hero Banner
                AnimatedVisibility(
                    visible = revealed,
                    enter = fadeIn() + slideInVertically { it / 6 },
                ) {
                    HeroStudioBanner()
                }

                // Two Main Tool Cards ONLY
                AnimatedVisibility(
                    visible = revealed,
                    enter = fadeIn() + slideInVertically { it / 4 },
                ) {
                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            MainToolCard(
                                title = stringResource(R.string.home_tts_title),
                                subtitle = "Bunty Original • Horror • Funny • Normal • MP3",
                                metaBadge = "BUNTY ORIGINAL HINDI VOICE",
                                actionLabel = "Open TTS Studio",
                                icon = Icons.Rounded.RecordVoiceOver,
                                artworkRes = R.drawable.img_bunty_tts_card_1798448294056,
                                artworkCd = stringResource(R.string.cd_tts_artwork),
                                accentColor = ElectricCyan,
                                accentMuted = CyanMuted,
                                borderBrush = ttsBorderBrush,
                                testTag = "home_tts_card",
                                onClick = onOpenTts,
                                modifier = Modifier.weight(1f),
                            )
                            MainToolCard(
                                title = stringResource(R.string.home_stt_title),
                                subtitle = "Live Mic & Audio File • Hindi, English & Bengali",
                                metaBadge = "MIC & AUDIO • TXT EXPORT",
                                actionLabel = "Open STT Studio",
                                icon = Icons.Rounded.Mic,
                                artworkRes = R.drawable.img_bunty_stt_card_1798448294040,
                                artworkCd = stringResource(R.string.cd_stt_artwork),
                                accentColor = HotMagenta,
                                accentMuted = MagentaMuted,
                                borderBrush = sttBorderBrush,
                                testTag = "home_stt_card",
                                onClick = onOpenStt,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            MainToolCard(
                                title = stringResource(R.string.home_tts_title),
                                subtitle = "Bunty Original • Horror • Funny • Normal • MP3",
                                metaBadge = "BUNTY ORIGINAL HINDI VOICE",
                                actionLabel = "Open TTS Studio",
                                icon = Icons.Rounded.RecordVoiceOver,
                                artworkRes = R.drawable.img_bunty_tts_card_1798448294056,
                                artworkCd = stringResource(R.string.cd_tts_artwork),
                                accentColor = ElectricCyan,
                                accentMuted = CyanMuted,
                                borderBrush = ttsBorderBrush,
                                testTag = "home_tts_card",
                                onClick = onOpenTts,
                            )
                            MainToolCard(
                                title = stringResource(R.string.home_stt_title),
                                subtitle = "Live Mic & Audio File • Hindi, English & Bengali",
                                metaBadge = "MIC & AUDIO • TXT EXPORT",
                                actionLabel = "Open STT Studio",
                                icon = Icons.Rounded.Mic,
                                artworkRes = R.drawable.img_bunty_stt_card_1798448294040,
                                artworkCd = stringResource(R.string.cd_stt_artwork),
                                accentColor = HotMagenta,
                                accentMuted = MagentaMuted,
                                borderBrush = sttBorderBrush,
                                testTag = "home_stt_card",
                                onClick = onOpenStt,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                // Honest zero-cost footer
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                    shape = RoundedCornerShape(16.dp),
                    color = StudioCard.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = NeonMint,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.home_footer_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroStudioBanner() {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_studio_hero_1798448292762)
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 7.8f)
            .clip(RoundedCornerShape(24.dp))
            .border(
                width = 1.dp,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        ElectricCyan.copy(alpha = 0.55f),
                        NeonViolet.copy(alpha = 0.45f),
                        HotMagenta.copy(alpha = 0.55f),
                    )
                ),
                shape = RoundedCornerShape(24.dp),
            ),
    ) {
        AsyncImage(
            model = R.drawable.img_studio_hero_1798448292762,
            contentDescription = stringResource(R.string.cd_hero_banner),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            VoidObsidian.copy(alpha = 0.90f),
                            VoidObsidian.copy(alpha = 0.55f),
                            Color.Transparent,
                        )
                    )
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(0.68f)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "CREATOR AUDIO STUDIO",
                style = MaterialTheme.typography.labelSmall,
                color = ElectricCyan,
            )
            Text(
                text = "Speak, Create &\nExport for Free",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
            )
            Text(
                text = "No coins • No login • Offline ready",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
    }
}

@Composable
private fun MainToolCard(
    title: String,
    subtitle: String,
    metaBadge: String,
    actionLabel: String,
    icon: ImageVector,
    artworkRes: Int,
    artworkCd: String,
    accentColor: Color,
    accentMuted: Color,
    borderBrush: Brush,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(artworkRes)
    } else {
        null
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 196.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(StudioCard)
            .rgbGlowBorder(brush = borderBrush, cornerRadius = 26.dp, borderWidth = 1.8.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        // Subtle ambient artwork blended smoothly into right side
        AsyncImage(
            model = artworkRes,
            contentDescription = artworkCd,
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .matchParentSize()
                .alpha(0.36f),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            StudioCard.copy(alpha = 0.96f),
                            StudioCard.copy(alpha = 0.78f),
                            accentMuted.copy(alpha = 0.32f),
                        )
                    )
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = accentMuted.copy(alpha = 0.9f),
                    border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.7f)),
                    modifier = Modifier.size(54.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = VoidObsidian.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                ) {
                    Box(
                        modifier = Modifier.size(44.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = actionLabel,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = metaBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = MaterialTheme.typography.headlineMedium.fontSize,
                    ),
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            }
        }
    }
}

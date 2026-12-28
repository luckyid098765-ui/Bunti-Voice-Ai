package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.SpeechLanguage
import com.example.ui.theme.CyanMuted
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ErrorContainerDark
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.HotMagenta
import com.example.ui.theme.MintMuted
import com.example.ui.theme.NeonMint
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioCardElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidObsidian
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun RgbAmbientBackground(
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "rgb_ambient")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ambient_phase",
    )

    Canvas(
        modifier = modifier.background(VoidObsidian),
    ) {
        val w = size.width
        val h = size.height
        val cyanCenter = Offset(
            x = w * (0.20f + 0.08f * cos(phase)),
            y = h * (0.14f + 0.04f * sin(phase)),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(ElectricCyan.copy(alpha = 0.16f), Color.Transparent),
                center = cyanCenter,
                radius = w * 0.72f,
            ),
            radius = w * 0.72f,
            center = cyanCenter,
        )

        val violetCenter = Offset(
            x = w * (0.85f + 0.06f * sin(phase * 0.9f)),
            y = h * (0.42f + 0.05f * cos(phase)),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(NeonViolet.copy(alpha = 0.14f), Color.Transparent),
                center = violetCenter,
                radius = w * 0.68f,
            ),
            radius = w * 0.68f,
            center = violetCenter,
        )

        val magentaCenter = Offset(
            x = w * (0.28f + 0.07f * sin(phase * 0.7f)),
            y = h * (0.88f + 0.04f * cos(phase * 0.8f)),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(HotMagenta.copy(alpha = 0.13f), Color.Transparent),
                center = magentaCenter,
                radius = w * 0.64f,
            ),
            radius = w * 0.64f,
            center = magentaCenter,
        )
    }
}

@Composable
fun rememberAnimatedRgbBrush(
    colors: List<Color> = listOf(ElectricCyan, NeonViolet, HotMagenta, NeonMint, ElectricCyan),
    durationMs: Int = 5500,
): Brush {
    val transition = rememberInfiniteTransition(label = "rgb_border")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1200f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "rgb_shift",
    )
    return Brush.linearGradient(
        colors = colors,
        start = Offset(shift - 400f, 0f),
        end = Offset(shift + 500f, 450f),
    )
}

@Composable
fun FreeBadgePill(
    text: String = "100% FREE",
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = MintMuted.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, NeonMint.copy(alpha = 0.65f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(NeonMint),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = NeonMint,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
fun ConnectionStatusChip(
    isOnline: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = if (isOnline) ElectricCyan else TextSecondary
    val label = if (isOnline) "Online" else "Offline"
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = StudioCard.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = if (isOnline) Icons.Rounded.Wifi else Icons.Rounded.CloudOff,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
fun LanguageSelectorRow(
    selected: SpeechLanguage,
    onSelect: (SpeechLanguage) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SpeechLanguage.entries.forEach { lang ->
            val isSelected = lang == selected
            val bg by animateColorAsState(
                targetValue = if (isSelected) CyanMuted else StudioCard,
                animationSpec = tween(180, easing = FastOutSlowInEasing),
                label = "lang_bg",
            )
            val borderColor by animateColorAsState(
                targetValue = if (isSelected) ElectricCyan else StudioBorder,
                animationSpec = tween(180),
                label = "lang_border",
            )
            val textColor by animateColorAsState(
                targetValue = if (isSelected) ElectricCyan else TextPrimary,
                animationSpec = tween(180),
                label = "lang_text",
            )

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .testTag("lang_chip_${lang.shortLabel.lowercase()}"),
                onClick = { onSelect(lang) },
                shape = RoundedCornerShape(14.dp),
                color = bg,
                border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = lang.buttonLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = textColor,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = when (lang) {
                            SpeechLanguage.HINDI -> "हिंदी"
                            SpeechLanguage.ENGLISH -> "EN"
                            SpeechLanguage.BENGALI -> "বাংলা"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) ElectricCyan.copy(alpha = 0.85f) else TextSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
fun RgbGradientButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean,
    loading: Boolean = false,
    icon: @Composable (() -> Unit)? = null,
    colors: List<Color> = listOf(ElectricCyan, NeonViolet, HotMagenta),
    shape: Shape = RoundedCornerShape(18.dp),
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val activeBrush = if (enabled) {
        Brush.horizontalGradient(colors = colors)
    } else {
        Brush.horizontalGradient(colors = listOf(StudioCardElevated, StudioBorder))
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(activeBrush)
            .clickable(enabled = enabled && !loading, onClick = onClick)
            .testTag(testTag),
        color = Color.Transparent,
        shape = shape,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                icon()
                Spacer(modifier = Modifier.width(10.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (enabled) VoidObsidian else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun StudioBannerMessage(
    message: String,
    isError: Boolean,
    onRetry: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val bg = if (isError) ErrorContainerDark else MintMuted.copy(alpha = 0.72f)
    val accent = if (isError) ErrorCrimson else NeonMint
    val icon = if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag(if (isError) "error_banner" else "info_banner"),
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(20.dp),
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (onDismiss != null) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("dismiss_banner_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss message",
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            if (onRetry != null) {
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent.copy(alpha = 0.2f),
                        contentColor = accent,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("retry_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Retry",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
fun AudioWaveformBar(
    peaks: List<Float>,
    progress: Float,
    isPlaying: Boolean,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 56.dp,
) {
    val pulseTransition = rememberInfiniteTransition(label = "wave_pulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_scale",
    )

    val safePeaks = if (peaks.isEmpty()) List(40) { 0.2f } else peaks

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(12.dp))
            .pointerInput(safePeaks) {
                detectTapGestures { offset ->
                    val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeek(fraction)
                }
            }
            .testTag("audio_waveform_scrubber"),
    ) {
        val count = safePeaks.size
        val slotWidth = size.width / count
        val barWidth = (slotWidth * 0.56f).coerceAtLeast(3.dp.toPx())
        val midY = size.height / 2f

        safePeaks.forEachIndexed { index, rawPeak ->
            val ratio = (index + 0.5f) / count
            val played = ratio <= progress
            val activeScale = if (isPlaying && played) pulse else 1f
            val barHeight = (rawPeak * size.height * 0.88f * activeScale)
                .coerceIn(6.dp.toPx(), size.height * 0.94f)
            val x = index * slotWidth + (slotWidth - barWidth) / 2f
            val top = midY - barHeight / 2f

            val color = if (played) {
                if (ratio < 0.5f) ElectricCyan else NeonViolet
            } else {
                StudioBorder.copy(alpha = 0.72f)
            }

            drawRoundRect(
                color = color,
                topLeft = Offset(x, top),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }

        // Playhead indicator
        val playheadX = (progress.coerceIn(0f, 1f) * size.width)
        drawRoundRect(
            color = HotMagenta,
            topLeft = Offset((playheadX - 1.5.dp.toPx()).coerceAtLeast(0f), 2.dp.toPx()),
            size = Size(3.dp.toPx(), size.height - 4.dp.toPx()),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
        )
    }
}

fun Modifier.rgbGlowBorder(
    brush: Brush,
    cornerRadius: Dp = 24.dp,
    borderWidth: Dp = 1.6.dp,
): Modifier = this.drawBehind {
    val radiusPx = cornerRadius.toPx()
    val strokePx = borderWidth.toPx()
    drawRoundRect(
        brush = brush,
        cornerRadius = CornerRadius(radiusPx, radiusPx),
        style = Stroke(width = strokePx),
    )
}

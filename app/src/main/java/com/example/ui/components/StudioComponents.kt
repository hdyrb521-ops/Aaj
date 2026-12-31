package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.LiveStatus
import com.example.ui.theme.SaffronBright
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.TealAccent
import kotlin.math.sin

@Composable
fun StudioAcousticOrb(
    status: LiveStatus,
    isRunning: Boolean,
    audioLevel: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "orb_pulse")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isRunning) 1500 else 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_value"
    )
    val smoothLevel by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 120, easing = LinearEasing),
        label = "smooth_level"
    )

    val ringColor = when (status) {
        LiveStatus.SPEAKING -> SaffronPrimary
        LiveStatus.TRANSLATING -> SaffronBright
        LiveStatus.LISTENING -> TealAccent
        LiveStatus.PAUSED -> MaterialTheme.colorScheme.onSurfaceVariant
        LiveStatus.BLOCKED_OR_SILENT -> StudioAmber
        LiveStatus.ERROR -> StudioCoral
        else -> SaffronPrimary
    }

    val orbGradient = if (isRunning) {
        listOf(ringColor, ringColor.copy(alpha = 0.72f))
    } else {
        listOf(SaffronBright, SaffronPrimary)
    }

    val orbIcon = when {
        !isRunning -> Icons.Rounded.Mic
        status == LiveStatus.PAUSED -> Icons.Rounded.Pause
        status == LiveStatus.SPEAKING || status == LiveStatus.TRANSLATING -> Icons.Rounded.GraphicEq
        else -> Icons.Rounded.Stop
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(216.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension * 0.34f
            val outerGlowRadius = baseRadius + 26.dp.toPx() + (14.dp.toPx() * pulse) + (18.dp.toPx() * smoothLevel)
            val midRingRadius = baseRadius + 13.dp.toPx() + (7.dp.toPx() * pulse) + (10.dp.toPx() * smoothLevel)

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ringColor.copy(alpha = if (isRunning) 0.34f else 0.22f), Color.Transparent),
                    center = center,
                    radius = outerGlowRadius + 20.dp.toPx()
                ),
                radius = outerGlowRadius + 20.dp.toPx(),
                center = center
            )

            drawCircle(
                color = ringColor.copy(alpha = if (isRunning) 0.28f else 0.16f),
                radius = outerGlowRadius,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )

            drawCircle(
                color = ringColor.copy(alpha = if (isRunning) 0.52f else 0.28f),
                radius = midRingRadius,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
        }

        Surface(
            shape = CircleShape,
            shadowElevation = 14.dp,
            color = Color.Transparent,
            modifier = Modifier
                .size(126.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(orbGradient))
                .clickable(onClick = onClick)
                .testTag("live_toggle_orb")
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Icon(
                    imageVector = orbIcon,
                    contentDescription = if (isRunning) "Stop live Hindi dubbing" else "Start live Hindi dubbing",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(40.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isRunning) "STOP" else "START",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}

@Composable
fun WaveformBarVisualizer(
    audioLevel: Float,
    isActive: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "wave_bars")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
    ) {
        val barCount = 24
        val gap = 4.dp.toPx()
        val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(2.dp.toPx())
        val centerY = size.height / 2f

        for (i in 0 until barCount) {
            val normalizedPos = i / (barCount - 1f)
            val envelope = sin(normalizedPos * Math.PI).toFloat()
            val dynamicWave = if (isActive) {
                ((sin(phase + i * 0.55f) + 1f) / 2f) * (0.3f + audioLevel.coerceIn(0f, 1f) * 0.7f)
            } else {
                0.12f
            }
            val barHeight = (size.height * (0.14f + 0.82f * dynamicWave * envelope))
                .coerceIn(4.dp.toPx(), size.height)
            val x = i * (barWidth + gap)
            drawRoundRect(
                color = accentColor.copy(alpha = if (isActive) 0.45f + 0.5f * envelope else 0.25f),
                topLeft = Offset(x, centerY - barHeight / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun PermissionPill(
    label: String,
    granted: Boolean,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val borderColor = if (granted) StudioSuccess.copy(alpha = 0.45f) else StudioAmber.copy(alpha = 0.55f)
    val bgColor = if (granted) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                contentDescription = if (granted) "$label granted" else "Grant $label permission",
                tint = if (granted) StudioSuccess else StudioAmber,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun LanguageRouteBadge(
    sourceCode: String,
    modifier: Modifier = Modifier
) {
    val cleanCode = sourceCode.ifBlank { "AUTO" }.uppercase()
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
    ) {
        Text(
            text = "$cleanCode → HI",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun StatusNoticeBanner(
    message: String,
    isError: Boolean,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val accent = if (isError) StudioCoral else StudioAmber
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = if (isError) "Error notice" else "Warning notice",
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    onClick = onAction,
                    shape = RoundedCornerShape(10.dp),
                    color = accent.copy(alpha = 0.22f),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

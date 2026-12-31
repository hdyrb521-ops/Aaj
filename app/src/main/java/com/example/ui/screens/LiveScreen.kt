package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.LiveSessionState
import com.example.data.LiveStatus
import com.example.data.PermissionStatus
import com.example.data.VoiceSettings
import com.example.ui.components.LanguageRouteBadge
import com.example.ui.components.PermissionPill
import com.example.ui.components.StatusNoticeBanner
import com.example.ui.components.StudioAcousticOrb
import com.example.ui.components.WaveformBarVisualizer
import com.example.ui.theme.HindiSubtitleStyle
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.TealAccent

@Composable
fun LiveScreen(
    liveState: LiveSessionState,
    voiceSettings: VoiceSettings,
    permissions: PermissionStatus,
    onStartOrStop: () -> Unit,
    onTogglePause: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleCaptions: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestAudioPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_studio_wave)
    } else {
        null
    }

    val statusText = when (liveState.status) {
        LiveStatus.IDLE -> "READY · AUTO → HI"
        LiveStatus.STARTING -> "STARTING CAPTURE…"
        LiveStatus.LISTENING -> "LISTENING FOR SPEECH"
        LiveStatus.TRANSLATING -> "TRANSLATING TO HINDI…"
        LiveStatus.SPEAKING -> "SPEAKING HINDI DUB"
        LiveStatus.PAUSED -> "SESSION PAUSED"
        LiveStatus.BLOCKED_OR_SILENT -> "SILENT / DRM PROTECTED"
        LiveStatus.ERROR -> "CAPTURE ERROR"
    }

    val statusColor = when (liveState.status) {
        LiveStatus.SPEAKING, LiveStatus.TRANSLATING -> SaffronPrimary
        LiveStatus.LISTENING -> TealAccent
        LiveStatus.BLOCKED_OR_SILENT -> StudioAmber
        LiveStatus.ERROR -> StudioCoral
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Atmospheric studio soundwave backdrop
        AsyncImage(
            model = R.drawable.img_studio_wave,
            contentDescription = null,
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            alpha = 0.28f,
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .align(Alignment.TopCenter)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            MaterialTheme.colorScheme.background
                        )
                    )
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            // Minimal header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.live_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.live_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LanguageRouteBadge(sourceCode = liveState.detectedLanguageCode)
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Permission readiness pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                PermissionPill(
                    label = stringResource(R.string.perm_overlay),
                    granted = permissions.hasOverlay,
                    icon = Icons.Rounded.Layers,
                    onClick = onRequestOverlayPermission,
                    testTag = "perm_overlay_chip",
                    modifier = Modifier.weight(1f)
                )
                PermissionPill(
                    label = stringResource(R.string.perm_audio),
                    granted = permissions.hasRecordAudio,
                    icon = Icons.Rounded.GraphicEq,
                    onClick = onRequestAudioPermission,
                    testTag = "perm_audio_chip",
                    modifier = Modifier.weight(1f)
                )
                PermissionPill(
                    label = stringResource(R.string.perm_alerts),
                    granted = permissions.hasNotifications,
                    icon = Icons.Rounded.NotificationsActive,
                    onClick = onRequestNotificationPermission,
                    testTag = "perm_alerts_chip",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Center hero orb
            StudioAcousticOrb(
                status = liveState.status,
                isRunning = liveState.isRunning,
                audioLevel = liveState.audioLevel,
                onClick = onStartOrStop
            )

            Text(
                text = statusText,
                style = MaterialTheme.typography.labelMedium,
                color = statusColor,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(10.dp))

            WaveformBarVisualizer(
                audioLevel = liveState.audioLevel,
                isActive = liveState.isRunning && !liveState.isPaused,
                accentColor = statusColor,
                modifier = Modifier.padding(horizontal = 24.dp)
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Error or DRM/silent warning banner
            AnimatedVisibility(visible = liveState.status == LiveStatus.BLOCKED_OR_SILENT) {
                StatusNoticeBanner(
                    message = stringResource(R.string.live_drm_warning),
                    isError = false,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }

            AnimatedVisibility(visible = !liveState.errorMessage.isNullOrBlank()) {
                StatusNoticeBanner(
                    message = liveState.errorMessage.orEmpty(),
                    isError = true,
                    actionLabel = "Dismiss",
                    onAction = onDismissError,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }

            // Live quick control bar (visible when running)
            AnimatedVisibility(visible = liveState.isRunning) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                ) {
                    QuickControlTile(
                        label = if (liveState.isPaused) "Resume" else "Pause",
                        active = !liveState.isPaused,
                        icon = if (liveState.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        onClick = onTogglePause,
                        testTag = "live_pause_button",
                        modifier = Modifier.weight(1f)
                    )
                    QuickControlTile(
                        label = if (voiceSettings.muteDubbingVoice) "Muted" else "Dub On",
                        active = !voiceSettings.muteDubbingVoice,
                        icon = if (voiceSettings.muteDubbingVoice) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                        onClick = onToggleMute,
                        testTag = "live_mute_button",
                        modifier = Modifier.weight(1f)
                    )
                    QuickControlTile(
                        label = if (voiceSettings.showFloatingCaptions) "CC On" else "CC Off",
                        active = voiceSettings.showFloatingCaptions,
                        icon = Icons.Rounded.ClosedCaption,
                        onClick = onToggleCaptions,
                        testTag = "live_cc_button",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Live caption monitor card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "LIVE CAPTION MONITOR",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${liveState.segmentCount} lines",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    if (liveState.latestOriginal.isNotBlank()) {
                        Text(
                            text = liveState.latestOriginal,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    Text(
                        text = liveState.latestHindi.ifBlank {
                            if (liveState.isRunning) {
                                "ऑडियो सुन रहे हैं… लाइव हिंदी अनुवाद यहाँ और फ़्लोटिंग बार में दिखेगा।"
                            } else {
                                "स्टार्ट दबाएँ — किसी भी भाषा के वीडियो की आवाज़ तुरंत हिंदी में सुनें और पढ़ें।"
                            }
                        },
                        style = HindiSubtitleStyle.copy(
                            fontSize = (18f * voiceSettings.captionFontScale).sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Compact footer hint
            Text(
                text = "Voice ${String.format("%.2fx", voiceSettings.speechRate)} · Pitch ${
                    String.format("%.2fx", voiceSettings.pitch)
                } · Ducking ${if (voiceSettings.duckBackgroundAudio) "On" else "Off"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun QuickControlTile(
    label: String,
    active: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (active) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .heightIn(min = 52.dp)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

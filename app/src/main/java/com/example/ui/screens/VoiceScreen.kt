package com.example.ui.screens

import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.VoiceSettings
import com.example.ui.components.LanguageRouteBadge
import com.example.ui.components.StatusNoticeBanner
import com.example.ui.theme.HindiSubtitleStyle
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.TealAccent
import java.util.Locale

@Composable
fun VoiceScreen(
    settings: VoiceSettings,
    hindiVoiceAvailable: Boolean,
    isPreviewSpeaking: Boolean,
    onUpdateSettings: ((VoiceSettings) -> VoiceSettings) -> Unit,
    onPreviewVoice: (String) -> Unit,
    onStopPreview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val samplePhrase = stringResource(R.string.voice_preview_sample)

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Text(
                text = stringResource(R.string.voice_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.voice_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (!hindiVoiceAvailable) {
                StatusNoticeBanner(
                    message = "Hindi (hi-IN) voice data is not installed yet on this device. Install it in TTS settings for natural dubbing.",
                    isError = false,
                    actionLabel = "Install",
                    onAction = {
                        try {
                            context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
                        } catch (_: Exception) {
                        }
                    },
                    modifier = Modifier.padding(bottom = 14.dp)
                )
            }

            // Live overlay preview card reflecting opacity + font size immediately
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = ObsidianCanvas.copy(alpha = settings.captionOpacity),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LanguageRouteBadge(sourceCode = "EN")
                        Text(
                            text = "Overlay Caption Preview",
                            style = MaterialTheme.typography.labelSmall,
                            color = TealAccent
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Welcome back! Today we're exploring live Hindi dubbing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "वापस स्वागत है! आज हम लाइव हिंदी डबिंग का अनुभव ले रहे हैं।",
                        style = HindiSubtitleStyle.copy(fontSize = (17f * settings.captionFontScale).sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Preview / TTS settings actions
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = { if (isPreviewSpeaking) onStopPreview() else onPreviewVoice(samplePhrase) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .testTag("voice_preview_button")
                ) {
                    Icon(
                        imageVector = if (isPreviewSpeaking) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isPreviewSpeaking) "Stop Preview" else stringResource(R.string.voice_preview))
                }
                OutlinedButton(
                    onClick = {
                        try {
                            context.startActivity(Intent("com.android.settings.TTS_SETTINGS"))
                        } catch (_: Exception) {
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .heightIn(min = 50.dp)
                        .testTag("open_tts_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Open Android Text-to-Speech settings",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Dubbing Voice Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "DUBBING VOICE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    SliderControlRow(
                        label = "Speech Speed",
                        valueText = String.format(Locale.US, "%.2fx", settings.speechRate),
                        value = settings.speechRate,
                        range = 0.7f..1.6f,
                        onValueChange = { value ->
                            onUpdateSettings { it.copy(speechRate = value) }
                        },
                        testTag = "speech_rate_slider"
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    SliderControlRow(
                        label = "Voice Pitch",
                        valueText = String.format(Locale.US, "%.2fx", settings.pitch),
                        value = settings.pitch,
                        range = 0.7f..1.4f,
                        onValueChange = { value ->
                            onUpdateSettings { it.copy(pitch = value) }
                        },
                        testTag = "voice_pitch_slider"
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    SwitchControlRow(
                        title = "Auto Duck Background Audio",
                        subtitle = "Soften original video volume while Hindi dub speaks",
                        checked = settings.duckBackgroundAudio,
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(duckBackgroundAudio = checked) }
                        },
                        testTag = "ducking_switch"
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Floating Overlay & History Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "OVERLAY & CAPTIONS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    SliderControlRow(
                        label = "Caption Size",
                        valueText = "${(settings.captionFontScale * 100).toInt()}%",
                        value = settings.captionFontScale,
                        range = 0.85f..1.4f,
                        onValueChange = { value ->
                            onUpdateSettings { it.copy(captionFontScale = value) }
                        },
                        testTag = "caption_size_slider"
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    SliderControlRow(
                        label = "Backdrop Opacity",
                        valueText = "${(settings.captionOpacity * 100).toInt()}%",
                        value = settings.captionOpacity,
                        range = 0.45f..1.0f,
                        onValueChange = { value ->
                            onUpdateSettings { it.copy(captionOpacity = value) }
                        },
                        testTag = "caption_opacity_slider"
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    SwitchControlRow(
                        title = "Floating Hindi Captions",
                        subtitle = "Display live Devanagari subtitle bar during dubbing",
                        checked = settings.showFloatingCaptions,
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(showFloatingCaptions = checked) }
                        },
                        testTag = "captions_toggle_switch"
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    SwitchControlRow(
                        title = "Auto-Save Transcript History",
                        subtitle = "Keep live dubbing scripts saved locally on device",
                        checked = settings.autoSaveHistory,
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(autoSaveHistory = checked) }
                        },
                        testTag = "autosave_switch"
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SliderControlRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SwitchControlRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

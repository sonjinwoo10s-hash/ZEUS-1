package com.zeus.feature.player

import android.graphics.Color as AndroidColor
import android.util.TypedValue
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.zeus.core.ui.R
import com.zeus.core.ui.theme.OlympusColors
import kotlin.math.roundToLong

@OptIn(UnstableApi::class)
@Composable
fun AudioTrackDialog(
    exoPlayer: ExoPlayer,
    onDismiss: () -> Unit,
) {
    val audioGroups = exoPlayer.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OlympusColors.ObsidianSurface,
        title = { Text(stringResource(R.string.player_audio), color = OlympusColors.GoldBright) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (audioGroups.isEmpty()) {
                    Text(
                        text = "Only one default audio track detected.",
                        color = OlympusColors.MarbleMuted,
                    )
                } else {
                    audioGroups.forEachIndexed { idx, group ->
                        val fmt = group.getTrackFormat(0)
                        val label = listOfNotNull(
                            fmt.label,
                            fmt.language?.uppercase(),
                            fmt.codecs,
                        ).joinToString(" • ").ifBlank { "Audio Track ${idx + 1}" }
                        TextButton(
                            onClick = {
                                selectSingleTrack(exoPlayer, C.TRACK_TYPE_AUDIO, group.mediaTrackGroup, false)
                                onDismiss()
                            },
                        ) {
                            Text(label, color = if (group.isSelected) OlympusColors.LightningCyan else OlympusColors.Marble)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@OptIn(UnstableApi::class)
@Composable
fun SubtitleAndSyncDialog(
    exoPlayer: ExoPlayer,
    currentOffsetMs: Long,
    onOffsetChange: (Long) -> Unit,
    onOpenStyleSheet: () -> Unit,
    onDismiss: () -> Unit,
) {
    val textGroups = exoPlayer.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
    var draftOffset by remember(currentOffsetMs) { mutableLongStateOf(currentOffsetMs) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OlympusColors.ObsidianSurface,
        title = { Text(stringResource(R.string.player_subtitles), color = OlympusColors.GoldBright) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = {
                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                            .buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                            .build()
                        onDismiss()
                    },
                ) {
                    Text("Off", color = OlympusColors.Marble)
                }
                if (textGroups.isEmpty()) {
                    Text(
                        text = "No embedded subtitle tracks detected.",
                        color = OlympusColors.MarbleMuted,
                    )
                } else {
                    textGroups.forEachIndexed { idx, group ->
                        val fmt = group.getTrackFormat(0)
                        val label = listOfNotNull(fmt.label, fmt.language?.uppercase())
                            .joinToString(" • ").ifBlank { "Subtitle ${idx + 1}" }
                        TextButton(
                            onClick = {
                                selectSingleTrack(exoPlayer, C.TRACK_TYPE_TEXT, group.mediaTrackGroup, false)
                                onDismiss()
                            },
                        ) {
                            Text(label, color = if (group.isSelected) OlympusColors.GoldBright else OlympusColors.Marble)
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Sync Offset: ${if (draftOffset >= 0) "+$draftOffset" else "$draftOffset"} ms",
                    style = MaterialTheme.typography.labelLarge,
                    color = OlympusColors.LightningCyan,
                )
                Slider(
                    value = draftOffset.toFloat(),
                    onValueChange = { draftOffset = (it / 50f).roundToLong() * 50L },
                    onValueChangeFinished = { onOffsetChange(draftOffset) },
                    valueRange = -500f..500f,
                    colors = SliderDefaults.colors(
                        thumbColor = OlympusColors.GoldBright,
                        activeTrackColor = OlympusColors.LightningCyan,
                    ),
                )

                TextButton(onClick = {
                    onDismiss()
                    onOpenStyleSheet()
                }) {
                    Text("Customize Subtitle Style", color = OlympusColors.GoldBright)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_save)) }
        },
    )
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubtitleStyleBottomSheet(
    fontSizeSp: Float,
    colorHex: Long,
    bgAlpha: Float,
    onApply: (Float, Long, Float) -> Unit,
    onDismiss: () -> Unit,
) {
    var draftSize by remember(fontSizeSp) { mutableFloatStateOf(fontSizeSp) }
    var draftColor by remember(colorHex) { mutableLongStateOf(colorHex) }
    var draftAlpha by remember(bgAlpha) { mutableFloatStateOf(bgAlpha) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = OlympusColors.ObsidianSurface,
        contentColor = OlympusColors.Marble,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Subtitle Style", style = MaterialTheme.typography.titleLarge, color = OlympusColors.GoldBright)
            Text("Font Size: ${draftSize.toInt()}sp", color = OlympusColors.Marble)
            Slider(
                value = draftSize,
                onValueChange = { draftSize = it },
                valueRange = 12f..28f,
            )
            Text("Text Color", color = OlympusColors.Marble)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "Marble" to 0xFFF4F1EAL,
                    "Gold" to 0xFFF5D77AL,
                    "Cyan" to 0xFF6FE3FFL,
                ).forEach { (label, hex) ->
                    FilterChip(
                        selected = draftColor == hex,
                        onClick = { draftColor = hex },
                        label = { Text(label, color = Color(hex)) },
                    )
                }
            }
            Text("Background Opacity: ${(draftAlpha * 100).toInt()}%", color = OlympusColors.Marble)
            Slider(
                value = draftAlpha,
                onValueChange = { draftAlpha = it },
                valueRange = 0f..0.9f,
            )
            TextButton(
                onClick = {
                    onApply(draftSize, draftColor, draftAlpha)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Apply Subtitle Style", color = OlympusColors.GoldBright)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun SleepTimerDialog(
    activeRemainingLabel: String?,
    onSelectMinutes: (Int?) -> Unit,
    onEndOfEpisode: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OlympusColors.ObsidianSurface,
        title = {
            Column {
                Text(stringResource(R.string.player_sleep_timer), color = OlympusColors.GoldBright)
                if (!activeRemainingLabel.isNullOrBlank()) {
                    Text(
                        text = "Active: $activeRemainingLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = OlympusColors.LightningCyan,
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(15, 30, 45, 60).forEach { mins ->
                    TextButton(
                        onClick = {
                            onSelectMinutes(mins)
                            onDismiss()
                        },
                    ) {
                        Text("$mins minutes", color = OlympusColors.Marble)
                    }
                }
                TextButton(
                    onClick = {
                        onEndOfEpisode()
                        onDismiss()
                    },
                ) {
                    Text("End of episode", color = OlympusColors.GoldBright)
                }
                TextButton(
                    onClick = {
                        onSelectMinutes(null)
                        onDismiss()
                    },
                ) {
                    Text("Turn Off", color = OlympusColors.Crimson)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@OptIn(UnstableApi::class)
fun selectSingleTrack(
    exoPlayer: ExoPlayer,
    trackType: Int,
    group: TrackGroup,
    disabled: Boolean,
) {
    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
        .buildUpon()
        .setTrackTypeDisabled(trackType, disabled)
        .setOverrideForType(TrackSelectionOverride(group, 0))
        .build()
}

@OptIn(UnstableApi::class)
fun applySubtitleStyling(
    playerView: PlayerView,
    fontSizeSp: Float,
    colorHex: Long,
    bgAlpha: Float,
) {
    val subView = playerView.subtitleView ?: return
    val bgAlphaInt = (bgAlpha.coerceIn(0f, 1f) * 255).toInt()
    val fgColor = (colorHex.toInt() or (0xFF shl 24))
    val bgColor = AndroidColor.argb(bgAlphaInt, 10, 14, 26)
    subView.setStyle(
        CaptionStyleCompat(
            fgColor,
            bgColor,
            AndroidColor.TRANSPARENT,
            CaptionStyleCompat.EDGE_TYPE_OUTLINE,
            AndroidColor.BLACK,
            null,
        ),
    )
    subView.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp)
}

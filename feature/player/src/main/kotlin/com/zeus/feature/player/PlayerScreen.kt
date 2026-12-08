package com.zeus.feature.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.util.Rational
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.ui.PlayerView
import com.zeus.core.domain.model.EpisodeContext
import com.zeus.core.ui.R
import com.zeus.core.ui.components.OlympusErrorView
import com.zeus.core.ui.components.OlympusLoadingView
import com.zeus.core.ui.components.OlympusPrimaryButton
import com.zeus.core.ui.format.formatDuration
import com.zeus.core.ui.theme.OlympusColors
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun ZeusPlayerScreen(
    torrentId: String,
    streamUrl: String,
    title: String,
    initialResumeMs: Long,
    episodeContext: EpisodeContext? = null,
    onSwitchEpisode: (
        torrentId: String,
        streamUrl: String,
        title: String,
        resumeMs: Long,
        episodeContext: EpisodeContext,
    ) -> Unit = { _, _, _, _, _ -> },
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val seriesSpeed by viewModel.seriesPreferredSpeed.collectAsStateWithLifecycle()
    val subtitleOffsetMs by viewModel.subtitleOffsetMs.collectAsStateWithLifecycle()
    val nextEpisode by viewModel.nextEpisode.collectAsStateWithLifecycle()
    val prevEpisode by viewModel.prevEpisode.collectAsStateWithLifecycle()

    LaunchedEffect(episodeContext?.episodeId) {
        viewModel.loadEpisodeState(episodeContext)
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { ev ->
            if (ev is PlayerNavigationEvent.SwitchEpisode) {
                onSwitchEpisode(ev.torrentId, ev.streamUrl, ev.title, ev.resumeMs, ev.episodeContext)
            }
        }
    }

    val effectiveSpeed = seriesSpeed ?: settings.defaultPlaybackSpeed
    val displayTitle = remember(title, episodeContext) {
        if (episodeContext != null) {
            val code = "S${episodeContext.seasonNumber.toString().padStart(2, '0')}" +
                "E${episodeContext.episodeNumber.toString().padStart(2, '0')}"
            val epName = episodeContext.episodeTitle ?: "Episode ${episodeContext.episodeNumber}"
            "${episodeContext.seriesTitle} $code — $epName"
        } else {
            title
        }
    }

    var showControls by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(true) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var currentSpeed by remember(effectiveSpeed) { mutableFloatStateOf(effectiveSpeed) }

    var showSpeedMenu by remember { mutableStateOf(false) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    var showAudioDialog by remember { mutableStateOf(false) }
    var showSubtitleStyleSheet by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var gestureHint by remember { mutableStateOf<String?>(null) }

    // Sleep timer state
    var sleepRemainingSec by remember { mutableStateOf<Int?>(null) }
    var sleepOnEpisodeEnd by remember { mutableStateOf(false) }

    // Auto-play next episode 10s countdown when stream finishes
    var nextCountdownSec by remember { mutableStateOf<Int?>(null) }

    val exoPlayer = remember(streamUrl) {
        val mediaItem = MediaItem.Builder()
            .setUri(streamUrl)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(displayTitle)
                    .setArtist(episodeContext?.seriesTitle ?: "ZEUS")
                    .build(),
            )
            .build()

        ExoPlayer.Builder(context).build().apply {
            if (settings.preferredAudioLanguage.isNotBlank()) {
                trackSelectionParameters = trackSelectionParameters
                    .buildUpon()
                    .setPreferredAudioLanguage(settings.preferredAudioLanguage)
                    .build()
            }
            setMediaItem(mediaItem)
            if (settings.resumePlaybackEnabled && initialResumeMs > 2_000L) {
                seekTo(initialResumeMs)
            }
            setPlaybackSpeed(effectiveSpeed)
            playWhenReady = true
            prepare()
        }
    }

    val mediaSession = remember(exoPlayer) {
        MediaSession.Builder(context, exoPlayer)
            .setId("zeus_session_${System.currentTimeMillis()}")
            .build()
    }

    LaunchedEffect(effectiveSpeed) {
        currentSpeed = effectiveSpeed
        exoPlayer.setPlaybackSpeed(effectiveSpeed)
    }

    DisposableEffect(exoPlayer, mediaSession) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                }
                if (playbackState == Player.STATE_ENDED) {
                    viewModel.saveProgress(
                        torrentId = torrentId,
                        episodeContext = episodeContext,
                        positionMs = exoPlayer.duration.coerceAtLeast(exoPlayer.currentPosition),
                        durationMs = exoPlayer.duration.coerceAtLeast(1L),
                        onExit = true,
                    )
                    if (sleepOnEpisodeEnd) {
                        sleepOnEpisodeEnd = false
                        exoPlayer.pause()
                    } else if (settings.autoPlayNextEpisode && nextEpisode != null) {
                        nextCountdownSec = 10
                    }
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (!playing) {
                    viewModel.saveProgress(
                        torrentId = torrentId,
                        episodeContext = episodeContext,
                        positionMs = exoPlayer.currentPosition,
                        durationMs = exoPlayer.duration.coerceAtLeast(0L),
                        onExit = false,
                    )
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                playerError = error.localizedMessage ?: "Playback error"
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            viewModel.saveProgress(
                torrentId = torrentId,
                episodeContext = episodeContext,
                positionMs = exoPlayer.currentPosition,
                durationMs = exoPlayer.duration.coerceAtLeast(0L),
                onExit = true,
            )
            exoPlayer.removeListener(listener)
            mediaSession.release()
            exoPlayer.release()
        }
    }

    // 5-second throttled position persistence + 1s UI position poll + sleep countdown fade
    LaunchedEffect(exoPlayer) {
        var saveCounter = 0
        while (true) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            saveCounter++
            if (saveCounter >= 5) {
                saveCounter = 0
                if (positionMs > 0L) {
                    viewModel.saveProgress(
                        torrentId = torrentId,
                        episodeContext = episodeContext,
                        positionMs = positionMs,
                        durationMs = durationMs,
                        onExit = false,
                    )
                }
            }
            val rem = sleepRemainingSec
            if (rem != null) {
                if (rem <= 30 && rem > 0) {
                    exoPlayer.volume = (rem / 30f).coerceIn(0.05f, 1f)
                }
                if (rem <= 0) {
                    sleepRemainingSec = null
                    exoPlayer.pause()
                    exoPlayer.volume = 1f
                } else {
                    sleepRemainingSec = rem - 1
                }
            }
            delay(1000L)
        }
    }

    LaunchedEffect(nextCountdownSec) {
        val sec = nextCountdownSec ?: return@LaunchedEffect
        if (sec <= 0) {
            nextCountdownSec = null
            val ep = nextEpisode
            if (ep != null && episodeContext != null) {
                viewModel.openAdjacentEpisode(episodeContext.seriesTitle, ep)
            }
        } else {
            delay(1000L)
            nextCountdownSec = sec - 1
        }
    }

    LaunchedEffect(gestureHint) {
        if (gestureHint != null) {
            delay(1200L)
            gestureHint = null
        }
    }

    val progressFraction = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()) else 0f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { showControls = !showControls },
                    onDoubleTap = { offset ->
                        val isLeft = offset.x < size.width / 2f
                        val delta = if (isLeft) -10_000L else 10_000L
                        val target = (exoPlayer.currentPosition + delta).coerceAtLeast(0L)
                        exoPlayer.seekTo(target)
                        gestureHint = if (isLeft) "-10s" else "+10s"
                    },
                )
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures { change, dragAmount ->
                    val isLeft = change.position.x < size.width / 2f
                    if (isLeft) {
                        val window = activity?.window ?: return@detectVerticalDragGestures
                        val lp = window.attributes
                        val current = if (lp.screenBrightness < 0f) 0.5f else lp.screenBrightness
                        val next = (current - dragAmount / 700f).coerceIn(0.05f, 1f)
                        lp.screenBrightness = next
                        window.attributes = lp
                        gestureHint = "Brightness ${(next * 100).toInt()}%"
                    } else {
                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                        val step = if (dragAmount < -18f) 1 else if (dragAmount > 18f) -1 else 0
                        if (step != 0) {
                            val next = (curVol + step).coerceIn(0, maxVol)
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
                            gestureHint = "Volume $next / $maxVol"
                        }
                    }
                }
            },
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    applySubtitleStyling(
                        this,
                        settings.subtitleFontSizeSp,
                        settings.subtitleColorHex,
                        settings.subtitleBgAlpha,
                    )
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
                applySubtitleStyling(
                    view,
                    settings.subtitleFontSizeSp,
                    settings.subtitleColorHex,
                    settings.subtitleBgAlpha,
                )
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (isBuffering && playerError == null) {
            OlympusLoadingView(
                message = stringResource(R.string.player_loading),
                modifier = Modifier.align(Alignment.Center),
            )
        }

        val err = playerError
        if (err != null) {
            OlympusErrorView(
                message = err,
                onRetry = {
                    playerError = null
                    exoPlayer.prepare()
                    exoPlayer.play()
                },
                modifier = Modifier.align(Alignment.Center),
            )
        }

        if (gestureHint != null) {
            Text(
                text = gestureHint.orEmpty(),
                style = MaterialTheme.typography.titleLarge,
                color = OlympusColors.GoldBright,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(OlympusColors.Obsidian.copy(alpha = 0.78f), MaterialTheme.shapes.medium)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            )
        }

        // Next episode floating button at >=85%
        if (progressFraction >= 0.85f && nextEpisode != null && episodeContext != null && nextCountdownSec == null) {
            OlympusPrimaryButton(
                text = stringResource(R.string.player_next_episode),
                onClick = { viewModel.openAdjacentEpisode(episodeContext.seriesTitle, nextEpisode!!) },
                leadingIcon = { Icon(Icons.Rounded.SkipNext, null) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 18.dp, bottom = 84.dp)
                    .testTag("player_next_episode_button"),
            )
        }

        // Auto-play 10-second countdown overlay when ended
        val countdown = nextCountdownSec
        if (countdown != null && nextEpisode != null && episodeContext != null) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = OlympusColors.ObsidianSurface.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, OlympusColors.GoldPrimary),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Up Next in ${countdown}s", style = MaterialTheme.typography.titleLarge, color = OlympusColors.GoldBright)
                    Text(
                        text = nextEpisode!!.title ?: "Episode ${nextEpisode!!.episodeNumber}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = OlympusColors.Marble,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = { nextCountdownSec = null }) {
                            Text(stringResource(R.string.action_cancel))
                        }
                        OlympusPrimaryButton(
                            text = "Play Now",
                            onClick = {
                                nextCountdownSec = null
                                viewModel.openAdjacentEpisode(episodeContext.seriesTitle, nextEpisode!!)
                            },
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showControls,
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .statusBarsPadding()
                    .padding(16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_cancel),
                            tint = OlympusColors.Marble,
                        )
                    }
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = OlympusColors.Marble,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (prevEpisode != null && episodeContext != null) {
                        IconButton(
                            onClick = { viewModel.openAdjacentEpisode(episodeContext.seriesTitle, prevEpisode!!) },
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.player_prev_episode), tint = OlympusColors.Marble)
                        }
                    }
                    IconButton(onClick = { showAudioDialog = true }, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Rounded.Audiotrack, stringResource(R.string.player_audio), tint = OlympusColors.GoldBright)
                    }
                    IconButton(onClick = { showSubtitleDialog = true }, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Rounded.Subtitles, stringResource(R.string.player_subtitles), tint = OlympusColors.GoldBright)
                    }
                    IconButton(onClick = { showSleepDialog = true }, modifier = Modifier.size(44.dp)) {
                        Icon(
                            Icons.Rounded.Bedtime,
                            stringResource(R.string.player_sleep_timer),
                            tint = if (sleepRemainingSec != null || sleepOnEpisodeEnd) OlympusColors.LightningCyan else OlympusColors.Marble,
                        )
                    }
                    Box {
                        IconButton(onClick = { showSpeedMenu = true }, modifier = Modifier.size(44.dp)) {
                            Icon(Icons.Rounded.Speed, stringResource(R.string.player_speed), tint = OlympusColors.GoldBright)
                        }
                        DropdownMenu(
                            expanded = showSpeedMenu,
                            onDismissRequest = { showSpeedMenu = false },
                        ) {
                            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { spd ->
                                DropdownMenuItem(
                                    text = { Text("${spd}x") },
                                    onClick = {
                                        currentSpeed = spd
                                        exoPlayer.setPlaybackSpeed(spd)
                                        viewModel.saveSeriesSpeed(episodeContext?.seriesId, spd)
                                        showSpeedMenu = false
                                    },
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = { viewModel.launchExternalPlayer(streamUrl, displayTitle) },
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(Icons.Rounded.OpenInNew, stringResource(R.string.player_external), tint = OlympusColors.Marble)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
                        IconButton(
                            onClick = {
                                val params = PictureInPictureParams.Builder()
                                    .setAspectRatio(Rational(16, 9))
                                    .build()
                                activity.enterPictureInPictureMode(params)
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("player_pip_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PictureInPictureAlt,
                                contentDescription = stringResource(R.string.player_pip),
                                tint = OlympusColors.LightningCyan,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)) },
                        modifier = Modifier.size(56.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Replay10,
                            contentDescription = "-10s",
                            tint = OlympusColors.Marble,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                    IconButton(
                        onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                        modifier = Modifier
                            .size(68.dp)
                            .testTag("player_play_pause_button"),
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = OlympusColors.GoldBright,
                            modifier = Modifier.size(48.dp),
                        )
                    }
                    IconButton(
                        onClick = { exoPlayer.seekTo(exoPlayer.currentPosition + 10_000L) },
                        modifier = Modifier.size(56.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Forward10,
                            contentDescription = "+10s",
                            tint = OlympusColors.Marble,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter),
                ) {
                    val safeDuration = durationMs.coerceAtLeast(1L)
                    Slider(
                        value = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f),
                        onValueChange = { frac -> exoPlayer.seekTo((frac * safeDuration).toLong()) },
                        colors = SliderDefaults.colors(
                            thumbColor = OlympusColors.GoldBright,
                            activeTrackColor = OlympusColors.LightningCyan,
                        ),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = formatDuration(positionMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = OlympusColors.Marble,
                        )
                        Text(
                            text = "${currentSpeed}x • ${formatDuration(durationMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = OlympusColors.MarbleMuted,
                        )
                    }
                }
            }
        }
    }

    if (showAudioDialog) {
        AudioTrackDialog(exoPlayer = exoPlayer, onDismiss = { showAudioDialog = false })
    }

    if (showSubtitleDialog) {
        SubtitleAndSyncDialog(
            exoPlayer = exoPlayer,
            currentOffsetMs = subtitleOffsetMs,
            onOffsetChange = { off ->
                val hash = episodeContext?.fileHash ?: torrentId.ifBlank { streamUrl }
                viewModel.saveSubtitleOffset(hash, off)
            },
            onOpenStyleSheet = { showSubtitleStyleSheet = true },
            onDismiss = { showSubtitleDialog = false },
        )
    }

    if (showSubtitleStyleSheet) {
        SubtitleStyleBottomSheet(
            fontSizeSp = settings.subtitleFontSizeSp,
            colorHex = settings.subtitleColorHex,
            bgAlpha = settings.subtitleBgAlpha,
            onApply = viewModel::updateSubtitleStyle,
            onDismiss = { showSubtitleStyleSheet = false },
        )
    }

    if (showSleepDialog) {
        val remLabel = when {
            sleepOnEpisodeEnd -> "End of episode"
            sleepRemainingSec != null -> "${sleepRemainingSec!! / 60}m ${sleepRemainingSec!! % 60}s"
            else -> null
        }
        SleepTimerDialog(
            activeRemainingLabel = remLabel,
            onSelectMinutes = { mins ->
                sleepOnEpisodeEnd = false
                exoPlayer.volume = 1f
                sleepRemainingSec = mins?.times(60)
            },
            onEndOfEpisode = {
                sleepRemainingSec = null
                sleepOnEpisodeEnd = true
            },
            onDismiss = { showSleepDialog = false },
        )
    }
}

package com.zeus.feature.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zeus.core.domain.model.DefaultPlayerMode
import com.zeus.core.domain.model.Episode
import com.zeus.core.domain.model.EpisodeContext
import com.zeus.core.domain.model.ZeusSettings
import com.zeus.core.domain.repository.DebridRepository
import com.zeus.core.domain.repository.SeriesRepository
import com.zeus.core.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface PlayerNavigationEvent {
    data class SwitchEpisode(
        val torrentId: String,
        val streamUrl: String,
        val title: String,
        val resumeMs: Long,
        val episodeContext: EpisodeContext,
    ) : PlayerNavigationEvent

    data class Message(val text: String) : PlayerNavigationEvent
}

@HiltViewModel
class PlayerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val debridRepository: DebridRepository,
    private val seriesRepository: SeriesRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    val settings: StateFlow<ZeusSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ZeusSettings())

    private val _seriesPreferredSpeed = MutableStateFlow<Float?>(null)
    val seriesPreferredSpeed: StateFlow<Float?> = _seriesPreferredSpeed.asStateFlow()

    private val _subtitleOffsetMs = MutableStateFlow(0L)
    val subtitleOffsetMs: StateFlow<Long> = _subtitleOffsetMs.asStateFlow()

    private val _nextEpisode = MutableStateFlow<Episode?>(null)
    val nextEpisode: StateFlow<Episode?> = _nextEpisode.asStateFlow()

    private val _prevEpisode = MutableStateFlow<Episode?>(null)
    val prevEpisode: StateFlow<Episode?> = _prevEpisode.asStateFlow()

    private val _events = MutableSharedFlow<PlayerNavigationEvent>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    fun loadEpisodeState(episodeContext: EpisodeContext?) {
        if (episodeContext == null) return
        viewModelScope.launch {
            val series = seriesRepository.observeSeriesById(episodeContext.seriesId).first()
            _seriesPreferredSpeed.value = series?.preferredSpeed
            _subtitleOffsetMs.value = seriesRepository.getSubtitleOffsetMs(episodeContext.fileHash)
            _nextEpisode.value = seriesRepository.findAdjacentEpisode(
                episodeContext.seriesId,
                episodeContext.seasonNumber,
                episodeContext.episodeNumber,
                next = true,
            )
            _prevEpisode.value = seriesRepository.findAdjacentEpisode(
                episodeContext.seriesId,
                episodeContext.seasonNumber,
                episodeContext.episodeNumber,
                next = false,
            )
        }
    }

    fun saveProgress(
        torrentId: String,
        episodeContext: EpisodeContext?,
        positionMs: Long,
        durationMs: Long,
        onExit: Boolean,
    ) {
        viewModelScope.launch {
            if (torrentId.isNotBlank() && positionMs > 0L) {
                debridRepository.updateResumePosition(torrentId, positionMs)
            }
            if (episodeContext != null) {
                seriesRepository.updateEpisodeWatchProgress(
                    episodeId = episodeContext.episodeId,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    onExit = onExit,
                )
            }
        }
    }

    fun saveSeriesSpeed(seriesId: String?, speed: Float) {
        if (seriesId.isNullOrBlank()) return
        _seriesPreferredSpeed.value = speed
        viewModelScope.launch {
            seriesRepository.setSeriesPlaybackPrefs(seriesId, speed = speed, audioLang = null)
        }
    }

    fun saveSubtitleOffset(fileHash: String, offsetMs: Long) {
        _subtitleOffsetMs.value = offsetMs
        viewModelScope.launch {
            seriesRepository.setSubtitleOffsetMs(fileHash, offsetMs)
        }
    }

    fun updateSubtitleStyle(fontSizeSp: Float, colorHex: Long, bgAlpha: Float) {
        viewModelScope.launch {
            settingsRepository.update {
                it.copy(
                    subtitleFontSizeSp = fontSizeSp.coerceIn(12f, 28f),
                    subtitleColorHex = colorHex,
                    subtitleBgAlpha = bgAlpha.coerceIn(0f, 0.9f),
                )
            }
        }
    }

    fun openAdjacentEpisode(seriesTitle: String, episode: Episode) {
        viewModelScope.launch {
            seriesRepository.resolveEpisodeStreamUrl(episode.id).onSuccess { url ->
                val code = "S${episode.seasonNumber.toString().padStart(2, '0')}E${episode.episodeNumber.toString().padStart(2, '0')}"
                _events.tryEmit(
                    PlayerNavigationEvent.SwitchEpisode(
                        torrentId = episode.fileId?.substringBefore("::").orEmpty(),
                        streamUrl = url,
                        title = "$seriesTitle $code — ${episode.title ?: "Episode"}",
                        resumeMs = episode.watchPositionMs,
                        episodeContext = EpisodeContext(
                            seriesId = episode.seriesId,
                            seriesTitle = seriesTitle,
                            seasonNumber = episode.seasonNumber,
                            episodeNumber = episode.episodeNumber,
                            episodeId = episode.id,
                            episodeTitle = episode.title,
                            fileHash = episode.fileId ?: episode.id,
                        ),
                    ),
                )
            }.onFailure { err ->
                _events.tryEmit(PlayerNavigationEvent.Message(err.message ?: "Episode link unavailable"))
            }
        }
    }

    fun launchExternalPlayer(streamUrl: String, title: String, modeOverride: DefaultPlayerMode? = null) {
        val mode = modeOverride ?: settings.value.defaultPlayerMode
        val uri = resolveShareableUri(streamUrl)
        val pkg = when (mode) {
            DefaultPlayerMode.VLC -> "org.videolan.vlc"
            DefaultPlayerMode.MX_PLAYER -> "com.mxtech.videoplayer.ad"
            else -> null
        }

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "video/*")
            putExtra("title", title)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (pkg != null) setPackage(pkg)
        }

        val launched = runCatching {
            val targetIntent = if (pkg != null && intent.resolveActivity(context.packageManager) != null) {
                intent
            } else {
                Intent.createChooser(intent.apply { setPackage(null) }, "Open with External Player").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(targetIntent)
        }.isSuccess

        if (!launched) {
            _events.tryEmit(PlayerNavigationEvent.Message("No external video player found"))
        }
    }

    private fun resolveShareableUri(raw: String): Uri {
        val parsed = Uri.parse(raw)
        if (parsed.scheme == "file" && !parsed.path.isNullOrBlank()) {
            return runCatching {
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    File(parsed.path!!),
                )
            }.getOrDefault(parsed)
        }
        return parsed
    }
}

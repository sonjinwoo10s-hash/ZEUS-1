package com.zeus.feature.series

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zeus.core.data.parser.EpisodeParser
import com.zeus.core.domain.model.Episode
import com.zeus.core.domain.model.EpisodeContext
import com.zeus.core.domain.model.ParsedEpisode
import com.zeus.core.domain.model.RssSeriesRule
import com.zeus.core.domain.model.Season
import com.zeus.core.domain.model.Series
import com.zeus.core.domain.model.SeriesFilterOption
import com.zeus.core.domain.model.SeriesSortOption
import com.zeus.core.domain.model.TmdbSearchCandidate
import com.zeus.core.domain.model.UpcomingEpisodeItem
import com.zeus.core.domain.repository.DebridRepository
import com.zeus.core.domain.repository.SeriesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class ParsedImportDraft(
    val fileRef: String,
    val displayName: String,
    val parsed: ParsedEpisode,
    val selected: Boolean = true,
)

@Immutable
data class SeriesDetailUiState(
    val series: Series? = null,
    val seasons: List<Season> = emptyList(),
    val episodes: List<Episode> = emptyList(),
)

sealed interface SeriesEvent {
    data class ShowMessage(val message: String) : SeriesEvent
    data class PlayEpisode(
        val torrentId: String,
        val streamUrl: String,
        val title: String,
        val resumeMs: Long,
        val episodeContext: EpisodeContext,
    ) : SeriesEvent
}

@HiltViewModel
class SeriesViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val seriesRepository: SeriesRepository,
    private val debridRepository: DebridRepository,
    private val episodeParser: EpisodeParser,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _sort = MutableStateFlow(SeriesSortOption.RECENTLY_WATCHED)
    val sort: StateFlow<SeriesSortOption> = _sort.asStateFlow()

    private val _filter = MutableStateFlow(SeriesFilterOption.ALL)
    val filter: StateFlow<SeriesFilterOption> = _filter.asStateFlow()

    private val _pendingDrafts = MutableStateFlow<List<ParsedImportDraft>>(emptyList())
    val pendingDrafts: StateFlow<List<ParsedImportDraft>> = _pendingDrafts.asStateFlow()

    private val _tmdbCandidates = MutableStateFlow<List<TmdbSearchCandidate>>(emptyList())
    val tmdbCandidates: StateFlow<List<TmdbSearchCandidate>> = _tmdbCandidates.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _events = MutableSharedFlow<SeriesEvent>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    @OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val seriesGrid: StateFlow<List<Series>> = combine(
        _query.debounce(300L),
        _sort,
        _filter,
    ) { q, s, f -> Triple(q, s, f) }
        .flatMapLatest { (q, s, f) ->
            seriesRepository.observeSeriesGrid(q, s, f)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val upcomingCalendar: StateFlow<List<UpcomingEpisodeItem>> =
        seriesRepository.observeUpcomingCalendar(daysAhead = 30)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun observeDetail(seriesId: String): Flow<SeriesDetailUiState> = combine(
        seriesRepository.observeSeriesById(seriesId),
        seriesRepository.observeSeasons(seriesId),
        seriesRepository.observeEpisodes(seriesId, null),
    ) { series, seasons, episodes ->
        SeriesDetailUiState(series = series, seasons = seasons, episodes = episodes)
    }

    fun setQuery(value: String) {
        _query.value = value
    }

    fun setSort(value: SeriesSortOption) {
        _sort.value = value
    }

    fun setFilter(value: SeriesFilterOption) {
        _filter.value = value
    }

    fun stageDeviceUris(uris: List<Uri>) {
        val drafts = uris.mapNotNull { uri ->
            val name = queryDisplayName(uri) ?: uri.lastPathSegment ?: return@mapNotNull null
            ParsedImportDraft(
                fileRef = uri.toString(),
                displayName = name,
                parsed = episodeParser.parse(name),
            )
        }
        _pendingDrafts.value = drafts
    }

    fun stageDebridLibrarySeriesFiles() {
        viewModelScope.launch {
            val torrents = debridRepository.observeRecentTorrents(limit = 50).first()
            val drafts = mutableListOf<ParsedImportDraft>()
            torrents.forEach { t ->
                if (t.files.isEmpty()) {
                    val parsed = episodeParser.parse(t.title)
                    if (parsed.episode != null) {
                        drafts += ParsedImportDraft(
                            fileRef = t.id,
                            displayName = t.title,
                            parsed = parsed,
                        )
                    }
                } else {
                    t.files.filter { it.isPlayable }.forEach { f ->
                        val parsed = episodeParser.parse(f.name)
                        if (parsed.episode != null) {
                            drafts += ParsedImportDraft(
                                fileRef = "${t.id}::${f.id}",
                                displayName = f.name,
                                parsed = parsed,
                            )
                        }
                    }
                }
            }
            if (drafts.isEmpty()) {
                _events.tryEmit(SeriesEvent.ShowMessage("No episodic files detected in recent library"))
            } else {
                _pendingDrafts.value = drafts
            }
        }
    }

    fun updateDraftTitle(index: Int, newTitle: String) {
        _pendingDrafts.value = _pendingDrafts.value.mapIndexed { idx, item ->
            if (idx == index) item.copy(parsed = item.parsed.copy(title = newTitle)) else item
        }
    }

    fun toggleDraftSelected(index: Int) {
        _pendingDrafts.value = _pendingDrafts.value.mapIndexed { idx, item ->
            if (idx == index) item.copy(selected = !item.selected) else item
        }
    }

    fun dismissDrafts() {
        _pendingDrafts.value = emptyList()
    }

    fun confirmImportDrafts() {
        val chosen = _pendingDrafts.value.filter { it.selected }
        if (chosen.isEmpty()) {
            _pendingDrafts.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            seriesRepository.importParsedFiles(chosen.map { it.fileRef to it.parsed })
                .onSuccess { list ->
                    _pendingDrafts.value = emptyList()
                    _events.tryEmit(SeriesEvent.ShowMessage("Imported ${list.size} series"))
                }.onFailure { err ->
                    _events.tryEmit(SeriesEvent.ShowMessage(err.message ?: "Import failed"))
                }
            _isBusy.value = false
        }
    }

    fun playEpisode(series: Series, episode: Episode) {
        viewModelScope.launch {
            seriesRepository.resolveEpisodeStreamUrl(episode.id).onSuccess { url ->
                val epTitle = "S${episode.seasonNumber.toString().padStart(2, '0')}" +
                    "E${episode.episodeNumber.toString().padStart(2, '0')} — ${episode.title ?: "Episode"}"
                _events.tryEmit(
                    SeriesEvent.PlayEpisode(
                        torrentId = episode.fileId?.substringBefore("::").orEmpty(),
                        streamUrl = url,
                        title = "${series.title} $epTitle",
                        resumeMs = episode.watchPositionMs,
                        episodeContext = EpisodeContext(
                            seriesId = series.id,
                            seriesTitle = series.title,
                            seasonNumber = episode.seasonNumber,
                            episodeNumber = episode.episodeNumber,
                            episodeId = episode.id,
                            episodeTitle = episode.title,
                            fileHash = episode.fileId ?: episode.id,
                        ),
                    ),
                )
            }.onFailure { err ->
                _events.tryEmit(SeriesEvent.ShowMessage(err.message ?: "No playable source linked"))
            }
        }
    }

    fun continueSeries(series: Series, episodes: List<Episode>) {
        val next = episodes
            .sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
            .firstOrNull { !it.watched && !it.fileId.isNullOrBlank() }
            ?: episodes.firstOrNull { !it.fileId.isNullOrBlank() }
        if (next == null) {
            _events.tryEmit(SeriesEvent.ShowMessage("No playable episode files linked yet"))
            return
        }
        playEpisode(series, next)
    }

    fun playRandomUnwatched(series: Series, episodes: List<Episode>) {
        val candidates = episodes.filter { !it.watched && !it.fileId.isNullOrBlank() }
        val pick = candidates.randomOrNull()
        if (pick == null) {
            _events.tryEmit(SeriesEvent.ShowMessage("No unwatched playable episodes remaining"))
            return
        }
        playEpisode(series, pick)
    }

    fun toggleWatchlist(seriesId: String) {
        viewModelScope.launch { seriesRepository.toggleWatchlist(seriesId) }
    }

    fun setNotifyNewEpisodes(seriesId: String, enabled: Boolean) {
        viewModelScope.launch { seriesRepository.setNotifyNewEpisodes(seriesId, enabled) }
    }

    fun refreshMetadata(seriesId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            seriesRepository.refreshSeriesMetadata(seriesId)
                .onSuccess { _events.tryEmit(SeriesEvent.ShowMessage("Metadata refreshed")) }
                .onFailure { _events.tryEmit(SeriesEvent.ShowMessage(it.message ?: "Refresh failed")) }
            _isBusy.value = false
        }
    }

    fun searchTmdb(query: String, year: Int?) {
        viewModelScope.launch {
            _isBusy.value = true
            seriesRepository.searchTmdbCandidates(query, year)
                .onSuccess { _tmdbCandidates.value = it }
                .onFailure { _events.tryEmit(SeriesEvent.ShowMessage(it.message ?: "TMDB search failed")) }
            _isBusy.value = false
        }
    }

    fun fixMatch(seriesId: String, tmdbId: Int) {
        viewModelScope.launch {
            _isBusy.value = true
            seriesRepository.fixSeriesMatch(seriesId, tmdbId)
                .onSuccess {
                    _tmdbCandidates.value = emptyList()
                    _events.tryEmit(SeriesEvent.ShowMessage("Series match updated"))
                }.onFailure {
                    _events.tryEmit(SeriesEvent.ShowMessage(it.message ?: "Fix match failed"))
                }
            _isBusy.value = false
        }
    }

    fun markWatched(episodeId: String, watched: Boolean) {
        viewModelScope.launch { seriesRepository.markEpisodeWatched(episodeId, watched) }
    }

    fun markEpisodesWatched(ids: List<String>, watched: Boolean) {
        viewModelScope.launch { seriesRepository.markEpisodesWatched(ids, watched) }
    }

    fun unlinkEpisode(episodeId: String) {
        viewModelScope.launch { seriesRepository.unlinkEpisodeFile(episodeId) }
    }

    suspend fun loadRssRule(seriesId: String): RssSeriesRule =
        seriesRepository.getRssRule(seriesId)

    fun saveRssRule(rule: RssSeriesRule) {
        viewModelScope.launch {
            seriesRepository.saveRssRule(rule)
            _events.tryEmit(SeriesEvent.ShowMessage("RSS rule saved"))
        }
    }

    fun refreshCalendar() {
        viewModelScope.launch {
            _isBusy.value = true
            seriesRepository.refreshWatchlistCalendar()
                .onSuccess { count -> _events.tryEmit(SeriesEvent.ShowMessage("Updated $count watchlist shows")) }
                .onFailure { _events.tryEmit(SeriesEvent.ShowMessage(it.message ?: "Calendar refresh failed")) }
            _isBusy.value = false
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }
}

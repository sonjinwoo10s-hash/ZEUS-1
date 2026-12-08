package com.zeus.feature.series

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.zeus.core.domain.model.Episode
import com.zeus.core.domain.model.EpisodeContext
import com.zeus.core.domain.model.RssSeriesRule
import com.zeus.core.ui.R
import com.zeus.core.ui.components.LightningProgressBar
import com.zeus.core.ui.components.OlympusLoadingView
import com.zeus.core.ui.components.OlympusPrimaryButton
import com.zeus.core.ui.components.OlympusStarfieldBackground
import com.zeus.core.ui.theme.OlympusColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SeriesDetailScreen(
    seriesId: String,
    initialSeasonNumber: Int? = null,
    initialEpisodeNumber: Int? = null,
    onBack: () -> Unit,
    onPlayEpisode: (
        torrentId: String,
        streamUrl: String,
        title: String,
        resumeMs: Long,
        episodeContext: EpisodeContext,
    ) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SeriesViewModel = hiltViewModel(),
) {
    val detailState by remember(seriesId) {
        viewModel.observeDetail(seriesId)
    }.collectAsStateWithLifecycle(initialValue = SeriesDetailUiState())
    val tmdbCandidates by viewModel.tmdbCandidates.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedSeason by remember(initialSeasonNumber) { mutableStateOf(initialSeasonNumber) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var activeSheetEpisode by remember { mutableStateOf<Episode?>(null) }
    var showFixMatchDialog by remember { mutableStateOf(false) }
    var showRssRuleDialog by remember { mutableStateOf(false) }
    var currentRssRule by remember { mutableStateOf(RssSeriesRule(seriesId)) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { ev ->
            when (ev) {
                is SeriesEvent.ShowMessage -> snackbarHostState.showSnackbar(ev.message)
                is SeriesEvent.PlayEpisode -> onPlayEpisode(
                    ev.torrentId,
                    ev.streamUrl,
                    ev.title,
                    ev.resumeMs,
                    ev.episodeContext,
                )
            }
        }
    }

    LaunchedEffect(initialEpisodeNumber, detailState.episodes) {
        if (initialEpisodeNumber != null && initialSeasonNumber != null) {
            activeSheetEpisode = detailState.episodes.firstOrNull {
                it.seasonNumber == initialSeasonNumber && it.episodeNumber == initialEpisodeNumber
            }
        }
    }

    OlympusStarfieldBackground(modifier = modifier) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { innerPadding ->
            val series = detailState.series
            if (series == null) {
                OlympusLoadingView(
                    message = stringResource(R.string.loading_default),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
                return@Scaffold
            }

            val seasons = detailState.seasons
            val effectiveSeason = selectedSeason ?: seasons.firstOrNull()?.seasonNumber
            val seasonEpisodes = remember(detailState.episodes, effectiveSeason) {
                if (effectiveSeason == null) {
                    detailState.episodes
                } else {
                    detailState.episodes.filter { it.seasonNumber == effectiveSeason }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(bottom = 28.dp),
            ) {
                item(key = "hero") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp)
                            .background(OlympusColors.ObsidianElevated),
                    ) {
                        val heroImg = series.backdropUrl ?: series.posterUrl
                        if (!heroImg.isNullOrBlank()) {
                            AsyncImage(
                                model = heroImg,
                                contentDescription = series.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Black.copy(alpha = 0.4f),
                                            OlympusColors.Obsidian,
                                        ),
                                    ),
                                ),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp)
                                .align(Alignment.TopCenter),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.action_cancel),
                                    tint = OlympusColors.Marble,
                                )
                            }
                            Row {
                                IconButton(
                                    onClick = { viewModel.toggleWatchlist(series.id) },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = if (series.inWatchlist) {
                                            Icons.Rounded.Bookmark
                                        } else {
                                            Icons.Rounded.BookmarkBorder
                                        },
                                        contentDescription = "Watchlist",
                                        tint = OlympusColors.GoldBright,
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.refreshMetadata(series.id) },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Refresh",
                                        tint = OlympusColors.LightningCyan,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        viewModel.searchTmdb(series.title, series.year)
                                        showFixMatchDialog = true
                                    },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = stringResource(R.string.series_fix_match),
                                        tint = OlympusColors.GoldPrimary,
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(16.dp),
                        ) {
                            Text(
                                text = series.title,
                                style = MaterialTheme.typography.headlineLarge,
                                color = OlympusColors.GoldBright,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val meta = listOfNotNull(
                                series.year?.toString(),
                                series.status,
                                series.network,
                                "${series.watchedEpisodes}/${series.totalEpisodes.coerceAtLeast(detailState.episodes.size)} eps",
                            ).joinToString(" • ")
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodyMedium,
                                color = OlympusColors.MarbleMuted,
                            )
                        }
                    }
                }

                item(key = "actions") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OlympusPrimaryButton(
                            text = stringResource(R.string.series_continue_btn),
                            onClick = { viewModel.continueSeries(series, detailState.episodes) },
                            leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("series_continue_button"),
                        )
                        OutlinedButton(
                            onClick = { viewModel.playRandomUnwatched(series, detailState.episodes) },
                            border = BorderStroke(1.dp, OlympusColors.LightningCyan),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("series_random_button"),
                        ) {
                            Icon(
                                Icons.Rounded.Shuffle,
                                contentDescription = stringResource(R.string.series_play_random),
                                tint = OlympusColors.LightningCyan,
                            )
                        }
                    }
                }

                if (selectedIds.isNotEmpty()) {
                    item(key = "bulk_bar") {
                        Surface(
                            color = OlympusColors.ObsidianElevated,
                            border = BorderStroke(1.dp, OlympusColors.GoldPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${selectedIds.size} selected",
                                    color = OlympusColors.GoldBright,
                                )
                                Row {
                                    TextButton(onClick = {
                                        viewModel.markEpisodesWatched(selectedIds.toList(), true)
                                        selectedIds = emptySet()
                                    }) {
                                        Icon(Icons.Rounded.DoneAll, null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Watched")
                                    }
                                    TextButton(onClick = {
                                        viewModel.markEpisodesWatched(selectedIds.toList(), false)
                                        selectedIds = emptySet()
                                    }) {
                                        Text("Unwatched")
                                    }
                                    TextButton(onClick = { selectedIds = emptySet() }) {
                                        Text("Clear")
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "tabs") {
                    TabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = OlympusColors.ObsidianSurface,
                        contentColor = OlympusColors.GoldBright,
                    ) {
                        Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Episodes") })
                        Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Info") })
                        Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Watchlist") })
                    }
                }

                when (selectedTab) {
                    0 -> {
                        if (seasons.isNotEmpty()) {
                            item(key = "seasons_row") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(seasons, key = { it.id }) { season ->
                                        FilterChip(
                                            selected = effectiveSeason == season.seasonNumber,
                                            onClick = { selectedSeason = season.seasonNumber },
                                            label = { Text(season.title ?: "Season ${season.seasonNumber}") },
                                        )
                                    }
                                }
                            }
                        }

                        items(
                            items = seasonEpisodes,
                            key = { it.id },
                            contentType = { "episode_row" },
                        ) { ep ->
                            val isSelected = ep.id in selectedIds
                            val dismissState = rememberSwipeToDismissBoxState(
                                confirmValueChange = { value ->
                                    when (value) {
                                        SwipeToDismissBoxValue.StartToEnd -> {
                                            viewModel.markWatched(ep.id, !ep.watched)
                                            false
                                        }

                                        SwipeToDismissBoxValue.EndToStart -> {
                                            viewModel.unlinkEpisode(ep.id)
                                            false
                                        }

                                        SwipeToDismissBoxValue.Settled -> false
                                    }
                                },
                            )
                            SwipeToDismissBox(
                                state = dismissState,
                                backgroundContent = {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 24.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = OlympusColors.EmeraldCached,
                                        )
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = null,
                                            tint = OlympusColors.Crimson,
                                        )
                                    }
                                },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp),
                            ) {
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = if (isSelected) {
                                        OlympusColors.GoldPrimary.copy(alpha = 0.16f)
                                    } else {
                                        OlympusColors.ObsidianSurface
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (ep.watched) OlympusColors.EmeraldCached.copy(alpha = 0.5f) else OlympusColors.ObsidianBorder,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = {
                                                if (selectedIds.isNotEmpty()) {
                                                    selectedIds = if (isSelected) selectedIds - ep.id else selectedIds + ep.id
                                                } else {
                                                    activeSheetEpisode = ep
                                                }
                                            },
                                            onLongClick = {
                                                selectedIds = if (isSelected) selectedIds - ep.id else selectedIds + ep.id
                                            },
                                        ),
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                val epCode = "S${ep.seasonNumber.toString().padStart(2, '0')}" +
                                                    "E${ep.episodeNumber.toString().padStart(2, '0')}"
                                                Text(
                                                    text = "$epCode • ${ep.title ?: "Episode ${ep.episodeNumber}"}",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = if (ep.watched) OlympusColors.MarbleMuted else OlympusColors.Marble,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                val sub = buildString {
                                                    if (ep.runtimeMinutes != null) append("${ep.runtimeMinutes}m")
                                                    if (!ep.fileId.isNullOrBlank()) {
                                                        if (isNotEmpty()) append(" • ")
                                                        append("Ready")
                                                    } else {
                                                        if (isNotEmpty()) append(" • ")
                                                        append("No file")
                                                    }
                                                }
                                                Text(
                                                    text = sub,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = OlympusColors.MarbleMuted,
                                                )
                                            }
                                            IconButton(
                                                onClick = { viewModel.markWatched(ep.id, !ep.watched) },
                                                modifier = Modifier.size(48.dp),
                                            ) {
                                                Icon(
                                                    Icons.Rounded.CheckCircle,
                                                    contentDescription = "Toggle watched",
                                                    tint = if (ep.watched) OlympusColors.EmeraldCached else OlympusColors.MarbleMuted,
                                                )
                                            }
                                            if (!ep.fileId.isNullOrBlank()) {
                                                IconButton(
                                                    onClick = { viewModel.playEpisode(series, ep) },
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.PlayArrow,
                                                        contentDescription = "Play episode",
                                                        tint = OlympusColors.GoldBright,
                                                    )
                                                }
                                            }
                                        }
                                        if (ep.progress > 0f && !ep.watched) {
                                            Spacer(Modifier.height(6.dp))
                                            LightningProgressBar(progress = ep.progress)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        item(key = "info_tab") {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                if (!series.overview.isNullOrBlank()) {
                                    Text(
                                        text = series.overview!!,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = OlympusColors.Marble,
                                    )
                                }
                                if (series.genres.isNotEmpty()) {
                                    Text(
                                        text = "Genres: ${series.genres.joinToString(", ")}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = OlympusColors.GoldBright,
                                    )
                                }
                                if (series.castTop5.isNotEmpty()) {
                                    Text(
                                        text = "Cast: ${series.castTop5.joinToString(", ")}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = OlympusColors.MarbleMuted,
                                    )
                                }
                                val idsText = listOfNotNull(
                                    series.tmdbId?.let { "TMDB $it" },
                                    series.imdbId?.let { "IMDB $it" },
                                    series.tvdbId?.let { "TVDB $it" },
                                ).joinToString(" • ")
                                if (idsText.isNotBlank()) {
                                    Text(
                                        text = idsText,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = OlympusColors.LightningCyan,
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        item(key = "watchlist_tab") {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = OlympusColors.ObsidianSurface,
                                    border = BorderStroke(1.dp, OlympusColors.ObsidianBorder),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.NotificationsActive, null, tint = OlympusColors.GoldBright)
                                            Spacer(Modifier.width(10.dp))
                                            Text("Notify on new episodes", color = OlympusColors.Marble)
                                        }
                                        Switch(
                                            checked = series.notifyNewEpisodes,
                                            onCheckedChange = { viewModel.setNotifyNewEpisodes(series.id, it) },
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        showRssRuleDialog = true
                                    },
                                    border = BorderStroke(1.dp, OlympusColors.LightningCyan),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                ) {
                                    Icon(Icons.Rounded.RssFeed, null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.series_rss_rules))
                                }
                            }
                        }
                    }
                }
            }

            LaunchedEffect(showRssRuleDialog) {
                if (showRssRuleDialog) {
                    currentRssRule = viewModel.loadRssRule(seriesId)
                }
            }

            activeSheetEpisode?.let { ep ->
                EpisodeDetailSheet(
                    series = series,
                    episode = ep,
                    onDismiss = { activeSheetEpisode = null },
                    onPlay = {
                        activeSheetEpisode = null
                        viewModel.playEpisode(series, ep)
                    },
                    onToggleWatched = {
                        viewModel.markWatched(ep.id, !ep.watched)
                        activeSheetEpisode = null
                    },
                )
            }

            if (showFixMatchDialog) {
                FixMatchDialog(
                    initialQuery = series.title,
                    candidates = tmdbCandidates,
                    onSearch = { q -> viewModel.searchTmdb(q, series.year) },
                    onSelectCandidate = { tmdbId ->
                        viewModel.fixMatch(series.id, tmdbId)
                        showFixMatchDialog = false
                    },
                    onDismiss = { showFixMatchDialog = false },
                )
            }

            if (showRssRuleDialog) {
                RssRulesDialog(
                    rule = currentRssRule,
                    onSave = { updated ->
                        viewModel.saveRssRule(updated)
                        showRssRuleDialog = false
                    },
                    onDismiss = { showRssRuleDialog = false },
                )
            }
        }
    }
}

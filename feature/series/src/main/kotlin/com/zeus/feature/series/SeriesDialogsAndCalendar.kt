package com.zeus.feature.series

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zeus.core.domain.model.Episode
import com.zeus.core.domain.model.RssSeriesRule
import com.zeus.core.domain.model.Series
import com.zeus.core.domain.model.TmdbSearchCandidate
import com.zeus.core.ui.R
import com.zeus.core.ui.components.OlympusEmptyView
import com.zeus.core.ui.components.OlympusPrimaryButton
import com.zeus.core.ui.components.OlympusStarfieldBackground
import com.zeus.core.ui.theme.OlympusColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpisodeDetailSheet(
    series: Series,
    episode: Episode,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onToggleWatched: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = OlympusColors.ObsidianSurface,
        contentColor = OlympusColors.Marble,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val code = "S${episode.seasonNumber.toString().padStart(2, '0')}E${episode.episodeNumber.toString().padStart(2, '0')}"
            Text(
                text = "${series.title} • $code",
                style = MaterialTheme.typography.titleLarge,
                color = OlympusColors.GoldBright,
            )
            Text(
                text = episode.title ?: "Episode ${episode.episodeNumber}",
                style = MaterialTheme.typography.titleMedium,
                color = OlympusColors.Marble,
            )
            if (!episode.overview.isNullOrBlank()) {
                Text(
                    text = episode.overview!!,
                    style = MaterialTheme.typography.bodyMedium,
                    color = OlympusColors.MarbleMuted,
                )
            }
            if (episode.files.isNotEmpty()) {
                Text(
                    text = "Linked Versions: ${episode.files.joinToString { it.quality ?: "Source" }}",
                    style = MaterialTheme.typography.labelMedium,
                    color = OlympusColors.LightningCyan,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OlympusPrimaryButton(
                    text = if (episode.fileId != null) "Play Episode" else "No File Linked",
                    enabled = episode.fileId != null,
                    onClick = onPlay,
                    leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = onToggleWatched,
                    border = BorderStroke(1.dp, OlympusColors.EmeraldCached),
                    modifier = Modifier.height(52.dp),
                ) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = OlympusColors.EmeraldCached)
                    Spacer(Modifier.width(6.dp))
                    Text(if (episode.watched) "Mark Unwatched" else "Watched")
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
fun FixMatchDialog(
    initialQuery: String,
    candidates: List<TmdbSearchCandidate>,
    onSearch: (String) -> Unit,
    onSelectCandidate: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var searchQuery by remember(initialQuery) { mutableStateOf(initialQuery) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OlympusColors.ObsidianSurface,
        title = { Text(stringResource(R.string.series_fix_match), color = OlympusColors.GoldBright) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("TMDB Title") },
                    trailingIcon = {
                        IconButton(onClick = { onSearch(searchQuery) }) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search TMDB")
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(candidates, key = { it.tmdbId }) { cand ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = OlympusColors.ObsidianElevated,
                            border = BorderStroke(1.dp, OlympusColors.ObsidianBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectCandidate(cand.tmdbId) },
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "${cand.title} ${cand.year?.let { "($it)" }.orEmpty()}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = OlympusColors.Marble,
                                )
                                if (!cand.overview.isNullOrBlank()) {
                                    Text(
                                        text = cand.overview!!,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = OlympusColors.MarbleMuted,
                                        maxLines = 2,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSearch(searchQuery) }) {
                Text("Search", color = OlympusColors.LightningCyan)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun RssRulesDialog(
    rule: RssSeriesRule,
    onSave: (RssSeriesRule) -> Unit,
    onDismiss: () -> Unit,
) {
    var allowedDays by remember(rule) { mutableStateOf(rule.allowedDaysCsv) }
    var blockedGroups by remember(rule) { mutableStateOf(rule.blockedGroupsCsv) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OlympusColors.ObsidianSurface,
        title = { Text(stringResource(R.string.series_rss_rules), color = OlympusColors.GoldBright) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Only watchlist series matching these rules will auto-download.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OlympusColors.MarbleMuted,
                )
                OutlinedTextField(
                    value = allowedDays,
                    onValueChange = { allowedDays = it },
                    label = { Text("Allowed days (e.g. MON,THU — empty = any)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = blockedGroups,
                    onValueChange = { blockedGroups = it },
                    label = { Text("Blocked release groups (comma-separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        rule.copy(
                            allowedDaysCsv = allowedDays.trim(),
                            blockedGroupsCsv = blockedGroups.trim(),
                        ),
                    )
                },
            ) {
                Text(stringResource(R.string.action_save), color = OlympusColors.GoldBright)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun EpisodeCalendarScreen(
    onBack: () -> Unit,
    onOpenSeriesDetail: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SeriesViewModel = hiltViewModel(),
) {
    val upcoming by viewModel.upcomingCalendar.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val dateFmt = remember { SimpleDateFormat("EEE, MMM d", Locale.getDefault()) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { ev ->
            if (ev is SeriesEvent.ShowMessage) snackbarHostState.showSnackbar(ev.message)
        }
    }

    OlympusStarfieldBackground(modifier = modifier) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.action_cancel),
                                tint = OlympusColors.GoldBright,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.series_calendar_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = OlympusColors.GoldBright,
                        )
                    }
                    IconButton(onClick = viewModel::refreshCalendar, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "Refresh calendar",
                            tint = OlympusColors.LightningCyan,
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                if (upcoming.isEmpty()) {
                    OlympusEmptyView(
                        title = "No Upcoming Episodes",
                        subtitle = "Add ongoing series to your Watchlist with a TMDB key to track air dates for the next 30 days.",
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(upcoming, key = { it.episode.id }) { item ->
                            val ep = item.episode
                            val dateLabel = ep.airDateEpochMs?.let { dateFmt.format(Date(it)) } ?: "TBA"
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = OlympusColors.ObsidianSurface,
                                border = BorderStroke(1.dp, OlympusColors.GoldPrimary.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenSeriesDetail(ep.seriesId) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.seriesTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = OlympusColors.GoldBright,
                                        )
                                        val code = "S${ep.seasonNumber.toString().padStart(2, '0')}E${ep.episodeNumber.toString().padStart(2, '0')}"
                                        Text(
                                            text = "$code • ${ep.title ?: "Upcoming Episode"}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = OlympusColors.Marble,
                                        )
                                    }
                                    Text(
                                        text = dateLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = OlympusColors.LightningCyan,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

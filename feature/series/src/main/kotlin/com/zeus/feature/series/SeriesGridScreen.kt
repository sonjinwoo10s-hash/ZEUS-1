package com.zeus.feature.series

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.zeus.core.domain.model.Series
import com.zeus.core.domain.model.SeriesFilterOption
import com.zeus.core.domain.model.SeriesSortOption
import com.zeus.core.ui.R
import com.zeus.core.ui.components.LaurelWreathDivider
import com.zeus.core.ui.components.LightningProgressBar
import com.zeus.core.ui.components.OlympusEmptyView
import com.zeus.core.ui.components.OlympusPrimaryButton
import com.zeus.core.ui.components.OlympusStarfieldBackground
import com.zeus.core.ui.theme.OlympusColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesGridScreen(
    onOpenSeriesDetail: (String) -> Unit,
    onOpenCalendar: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SeriesViewModel = hiltViewModel(),
) {
    val seriesList by viewModel.seriesGrid.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val sort by viewModel.sort.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val drafts by viewModel.pendingDrafts.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var showSourceChooser by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.stageDeviceUris(uris)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { ev ->
            if (ev is SeriesEvent.ShowMessage) {
                snackbarHostState.showSnackbar(ev.message)
            }
        }
    }

    OlympusStarfieldBackground(modifier = modifier) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { showSourceChooser = true },
                    containerColor = OlympusColors.GoldPrimary,
                    contentColor = OlympusColors.Obsidian,
                    modifier = Modifier.testTag("series_add_fab"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.series_add_button))
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.series_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = OlympusColors.GoldBright,
                    )
                    IconButton(
                        onClick = onOpenCalendar,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("series_open_calendar_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = stringResource(R.string.series_calendar_title),
                            tint = OlympusColors.LightningCyan,
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = viewModel::setQuery,
                    placeholder = { Text(stringResource(R.string.series_search_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("series_search_input"),
                )

                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SeriesFilterOption.entries, key = { it.name }) { opt ->
                        FilterChip(
                            selected = filter == opt,
                            onClick = { viewModel.setFilter(opt) },
                            label = {
                                Text(
                                    when (opt) {
                                        SeriesFilterOption.ALL -> "All"
                                        SeriesFilterOption.WATCHING -> "Watching"
                                        SeriesFilterOption.COMPLETED -> "Completed"
                                        SeriesFilterOption.WATCHLIST -> "Watchlist"
                                        SeriesFilterOption.NOT_STARTED -> "Not Started"
                                    },
                                )
                            },
                        )
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SeriesSortOption.entries, key = { it.name }) { opt ->
                        FilterChip(
                            selected = sort == opt,
                            onClick = { viewModel.setSort(opt) },
                            label = {
                                Text(
                                    when (opt) {
                                        SeriesSortOption.RECENTLY_WATCHED -> "Recent Watch"
                                        SeriesSortOption.RECENTLY_ADDED -> "Recent Added"
                                        SeriesSortOption.TITLE_AZ -> "A–Z"
                                        SeriesSortOption.MOST_EPISODES -> "Most Eps"
                                    },
                                )
                            },
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))
                LaurelWreathDivider()
                if (isBusy) {
                    LightningProgressBar(progress = 0.5f, indeterminate = true)
                }
                Spacer(Modifier.height(8.dp))

                if (seriesList.isEmpty()) {
                    OlympusEmptyView(
                        title = stringResource(R.string.series_empty_title),
                        subtitle = stringResource(R.string.series_empty_desc),
                        actionLabel = stringResource(R.string.series_add_button),
                        onAction = { showSourceChooser = true },
                    )
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val columns = if (maxWidth >= 560.dp) 3 else 2
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columns),
                            contentPadding = PaddingValues(bottom = 84.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(
                                items = seriesList,
                                key = { it.id },
                                contentType = { "series_poster" },
                            ) { series ->
                                SeriesPosterCard(
                                    series = series,
                                    onClick = { onOpenSeriesDetail(series.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSourceChooser) {
        ModalBottomSheet(
            onDismissRequest = { showSourceChooser = false },
            containerColor = OlympusColors.ObsidianSurface,
            contentColor = OlympusColors.Marble,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.series_add_button),
                    style = MaterialTheme.typography.headlineMedium,
                    color = OlympusColors.GoldBright,
                )
                OlympusPrimaryButton(
                    text = "Scan Debrid Vault Torrents",
                    onClick = {
                        showSourceChooser = false
                        viewModel.stageDebridLibrarySeriesFiles()
                    },
                    leadingIcon = { Icon(Icons.Rounded.CloudDownload, null) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    onClick = {
                        showSourceChooser = false
                        filePicker.launch(arrayOf("video/*", "*/*"))
                    },
                    border = BorderStroke(1.dp, OlympusColors.GoldPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Icon(Icons.Rounded.FolderOpen, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Pick Local Episode Files")
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (drafts.isNotEmpty()) {
        ModalBottomSheet(
            onDismissRequest = viewModel::dismissDrafts,
            containerColor = OlympusColors.ObsidianSurface,
            contentColor = OlympusColors.Marble,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Review Parsed Episodes (${drafts.count { it.selected }})",
                    style = MaterialTheme.typography.titleLarge,
                    color = OlympusColors.GoldBright,
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(drafts) { index, draft ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = OlympusColors.ObsidianElevated,
                            border = BorderStroke(1.dp, OlympusColors.ObsidianBorder),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = draft.selected,
                                    onCheckedChange = { viewModel.toggleDraftSelected(index) },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    OutlinedTextField(
                                        value = draft.parsed.title,
                                        onValueChange = { viewModel.updateDraftTitle(index, it) },
                                        singleLine = true,
                                        label = {
                                            val code = "S${draft.parsed.season ?: 1}E${draft.parsed.episode ?: 1}"
                                            Text("$code • ${draft.parsed.quality ?: "HD"}")
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }
                OlympusPrimaryButton(
                    text = "Confirm & Match Metadata",
                    onClick = viewModel::confirmImportDrafts,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SeriesPosterCard(
    series: Series,
    onClick: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = OlympusColors.ObsidianSurface,
        border = BorderStroke(
            1.dp,
            if (series.inWatchlist) OlympusColors.GoldPrimary else OlympusColors.ObsidianBorder,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("series_card_${series.id}"),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .background(OlympusColors.ObsidianElevated),
            ) {
                if (!series.posterUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = series.posterUrl,
                        contentDescription = series.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Tv,
                        contentDescription = series.title,
                        tint = OlympusColors.GoldPrimary.copy(alpha = 0.65f),
                        modifier = Modifier
                            .size(56.dp)
                            .align(Alignment.Center),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)),
                            ),
                        ),
                )
                val badgeText = "${series.watchedEpisodes}/${series.totalEpisodes.coerceAtLeast(series.watchedEpisodes)}"
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = OlympusColors.Obsidian.copy(alpha = 0.86f),
                    border = BorderStroke(1.dp, OlympusColors.GoldPrimary.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = OlympusColors.GoldBright,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                if (!series.isMatched) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = OlympusColors.Crimson.copy(alpha = 0.88f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp),
                    ) {
                        Text(
                            text = "Unmatched",
                            style = MaterialTheme.typography.labelSmall,
                            color = OlympusColors.Marble,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp),
                ) {
                    Text(
                        text = series.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = OlympusColors.Marble,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (series.year != null) {
                        Text(
                            text = "${series.year}",
                            style = MaterialTheme.typography.labelSmall,
                            color = OlympusColors.MarbleMuted,
                        )
                    }
                }
            }
            val pct = if (series.totalEpisodes > 0) {
                series.watchedEpisodes.toFloat() / series.totalEpisodes.toFloat()
            } else {
                0f
            }
            LightningProgressBar(progress = pct)
        }
    }
}

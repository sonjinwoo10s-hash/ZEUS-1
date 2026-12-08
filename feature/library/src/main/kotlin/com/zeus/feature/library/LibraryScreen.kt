package com.zeus.feature.library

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import com.zeus.core.domain.model.Torrent
import com.zeus.core.domain.model.TorrentFile
import com.zeus.core.domain.model.TorrentStatus
import com.zeus.core.domain.model.UiState
import com.zeus.core.ui.R
import com.zeus.core.ui.components.GreekKeyBorder
import com.zeus.core.ui.components.LaurelWreathDivider
import com.zeus.core.ui.components.LightningProgressBar
import com.zeus.core.ui.components.OlympusEmptyView
import com.zeus.core.ui.components.OlympusErrorView
import com.zeus.core.ui.components.OlympusLoadingView
import com.zeus.core.ui.components.OlympusPrimaryButton
import com.zeus.core.ui.components.OlympusStarfieldBackground
import com.zeus.core.ui.format.formatBytes
import com.zeus.core.ui.theme.OlympusColors

@Composable
fun LibraryScreen(
    initialQuery: String?,
    onOpenDetails: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val filters by viewModel.filterState.collectAsStateWithLifecycle()
    val items = viewModel.pagedTorrents.collectAsLazyPagingItems()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(initialQuery) {
        if (!initialQuery.isNullOrBlank()) {
            viewModel.setQuery(initialQuery)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    OlympusStarfieldBackground(modifier = modifier) {
        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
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
                        text = stringResource(R.string.library_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = OlympusColors.GoldBright,
                    )
                    IconButton(
                        onClick = viewModel::syncLibrary,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("library_sync_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudSync,
                            contentDescription = stringResource(R.string.home_sync_now),
                            tint = OlympusColors.GoldBright,
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = filters.query,
                    onValueChange = viewModel::setQuery,
                    placeholder = { Text(stringResource(R.string.home_search_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_search_input"),
                )

                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = filters.statusFilter == null,
                            onClick = { viewModel.setStatusFilter(null) },
                            label = { Text(stringResource(R.string.library_filter_all)) },
                        )
                    }
                    items(listOf(TorrentStatus.CACHED, TorrentStatus.CACHING, TorrentStatus.DOWNLOADING)) { status ->
                        FilterChip(
                            selected = filters.statusFilter == status,
                            onClick = {
                                viewModel.setStatusFilter(
                                    if (filters.statusFilter == status) null else status,
                                )
                            },
                            label = { Text(status.name) },
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                LaurelWreathDivider()
                Spacer(Modifier.height(8.dp))

                when (val refreshState = items.loadState.refresh) {
                    is LoadState.Loading -> OlympusLoadingView(stringResource(R.string.loading_default))
                    is LoadState.Error -> OlympusErrorView(
                        message = refreshState.error.message ?: "Library load error",
                        onRetry = { items.retry() },
                    )

                    is LoadState.NotLoading -> {
                        if (items.itemCount == 0) {
                            OlympusEmptyView(
                                title = stringResource(R.string.library_empty_title),
                                subtitle = stringResource(R.string.library_empty_desc),
                                actionLabel = stringResource(R.string.home_sync_now),
                                onAction = viewModel::syncLibrary,
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(bottom = 24.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(
                                    count = items.itemCount,
                                    key = items.itemKey { it.id },
                                    contentType = items.itemContentType { "library_torrent" },
                                ) { idx ->
                                    val torrent = items[idx]
                                    if (torrent != null) {
                                        LibraryTorrentCard(
                                            torrent = torrent,
                                            onClick = { onOpenDetails(torrent.id) },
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
}

@Composable
private fun LibraryTorrentCard(
    torrent: Torrent,
    onClick: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = OlympusColors.ObsidianSurface,
        border = BorderStroke(1.dp, OlympusColors.ObsidianBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("library_card_${torrent.id}"),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderZip,
                    contentDescription = null,
                    tint = OlympusColors.GoldBright,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = torrent.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = OlympusColors.Marble,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${torrent.providerType.displayName} • ${formatBytes(torrent.sizeBytes)} • ${torrent.status.name}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = OlympusColors.MarbleMuted,
                    )
                }
            }
            if (torrent.status != TorrentStatus.CACHED) {
                Spacer(Modifier.height(8.dp))
                LightningProgressBar(progress = torrent.progress)
            }
        }
    }
}

@Composable
fun FileDetailsScreen(
    torrentId: String,
    onBack: () -> Unit,
    onPlayStream: (torrentId: String, url: String, title: String, resumeMs: Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val detailsState by remember(torrentId) {
        viewModel.observeDetails(torrentId)
    }.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    OlympusStarfieldBackground(modifier = modifier) {
        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_cancel),
                            tint = OlympusColors.GoldBright,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.details_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = OlympusColors.GoldBright,
                    )
                }

                Spacer(Modifier.height(10.dp))

                when (val state = detailsState) {
                    UiState.Loading -> OlympusLoadingView(stringResource(R.string.loading_default))
                    is UiState.Error -> OlympusErrorView(state.message, onRetry = viewModel::syncLibrary)
                    is UiState.Empty -> OlympusEmptyView(
                        title = stringResource(R.string.library_empty_title),
                        subtitle = stringResource(R.string.library_empty_desc),
                    )

                    is UiState.Success -> {
                        val torrent = state.data
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            item(key = "hero", contentType = "details_hero") {
                                Surface(
                                    shape = MaterialTheme.shapes.large,
                                    color = OlympusColors.ObsidianSurface,
                                    border = BorderStroke(1.dp, OlympusColors.GoldPrimary.copy(alpha = 0.55f)),
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        GreekKeyBorder()
                                        Spacer(Modifier.height(10.dp))
                                        Text(
                                            text = torrent.title,
                                            style = MaterialTheme.typography.titleLarge,
                                            color = OlympusColors.Marble,
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = "${torrent.providerType.displayName} • ${formatBytes(torrent.sizeBytes)} • ${torrent.status.name}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = OlympusColors.MarbleMuted,
                                        )
                                        Spacer(Modifier.height(14.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            OlympusPrimaryButton(
                                                text = stringResource(R.string.details_stream),
                                                onClick = {
                                                    viewModel.streamFile(torrent, null) { url, title, resume ->
                                                        onPlayStream(torrent.id, url, title, resume)
                                                    }
                                                },
                                                leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("details_stream_button"),
                                            )
                                            OutlinedButton(
                                                onClick = { viewModel.downloadFile(torrent, null) },
                                                border = BorderStroke(1.dp, OlympusColors.LightningCyan),
                                                modifier = Modifier
                                                    .height(52.dp)
                                                    .testTag("details_download_button"),
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Download,
                                                    contentDescription = null,
                                                    tint = OlympusColors.LightningCyan,
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = stringResource(R.string.details_download),
                                                    color = OlympusColors.LightningCyan,
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        OutlinedButton(
                                            onClick = {
                                                viewModel.resolveLinkForCopy(torrent.id, null) { url ->
                                                    clipboard.setText(AnnotatedString(url))
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                                            Spacer(Modifier.width(8.dp))
                                            Text(stringResource(R.string.details_copy_link))
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        GreekKeyBorder()
                                    }
                                }
                            }

                            if (torrent.files.isNotEmpty()) {
                                item(key = "files_header", contentType = "header") {
                                    Column {
                                        LaurelWreathDivider()
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = stringResource(R.string.details_files_header),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = OlympusColors.GoldBright,
                                        )
                                    }
                                }
                                items(
                                    items = torrent.files,
                                    key = { "file_${it.id}_${it.name}" },
                                    contentType = { "torrent_file" },
                                ) { file ->
                                    TorrentFileRow(
                                        file = file,
                                        onPlay = {
                                            viewModel.streamFile(torrent, file.id) { url, title, resume ->
                                                onPlayStream(torrent.id, url, title, resume)
                                            }
                                        },
                                        onDownload = { viewModel.downloadFile(torrent, file.id) },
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

@Composable
private fun TorrentFileRow(
    file: TorrentFile,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = OlympusColors.ObsidianElevated,
        border = BorderStroke(1.dp, OlympusColors.ObsidianBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = OlympusColors.Marble,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = formatBytes(file.sizeBytes),
                    style = MaterialTheme.typography.labelMedium,
                    color = OlympusColors.MarbleMuted,
                )
            }
            if (file.isPlayable) {
                IconButton(onClick = onPlay, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.details_stream),
                        tint = OlympusColors.GoldBright,
                    )
                }
            }
            IconButton(onClick = onDownload, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = stringResource(R.string.details_download),
                    tint = OlympusColors.LightningCyan,
                )
            }
        }
    }
}

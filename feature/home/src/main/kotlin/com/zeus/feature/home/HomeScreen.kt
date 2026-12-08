package com.zeus.feature.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.zeus.core.domain.model.Account
import com.zeus.core.domain.model.ContinueWatchingItem
import com.zeus.core.domain.model.EpisodeContext
import com.zeus.core.domain.model.Torrent
import com.zeus.core.domain.model.TorrentStatus
import com.zeus.core.domain.model.TransferItem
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
import com.zeus.core.ui.components.ZeusBrandEmblem
import com.zeus.core.ui.format.formatBytes
import com.zeus.core.ui.format.formatSpeed
import com.zeus.core.ui.theme.OlympusColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    sharedLinkInput: String?,
    onConsumeSharedLink: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenLibraryWithQuery: (String) -> Unit,
    onOpenTorrentDetails: (String) -> Unit,
    onOpenTransfers: () -> Unit,
    onOpenCalendar: () -> Unit,
    onPlayEpisode: (
        torrentId: String,
        streamUrl: String,
        title: String,
        resumeMs: Long,
        episodeContext: EpisodeContext,
    ) -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showAddSheet by rememberSaveable { mutableStateOf(false) }
    var addLinkDraft by rememberSaveable { mutableStateOf("") }
    var searchDraft by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(sharedLinkInput) {
        if (!sharedLinkInput.isNullOrBlank()) {
            addLinkDraft = sharedLinkInput
            showAddSheet = true
            onConsumeSharedLink()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is HomeEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is HomeEvent.NavigateToDetails -> onOpenTorrentDetails(event.torrentId)
                is HomeEvent.PlayContinueWatching -> onPlayEpisode(
                    event.torrentId,
                    event.streamUrl,
                    event.title,
                    event.resumeMs,
                    event.episodeContext,
                )

                HomeEvent.LinkDispatched -> {
                    showAddSheet = false
                    addLinkDraft = ""
                }
            }
        }
    }

    OlympusStarfieldBackground(modifier = modifier) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { innerPadding ->
            when (val state = uiState) {
                UiState.Loading -> OlympusLoadingView(
                    message = stringResource(R.string.loading_default),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )

                is UiState.Error -> OlympusErrorView(
                    message = state.message,
                    onRetry = viewModel::syncVault,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )

                is UiState.Empty -> OlympusEmptyView(
                    title = stringResource(R.string.home_empty_title),
                    subtitle = stringResource(R.string.home_empty_desc),
                    actionLabel = stringResource(R.string.home_add_link),
                    onAction = { showAddSheet = true },
                    modifier = Modifier.padding(innerPadding),
                )

                is UiState.Success -> {
                    val data = state.data
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        item(key = "header", contentType = "header") {
                            OlympusHeaderRow(
                                isSyncing = data.isSyncing,
                                onSyncClick = viewModel::syncVault,
                                onAccountsClick = onOpenAccounts,
                                onEmblemClick = onOpenAbout,
                            )
                        }

                        item(key = "search", contentType = "search") {
                            OutlinedTextField(
                                value = searchDraft,
                                onValueChange = { searchDraft = it },
                                placeholder = { Text(stringResource(R.string.home_search_hint)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = OlympusColors.GoldBright,
                                    )
                                },
                                trailingIcon = {
                                    if (searchDraft.isNotBlank()) {
                                        IconButton(onClick = { onOpenLibraryWithQuery(searchDraft) }) {
                                            Icon(
                                                imageVector = Icons.Rounded.Bolt,
                                                contentDescription = stringResource(R.string.library_title),
                                                tint = OlympusColors.LightningCyan,
                                            )
                                        }
                                    }
                                },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = OlympusColors.GoldPrimary,
                                    unfocusedBorderColor = OlympusColors.ObsidianBorder,
                                    focusedContainerColor = OlympusColors.ObsidianSurface,
                                    unfocusedContainerColor = OlympusColors.ObsidianSurface,
                                ),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_search_input"),
                            )
                        }

                        if (data.newEpisodesTodayCount > 0) {
                            item(key = "new_episodes_today", contentType = "badge_card") {
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = OlympusColors.LightningCyanDim,
                                    border = BorderStroke(1.dp, OlympusColors.LightningCyan),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = onOpenCalendar)
                                        .testTag("home_new_episodes_today_card"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Rounded.CalendarMonth,
                                                contentDescription = null,
                                                tint = OlympusColors.LightningCyan,
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                text = stringResource(R.string.home_new_episodes_today),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = OlympusColors.Marble,
                                            )
                                        }
                                        Text(
                                            text = "${data.newEpisodesTodayCount}",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = OlympusColors.GoldBright,
                                        )
                                    }
                                }
                            }
                        }

                        if (data.continueWatching.isNotEmpty()) {
                            item(key = "continue_watching", contentType = "continue_row") {
                                Column {
                                    Text(
                                        text = stringResource(R.string.home_continue_watching),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = OlympusColors.GoldBright,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(
                                            items = data.continueWatching,
                                            key = { it.episode.id },
                                        ) { cw ->
                                            ContinueWatchingCard(
                                                item = cw,
                                                onClick = { viewModel.resumeContinueWatching(cw) },
                                                onDismiss = { viewModel.dismissContinueWatching(cw.episode.id) },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "account_card", contentType = "account_card") {
                            ActiveAccountCard(
                                active = data.activeAccount,
                                accounts = data.accounts,
                                onSwitchAccount = viewModel::switchAccount,
                                onManageAccounts = onOpenAccounts,
                            )
                        }

                        item(key = "quick_actions", contentType = "actions") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                OlympusPrimaryButton(
                                    text = stringResource(R.string.home_add_link),
                                    onClick = { showAddSheet = true },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.AddLink, contentDescription = null)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("add_link_button"),
                                )
                                OutlinedButton(
                                    onClick = viewModel::syncVault,
                                    border = BorderStroke(1.dp, OlympusColors.GoldPrimary),
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier
                                        .height(52.dp)
                                        .testTag("sync_vault_button"),
                                ) {
                                    Icon(
                                        Icons.Rounded.CloudSync,
                                        contentDescription = null,
                                        tint = OlympusColors.GoldBright,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.home_sync_now),
                                        color = OlympusColors.Marble,
                                    )
                                }
                            }
                        }

                        if (data.activeTransfers.isNotEmpty()) {
                            item(key = "transfers_header", contentType = "section_header") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(R.string.home_active_transfers),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = OlympusColors.LightningCyan,
                                    )
                                    AssistChip(
                                        onClick = onOpenTransfers,
                                        label = { Text("${data.activeTransfers.size}") },
                                        colors = AssistChipDefaults.assistChipColors(
                                            containerColor = OlympusColors.LightningCyanDim,
                                            labelColor = OlympusColors.LightningCyan,
                                        ),
                                    )
                                }
                            }
                            items(
                                items = data.activeTransfers.take(3),
                                key = { "tr_${it.id}" },
                                contentType = { "transfer_mini" },
                            ) { transfer ->
                                MiniTransferCard(transfer = transfer, onClick = onOpenTransfers)
                            }
                        }

                        item(key = "vault_divider", contentType = "divider") {
                            Column {
                                LaurelWreathDivider()
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.home_recent_vault),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = OlympusColors.Marble,
                                )
                            }
                        }

                        if (data.recentTorrents.isEmpty()) {
                            item(key = "vault_empty", contentType = "empty") {
                                OlympusEmptyView(
                                    title = stringResource(R.string.home_empty_title),
                                    subtitle = stringResource(R.string.home_empty_desc),
                                    actionLabel = stringResource(R.string.home_add_link),
                                    onAction = { showAddSheet = true },
                                )
                            }
                        } else {
                            items(
                                items = data.recentTorrents,
                                key = { it.id },
                                contentType = { "torrent_card" },
                            ) { torrent ->
                                RecentTorrentCard(
                                    torrent = torrent,
                                    onClick = { onOpenTorrentDetails(torrent.id) },
                                )
                            }
                        }
                    }

                    if (showAddSheet) {
                        AddLinkModalSheet(
                            initialInput = addLinkDraft,
                            accounts = data.accounts,
                            activeAccount = data.activeAccount,
                            defaultAutoDownload = data.autoDownloadDefault,
                            onDismiss = { showAddSheet = false },
                            onSubmitText = { text, accountId, autoDl ->
                                viewModel.submitLink(text, accountId, autoDl)
                            },
                            onSubmitTorrentUri = { uri, accountId, autoDl ->
                                viewModel.submitTorrentUri(uri, accountId, autoDl)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    item: ContinueWatchingItem,
    onClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ep = item.episode
    val code = "S${ep.seasonNumber.toString().padStart(2, '0')}E${ep.episodeNumber.toString().padStart(2, '0')}"
    Surface(
        shape = MaterialTheme.shapes.large,
        color = OlympusColors.ObsidianSurface,
        border = BorderStroke(1.dp, OlympusColors.GoldPrimary.copy(alpha = 0.55f)),
        modifier = Modifier
            .width(230.dp)
            .clickable(onClick = onClick)
            .testTag("cw_card_${ep.id}"),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .background(OlympusColors.ObsidianElevated),
            ) {
                val art = ep.stillUrl ?: item.backdropUrl
                if (!art.isNullOrBlank()) {
                    AsyncImage(
                        model = art,
                        contentDescription = item.seriesTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))),
                        ),
                )
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = "Resume",
                    tint = OlympusColors.GoldBright,
                    modifier = Modifier
                        .size(40.dp)
                        .align(Alignment.Center),
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(36.dp),
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Hide 7 days",
                        tint = OlympusColors.Marble,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp),
                ) {
                    Text(
                        text = item.seriesTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = OlympusColors.Marble,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "$code • ${ep.title ?: "Episode ${ep.episodeNumber}"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = OlympusColors.GoldBright,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            LightningProgressBar(progress = ep.progress)
        }
    }
}

@Composable
private fun OlympusHeaderRow(
    isSyncing: Boolean,
    onSyncClick: () -> Unit,
    onAccountsClick: () -> Unit,
    onEmblemClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable(onClick = onEmblemClick),
        ) {
            ZeusBrandEmblem(size = 46.dp, animateGlow = true)
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineLarge,
                    color = OlympusColors.GoldBright,
                )
                Text(
                    text = stringResource(R.string.home_subtitle),
                    style = MaterialTheme.typography.labelMedium,
                    color = OlympusColors.MarbleMuted,
                )
            }
        }
        Row {
            IconButton(
                onClick = onAccountsClick,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountCircle,
                    contentDescription = stringResource(R.string.accounts_title),
                    tint = OlympusColors.GoldBright,
                )
            }
            IconButton(
                onClick = onSyncClick,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudSync,
                    contentDescription = stringResource(R.string.home_sync_now),
                    tint = if (isSyncing) OlympusColors.LightningCyan else OlympusColors.GoldPrimary,
                )
            }
        }
    }
}

@Composable
private fun ActiveAccountCard(
    active: Account?,
    accounts: List<Account>,
    onSwitchAccount: (String) -> Unit,
    onManageAccounts: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = OlympusColors.ObsidianSurface,
        border = BorderStroke(1.dp, OlympusColors.GoldPrimary.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            GreekKeyBorder()
            Spacer(Modifier.height(10.dp))
            if (active == null) {
                Text(
                    text = stringResource(R.string.home_no_account_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = OlympusColors.Marble,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.home_no_account_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = OlympusColors.MarbleMuted,
                )
                Spacer(Modifier.height(12.dp))
                OlympusPrimaryButton(
                    text = stringResource(R.string.accounts_title),
                    onClick = onManageAccounts,
                    modifier = Modifier.testTag("home_open_accounts_button"),
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.home_active_account),
                            style = MaterialTheme.typography.labelMedium,
                            color = OlympusColors.GoldPrimary,
                        )
                        Text(
                            text = "${active.providerType.displayName} • ${active.username}",
                            style = MaterialTheme.typography.titleLarge,
                            color = OlympusColors.Marble,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val quotaText = if (active.storageTotalBytes > 0L) {
                            "${formatBytes(active.storageUsedBytes)} / ${formatBytes(active.storageTotalBytes)}"
                        } else {
                            if (active.isPremium) {
                                stringResource(R.string.accounts_premium)
                            } else {
                                stringResource(R.string.accounts_free)
                            }
                        }
                        Text(
                            text = quotaText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = OlympusColors.MarbleMuted,
                        )
                    }
                    IconButton(
                        onClick = onManageAccounts,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwitchAccount,
                            contentDescription = stringResource(R.string.accounts_title),
                            tint = OlympusColors.GoldBright,
                        )
                    }
                }
                if (accounts.size > 1) {
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(accounts, key = { it.id }) { acct ->
                            FilterChip(
                                selected = acct.isActive,
                                onClick = { onSwitchAccount(acct.id) },
                                label = { Text("${acct.providerType.badgeCode} • ${acct.username}") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OlympusColors.GoldPrimary.copy(alpha = 0.22f),
                                    selectedLabelColor = OlympusColors.GoldBright,
                                ),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            GreekKeyBorder()
        }
    }
}

@Composable
private fun MiniTransferCard(
    transfer: TransferItem,
    onClick: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = OlympusColors.ObsidianElevated,
        border = BorderStroke(1.dp, OlympusColors.LightningCyan.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = transfer.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = OlympusColors.Marble,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatSpeed(transfer.speedBytesPerSec),
                    style = MaterialTheme.typography.labelMedium,
                    color = OlympusColors.LightningCyan,
                )
            }
            Spacer(Modifier.height(8.dp))
            LightningProgressBar(progress = transfer.progress)
        }
    }
}

@Composable
private fun RecentTorrentCard(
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
            .testTag("torrent_card_${torrent.id}"),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayCircle,
                    contentDescription = null,
                    tint = if (torrent.status == TorrentStatus.CACHED) {
                        OlympusColors.GoldBright
                    } else {
                        OlympusColors.LightningCyan
                    },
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
            AnimatedVisibility(visible = torrent.status != TorrentStatus.CACHED) {
                Column {
                    Spacer(Modifier.height(8.dp))
                    LightningProgressBar(progress = torrent.progress)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddLinkModalSheet(
    initialInput: String,
    accounts: List<Account>,
    activeAccount: Account?,
    defaultAutoDownload: Boolean,
    onDismiss: () -> Unit,
    onSubmitText: (String, String?, Boolean) -> Unit,
    onSubmitTorrentUri: (Uri, String?, Boolean) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var linkText by rememberSaveable { mutableStateOf(initialInput) }
    var selectedAccountId by rememberSaveable { mutableStateOf(activeAccount?.id) }
    var autoDownload by rememberSaveable { mutableStateOf(defaultAutoDownload) }

    val torrentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onSubmitTorrentUri(uri, selectedAccountId, autoDownload)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = OlympusColors.ObsidianSurface,
        contentColor = OlympusColors.Marble,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.add_link_title),
                style = MaterialTheme.typography.headlineMedium,
                color = OlympusColors.GoldBright,
            )

            if (accounts.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(accounts, key = { it.id }) { acct ->
                        FilterChip(
                            selected = acct.id == selectedAccountId,
                            onClick = { selectedAccountId = acct.id },
                            label = { Text("${acct.providerType.displayName} (${acct.username})") },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = linkText,
                onValueChange = { linkText = it },
                label = { Text(stringResource(R.string.add_link_input_label)) },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_link_input"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.add_link_auto_download),
                    style = MaterialTheme.typography.bodyLarge,
                    color = OlympusColors.Marble,
                )
                Switch(
                    checked = autoDownload,
                    onCheckedChange = { autoDownload = it },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        torrentPicker.launch(arrayOf("application/x-bittorrent", "*/*"))
                    },
                    border = BorderStroke(1.dp, OlympusColors.GoldPrimary),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("pick_torrent_button"),
                ) {
                    Icon(Icons.Rounded.FileUpload, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.add_link_pick_torrent))
                }

                OlympusPrimaryButton(
                    text = stringResource(R.string.add_link_submit),
                    onClick = { onSubmitText(linkText, selectedAccountId, autoDownload) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("submit_link_button"),
                )
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

package com.zeus.feature.transfers

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import com.zeus.core.domain.model.DownloadTelemetrySnapshot
import com.zeus.core.domain.model.TransferItem
import com.zeus.core.domain.model.TransferStatus
import com.zeus.core.ui.R
import com.zeus.core.ui.components.LaurelWreathDivider
import com.zeus.core.ui.components.LightningProgressBar
import com.zeus.core.ui.components.OlympusEmptyView
import com.zeus.core.ui.components.OlympusErrorView
import com.zeus.core.ui.components.OlympusLoadingView
import com.zeus.core.ui.components.OlympusStarfieldBackground
import com.zeus.core.ui.components.SparklineChart
import com.zeus.core.ui.format.formatBytes
import com.zeus.core.ui.format.formatSpeed
import com.zeus.core.ui.theme.OlympusColors

@Composable
fun TransfersScreen(
    modifier: Modifier = Modifier,
    viewModel: TransfersViewModel = hiltViewModel(),
) {
    val items = viewModel.pagedTransfers.collectAsLazyPagingItems()
    val snapshot by viewModel.liveSnapshot.collectAsStateWithLifecycle()

    OlympusStarfieldBackground(modifier = modifier) {
        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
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
                        text = stringResource(R.string.transfers_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = OlympusColors.GoldBright,
                    )
                    TextButton(
                        onClick = viewModel::clearCompleted,
                        modifier = Modifier.testTag("clear_completed_transfers_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CleaningServices,
                            contentDescription = null,
                            tint = OlympusColors.GoldPrimary,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.transfers_clear_completed),
                            color = OlympusColors.GoldBright,
                        )
                    }
                }

                if (snapshot.isNetworkPaused || snapshot.isDataSaverActive) {
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = OlympusColors.CrimsonSoft.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, OlympusColors.Crimson),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = OlympusColors.GoldBright)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (snapshot.isDataSaverActive) {
                                    stringResource(R.string.transfers_data_saver)
                                } else {
                                    stringResource(R.string.transfers_network_paused)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = OlympusColors.Marble,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                LaurelWreathDivider()
                Spacer(Modifier.height(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    when (val refreshState = items.loadState.refresh) {
                        is LoadState.Loading -> OlympusLoadingView(stringResource(R.string.loading_default))
                        is LoadState.Error -> OlympusErrorView(
                            message = refreshState.error.message ?: "Transfer load error",
                            onRetry = { items.retry() },
                        )

                        is LoadState.NotLoading -> {
                            if (items.itemCount == 0) {
                                OlympusEmptyView(
                                    title = stringResource(R.string.transfers_empty_title),
                                    subtitle = stringResource(R.string.transfers_empty_desc),
                                )
                            } else {
                                LazyColumn(
                                    contentPadding = PaddingValues(bottom = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(
                                        count = items.itemCount,
                                        key = items.itemKey { it.id },
                                        contentType = items.itemContentType { "transfer" },
                                    ) { idx ->
                                        val transfer = items[idx]
                                        if (transfer != null) {
                                            val curBps = snapshot.perTransferCurrentBps[transfer.id] ?: transfer.speedBytesPerSec
                                            val avgBps = snapshot.perTransferMovingAvgBps[transfer.id] ?: transfer.movingAvgSpeedBps
                                            TransferRowCard(
                                                item = transfer,
                                                currentSpeedBps = curBps,
                                                movingAvgSpeedBps = avgBps,
                                                onPause = { viewModel.pause(transfer.id) },
                                                onResume = { viewModel.resume(transfer.id) },
                                                onCancel = { viewModel.cancel(transfer.id) },
                                                onRetry = { viewModel.retry(transfer.id) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                GlobalSpeedFooter(snapshot = snapshot)
            }
        }
    }
}

@Composable
private fun GlobalSpeedFooter(snapshot: DownloadTelemetrySnapshot) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = OlympusColors.ObsidianSurface,
        border = BorderStroke(1.dp, OlympusColors.GoldPrimary.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("transfers_speed_footer"),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.transfers_live_speed),
                        style = MaterialTheme.typography.labelSmall,
                        color = OlympusColors.MarbleMuted,
                    )
                    Text(
                        text = formatSpeed(snapshot.totalSpeedBps),
                        style = MaterialTheme.typography.titleMedium,
                        color = OlympusColors.LightningCyan,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = stringResource(R.string.transfers_session_total),
                        style = MaterialTheme.typography.labelSmall,
                        color = OlympusColors.MarbleMuted,
                    )
                    Text(
                        text = "${formatBytes(snapshot.sessionDownloadedBytes)} • ${snapshot.activeSocketCount} sockets",
                        style = MaterialTheme.typography.titleSmall,
                        color = OlympusColors.GoldBright,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            SparklineChart(samplesBps = snapshot.sparklineBps)
        }
    }
}

@Composable
private fun TransferRowCard(
    item: TransferItem,
    currentSpeedBps: Long,
    movingAvgSpeedBps: Long,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = OlympusColors.ObsidianSurface,
        border = BorderStroke(
            width = 1.dp,
            color = when (item.status) {
                TransferStatus.FAILED -> OlympusColors.Crimson
                TransferStatus.RUNNING -> OlympusColors.LightningCyan.copy(alpha = 0.6f)
                TransferStatus.COMPLETED -> OlympusColors.EmeraldCached.copy(alpha = 0.5f)
                else -> OlympusColors.ObsidianBorder
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("transfer_card_${item.id}"),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = OlympusColors.Marble,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (item.isAutoDownloaded) {
                            Spacer(Modifier.width(6.dp))
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = OlympusColors.GoldPrimary.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, OlympusColors.GoldPrimary),
                            ) {
                                Text(
                                    text = stringResource(R.string.transfers_auto_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OlympusColors.GoldBright,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }
                    val meta = buildString {
                        append(item.providerType.displayName)
                        append(" • ")
                        append(item.status.name)
                        if (item.totalBytes > 0L) {
                            append(" • ")
                            append("${formatBytes(item.downloadedBytes)} / ${formatBytes(item.totalBytes)}")
                        }
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodyMedium,
                        color = OlympusColors.MarbleMuted,
                    )
                    if (item.status == TransferStatus.RUNNING) {
                        Text(
                            text = "Now: ${formatSpeed(currentSpeedBps)} • 10s avg: ${formatSpeed(movingAvgSpeedBps)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = OlympusColors.LightningCyan,
                        )
                    }
                    if (!item.errorMessage.isNullOrBlank()) {
                        Text(
                            text = item.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = OlympusColors.Crimson,
                        )
                    }
                }

                when (item.status) {
                    TransferStatus.RUNNING, TransferStatus.PENDING -> {
                        IconButton(onClick = onPause, modifier = Modifier.size(48.dp)) {
                            Icon(
                                Icons.Rounded.Pause,
                                contentDescription = stringResource(R.string.action_pause),
                                tint = OlympusColors.GoldBright,
                            )
                        }
                        IconButton(onClick = onCancel, modifier = Modifier.size(48.dp)) {
                            Icon(
                                Icons.Rounded.Cancel,
                                contentDescription = stringResource(R.string.action_cancel),
                                tint = OlympusColors.Crimson,
                            )
                        }
                    }

                    TransferStatus.PAUSED -> {
                        IconButton(onClick = onResume, modifier = Modifier.size(48.dp)) {
                            Icon(
                                Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.action_resume),
                                tint = OlympusColors.LightningCyan,
                            )
                        }
                        IconButton(onClick = onCancel, modifier = Modifier.size(48.dp)) {
                            Icon(
                                Icons.Rounded.Cancel,
                                contentDescription = stringResource(R.string.action_cancel),
                                tint = OlympusColors.Crimson,
                            )
                        }
                    }

                    TransferStatus.FAILED -> {
                        IconButton(onClick = onRetry, modifier = Modifier.size(48.dp)) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.action_retry),
                                tint = OlympusColors.GoldBright,
                            )
                        }
                    }

                    TransferStatus.COMPLETED, TransferStatus.CANCELLED -> Unit
                }
            }

            if (item.status == TransferStatus.RUNNING || item.status == TransferStatus.PAUSED) {
                Spacer(Modifier.height(10.dp))
                LightningProgressBar(
                    progress = item.progress,
                    indeterminate = item.totalBytes <= 0L && item.status == TransferStatus.RUNNING,
                )
            }
        }
    }
}

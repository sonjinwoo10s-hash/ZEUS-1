package com.zeus.feature.settings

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zeus.core.domain.model.DuplicateFileGroup
import com.zeus.core.ui.R
import com.zeus.core.ui.components.GreekKeyBorder
import com.zeus.core.ui.components.LaurelWreathDivider
import com.zeus.core.ui.components.OlympusEmptyView
import com.zeus.core.ui.components.OlympusPrimaryButton
import com.zeus.core.ui.components.OlympusStarfieldBackground
import com.zeus.core.ui.components.ZeusBrandEmblem
import com.zeus.core.ui.format.formatBytes
import com.zeus.core.ui.format.formatDuration
import com.zeus.core.ui.format.formatSpeed
import com.zeus.core.ui.theme.OlympusColors

@Composable
fun DiagnosticsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val sessions by viewModel.telemetryHistory.collectAsStateWithLifecycle()

    OlympusStarfieldBackground(modifier = modifier) {
        Scaffold(containerColor = Color.Transparent) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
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
                        text = stringResource(R.string.settings_diagnostics),
                        style = MaterialTheme.typography.headlineSmall,
                        color = OlympusColors.GoldBright,
                    )
                }

                Spacer(Modifier.height(10.dp))
                if (sessions.isEmpty()) {
                    OlympusEmptyView(
                        title = "No Telemetry Recorded Yet",
                        subtitle = "Local-only telemetry from your last 100 completed downloads will appear here.",
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(sessions, key = { it.id }) { s ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = OlympusColors.ObsidianSurface,
                                border = BorderStroke(1.dp, OlympusColors.ObsidianBorder),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(
                                        text = s.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = OlympusColors.Marble,
                                    )
                                    Text(
                                        text = "${s.providerType.displayName} • ${formatBytes(s.fileSizeBytes)} • Avg ${formatSpeed(s.avgSpeedBytesPerSec)} • ${s.connectionsUsed} conns • ${formatDuration(s.durationMs)}",
                                        style = MaterialTheme.typography.bodySmall,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuplicateFinderSheet(
    groups: List<DuplicateFileGroup>,
    onDeleteNonRecommended: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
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
            Text(
                text = stringResource(R.string.settings_find_duplicates),
                style = MaterialTheme.typography.titleLarge,
                color = OlympusColors.GoldBright,
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(groups, key = { it.groupKey }) { group ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = OlympusColors.ObsidianElevated,
                        border = BorderStroke(1.dp, OlympusColors.ObsidianBorder),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(group.displayTitle, color = OlympusColors.GoldBright, style = MaterialTheme.typography.titleSmall)
                            group.entries.forEach { entry ->
                                val tag = if (entry.keepRecommended) "KEEP" else "DUPLICATE"
                                val color = if (entry.keepRecommended) OlympusColors.EmeraldCached else OlympusColors.Crimson
                                Text(
                                    text = "[$tag] ${entry.quality ?: "Unknown"} • ${formatBytes(entry.sizeBytes)} • ${entry.source}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = color,
                                )
                            }
                        }
                    }
                }
            }
            OlympusPrimaryButton(
                text = "Delete Non-Recommended Duplicates",
                onClick = { onDeleteNonRecommended(groups.map { it.groupKey }) },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
fun AboutScreen(
    versionName: String,
    versionCode: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OlympusStarfieldBackground(modifier = modifier) {
        Scaffold(containerColor = Color.Transparent) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_cancel),
                            tint = OlympusColors.GoldBright,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.about_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = OlympusColors.GoldBright,
                    )
                }

                Spacer(Modifier.height(24.dp))
                ZeusBrandEmblem(size = 112.dp, animateGlow = true)
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.displayMedium,
                    color = OlympusColors.GoldBright,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.about_tagline),
                    style = MaterialTheme.typography.bodyLarge,
                    color = OlympusColors.MarbleMuted,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = OlympusColors.ObsidianSurface,
                    border = BorderStroke(1.dp, OlympusColors.GoldPrimary.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GreekKeyBorder()
                        Text(
                            text = "v$versionName ($versionCode)",
                            style = MaterialTheme.typography.titleLarge,
                            color = OlympusColors.LightningCyan,
                        )
                        Text(
                            text = stringResource(R.string.about_license),
                            style = MaterialTheme.typography.bodyMedium,
                            color = OlympusColors.MarbleMuted,
                            textAlign = TextAlign.Center,
                        )
                        LaurelWreathDivider()
                        Text(
                            text = "TorBox • Real-Debrid • AllDebrid • Premiumize • Debrid-Link • Offcloud",
                            style = MaterialTheme.typography.labelLarge,
                            color = OlympusColors.GoldBright,
                            textAlign = TextAlign.Center,
                        )
                        GreekKeyBorder()
                    }
                }
            }
        }
    }
}

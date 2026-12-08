package com.zeus.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zeus.core.domain.model.AppLanguage
import com.zeus.core.domain.model.DefaultPlayerMode
import com.zeus.core.domain.model.PreferredQuality
import com.zeus.core.ui.R
import com.zeus.core.ui.components.LaurelWreathDivider
import com.zeus.core.ui.components.OlympusPrimaryButton
import com.zeus.core.ui.components.OlympusStarfieldBackground
import com.zeus.core.ui.theme.OlympusColors
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    onOpenAbout: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenAccounts: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val duplicates by viewModel.duplicateGroups.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var newFeedDraft by remember { mutableStateOf("") }
    var tmdbDraft by remember(settings.tmdbApiKey) { mutableStateOf(settings.tmdbApiKey) }
    var audioLangDraft by remember(settings.preferredAudioLanguage) { mutableStateOf(settings.preferredAudioLanguage) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> if (uri != null) viewModel.exportToUri(uri) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.importFromUri(uri) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    OlympusStarfieldBackground(modifier = modifier) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "title") {
                    Column {
                        Text(
                            text = stringResource(R.string.settings_title),
                            style = MaterialTheme.typography.headlineLarge,
                            color = OlympusColors.GoldBright,
                        )
                        Spacer(Modifier.height(8.dp))
                        LaurelWreathDivider()
                    }
                }

                item(key = "accounts_link") {
                    SettingsNavRow(
                        icon = Icons.Rounded.AccountCircle,
                        label = stringResource(R.string.accounts_title),
                        tint = OlympusColors.GoldBright,
                        onClick = onOpenAccounts,
                        testTag = "settings_open_accounts_button",
                    )
                }

                item(key = "sec_dl") {
                    SectionLabel(stringResource(R.string.settings_section_downloads))
                }

                item(key = "max_files_slider") {
                    SliderSettingCard(
                        label = stringResource(R.string.settings_concurrency),
                        valueText = "${settings.maxConcurrentDownloads} files",
                        value = settings.maxConcurrentDownloads.toFloat(),
                        valueRange = 1f..5f,
                        steps = 3,
                        onValueChange = { viewModel.setMaxConcurrent(it.roundToInt()) },
                    )
                }

                item(key = "conn_per_file_slider") {
                    SliderSettingCard(
                        label = stringResource(R.string.settings_connections_per_file),
                        valueText = "${settings.connectionsPerFile} streams (cap ${(settings.maxConcurrentDownloads * settings.connectionsPerFile).coerceAtMost(40)}/40)",
                        value = settings.connectionsPerFile.toFloat(),
                        valueRange = 1f..8f,
                        steps = 6,
                        onValueChange = { viewModel.setConnectionsPerFile(it.roundToInt()) },
                    )
                }

                item(key = "wifi") {
                    SettingSwitchRow(
                        label = stringResource(R.string.settings_wifi_only),
                        checked = settings.wifiOnlyDownloads,
                        onCheckedChange = viewModel::setWifiOnly,
                        testTag = "setting_wifi_only",
                    )
                }

                item(key = "battery") {
                    SettingSwitchRow(
                        label = stringResource(R.string.settings_battery_not_low),
                        checked = settings.batteryNotLowRequired,
                        onCheckedChange = viewModel::setBatteryNotLow,
                        testTag = "setting_battery_not_low",
                    )
                }

                item(key = "autodl") {
                    SettingSwitchRow(
                        label = stringResource(R.string.settings_auto_download),
                        checked = settings.autoDownloadOnCached,
                        onCheckedChange = viewModel::setAutoDownload,
                        testTag = "setting_auto_download",
                    )
                }

                item(key = "notif") {
                    SettingSwitchRow(
                        label = stringResource(R.string.settings_notifications),
                        checked = settings.notificationsEnabled,
                        onCheckedChange = viewModel::setNotifications,
                        testTag = "setting_notifications",
                    )
                }

                item(key = "sec_auto") {
                    SectionLabel(stringResource(R.string.settings_section_automation))
                }

                item(key = "tmdb_key") {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = OlympusColors.ObsidianSurface,
                        border = BorderStroke(1.dp, OlympusColors.ObsidianBorder),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = tmdbDraft,
                                onValueChange = { tmdbDraft = it },
                                label = { Text("TMDB API Key (optional)") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.setTmdbApiKey(tmdbDraft) },
                                    border = BorderStroke(1.dp, OlympusColors.GoldPrimary),
                                ) {
                                    Text(stringResource(R.string.action_save))
                                }
                            }
                        }
                    }
                }

                item(key = "rss_feeds") {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = OlympusColors.ObsidianSurface,
                        border = BorderStroke(1.dp, OlympusColors.ObsidianBorder),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Preferred Quality", color = OlympusColors.Marble, style = MaterialTheme.typography.bodyLarge)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(PreferredQuality.entries, key = { it.name }) { q ->
                                    FilterChip(
                                        selected = settings.preferredQuality == q,
                                        onClick = { viewModel.setPreferredQuality(q) },
                                        label = { Text(q.label) },
                                    )
                                }
                            }
                            Text("Check Interval", color = OlympusColors.Marble, style = MaterialTheme.typography.bodyLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(15, 30, 60).forEach { mins ->
                                    FilterChip(
                                        selected = settings.rssCheckIntervalMinutes == mins,
                                        onClick = { viewModel.setRssIntervalMinutes(mins) },
                                        label = { Text("${mins}m") },
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = newFeedDraft,
                                    onValueChange = { newFeedDraft = it },
                                    label = { Text("RSS Feed URL") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                IconButton(
                                    onClick = {
                                        viewModel.addRssFeed(newFeedDraft)
                                        newFeedDraft = ""
                                    },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Add RSS feed", tint = OlympusColors.GoldBright)
                                }
                            }
                            settings.rssFeeds.forEach { feed ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = feed,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = OlympusColors.MarbleMuted,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = { viewModel.removeRssFeed(feed) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = OlympusColors.Crimson)
                                    }
                                }
                            }
                            OlympusPrimaryButton(
                                text = "Run RSS Automation Check Now",
                                onClick = viewModel::runRssNow,
                                leadingIcon = { Icon(Icons.Rounded.RssFeed, null) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                item(key = "sec_player") {
                    SectionLabel(stringResource(R.string.settings_section_player))
                }

                item(key = "resume") {
                    SettingSwitchRow(
                        label = stringResource(R.string.settings_resume_playback),
                        checked = settings.resumePlaybackEnabled,
                        onCheckedChange = viewModel::setResumePlayback,
                        testTag = "setting_resume_playback",
                    )
                }

                item(key = "autoplay_next") {
                    SettingSwitchRow(
                        label = stringResource(R.string.settings_autoplay_next),
                        checked = settings.autoPlayNextEpisode,
                        onCheckedChange = viewModel::setAutoPlayNext,
                        testTag = "setting_autoplay_next",
                    )
                }

                item(key = "player_mode") {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = OlympusColors.ObsidianSurface,
                        border = BorderStroke(1.dp, OlympusColors.ObsidianBorder),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Default Player", color = OlympusColors.Marble, style = MaterialTheme.typography.bodyLarge)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(DefaultPlayerMode.entries, key = { it.name }) { mode ->
                                    FilterChip(
                                        selected = settings.defaultPlayerMode == mode,
                                        onClick = { viewModel.setDefaultPlayerMode(mode) },
                                        label = {
                                            Text(
                                                when (mode) {
                                                    DefaultPlayerMode.BUILT_IN -> "Built-in"
                                                    DefaultPlayerMode.VLC -> "VLC"
                                                    DefaultPlayerMode.MX_PLAYER -> "MX Player"
                                                    DefaultPlayerMode.SYSTEM_CHOOSER -> "Chooser"
                                                },
                                            )
                                        },
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = audioLangDraft,
                                    onValueChange = { audioLangDraft = it },
                                    label = { Text("Preferred Audio Language (e.g. en, ar, ja)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                OutlinedButton(onClick = { viewModel.setPreferredAudioLang(audioLangDraft) }) {
                                    Text(stringResource(R.string.action_save))
                                }
                            }
                        }
                    }
                }

                item(key = "sec_library") {
                    SectionLabel(stringResource(R.string.settings_section_library))
                }

                item(key = "find_duplicates") {
                    SettingsNavRow(
                        icon = Icons.Rounded.CleaningServices,
                        label = stringResource(R.string.settings_find_duplicates),
                        tint = OlympusColors.GoldBright,
                        onClick = viewModel::scanDuplicates,
                        testTag = "settings_find_duplicates_button",
                    )
                }

                item(key = "bulk_recheck") {
                    SettingsNavRow(
                        icon = Icons.Rounded.Refresh,
                        label = stringResource(R.string.settings_bulk_recheck),
                        tint = OlympusColors.LightningCyan,
                        onClick = viewModel::bulkRecheckUnavailable,
                        testTag = "settings_bulk_recheck_button",
                    )
                }

                item(key = "diagnostics") {
                    SettingsNavRow(
                        icon = Icons.Rounded.Analytics,
                        label = stringResource(R.string.settings_diagnostics),
                        tint = OlympusColors.LightningCyan,
                        onClick = onOpenDiagnostics,
                        testTag = "settings_open_diagnostics_button",
                    )
                }

                item(key = "language") {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = OlympusColors.ObsidianSurface,
                        border = BorderStroke(1.dp, OlympusColors.ObsidianBorder),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = stringResource(R.string.settings_language),
                                style = MaterialTheme.typography.bodyLarge,
                                color = OlympusColors.Marble,
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AppLanguage.entries.forEach { lang ->
                                    FilterChip(
                                        selected = settings.language == lang,
                                        onClick = { viewModel.setLanguage(lang) },
                                        label = {
                                            Text(
                                                when (lang) {
                                                    AppLanguage.SYSTEM -> "System"
                                                    AppLanguage.ENGLISH -> "English"
                                                    AppLanguage.ARABIC -> "العربية"
                                                },
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "json_io") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { exportLauncher.launch("zeus-settings.json") },
                            border = BorderStroke(1.dp, OlympusColors.GoldPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("export_settings_button"),
                        ) {
                            Icon(Icons.Rounded.Upload, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.settings_export_json))
                        }
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("application/json")) },
                            border = BorderStroke(1.dp, OlympusColors.LightningCyan),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("import_settings_button"),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.settings_import_json))
                        }
                    }
                }

                item(key = "about") {
                    SettingsNavRow(
                        icon = Icons.Rounded.Info,
                        label = stringResource(R.string.settings_about),
                        tint = OlympusColors.GoldBright,
                        onClick = onOpenAbout,
                        testTag = "open_about_button",
                    )
                }
            }
        }
    }

    if (duplicates.isNotEmpty()) {
        DuplicateFinderSheet(
            groups = duplicates,
            onDeleteNonRecommended = { viewModel.deleteNonRecommendedDuplicates(it) },
            onDismiss = viewModel::clearDuplicates,
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = OlympusColors.GoldBright,
        modifier = Modifier.padding(top = 6.dp),
    )
}

@Composable
private fun SliderSettingCard(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = OlympusColors.ObsidianSurface,
        border = BorderStroke(1.dp, OlympusColors.ObsidianBorder),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(label, style = MaterialTheme.typography.bodyLarge, color = OlympusColors.Marble)
                Text(valueText, style = MaterialTheme.typography.labelLarge, color = OlympusColors.LightningCyan)
            }
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange,
                steps = steps,
                colors = SliderDefaults.colors(
                    thumbColor = OlympusColors.GoldBright,
                    activeTrackColor = OlympusColors.GoldPrimary,
                ),
            )
        }
    }
}

@Composable
private fun SettingsNavRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = OlympusColors.ObsidianSurface,
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint)
            Spacer(Modifier.width(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = OlympusColors.Marble,
            )
        }
    }
}

@Composable
private fun SettingSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = OlympusColors.ObsidianSurface,
        border = BorderStroke(1.dp, OlympusColors.ObsidianBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = OlympusColors.Marble,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.testTag(testTag),
            )
        }
    }
}

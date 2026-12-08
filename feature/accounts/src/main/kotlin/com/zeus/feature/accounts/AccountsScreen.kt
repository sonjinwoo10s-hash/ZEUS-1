package com.zeus.feature.accounts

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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zeus.core.domain.model.Account
import com.zeus.core.domain.model.DebridProviderType
import com.zeus.core.domain.model.UiState
import com.zeus.core.ui.R
import com.zeus.core.ui.components.LaurelWreathDivider
import com.zeus.core.ui.components.OlympusEmptyView
import com.zeus.core.ui.components.OlympusErrorView
import com.zeus.core.ui.components.OlympusLoadingView
import com.zeus.core.ui.components.OlympusPrimaryButton
import com.zeus.core.ui.components.OlympusStarfieldBackground
import com.zeus.core.ui.format.formatBytes
import com.zeus.core.ui.theme.OlympusColors

@Composable
fun AccountsScreen(
    modifier: Modifier = Modifier,
    viewModel: AccountsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showConnectDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg -> snackbarHostState.showSnackbar(msg) }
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.accounts_title),
                            style = MaterialTheme.typography.headlineLarge,
                            color = OlympusColors.GoldBright,
                        )
                        Text(
                            text = stringResource(R.string.accounts_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = OlympusColors.MarbleMuted,
                        )
                    }
                    IconButton(
                        onClick = viewModel::refreshActive,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.action_retry),
                            tint = OlympusColors.GoldBright,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OlympusPrimaryButton(
                        text = stringResource(R.string.accounts_add_button),
                        onClick = { showConnectDialog = true },
                        leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("connect_provider_button"),
                    )
                    OutlinedButton(
                        onClick = viewModel::activateSandbox,
                        border = BorderStroke(1.dp, OlympusColors.LightningCyan),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("activate_sandbox_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.accounts_sandbox_button),
                            color = OlympusColors.LightningCyan,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                LaurelWreathDivider()
                Spacer(Modifier.height(12.dp))

                when (val state = uiState) {
                    UiState.Loading -> OlympusLoadingView(stringResource(R.string.loading_default))
                    is UiState.Error -> OlympusErrorView(state.message, onRetry = viewModel::refreshActive)
                    is UiState.Empty -> OlympusEmptyView(
                        title = stringResource(R.string.accounts_empty_title),
                        subtitle = stringResource(R.string.accounts_empty_desc),
                        actionLabel = stringResource(R.string.accounts_sandbox_button),
                        onAction = viewModel::activateSandbox,
                    )

                    is UiState.Success -> {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(
                                items = state.data.accounts,
                                key = { it.id },
                                contentType = { "account_card" },
                            ) { account ->
                                AccountCard(
                                    account = account,
                                    onSelect = { viewModel.switchAccount(account.id) },
                                    onRemove = { viewModel.removeAccount(account.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConnectDialog) {
        ConnectProviderDialog(
            onDismiss = { showConnectDialog = false },
            onConnect = { provider, apiKey, label ->
                showConnectDialog = false
                viewModel.connectProvider(provider, apiKey, label)
            },
        )
    }
}

@Composable
private fun AccountCard(
    account: Account,
    onSelect: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = OlympusColors.ObsidianSurface,
        border = BorderStroke(
            width = if (account.isActive) 1.5.dp else 1.dp,
            color = if (account.isActive) OlympusColors.GoldBright else OlympusColors.ObsidianBorder,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("account_card_${account.id}"),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = OlympusColors.ObsidianElevated,
                modifier = Modifier.size(46.dp),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = account.providerType.badgeCode,
                        style = MaterialTheme.typography.titleMedium,
                        color = OlympusColors.GoldBright,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = account.username,
                        style = MaterialTheme.typography.titleMedium,
                        color = OlympusColors.Marble,
                    )
                    if (account.isActive) {
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = stringResource(R.string.accounts_active_badge),
                            tint = OlympusColors.GoldBright,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Text(
                    text = "${account.providerType.displayName} • ${
                        if (account.isPremium) stringResource(R.string.accounts_premium)
                        else stringResource(R.string.accounts_free)
                    }",
                    style = MaterialTheme.typography.bodyMedium,
                    color = OlympusColors.MarbleMuted,
                )
                if (account.storageTotalBytes > 0L) {
                    Text(
                        text = "${formatBytes(account.storageUsedBytes)} / ${formatBytes(account.storageTotalBytes)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = OlympusColors.LightningCyan,
                    )
                }
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.action_cancel),
                    tint = OlympusColors.Crimson,
                )
            }
        }
    }
}

@Composable
private fun ConnectProviderDialog(
    onDismiss: () -> Unit,
    onConnect: (DebridProviderType, String, String) -> Unit,
) {
    val providers = remember {
        DebridProviderType.entries.filter { it != DebridProviderType.MOCK }
    }
    var selected by remember { mutableStateOf(DebridProviderType.TORBOX) }
    var apiKey by rememberSaveable { mutableStateOf("") }
    var label by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OlympusColors.ObsidianSurface,
        title = {
            Text(
                text = stringResource(R.string.accounts_add_button),
                style = MaterialTheme.typography.headlineMedium,
                color = OlympusColors.GoldBright,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(providers, key = { it.name }) { type ->
                        FilterChip(
                            selected = selected == type,
                            onClick = { selected = type },
                            label = { Text(type.displayName) },
                        )
                    }
                }
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text(stringResource(R.string.accounts_api_key_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("provider_api_key_input"),
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(stringResource(R.string.accounts_label_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConnect(selected, apiKey, label) },
                modifier = Modifier.testTag("confirm_connect_provider_button"),
            ) {
                Text(stringResource(R.string.action_save), color = OlympusColors.GoldBright)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = OlympusColors.MarbleMuted)
            }
        },
    )
}

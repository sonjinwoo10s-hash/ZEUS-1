package com.zeus.feature.settings

import android.content.Context
import android.net.Uri
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zeus.core.domain.model.AppLanguage
import com.zeus.core.domain.model.DefaultPlayerMode
import com.zeus.core.domain.model.DownloadSessionTelemetry
import com.zeus.core.domain.model.DuplicateFileGroup
import com.zeus.core.domain.model.PreferredQuality
import com.zeus.core.domain.model.ZeusSettings
import com.zeus.core.domain.repository.DebridRepository
import com.zeus.core.domain.repository.RssAutomationRepository
import com.zeus.core.domain.repository.SettingsRepository
import com.zeus.core.domain.repository.TransferRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val transferRepository: TransferRepository,
    private val debridRepository: DebridRepository,
    private val rssAutomationRepository: RssAutomationRepository,
) : ViewModel() {

    val settings: StateFlow<ZeusSettings> = settingsRepository.settings
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = ZeusSettings(),
        )

    val telemetryHistory: StateFlow<List<DownloadSessionTelemetry>> =
        transferRepository.observeSessionTelemetry()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _duplicateGroups = MutableStateFlow<List<DuplicateFileGroup>>(emptyList())
    val duplicateGroups: StateFlow<List<DuplicateFileGroup>> = _duplicateGroups.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    fun setWifiOnly(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.update { it.copy(wifiOnlyDownloads = enabled) } }
    }

    fun setBatteryNotLow(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.update { it.copy(batteryNotLowRequired = enabled) } }
    }

    fun setAutoDownload(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.update { it.copy(autoDownloadOnCached = enabled) } }
    }

    fun setNotifications(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.update { it.copy(notificationsEnabled = enabled) } }
    }

    fun setResumePlayback(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.update { it.copy(resumePlaybackEnabled = enabled) } }
    }

    fun setAutoPlayNext(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.update { it.copy(autoPlayNextEpisode = enabled) } }
    }

    fun setMaxConcurrent(count: Int) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(maxConcurrentDownloads = count.coerceIn(1, 5)) }
        }
    }

    fun setConnectionsPerFile(count: Int) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(connectionsPerFile = count.coerceIn(1, 8)) }
        }
    }

    fun setDefaultPlayerMode(mode: DefaultPlayerMode) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(defaultPlayerMode = mode) }
        }
    }

    fun setPreferredAudioLang(lang: String) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(preferredAudioLanguage = lang.trim().lowercase()) }
        }
    }

    fun setPreferredQuality(quality: PreferredQuality) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(preferredQuality = quality) }
        }
    }

    fun setTmdbApiKey(key: String) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(tmdbApiKey = key.trim()) }
        }
    }

    fun addRssFeed(url: String) {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            settingsRepository.update { current ->
                if (trimmed in current.rssFeeds) current else current.copy(rssFeeds = current.rssFeeds + trimmed)
            }
        }
    }

    fun removeRssFeed(url: String) {
        viewModelScope.launch {
            settingsRepository.update { current ->
                current.copy(rssFeeds = current.rssFeeds.filterNot { it == url })
            }
        }
    }

    fun setRssIntervalMinutes(minutes: Int) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(rssCheckIntervalMinutes = minutes.coerceIn(15, 240)) }
        }
    }

    fun runRssNow() {
        viewModelScope.launch {
            _isBusy.value = true
            rssAutomationRepository.runRssCheck()
                .onSuccess { count -> _messages.tryEmit("RSS check finished: $count auto-downloads queued") }
                .onFailure { _messages.tryEmit(it.message ?: "RSS check failed") }
            _isBusy.value = false
        }
    }

    fun scanDuplicates() {
        viewModelScope.launch {
            _isBusy.value = true
            val groups = debridRepository.findDuplicateGroups()
            _duplicateGroups.value = groups
            if (groups.isEmpty()) {
                _messages.tryEmit("No duplicate releases found in your library")
            }
            _isBusy.value = false
        }
    }

    fun clearDuplicates() {
        _duplicateGroups.value = emptyList()
    }

    fun deleteNonRecommendedDuplicates(groupKeys: List<String>) {
        val targets = _duplicateGroups.value
            .filter { it.groupKey in groupKeys }
            .flatMap { grp -> grp.entries.filter { !it.keepRecommended }.map { it.id } }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            debridRepository.deleteDuplicateFiles(targets)
            _messages.tryEmit("Deleted ${targets.size} duplicate entries")
            _duplicateGroups.value = debridRepository.findDuplicateGroups()
        }
    }

    fun bulkRecheckUnavailable() {
        viewModelScope.launch {
            _isBusy.value = true
            val summary = debridRepository.bulkRecheckUnavailable()
            _messages.tryEmit("Recheck complete: ${summary.recoveredCount} recovered, ${summary.unavailableCount} unavailable")
            _isBusy.value = false
        }
    }

    fun setLanguage(lang: AppLanguage) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(language = lang) }
            val localeList = if (lang.tag.isBlank()) {
                LocaleListCompat.getEmptyLocaleList()
            } else {
                LocaleListCompat.forLanguageTags(lang.tag)
            }
            AppCompatDelegate.setApplicationLocales(localeList)
        }
    }

    fun exportToUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val json = settingsRepository.exportJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                }
            }.onSuccess {
                _messages.tryEmit("Settings exported to JSON")
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Export failed")
            }
        }
    }

    fun importFromUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        input.readBytes().toString(Charsets.UTF_8)
                    }.orEmpty()
                }
                settingsRepository.importJson(raw).getOrThrow()
            }.onSuccess {
                _messages.tryEmit("Settings imported successfully")
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Invalid JSON settings file")
            }
        }
    }
}

package com.zeus.feature.accounts

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zeus.core.domain.model.Account
import com.zeus.core.domain.model.Credentials
import com.zeus.core.domain.model.DebridProviderType
import com.zeus.core.domain.model.UiState
import com.zeus.core.domain.repository.AccountRepository
import com.zeus.core.domain.repository.DebridRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class AccountsUiData(
    val accounts: List<Account>,
    val isBusy: Boolean = false,
)

@HiltViewModel
class AccountsViewModel @Inject constructor(
    private val accountRepository: AccountRepository,
    private val debridRepository: DebridRepository,
) : ViewModel() {

    private val isBusy = MutableStateFlow(false)
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    val uiState: StateFlow<UiState<AccountsUiData>> = combine(
        accountRepository.observeAccounts(),
        isBusy,
    ) { list, busy ->
        if (list.isEmpty() && !busy) {
            UiState.Empty("accounts")
        } else {
            UiState.Success(AccountsUiData(accounts = list, isBusy = busy))
        }
    }.catch { err ->
        emit(UiState.Error(err.message ?: "Unable to load accounts", err))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UiState.Loading,
    )

    fun connectProvider(providerType: DebridProviderType, apiKey: String, label: String) {
        if (apiKey.isBlank() && providerType != DebridProviderType.MOCK) {
            _messages.tryEmit("API key cannot be empty")
            return
        }
        viewModelScope.launch {
            isBusy.value = true
            accountRepository.addOrUpdateAccount(
                Credentials(providerType = providerType, apiKey = apiKey.trim(), label = label.trim()),
            ).onSuccess { account ->
                debridRepository.syncActiveAccountTorrents()
                _messages.tryEmit("Connected ${account.providerType.displayName}")
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Connection failed")
            }
            isBusy.value = false
        }
    }

    fun activateSandbox() {
        viewModelScope.launch {
            isBusy.value = true
            accountRepository.enableSandboxAccount().onSuccess {
                debridRepository.syncActiveAccountTorrents()
                _messages.tryEmit("Olympus Sandbox activated")
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Failed to activate sandbox")
            }
            isBusy.value = false
        }
    }

    fun switchAccount(accountId: String) {
        viewModelScope.launch {
            accountRepository.switchActiveAccount(accountId).onSuccess {
                debridRepository.syncActiveAccountTorrents()
                _messages.tryEmit("Switched active account")
            }
        }
    }

    fun refreshActive() {
        viewModelScope.launch {
            isBusy.value = true
            accountRepository.refreshActiveAccountInfo().onSuccess {
                _messages.tryEmit("Refreshed ${it.username}")
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Refresh failed")
            }
            isBusy.value = false
        }
    }

    fun removeAccount(accountId: String) {
        viewModelScope.launch {
            accountRepository.removeAccount(accountId)
            _messages.tryEmit("Account removed from Keystore vault")
        }
    }
}

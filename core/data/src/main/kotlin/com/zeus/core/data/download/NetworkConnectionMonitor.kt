package com.zeus.core.data.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.zeus.core.domain.repository.SettingsRepository
import com.zeus.core.domain.repository.TransferRepository
import com.zeus.core.network.config.ZeusOkHttpConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Singleton
class NetworkConnectionMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpConfig: ZeusOkHttpConfig,
    private val speedTracker: DownloadSpeedTracker,
    private val transferRepository: TransferRepository,
    private val settingsRepository: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val autoPausedIds = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var registered = false

    fun start() {
        val cm = connectivityManager ?: return
        if (registered) return
        registered = true

        updateDataSaverState()
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        runCatching {
            cm.registerNetworkCallback(
                request,
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        updateDataSaverState()
                        okHttpConfig.warmUpDebridHosts()
                        handleNetworkRestored()
                    }

                    override fun onCapabilitiesChanged(
                        network: Network,
                        networkCapabilities: NetworkCapabilities,
                    ) {
                        updateDataSaverState()
                    }

                    override fun onLost(network: Network) {
                        if (!hasActiveInternet()) {
                            handleNetworkLost()
                        }
                    }
                },
            )
        }
    }

    fun isDataSaverBlocking(): Boolean {
        val cm = connectivityManager ?: return false
        return cm.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
    }

    private fun updateDataSaverState() {
        speedTracker.setNetworkState(
            isNetworkPaused = !hasActiveInternet(),
            isDataSaverActive = isDataSaverBlocking(),
        )
    }

    private fun hasActiveInternet(): Boolean {
        val cm = connectivityManager ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun handleNetworkLost() {
        speedTracker.setNetworkState(isNetworkPaused = true, isDataSaverActive = isDataSaverBlocking())
        scope.launch {
            val active = transferRepository.observeActiveTransfers().first()
            active.forEach { item ->
                if (item.status == com.zeus.core.domain.model.TransferStatus.RUNNING ||
                    item.status == com.zeus.core.domain.model.TransferStatus.PENDING
                ) {
                    autoPausedIds.add(item.id)
                    transferRepository.pauseTransfer(item.id)
                }
            }
        }
    }

    private fun handleNetworkRestored() {
        speedTracker.setNetworkState(isNetworkPaused = false, isDataSaverActive = isDataSaverBlocking())
        scope.launch {
            val wifiOnly = settingsRepository.settings.first().wifiOnlyDownloads
            val cm = connectivityManager
            val active = cm?.activeNetwork
            val caps = if (active != null) cm.getNetworkCapabilities(active) else null
            val isUnmetered = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
            if (wifiOnly && !isUnmetered) return@launch
            if (isDataSaverBlocking()) return@launch

            val toResume = autoPausedIds.toList()
            autoPausedIds.clear()
            toResume.forEach { id ->
                transferRepository.resumeTransfer(id)
            }
        }
    }
}

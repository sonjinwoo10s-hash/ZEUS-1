package com.zeus.core.network.provider

import com.zeus.core.domain.model.DebridProviderType
import com.zeus.core.domain.provider.DebridProvider
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DebridProviderRegistry @Inject constructor(
    providers: Set<@JvmSuppressWildcards DebridProvider>,
) {
    private val map: Map<DebridProviderType, DebridProvider> =
        providers.associateBy { it.providerType }

    fun get(providerType: DebridProviderType): DebridProvider {
        return map[providerType]
            ?: error("No DebridProvider registered for $providerType")
    }

    fun allTypes(): List<DebridProviderType> =
        DebridProviderType.entries.filter { it != DebridProviderType.MOCK }
}

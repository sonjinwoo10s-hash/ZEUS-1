package com.zeus.core.network.di

import com.zeus.core.domain.provider.DebridProvider
import com.zeus.core.network.config.ZeusOkHttpConfig
import com.zeus.core.network.provider.alldebrid.AllDebridProvider
import com.zeus.core.network.provider.debridlink.DebridLinkProvider
import com.zeus.core.network.provider.mock.MockDebridProvider
import com.zeus.core.network.provider.offcloud.OffcloudProvider
import com.zeus.core.network.provider.premiumize.PremiumizeProvider
import com.zeus.core.network.provider.realdebrid.RealDebridProvider
import com.zeus.core.network.provider.torbox.TorBoxProvider
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(config: ZeusOkHttpConfig): OkHttpClient = config.client
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DebridProviderBindModule {
    @Binds
    @IntoSet
    abstract fun bindTorBox(impl: TorBoxProvider): DebridProvider

    @Binds
    @IntoSet
    abstract fun bindRealDebrid(impl: RealDebridProvider): DebridProvider

    @Binds
    @IntoSet
    abstract fun bindAllDebrid(impl: AllDebridProvider): DebridProvider

    @Binds
    @IntoSet
    abstract fun bindPremiumize(impl: PremiumizeProvider): DebridProvider

    @Binds
    @IntoSet
    abstract fun bindDebridLink(impl: DebridLinkProvider): DebridProvider

    @Binds
    @IntoSet
    abstract fun bindOffcloud(impl: OffcloudProvider): DebridProvider

    @Binds
    @IntoSet
    abstract fun bindMock(impl: MockDebridProvider): DebridProvider
}

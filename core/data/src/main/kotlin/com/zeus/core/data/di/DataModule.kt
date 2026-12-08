package com.zeus.core.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.dataStoreFile
import androidx.room.Room
import com.zeus.core.data.datastore.ZeusSettingsSerializer
import com.zeus.core.data.db.AccountDao
import com.zeus.core.data.db.ContinueWatchingHiddenDao
import com.zeus.core.data.db.DownloadChunkDao
import com.zeus.core.data.db.DownloadTelemetryDao
import com.zeus.core.data.db.EpisodeDao
import com.zeus.core.data.db.EpisodeFileDao
import com.zeus.core.data.db.RssSeriesRuleDao
import com.zeus.core.data.db.SeasonDao
import com.zeus.core.data.db.SeriesDao
import com.zeus.core.data.db.SubtitleOffsetDao
import com.zeus.core.data.db.TmdbCacheDao
import com.zeus.core.data.db.TorrentDao
import com.zeus.core.data.db.TransferDao
import com.zeus.core.data.db.WatchlistDao
import com.zeus.core.data.db.ZeusDatabase
import com.zeus.core.data.repository.AccountRepositoryImpl
import com.zeus.core.data.repository.DebridRepositoryImpl
import com.zeus.core.data.repository.RssAutomationRepositoryImpl
import com.zeus.core.data.repository.SeriesRepositoryImpl
import com.zeus.core.data.repository.SettingsRepositoryImpl
import com.zeus.core.data.repository.TransferRepositoryImpl
import com.zeus.core.domain.model.ZeusSettings
import com.zeus.core.domain.repository.AccountRepository
import com.zeus.core.domain.repository.DebridRepository
import com.zeus.core.domain.repository.RssAutomationRepository
import com.zeus.core.domain.repository.SeriesRepository
import com.zeus.core.domain.repository.SettingsRepository
import com.zeus.core.domain.repository.TransferRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataStorageModule {
    @Provides
    @Singleton
    fun provideZeusDatabase(@ApplicationContext context: Context): ZeusDatabase =
        Room.databaseBuilder(context, ZeusDatabase::class.java, "zeus_olympus.db")
            .addMigrations(ZeusDatabase.MIGRATION_1_2)
            .build()

    @Provides
    fun provideAccountDao(db: ZeusDatabase): AccountDao = db.accountDao()

    @Provides
    fun provideTorrentDao(db: ZeusDatabase): TorrentDao = db.torrentDao()

    @Provides
    fun provideTransferDao(db: ZeusDatabase): TransferDao = db.transferDao()

    @Provides
    fun provideDownloadChunkDao(db: ZeusDatabase): DownloadChunkDao = db.downloadChunkDao()

    @Provides
    fun provideDownloadTelemetryDao(db: ZeusDatabase): DownloadTelemetryDao = db.downloadTelemetryDao()

    @Provides
    fun provideSeriesDao(db: ZeusDatabase): SeriesDao = db.seriesDao()

    @Provides
    fun provideSeasonDao(db: ZeusDatabase): SeasonDao = db.seasonDao()

    @Provides
    fun provideEpisodeDao(db: ZeusDatabase): EpisodeDao = db.episodeDao()

    @Provides
    fun provideEpisodeFileDao(db: ZeusDatabase): EpisodeFileDao = db.episodeFileDao()

    @Provides
    fun provideWatchlistDao(db: ZeusDatabase): WatchlistDao = db.watchlistDao()

    @Provides
    fun provideRssSeriesRuleDao(db: ZeusDatabase): RssSeriesRuleDao = db.rssSeriesRuleDao()

    @Provides
    fun provideTmdbCacheDao(db: ZeusDatabase): TmdbCacheDao = db.tmdbCacheDao()

    @Provides
    fun provideSubtitleOffsetDao(db: ZeusDatabase): SubtitleOffsetDao = db.subtitleOffsetDao()

    @Provides
    fun provideContinueWatchingHiddenDao(db: ZeusDatabase): ContinueWatchingHiddenDao =
        db.continueWatchingHiddenDao()

    @Provides
    @Singleton
    fun provideSettingsDataStore(@ApplicationContext context: Context): DataStore<ZeusSettings> =
        DataStoreFactory.create(
            serializer = ZeusSettingsSerializer,
            produceFile = { context.dataStoreFile("zeus_settings.pb") },
        )
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DataBindModule {
    @Binds
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    @Binds
    abstract fun bindAccountRepository(impl: AccountRepositoryImpl): AccountRepository

    @Binds
    abstract fun bindDebridRepository(impl: DebridRepositoryImpl): DebridRepository

    @Binds
    abstract fun bindTransferRepository(impl: TransferRepositoryImpl): TransferRepository

    @Binds
    abstract fun bindSeriesRepository(impl: SeriesRepositoryImpl): SeriesRepository

    @Binds
    abstract fun bindRssAutomationRepository(impl: RssAutomationRepositoryImpl): RssAutomationRepository
}

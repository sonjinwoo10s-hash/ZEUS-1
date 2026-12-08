package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.ZeusOnboardingScreen
import com.example.ui.ZeusSplashScreen
import com.zeus.core.domain.model.EpisodeContext
import com.zeus.core.domain.model.ZeusSettings
import com.zeus.core.domain.repository.AccountRepository
import com.zeus.core.domain.repository.DebridRepository
import com.zeus.core.domain.repository.SettingsRepository
import com.zeus.core.ui.R as UiR
import com.zeus.core.ui.theme.OlympusColors
import com.zeus.core.ui.theme.ZeusOlympusTheme
import com.zeus.feature.accounts.AccountsScreen
import com.zeus.feature.home.HomeScreen
import com.zeus.feature.library.FileDetailsScreen
import com.zeus.feature.library.LibraryScreen
import com.zeus.feature.player.ZeusPlayerScreen
import com.zeus.feature.series.EpisodeCalendarScreen
import com.zeus.feature.series.SeriesDetailScreen
import com.zeus.feature.series.SeriesGridScreen
import com.zeus.feature.settings.AboutScreen
import com.zeus.feature.settings.DiagnosticsScreen
import com.zeus.feature.settings.SettingsScreen
import com.zeus.feature.transfers.TransfersScreen
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data object SplashRoute

@Serializable
data object OnboardingRoute

@Serializable
data object HomeRoute

@Serializable
data object TransfersRoute

@Serializable
data class LibraryRoute(val query: String? = null)

@Serializable
data object SeriesRoute

@Serializable
data class SeriesDetailRoute(
    val seriesId: String,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
)

@Serializable
data object CalendarRoute

@Serializable
data object AccountsRoute

@Serializable
data object SettingsRoute

@Serializable
data object DiagnosticsRoute

@Serializable
data class FileDetailsRoute(val torrentId: String)

@Serializable
data class PlayerRoute(
    val torrentId: String,
    val streamUrl: String,
    val title: String,
    val resumeMs: Long = 0L,
    val epSeriesId: String? = null,
    val epSeriesTitle: String? = null,
    val epSeason: Int? = null,
    val epNumber: Int? = null,
    val epId: String? = null,
    val epTitle: String? = null,
    val epFileHash: String? = null,
)

@Serializable
data object AboutRoute

private data class TopDestination(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var accountRepository: AccountRepository

    @Inject
    lateinit var debridRepository: DebridRepository

    private var pendingSharedLink by mutableStateOf<String?>(null)
    private var pendingSeriesDeepLink by mutableStateOf<SeriesDetailRoute?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            ZeusOlympusTheme {
                ZeusAppRoot(
                    settingsRepository = settingsRepository,
                    accountRepository = accountRepository,
                    debridRepository = debridRepository,
                    sharedLinkInput = pendingSharedLink,
                    onConsumeSharedLink = { pendingSharedLink = null },
                    seriesDeepLink = pendingSeriesDeepLink,
                    onConsumeSeriesDeepLink = { pendingSeriesDeepLink = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                pendingSharedLink = text ?: streamUri?.toString()
            }

            Intent.ACTION_VIEW -> {
                val data = intent.data
                if (data?.scheme == "zeus" && data.host == "series") {
                    val segs = data.pathSegments
                    val seriesId = segs.getOrNull(0)
                    if (!seriesId.isNullOrBlank()) {
                        val sNum = segs.getOrNull(1)?.removePrefix("s")?.toIntOrNull()
                        val eNum = segs.getOrNull(2)?.removePrefix("e")?.toIntOrNull()
                        pendingSeriesDeepLink = SeriesDetailRoute(seriesId, sNum, eNum)
                    }
                } else {
                    pendingSharedLink = intent.dataString
                }
            }
        }
    }
}

@Composable
private fun ZeusAppRoot(
    settingsRepository: SettingsRepository,
    accountRepository: AccountRepository,
    debridRepository: DebridRepository,
    sharedLinkInput: String?,
    onConsumeSharedLink: () -> Unit,
    seriesDeepLink: SeriesDetailRoute?,
    onConsumeSeriesDeepLink: () -> Unit,
) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val settings by settingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = ZeusSettings(),
    )

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(seriesDeepLink) {
        if (seriesDeepLink != null) {
            navController.navigate(seriesDeepLink) { launchSingleTop = true }
            onConsumeSeriesDeepLink()
        }
    }

    val topDestinations = remember {
        listOf(
            TopDestination(HomeRoute, UiR.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home),
            TopDestination(TransfersRoute, UiR.string.nav_transfers, Icons.Rounded.Download, Icons.Outlined.Download),
            TopDestination(LibraryRoute(), UiR.string.nav_library, Icons.Rounded.Folder, Icons.Outlined.Folder),
            TopDestination(SeriesRoute, UiR.string.nav_series, Icons.Rounded.LiveTv, Icons.Outlined.LiveTv),
            TopDestination(SettingsRoute, UiR.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings),
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = navBackStackEntry?.destination
    val showNavigationChrome = currentDest != null &&
        !currentDest.hasRoute<SplashRoute>() &&
        !currentDest.hasRoute<OnboardingRoute>() &&
        !currentDest.hasRoute<PlayerRoute>()

    val navigateTopLevel: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val navigateToEpisodePlayer: (String, String, String, Long, EpisodeContext) -> Unit =
        { tId, url, title, resumeMs, epCtx ->
            navController.navigate(
                PlayerRoute(
                    torrentId = tId,
                    streamUrl = url,
                    title = title,
                    resumeMs = resumeMs,
                    epSeriesId = epCtx.seriesId,
                    epSeriesTitle = epCtx.seriesTitle,
                    epSeason = epCtx.seasonNumber,
                    epNumber = epCtx.episodeNumber,
                    epId = epCtx.episodeId,
                    epTitle = epCtx.episodeTitle,
                    epFileHash = epCtx.fileHash,
                ),
            )
        }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = OlympusColors.Obsidian,
            contentWindowInsets = WindowInsets.navigationBars,
            bottomBar = {
                if (showNavigationChrome && !useRail) {
                    NavigationBar(
                        containerColor = OlympusColors.ObsidianSurface,
                        contentColor = OlympusColors.Marble,
                    ) {
                        topDestinations.forEach { dest ->
                            val selected = currentDest?.hasRoute(dest.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes), maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = OlympusColors.Obsidian,
                                    selectedTextColor = OlympusColors.GoldBright,
                                    indicatorColor = OlympusColors.GoldPrimary,
                                    unselectedIconColor = OlympusColors.MarbleMuted,
                                    unselectedTextColor = OlympusColors.MarbleMuted,
                                ),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (showNavigationChrome && useRail) {
                    NavigationRail(
                        containerColor = OlympusColors.ObsidianSurface,
                        contentColor = OlympusColors.Marble,
                    ) {
                        topDestinations.forEach { dest ->
                            val selected = currentDest?.hasRoute(dest.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = OlympusColors.Obsidian,
                                    selectedTextColor = OlympusColors.GoldBright,
                                    indicatorColor = OlympusColors.GoldPrimary,
                                    unselectedIconColor = OlympusColors.MarbleMuted,
                                    unselectedTextColor = OlympusColors.MarbleMuted,
                                ),
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = SplashRoute,
                    enterTransition = { fadeIn(tween(240)) },
                    exitTransition = { fadeOut(tween(180)) },
                    modifier = Modifier.weight(1f),
                ) {
                    composable<SplashRoute> {
                        ZeusSplashScreen(
                            onFinished = {
                                val next = if (settings.hasCompletedOnboarding) {
                                    HomeRoute
                                } else {
                                    OnboardingRoute
                                }
                                navController.navigate(next) {
                                    popUpTo<SplashRoute> { inclusive = true }
                                }
                            },
                        )
                    }

                    composable<OnboardingRoute> {
                        ZeusOnboardingScreen(
                            onComplete = { activateSandbox ->
                                scope.launch {
                                    settingsRepository.update {
                                        it.copy(hasCompletedOnboarding = true)
                                    }
                                    if (activateSandbox) {
                                        accountRepository.enableSandboxAccount()
                                        debridRepository.syncActiveAccountTorrents()
                                    }
                                    navController.navigate(HomeRoute) {
                                        popUpTo<OnboardingRoute> { inclusive = true }
                                    }
                                }
                            },
                        )
                    }

                    composable<HomeRoute> {
                        HomeScreen(
                            sharedLinkInput = sharedLinkInput,
                            onConsumeSharedLink = onConsumeSharedLink,
                            onOpenAccounts = { navController.navigate(AccountsRoute) },
                            onOpenLibraryWithQuery = { q -> navigateTopLevel(LibraryRoute(q)) },
                            onOpenTorrentDetails = { id -> navController.navigate(FileDetailsRoute(id)) },
                            onOpenTransfers = { navigateTopLevel(TransfersRoute) },
                            onOpenCalendar = { navController.navigate(CalendarRoute) },
                            onPlayEpisode = navigateToEpisodePlayer,
                            onOpenAbout = { navController.navigate(AboutRoute) },
                        )
                    }

                    composable<TransfersRoute> {
                        TransfersScreen()
                    }

                    composable<LibraryRoute> { entry ->
                        val args = entry.toRoute<LibraryRoute>()
                        LibraryScreen(
                            initialQuery = args.query,
                            onOpenDetails = { id -> navController.navigate(FileDetailsRoute(id)) },
                        )
                    }

                    composable<SeriesRoute> {
                        SeriesGridScreen(
                            onOpenSeriesDetail = { id -> navController.navigate(SeriesDetailRoute(id)) },
                            onOpenCalendar = { navController.navigate(CalendarRoute) },
                        )
                    }

                    composable<SeriesDetailRoute> { entry ->
                        val args = entry.toRoute<SeriesDetailRoute>()
                        SeriesDetailScreen(
                            seriesId = args.seriesId,
                            initialSeasonNumber = args.seasonNumber,
                            initialEpisodeNumber = args.episodeNumber,
                            onBack = { navController.popBackStack() },
                            onPlayEpisode = navigateToEpisodePlayer,
                        )
                    }

                    composable<CalendarRoute> {
                        EpisodeCalendarScreen(
                            onBack = { navController.popBackStack() },
                            onOpenSeriesDetail = { id -> navController.navigate(SeriesDetailRoute(id)) },
                        )
                    }

                    composable<AccountsRoute> {
                        AccountsScreen()
                    }

                    composable<SettingsRoute> {
                        SettingsScreen(
                            onOpenAbout = { navController.navigate(AboutRoute) },
                            onOpenDiagnostics = { navController.navigate(DiagnosticsRoute) },
                            onOpenAccounts = { navController.navigate(AccountsRoute) },
                        )
                    }

                    composable<DiagnosticsRoute> {
                        DiagnosticsScreen(onBack = { navController.popBackStack() })
                    }

                    composable<FileDetailsRoute> { entry ->
                        val args = entry.toRoute<FileDetailsRoute>()
                        FileDetailsScreen(
                            torrentId = args.torrentId,
                            onBack = { navController.popBackStack() },
                            onPlayStream = { tId, url, title, resumeMs ->
                                navController.navigate(PlayerRoute(tId, url, title, resumeMs))
                            },
                        )
                    }

                    composable<PlayerRoute> { entry ->
                        val args = entry.toRoute<PlayerRoute>()
                        val epCtx = if (args.epSeriesId != null && args.epId != null &&
                            args.epSeason != null && args.epNumber != null
                        ) {
                            EpisodeContext(
                                seriesId = args.epSeriesId,
                                seriesTitle = args.epSeriesTitle ?: "Series",
                                seasonNumber = args.epSeason,
                                episodeNumber = args.epNumber,
                                episodeId = args.epId,
                                episodeTitle = args.epTitle,
                                fileHash = args.epFileHash.orEmpty(),
                            )
                        } else {
                            null
                        }
                        ZeusPlayerScreen(
                            torrentId = args.torrentId,
                            streamUrl = args.streamUrl,
                            title = args.title,
                            initialResumeMs = args.resumeMs,
                            episodeContext = epCtx,
                            onSwitchEpisode = { tId, url, title, resumeMs, nextCtx ->
                                navController.navigate(
                                    PlayerRoute(
                                        torrentId = tId,
                                        streamUrl = url,
                                        title = title,
                                        resumeMs = resumeMs,
                                        epSeriesId = nextCtx.seriesId,
                                        epSeriesTitle = nextCtx.seriesTitle,
                                        epSeason = nextCtx.seasonNumber,
                                        epNumber = nextCtx.episodeNumber,
                                        epId = nextCtx.episodeId,
                                        epTitle = nextCtx.episodeTitle,
                                        epFileHash = nextCtx.fileHash,
                                    ),
                                ) {
                                    popUpTo<PlayerRoute> { inclusive = true }
                                }
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable<AboutRoute> {
                        AboutScreen(
                            versionName = BuildConfig.VERSION_NAME,
                            versionCode = BuildConfig.VERSION_CODE,
                            onBack = { navController.popBackStack() },
                        )
                    }
                }
            }
        }
    }
}

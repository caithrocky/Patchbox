package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.sync.ReleaseCheckWorker
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.ThemeMode
import com.example.ui.PatchBoxViewModel
import com.example.ui.components.AddRepoDialog
import com.example.ui.navigation.PatchBoxRoutes
import com.example.ui.navigation.TopLevelDestination
import com.example.ui.screens.AppDetailScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ReleasesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.PatchBoxTheme

class MainActivity : ComponentActivity() {
    private var pendingDeepLinkRepo by mutableStateOf<String?>(null)
    private var pendingAutoInstallRepo by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleDeepLinkIntent(intent)
        enableEdgeToEdge()
        setContent {
            val vm: PatchBoxViewModel = viewModel()
            val uiState by vm.uiState.collectAsStateWithLifecycle()

            val darkTheme = when (uiState.prefs.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            PatchBoxTheme(darkTheme = darkTheme) {
                PatchBoxRootApp(
                    vm = vm,
                    uiState = uiState,
                    deepLinkRepoFullName = pendingDeepLinkRepo,
                    autoInstallRepoFullName = pendingAutoInstallRepo,
                    onConsumeDeepLink = {
                        pendingDeepLinkRepo = null
                        pendingAutoInstallRepo = null
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        val repo = intent?.getStringExtra(ReleaseCheckWorker.EXTRA_OPEN_REPO_FULL_NAME)
        if (!repo.isNullOrBlank()) {
            pendingDeepLinkRepo = repo
        }
        val autoRepo = intent?.getStringExtra(ReleaseCheckWorker.EXTRA_AUTO_INSTALL_REPO)
        if (!autoRepo.isNullOrBlank()) {
            pendingAutoInstallRepo = autoRepo
        }
    }
}

@Composable
private fun PatchBoxRootApp(
    vm: PatchBoxViewModel,
    uiState: com.example.ui.PatchBoxUiState,
    deepLinkRepoFullName: String?,
    autoInstallRepoFullName: String?,
    onConsumeDeepLink: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showChrome = currentRoute in TopLevelDestination.entries.map { it.route }
    val updateCount = uiState.updatesReady.size
    val installStates by vm.installStates.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        vm.launchConfirmEvents.collect { confirmIntent ->
            runCatching { context.startActivity(confirmIntent) }
        }
    }

    LaunchedEffect(deepLinkRepoFullName, autoInstallRepoFullName) {
        val target = deepLinkRepoFullName ?: autoInstallRepoFullName
        if (!target.isNullOrBlank()) {
            navController.navigate(PatchBoxRoutes.detailRoute(target)) {
                launchSingleTop = true
            }
            if (!autoInstallRepoFullName.isNullOrBlank()) {
                vm.startInternalInstallForRepo(autoInstallRepoFullName)
            }
            onConsumeDeepLink()
        }
    }

    LaunchedEffect(Unit) {
        vm.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val navigateTopLevel: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showChrome && !useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        TopLevelDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    NavIconWithBadge(
                                        dest = dest,
                                        selected = selected,
                                        updateCount = updateCount
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showChrome && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        TopLevelDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    NavIconWithBadge(
                                        dest = dest,
                                        selected = selected,
                                        updateCount = updateCount
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = PatchBoxRoutes.DASHBOARD,
                        enterTransition = { fadeIn() },
                        exitTransition = { fadeOut() }
                    ) {
                        composable(PatchBoxRoutes.DASHBOARD) {
                            DashboardScreen(
                                uiState = uiState,
                                installStates = installStates,
                                onRefresh = { vm.refreshAll() },
                                onDismissError = vm::dismissError,
                                onOpenAppDetail = { fullName ->
                                    navController.navigate(PatchBoxRoutes.detailRoute(fullName))
                                },
                                onOpenLibrary = { navigateTopLevel(PatchBoxRoutes.LIBRARY) },
                                onOpenReleases = { navigateTopLevel(PatchBoxRoutes.RELEASES) },
                                onOpenAddRepo = vm::openAddRepoDialog,
                                onStartInternalUpdate = { app -> vm.startInternalUpdate(app) },
                                onResumeInstall = vm::resumeInstallFromFile,
                                onCancelDownload = vm::cancelInternalDownload,
                                onAllowUnknownSources = {
                                    context.startActivity(vm.buildManageUnknownSourcesIntent())
                                },
                                onDownloadOpened = vm::logDownloadOpened,
                                onQuickMarkInstalled = vm::markInstalled
                            )
                        }

                        composable(PatchBoxRoutes.LIBRARY) {
                            LibraryScreen(
                                uiState = uiState,
                                onRefresh = { vm.refreshAll() },
                                onSearchChange = vm::setSearchQuery,
                                onSelectFilter = vm::setSelectedFilter,
                                onSelectSort = vm::setSelectedSort,
                                onOpenAppDetail = { fullName ->
                                    navController.navigate(PatchBoxRoutes.detailRoute(fullName))
                                },
                                onToggleFavorite = vm::toggleFavorite,
                                onOpenAddRepo = vm::openAddRepoDialog
                            )
                        }

                        composable(PatchBoxRoutes.RELEASES) {
                            ReleasesScreen(
                                uiState = uiState,
                                decodeAssets = vm::decodeAssets,
                                onRefresh = { vm.refreshAll() },
                                onSearchChange = vm::setReleaseSearchQuery,
                                onToggleApkOnly = vm::toggleReleaseApkOnly,
                                onToggleHidePrereleases = vm::toggleHidePrereleasesInFeed,
                                onStartInternalApkDownload = { fullName, asset ->
                                    val appEntity = uiState.apps.firstOrNull { it.fullName == fullName }
                                    if (appEntity != null) {
                                        vm.startInternalUpdate(appEntity, asset)
                                    }
                                    navController.navigate(PatchBoxRoutes.detailRoute(fullName))
                                },
                                onOpenAppDetail = { fullName ->
                                    navController.navigate(PatchBoxRoutes.detailRoute(fullName))
                                },
                                onOpenAddRepo = vm::openAddRepoDialog
                            )
                        }

                        composable(PatchBoxRoutes.SETTINGS) {
                            SettingsScreen(
                                uiState = uiState,
                                cachedApkBytes = vm.cachedApkBytes(),
                                onClearDownloadedApks = vm::clearDownloadedApks,
                                onChangeUsername = vm::changeGithubUsername,
                                onSaveToken = vm::saveGithubToken,
                                onSetIncludePrereleases = vm::setIncludePrereleases,
                                onSetNotifyNewReleases = vm::setNotifyNewReleases,
                                onSetCheckIntervalMinutes = vm::setCheckIntervalMinutes,
                                onRunBackgroundCheckNow = vm::runBackgroundCheckNow,
                                onSendTestAlert = vm::sendUpdateNotificationPreview,
                                onSetThemeMode = vm::setThemeMode,
                                onSetAbiPreference = vm::setAbiPreference,
                                onSetIncludeForks = vm::setIncludeForks,
                                onSetShowReposWithoutReleases = vm::setShowReposWithoutReleases,
                                onOpenAddRepo = vm::openAddRepoDialog,
                                onClearActivityLog = vm::clearActivityLog,
                                onClearCache = vm::clearCacheAndResync,
                                onExportJson = vm::exportLibraryJson
                            )
                        }

                        composable(
                            route = PatchBoxRoutes.DETAIL,
                            arguments = listOf(navArgument("fullName") { type = NavType.StringType })
                        ) { entry ->
                            val encoded = entry.arguments?.getString("fullName").orEmpty()
                            val fullName = remember(encoded) { Uri.decode(encoded) }
                            val appEntity by vm.observeApp(fullName).collectAsStateWithLifecycle(initialValue = null)
                            val releases by vm.observeReleasesForRepo(fullName).collectAsStateWithLifecycle(initialValue = emptyList())

                            AppDetailScreen(
                                app = appEntity,
                                releases = releases,
                                installState = installStates[fullName] ?: com.example.data.install.ApkInstallState.Idle,
                                decodeAssets = vm::decodeAssets,
                                onBack = { navController.popBackStack() },
                                onStartInternalUpdate = vm::startInternalUpdate,
                                onResumeInstall = vm::resumeInstallFromFile,
                                onCancelDownload = { vm.cancelInternalDownload(fullName) },
                                onAllowUnknownSources = {
                                    context.startActivity(vm.buildManageUnknownSourcesIntent())
                                },
                                onMarkInstalled = vm::markInstalled,
                                onDownloadOpened = vm::logDownloadOpened,
                                onTogglePinned = vm::togglePinned,
                                onToggleFavorite = vm::toggleFavorite,
                                onSaveNote = vm::saveUserNote,
                                onRemoveCustom = vm::removeCustomApp
                            )
                        }
                    }
                }
            }
        }
    }

    if (uiState.showAddRepoDialog) {
        AddRepoDialog(
            isBusy = uiState.isAddingRepo,
            errorText = uiState.addRepoError,
            onDismiss = vm::closeAddRepoDialog,
            onAdd = vm::addCustomRepo
        )
    }
}

@Composable
private fun NavIconWithBadge(
    dest: TopLevelDestination,
    selected: Boolean,
    updateCount: Int
) {
    val icon = if (selected) dest.selectedIcon else dest.unselectedIcon
    if (dest == TopLevelDestination.TODAY && updateCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                ) {
                    Text(if (updateCount > 9) "9+" else updateCount.toString())
                }
            }
        ) {
            Icon(icon, contentDescription = dest.label)
        }
    } else {
        Icon(icon, contentDescription = dest.label)
    }
}

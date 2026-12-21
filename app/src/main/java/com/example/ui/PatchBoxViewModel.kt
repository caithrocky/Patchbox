package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.PatchBoxApplication
import com.example.data.install.ApkInstallState
import com.example.data.local.AbiPreference
import com.example.data.local.ActivityLogEntity
import com.example.data.local.OwnerProfileEntity
import com.example.data.local.ReleaseEntity
import com.example.data.local.ThemeMode
import com.example.data.local.TrackedAppEntity
import com.example.data.local.UserPrefs
import com.example.data.model.GitHubAssetDto
import com.example.data.remote.RateLimitInfo
import com.example.data.repository.SyncResult
import com.example.data.sync.ReleaseCheckWorker
import com.example.domain.VersionUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LibraryFilter(val label: String) {
    ALL("All"),
    UPDATES("Updates"),
    INSTALLED("Installed"),
    HAS_APK("Has APK"),
    RELEASES("Has Releases"),
    FAVORITES("Favorites"),
    PINNED("Pinned")
}

enum class LibrarySort(val label: String) {
    RECENT_ACTIVITY("Recent Activity"),
    LATEST_RELEASE("Latest Release"),
    STARS("Most Stars"),
    NAME("Name A–Z")
}

data class PatchBoxUiState(
    val ownerProfile: OwnerProfileEntity? = null,
    val apps: List<TrackedAppEntity> = emptyList(),
    val releases: List<ReleaseEntity> = emptyList(),
    val activityLog: List<ActivityLogEntity> = emptyList(),
    val prefs: UserPrefs = UserPrefs(),
    val rateLimit: RateLimitInfo = RateLimitInfo(),
    val isSyncing: Boolean = false,
    val errorBanner: String? = null,
    val searchQuery: String = "",
    val selectedFilter: LibraryFilter = LibraryFilter.ALL,
    val selectedSort: LibrarySort = LibrarySort.RECENT_ACTIVITY,
    val showAddRepoDialog: Boolean = false,
    val isAddingRepo: Boolean = false,
    val addRepoError: String? = null,
    val releaseSearchQuery: String = "",
    val releaseApkOnly: Boolean = false,
    val hidePrereleasesInFeed: Boolean = false
) {
    val updatesReady: List<TrackedAppEntity>
        get() = apps.filter {
            VersionUtils.isUpdateAvailable(it.latestTagName, it.installedVersionTag, it.isPinned)
        }

    val installedApps: List<TrackedAppEntity>
        get() = apps.filter { !it.installedVersionTag.isNullOrBlank() }

    val appsWithReleases: List<TrackedAppEntity>
        get() = apps.filter { !it.latestTagName.isNullOrBlank() }

    val appsWithApk: List<TrackedAppEntity>
        get() = apps.filter { it.hasApkAsset }

    val totalStars: Int
        get() = apps.sumOf { it.stars }

    val filteredLibraryApps: List<TrackedAppEntity>
        get() {
            val base = apps.filter { app ->
                val passesReleaseToggle = prefs.showReposWithoutReleases || !app.latestTagName.isNullOrBlank()
                val passesFilter = when (selectedFilter) {
                    LibraryFilter.ALL -> passesReleaseToggle
                    LibraryFilter.UPDATES -> VersionUtils.isUpdateAvailable(app.latestTagName, app.installedVersionTag, app.isPinned)
                    LibraryFilter.INSTALLED -> !app.installedVersionTag.isNullOrBlank()
                    LibraryFilter.HAS_APK -> app.hasApkAsset
                    LibraryFilter.RELEASES -> !app.latestTagName.isNullOrBlank()
                    LibraryFilter.FAVORITES -> app.isFavorite
                    LibraryFilter.PINNED -> app.isPinned
                }
                val q = searchQuery.trim()
                val passesQuery = q.isEmpty() ||
                    app.name.contains(q, ignoreCase = true) ||
                    app.fullName.contains(q, ignoreCase = true) ||
                    app.description.contains(q, ignoreCase = true) ||
                    app.language.contains(q, ignoreCase = true) ||
                    app.topicsCsv.contains(q, ignoreCase = true) ||
                    app.userNote.contains(q, ignoreCase = true)
                passesFilter && passesQuery
            }
            return when (selectedSort) {
                LibrarySort.RECENT_ACTIVITY -> base.sortedWith(
                    compareByDescending<TrackedAppEntity> { it.isFavorite }
                        .thenByDescending { maxOf(it.latestReleasePublishedAtMillis, it.pushedAtMillis) }
                )
                LibrarySort.LATEST_RELEASE -> base.sortedWith(
                    compareByDescending<TrackedAppEntity> { it.latestReleasePublishedAtMillis }
                        .thenByDescending { it.pushedAtMillis }
                )
                LibrarySort.STARS -> base.sortedByDescending { it.stars }
                LibrarySort.NAME -> base.sortedBy { it.name.lowercase() }
            }
        }

    val filteredReleases: List<ReleaseEntity>
        get() = releases.filter { rel ->
            val passesPre = !hidePrereleasesInFeed || !rel.isPrerelease
            val passesApk = !releaseApkOnly || rel.hasApkAsset
            val q = releaseSearchQuery.trim()
            val passesQuery = q.isEmpty() ||
                rel.repoName.contains(q, ignoreCase = true) ||
                rel.tagName.contains(q, ignoreCase = true) ||
                rel.releaseName.contains(q, ignoreCase = true) ||
                rel.body.contains(q, ignoreCase = true)
            passesPre && passesApk && passesQuery
        }
}

private data class LocalControls(
    val isSyncing: Boolean = false,
    val errorBanner: String? = null,
    val searchQuery: String = "",
    val selectedFilter: LibraryFilter = LibraryFilter.ALL,
    val selectedSort: LibrarySort = LibrarySort.RECENT_ACTIVITY,
    val showAddRepoDialog: Boolean = false,
    val isAddingRepo: Boolean = false,
    val addRepoError: String? = null,
    val releaseSearchQuery: String = "",
    val releaseApkOnly: Boolean = false,
    val hidePrereleasesInFeed: Boolean = false
)

class PatchBoxViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PatchBoxApplication
    private val repository = app.repository
    private val apkInstaller = app.apkInstaller

    private val _controls = MutableStateFlow(LocalControls())
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val installStates: StateFlow<Map<String, ApkInstallState>> = apkInstaller.states
    val launchConfirmEvents: SharedFlow<android.content.Intent> = apkInstaller.launchConfirmEvents

    init {
        viewModelScope.launch {
            apkInstaller.events.collect { msg ->
                _messages.tryEmit(msg)
            }
        }
        refreshAll(silentIfCached = true)
    }

    private val dataFlow = combine(
        repository.ownerProfile,
        repository.visibleApps,
        repository.allReleases,
        repository.activityLog,
        repository.userPrefs
    ) { profile, apps, releases, logs, prefs ->
        DataSnapshot(profile, apps, releases, logs, prefs)
    }

    val uiState: StateFlow<PatchBoxUiState> = combine(
        dataFlow,
        repository.rateLimit,
        _controls
    ) { data, rateLimit, controls ->
        PatchBoxUiState(
            ownerProfile = data.profile,
            apps = data.apps,
            releases = data.releases,
            activityLog = data.logs,
            prefs = data.prefs,
            rateLimit = rateLimit,
            isSyncing = controls.isSyncing,
            errorBanner = controls.errorBanner,
            searchQuery = controls.searchQuery,
            selectedFilter = controls.selectedFilter,
            selectedSort = controls.selectedSort,
            showAddRepoDialog = controls.showAddRepoDialog,
            isAddingRepo = controls.isAddingRepo,
            addRepoError = controls.addRepoError,
            releaseSearchQuery = controls.releaseSearchQuery,
            releaseApkOnly = controls.releaseApkOnly,
            hidePrereleasesInFeed = controls.hidePrereleasesInFeed
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PatchBoxUiState()
    )

    fun observeApp(fullName: String): Flow<TrackedAppEntity?> = repository.observeApp(fullName)
    fun observeReleasesForRepo(fullName: String): Flow<List<ReleaseEntity>> = repository.observeReleasesForRepo(fullName)
    fun decodeAssets(assetsJson: String): List<GitHubAssetDto> = repository.decodeAssets(assetsJson)

    fun refreshAll(silentIfCached: Boolean = false) {
        if (_controls.value.isSyncing) return
        viewModelScope.launch {
            _controls.value = _controls.value.copy(isSyncing = true, errorBanner = null)
            when (val result = repository.syncAll(isBackground = false)) {
                is SyncResult.Success -> {
                    _controls.value = _controls.value.copy(isSyncing = false, errorBanner = null)
                    if (!silentIfCached) {
                        val msg = when {
                            result.newUpdatesDetected.isNotEmpty() -> {
                                if (prefsAllowsNotifications()) {
                                    ReleaseCheckWorker.postUpdateNotifications(app, result.newUpdatesDetected)
                                }
                                "Synced ${result.repoCount} repos · ${result.newUpdatesDetected.size} new update(s)"
                            }
                            result.usedWebFallback ->
                                "Synced ${result.repoCount} repos via GitHub Web (API limit bypassed)"
                            else ->
                                "Synced ${result.repoCount} repos · ${result.releasesFound} releases"
                        }
                        _messages.tryEmit(msg)
                    }
                }
                is SyncResult.Error -> {
                    _controls.value = _controls.value.copy(
                        isSyncing = false,
                        errorBanner = result.message
                    )
                }
            }
        }
    }

    fun dismissError() {
        _controls.value = _controls.value.copy(errorBanner = null)
    }

    fun setSearchQuery(q: String) {
        _controls.value = _controls.value.copy(searchQuery = q)
    }

    fun setSelectedFilter(filter: LibraryFilter) {
        _controls.value = _controls.value.copy(selectedFilter = filter)
    }

    fun setSelectedSort(sort: LibrarySort) {
        _controls.value = _controls.value.copy(selectedSort = sort)
    }

    fun setReleaseSearchQuery(q: String) {
        _controls.value = _controls.value.copy(releaseSearchQuery = q)
    }

    fun toggleReleaseApkOnly() {
        _controls.value = _controls.value.copy(releaseApkOnly = !_controls.value.releaseApkOnly)
    }

    fun toggleHidePrereleasesInFeed() {
        _controls.value = _controls.value.copy(hidePrereleasesInFeed = !_controls.value.hidePrereleasesInFeed)
    }

    fun openAddRepoDialog() {
        _controls.value = _controls.value.copy(showAddRepoDialog = true, addRepoError = null)
    }

    fun closeAddRepoDialog() {
        _controls.value = _controls.value.copy(showAddRepoDialog = false, addRepoError = null, isAddingRepo = false)
    }

    fun addCustomRepo(owner: String, repo: String) {
        viewModelScope.launch {
            _controls.value = _controls.value.copy(isAddingRepo = true, addRepoError = null)
            repository.addCustomRepo(owner, repo)
                .onSuccess { added ->
                    _controls.value = _controls.value.copy(
                        isAddingRepo = false,
                        showAddRepoDialog = false,
                        addRepoError = null
                    )
                    _messages.tryEmit("Added ${added.fullName} to your shelf")
                }
                .onFailure { err ->
                    _controls.value = _controls.value.copy(
                        isAddingRepo = false,
                        addRepoError = err.message ?: "Could not add repository"
                    )
                }
        }
    }

    fun removeCustomApp(appEntity: TrackedAppEntity) {
        viewModelScope.launch {
            repository.removeCustomApp(appEntity.fullName)
            _messages.tryEmit("Removed ${appEntity.fullName}")
        }
    }

    fun markInstalled(appEntity: TrackedAppEntity, versionTag: String?) {
        viewModelScope.launch {
            repository.markVersionInstalled(appEntity, versionTag)
            _messages.tryEmit(
                if (versionTag != null) "Marked ${appEntity.name} $versionTag as installed"
                else "Cleared installed status for ${appEntity.name}"
            )
        }
    }

    fun logDownloadOpened(appEntity: TrackedAppEntity, label: String) {
        viewModelScope.launch {
            repository.logDownloadOpened(appEntity, label)
        }
    }

    fun startInternalInstallForRepo(repoFullName: String) {
        viewModelScope.launch {
            val entity = uiState.value.apps.firstOrNull { it.fullName.equals(repoFullName, ignoreCase = true) }
            if (entity != null) {
                startInternalUpdate(entity)
            } else {
                _messages.tryEmit("Opening $repoFullName — tap Update once synced")
            }
        }
    }

    fun startInternalUpdate(appEntity: TrackedAppEntity, specificAsset: GitHubAssetDto? = null) {
        val assetUrl = specificAsset?.browserDownloadUrl ?: appEntity.primaryAssetUrl
        val assetName = specificAsset?.name ?: appEntity.primaryAssetName
        val versionTag = appEntity.latestTagName ?: appEntity.fallbackTagName ?: "latest"

        if (assetUrl.isNullOrBlank() || assetName.isNullOrBlank() || !VersionUtils.isApkAsset(assetName)) {
            _messages.tryEmit("No installable APK found in this release — opening GitHub page")
            return
        }

        viewModelScope.launch {
            val digest = specificAsset?.digest ?: run {
                val rel = repository.getLatestReleaseForRepo(appEntity.fullName)
                rel?.let { repository.decodeAssets(it.assetsJson) }
                    ?.firstOrNull { it.name == assetName }?.digest
            }
            apkInstaller.downloadAndInstall(
                repoFullName = appEntity.fullName,
                appDisplayName = VersionUtils.formatPrettyRepoName(appEntity.name),
                downloadUrl = assetUrl,
                assetName = assetName,
                versionTag = versionTag,
                expectedSha256Digest = digest
            )
        }
    }

    fun resumeInstallFromFile(appEntity: TrackedAppEntity, apkPath: String, assetName: String, versionTag: String) {
        apkInstaller.startInternalInstall(
            repoFullName = appEntity.fullName,
            appDisplayName = VersionUtils.formatPrettyRepoName(appEntity.name),
            apkFilePath = apkPath,
            assetName = assetName,
            versionTag = versionTag
        )
    }

    fun cancelInternalDownload(repoFullName: String) {
        apkInstaller.cancelDownload(repoFullName)
    }

    fun clearInstallState(repoFullName: String) {
        apkInstaller.clearState(repoFullName)
    }

    fun buildManageUnknownSourcesIntent(): android.content.Intent = apkInstaller.buildManageUnknownSourcesIntent()

    fun cachedApkBytes(): Long = apkInstaller.totalCachedApkBytes()

    fun clearDownloadedApks() {
        val freed = apkInstaller.clearDownloadedApks()
        _messages.tryEmit(
            if (freed > 0L) "Cleared ${VersionUtils.formatFileSize(freed)} of cached APKs"
            else "No cached APK files to clear"
        )
    }

    fun togglePinned(appEntity: TrackedAppEntity) {
        viewModelScope.launch {
            repository.togglePinned(appEntity)
            _messages.tryEmit(
                if (!appEntity.isPinned) "Pinned ${appEntity.name} — updates paused"
                else "Unpinned ${appEntity.name}"
            )
        }
    }

    fun toggleFavorite(appEntity: TrackedAppEntity) {
        viewModelScope.launch { repository.toggleFavorite(appEntity) }
    }

    fun saveUserNote(appEntity: TrackedAppEntity, note: String) {
        viewModelScope.launch {
            repository.saveUserNote(appEntity, note)
            _messages.tryEmit("Note saved")
        }
    }

    fun changeGithubUsername(username: String) {
        viewModelScope.launch {
            repository.updateGithubUsername(username)
            _messages.tryEmit("Switched shelf to @$username")
            refreshAll()
        }
    }

    fun saveGithubToken(token: String) {
        viewModelScope.launch {
            repository.updateGithubToken(token)
            _messages.tryEmit(if (token.isBlank()) "GitHub token cleared" else "Token saved locally on device")
        }
    }

    fun setIncludePrereleases(include: Boolean) {
        viewModelScope.launch { repository.updateIncludePrereleases(include) }
    }

    fun setNotifyNewReleases(notify: Boolean) {
        viewModelScope.launch { repository.updateNotifyNewReleases(notify) }
    }

    fun setCheckIntervalMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.updateCheckIntervalMinutes(minutes)
            ReleaseCheckWorker.schedule(app, minutes)
            val label = when {
                minutes <= 0 -> "Background checks turned off"
                minutes < 60 -> "Checking every ${minutes}m in background"
                else -> "Checking every ${minutes / 60}h in background"
            }
            _messages.tryEmit(label)
        }
    }

    fun runBackgroundCheckNow() {
        ReleaseCheckWorker.runImmediateCheck(app)
        _messages.tryEmit("Background update check queued")
    }

    fun sendUpdateNotificationPreview() {
        viewModelScope.launch {
            if (!ReleaseCheckWorker.canPostNotifications(app)) {
                _messages.tryEmit("Enable notification permission to preview alerts")
                return@launch
            }
            val sample = repository.getSampleUpdateForNotification()
            if (sample == null) {
                _messages.tryEmit("No GitHub releases cached yet — sync first")
            } else {
                ReleaseCheckWorker.postUpdateNotifications(app, listOf(sample))
                _messages.tryEmit("Notification sent for ${sample.repoName} ${sample.newVersion}")
            }
        }
    }

    private fun prefsAllowsNotifications(): Boolean = uiState.value.prefs.notifyNewReleases

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.updateThemeMode(mode) }
    }

    fun setAbiPreference(abi: AbiPreference) {
        viewModelScope.launch { repository.updateAbiPreference(abi) }
    }

    fun setIncludeForks(include: Boolean) {
        viewModelScope.launch {
            repository.updateIncludeForks(include)
            refreshAll()
        }
    }

    fun setShowReposWithoutReleases(show: Boolean) {
        viewModelScope.launch { repository.updateShowReposWithoutReleases(show) }
    }

    fun clearActivityLog() {
        viewModelScope.launch {
            repository.clearActivityLog()
            _messages.tryEmit("Activity log cleared")
        }
    }

    fun clearCacheAndResync() {
        viewModelScope.launch {
            repository.clearCache()
            _messages.tryEmit("Cache cleared — refreshing from GitHub")
            refreshAll()
        }
    }

    suspend fun exportLibraryJson(): String = repository.buildExportJson()

    private data class DataSnapshot(
        val profile: OwnerProfileEntity?,
        val apps: List<TrackedAppEntity>,
        val releases: List<ReleaseEntity>,
        val logs: List<ActivityLogEntity>,
        val prefs: UserPrefs
    )
}

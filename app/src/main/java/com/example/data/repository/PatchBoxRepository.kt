package com.example.data.repository

import com.example.data.local.AbiPreference
import com.example.data.local.ActivityLogEntity
import com.example.data.local.OwnerProfileEntity
import com.example.data.local.PatchBoxDao
import com.example.data.local.ReleaseEntity
import com.example.data.local.ThemeMode
import com.example.data.local.TrackedAppEntity
import com.example.data.local.UserPreferences
import com.example.data.local.UserPrefs
import com.example.data.model.GitHubAssetDto
import com.example.data.model.GitHubReleaseDto
import com.example.data.model.GitHubRepoDto
import com.example.data.remote.GitHubNetwork
import com.example.data.remote.RateLimitInfo
import com.example.domain.VersionUtils
import com.squareup.moshi.Types
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class DetectedUpdate(
    val repoFullName: String,
    val repoName: String,
    val installedVersion: String?,
    val newVersion: String,
    val releaseTitle: String,
    val publishedAtMillis: Long,
    val releaseBody: String,
    val downloadUrl: String,
    val releasePageUrl: String,
    val assetName: String?,
    val assetSizeBytes: Long,
    val hasApkAsset: Boolean,
    val isPrerelease: Boolean
)

sealed interface SyncResult {
    data class Success(
        val repoCount: Int,
        val releasesFound: Int,
        val newUpdatesDetected: List<DetectedUpdate>,
        val usedWebFallback: Boolean = false
    ) : SyncResult

    data class Error(
        val message: String,
        val isRateLimited: Boolean = false
    ) : SyncResult
}

class PatchBoxRepository(
    private val dao: PatchBoxDao,
    private val prefs: UserPreferences,
    private val network: GitHubNetwork
) {
    private val assetListType = Types.newParameterizedType(List::class.java, GitHubAssetDto::class.java)
    private val assetListAdapter = network.moshi.adapter<List<GitHubAssetDto>>(assetListType)

    val ownerProfile: Flow<OwnerProfileEntity?> = dao.observeOwnerProfile()
    val visibleApps: Flow<List<TrackedAppEntity>> = dao.observeVisibleApps()
    val allReleases: Flow<List<ReleaseEntity>> = dao.observeAllReleases()
    val activityLog: Flow<List<ActivityLogEntity>> = dao.observeActivityLog()
    val userPrefs: Flow<UserPrefs> = prefs.prefs
    val rateLimit: StateFlow<RateLimitInfo> = network.rateLimit

    fun observeApp(fullName: String): Flow<TrackedAppEntity?> = dao.observeApp(fullName)
    fun observeReleasesForRepo(fullName: String): Flow<List<ReleaseEntity>> = dao.observeReleasesForRepo(fullName)

    fun decodeAssets(assetsJson: String): List<GitHubAssetDto> {
        if (assetsJson.isBlank()) return emptyList()
        return runCatching { assetListAdapter.fromJson(assetsJson).orEmpty() }.getOrDefault(emptyList())
    }

    fun pickPreferredAsset(assets: List<GitHubAssetDto>, pref: AbiPreference): GitHubAssetDto? {
        if (assets.isEmpty()) return null
        val apks = assets.filter { VersionUtils.isApkAsset(it.name) }
        if (apks.isNotEmpty()) {
            val token = pref.matchToken
            if (token != null) {
                apks.firstOrNull { it.name.contains(token, ignoreCase = true) }?.let { return it }
            }
            apks.firstOrNull { it.name.contains("universal", ignoreCase = true) }?.let { return it }
            apks.firstOrNull { it.name.contains("arm64", ignoreCase = true) }?.let { return it }
            return apks.first()
        }
        return assets.firstOrNull { VersionUtils.isAndroidAsset(it.name) } ?: assets.first()
    }

    suspend fun syncAll(isBackground: Boolean = false): SyncResult = withContext(Dispatchers.IO) {
        val currentPrefs = prefs.prefs.first()
        val username = currentPrefs.githubUsername.ifBlank { UserPrefs.DEFAULT_USERNAME }
        val existingApps = dao.getAllAppsSnapshot().associateBy { it.fullName }
        val newUpdatesDetected = mutableListOf<DetectedUpdate>()
        var totalReleases = 0

        var usedWebFallback = false

        try {
            // 1. Fetch owner profile (REST first, automatic zero-limit Web fallback on 403/429)
            val userDto = run {
                val userResponse = runCatching { network.api.getUser(username) }.getOrNull()
                if (userResponse?.isSuccessful == true) {
                    userResponse.body()
                } else {
                    if (userResponse?.code() == 403 || userResponse?.code() == 429) {
                        usedWebFallback = true
                    }
                    network.webFallback.fetchUser(username)
                }
            }
            if (userDto != null) {
                dao.upsertOwnerProfile(
                    OwnerProfileEntity(
                        login = userDto.login,
                        displayName = userDto.name?.takeIf { it.isNotBlank() } ?: userDto.login,
                        avatarUrl = userDto.avatarUrl.orEmpty().ifBlank { "https://github.com/${userDto.login}.png?size=200" },
                        htmlUrl = userDto.htmlUrl ?: "https://github.com/${userDto.login}",
                        bio = userDto.bio.orEmpty(),
                        publicRepos = userDto.publicRepos,
                        followers = userDto.followers,
                        following = userDto.following,
                        company = userDto.company.orEmpty(),
                        location = userDto.location.orEmpty(),
                        blog = userDto.blog.orEmpty(),
                        syncedAtMillis = System.currentTimeMillis()
                    )
                )
            }

            // 2. Fetch owner repos (REST first, automatic Web fallback on 403/429 or error)
            val remoteRepos = run {
                if (usedWebFallback) {
                    network.webFallback.fetchUserRepos(username, currentPrefs.includeForks)
                } else {
                    val reposResponse = runCatching {
                        network.api.getUserRepos(username = username, sort = "pushed", direction = "desc")
                    }.getOrNull()
                    if (reposResponse?.isSuccessful == true) {
                        reposResponse.body().orEmpty().filter { currentPrefs.includeForks || !it.fork }
                    } else {
                        usedWebFallback = true
                        network.webFallback.fetchUserRepos(username, currentPrefs.includeForks)
                    }
                }
            }

            network.markWebFallback(usedWebFallback)

            if (remoteRepos.isEmpty() && existingApps.isEmpty()) {
                return@withContext SyncResult.Error(
                    message = "Couldn't load repositories for @$username right now. Check your connection or try again.",
                    isRateLimited = false
                )
            }

            // 3. Also refresh custom added repositories
            val customReposToRefresh = existingApps.values.filter { it.isCustomSource }
            val allTargets = mutableListOf<Pair<GitHubRepoDto, Boolean>>()
            remoteRepos.forEach { allTargets.add(it to false) }

            for (custom in customReposToRefresh) {
                if (remoteRepos.any { it.fullName.equals(custom.fullName, ignoreCase = true) }) continue
                val customDto = if (!usedWebFallback) {
                    val customResp = runCatching { network.api.getRepo(custom.owner, custom.name) }.getOrNull()
                    if (customResp?.isSuccessful == true) customResp.body()
                    else {
                        if (customResp?.code() == 403 || customResp?.code() == 429) usedWebFallback = true
                        network.webFallback.fetchSingleRepo(custom.owner, custom.name)
                    }
                } else {
                    network.webFallback.fetchSingleRepo(custom.owner, custom.name)
                }
                customDto?.let { allTargets.add(it to true) }
            }

            val now = System.currentTimeMillis()
            val updatedEntities = mutableListOf<TrackedAppEntity>()
            val hasToken = currentPrefs.githubToken.isNotBlank()
            val maxRestReleaseFetches = if (hasToken) 50 else 12

            var restReleaseFetchesDone = 0

            allTargets.forEachIndexed { index, (repo, isCustom) ->
                val existing = existingApps[repo.fullName]
                val remotePushedMs = VersionUtils.parseIsoToMillis(repo.pushedAt)
                val pushedChanged = existing == null || (remotePushedMs > 0L && remotePushedMs > existing.pushedAtMillis)
                val shouldFetchReleases = pushedChanged || isCustom || existing?.installedVersionTag != null || index < 10

                var releases: List<GitHubReleaseDto> = emptyList()
                val fallbackTag: String? = existing?.fallbackTagName

                if (shouldFetchReleases) {
                    if (!usedWebFallback && restReleaseFetchesDone < maxRestReleaseFetches) {
                        restReleaseFetchesDone++
                        val relResp = runCatching {
                            network.api.getRepoReleases(repo.owner.login, repo.name, perPage = 10)
                        }.getOrNull()

                        if (relResp?.isSuccessful == true) {
                            releases = relResp.body().orEmpty().filter { !it.draft }
                        } else if (relResp?.code() == 403 || relResp?.code() == 429) {
                            usedWebFallback = true
                            network.markWebFallback(true)
                            releases = network.webFallback.fetchReleasesFromAtom(repo.owner.login, repo.name)
                        }
                    } else if (usedWebFallback || index < 20 || isCustom || existing?.installedVersionTag != null) {
                        // Zero-rate-limit Atom feed + expanded_assets HTML fallback
                        releases = network.webFallback.fetchReleasesFromAtom(repo.owner.login, repo.name)
                    }
                }

                val filteredReleases = if (currentPrefs.includePrereleases) {
                    releases
                } else {
                    releases.filter { !it.prerelease }.ifEmpty { releases }
                }

                val releaseEntities = releases.map { rel ->
                    val assetsJson = runCatching { assetListAdapter.toJson(rel.assets) }.getOrDefault("[]")
                    ReleaseEntity(
                        id = rel.id,
                        repoFullName = repo.fullName,
                        repoName = repo.name,
                        owner = repo.owner.login,
                        ownerAvatarUrl = repo.owner.avatarUrl.orEmpty(),
                        tagName = rel.tagName,
                        releaseName = rel.name?.takeIf { it.isNotBlank() } ?: rel.tagName,
                        body = rel.body.orEmpty(),
                        isPrerelease = rel.prerelease,
                        htmlUrl = rel.htmlUrl,
                        publishedAtMillis = VersionUtils.parseIsoToMillis(rel.publishedAt ?: rel.createdAt),
                        assetsJson = assetsJson,
                        totalDownloads = rel.assets.sumOf { it.downloadCount },
                        hasApkAsset = rel.assets.any { VersionUtils.isApkAsset(it.name) },
                        authorLogin = rel.author?.login ?: repo.owner.login
                    )
                }

                if (releaseEntities.isNotEmpty()) {
                    dao.deleteReleasesForRepo(repo.fullName)
                    dao.upsertReleases(releaseEntities)
                    totalReleases += releaseEntities.size
                }

                val latestRelease = filteredReleases.maxByOrNull {
                    VersionUtils.parseIsoToMillis(it.publishedAt ?: it.createdAt)
                }
                val preferredAsset = latestRelease?.let {
                    pickPreferredAsset(it.assets, currentPrefs.abiPreference)
                }

                val entity = TrackedAppEntity(
                    fullName = repo.fullName,
                    repoId = repo.id,
                    owner = repo.owner.login,
                    name = repo.name,
                    ownerAvatarUrl = repo.owner.avatarUrl.orEmpty(),
                    description = repo.description.orEmpty(),
                    htmlUrl = repo.htmlUrl,
                    homepage = repo.homepage.orEmpty(),
                    language = repo.language.orEmpty(),
                    stars = repo.stargazersCount,
                    forks = repo.forksCount,
                    watchers = repo.watchersCount,
                    openIssues = repo.openIssuesCount,
                    defaultBranch = repo.defaultBranch,
                    topicsCsv = repo.topics.joinToString(","),
                    licenseName = repo.license?.spdxId ?: repo.license?.name.orEmpty(),
                    isArchived = repo.archived,
                    isFork = repo.fork,
                    isPrivate = repo.private,
                    pushedAtMillis = VersionUtils.parseIsoToMillis(repo.pushedAt),
                    updatedAtMillis = VersionUtils.parseIsoToMillis(repo.updatedAt),
                    createdAtMillis = VersionUtils.parseIsoToMillis(repo.createdAt),
                    lastSyncedAtMillis = now,
                    latestTagName = latestRelease?.tagName ?: existing?.latestTagName,
                    latestReleaseName = latestRelease?.name?.takeIf { it.isNotBlank() }
                        ?: latestRelease?.tagName ?: existing?.latestReleaseName,
                    latestReleaseBody = latestRelease?.body ?: existing?.latestReleaseBody,
                    latestReleaseUrl = latestRelease?.htmlUrl ?: existing?.latestReleaseUrl,
                    latestReleasePublishedAtMillis = latestRelease?.let {
                        VersionUtils.parseIsoToMillis(it.publishedAt ?: it.createdAt)
                    } ?: existing?.latestReleasePublishedAtMillis ?: 0L,
                    latestIsPrerelease = latestRelease?.prerelease ?: existing?.latestIsPrerelease ?: false,
                    hasApkAsset = latestRelease?.assets?.any { VersionUtils.isApkAsset(it.name) }
                        ?: existing?.hasApkAsset ?: false,
                    hasReleaseAsset = latestRelease?.assets?.isNotEmpty()
                        ?: existing?.hasReleaseAsset ?: false,
                    primaryAssetName = preferredAsset?.name ?: existing?.primaryAssetName,
                    primaryAssetUrl = preferredAsset?.browserDownloadUrl ?: existing?.primaryAssetUrl,
                    primaryAssetSize = preferredAsset?.size ?: existing?.primaryAssetSize ?: 0L,
                    primaryAssetDownloads = preferredAsset?.downloadCount ?: existing?.primaryAssetDownloads ?: 0,
                    releaseCount = if (releases.isNotEmpty()) releases.size else (existing?.releaseCount ?: 0),
                    fallbackTagName = fallbackTag,
                    installedVersionTag = existing?.installedVersionTag,
                    installedAtMillis = existing?.installedAtMillis ?: 0L,
                    isPinned = existing?.isPinned ?: false,
                    isFavorite = existing?.isFavorite ?: false,
                    isCustomSource = existing?.isCustomSource ?: isCustom,
                    isHidden = existing?.isHidden ?: false,
                    userNote = existing?.userNote ?: ""
                )

                // Detect brand new update for tracked/installed apps
                val hadOlderRelease = existing?.latestTagName != null
                val discoveredNewRelease = latestRelease != null &&
                    hadOlderRelease &&
                    VersionUtils.compareVersions(latestRelease.tagName, existing.latestTagName) > 0
                val hasPendingUpdate = VersionUtils.isUpdateAvailable(
                    latestTag = entity.latestTagName,
                    installedTag = entity.installedVersionTag,
                    isPinned = entity.isPinned
                )

                if (discoveredNewRelease || (isBackground && hasPendingUpdate)) {
                    entity.latestTagName?.let { newTag ->
                        newUpdatesDetected.add(
                            DetectedUpdate(
                                repoFullName = entity.fullName,
                                repoName = entity.name,
                                installedVersion = entity.installedVersionTag,
                                newVersion = newTag,
                                releaseTitle = entity.latestReleaseName ?: newTag,
                                publishedAtMillis = entity.latestReleasePublishedAtMillis,
                                releaseBody = entity.latestReleaseBody.orEmpty(),
                                downloadUrl = entity.primaryAssetUrl ?: entity.latestReleaseUrl ?: entity.htmlUrl,
                                releasePageUrl = entity.latestReleaseUrl ?: entity.htmlUrl,
                                assetName = entity.primaryAssetName,
                                assetSizeBytes = entity.primaryAssetSize,
                                hasApkAsset = entity.hasApkAsset,
                                isPrerelease = entity.latestIsPrerelease
                            )
                        )
                    }
                    dao.insertActivity(
                        ActivityLogEntity(
                            repoFullName = entity.fullName,
                            actionType = "DISCOVER",
                            title = "New release for ${entity.name}",
                            subtitle = "Version ${entity.latestTagName} is available on GitHub"
                        )
                    )
                }

                updatedEntities.add(entity)
            }

            if (updatedEntities.isNotEmpty()) {
                dao.upsertApps(updatedEntities)
            }
            prefs.setLastSyncMillis(now)

            if (!isBackground) {
                dao.insertActivity(
                    ActivityLogEntity(
                        repoFullName = null,
                        actionType = "SYNC",
                        title = "Synced ${updatedEntities.size} repositories",
                        subtitle = if (usedWebFallback) {
                            "Via GitHub Web (API limit bypassed) · $totalReleases releases cached"
                        } else {
                            "From @$username · $totalReleases releases cached"
                        }
                    )
                )
            }

            SyncResult.Success(
                repoCount = updatedEntities.size,
                releasesFound = totalReleases,
                newUpdatesDetected = newUpdatesDetected,
                usedWebFallback = usedWebFallback
            )
        } catch (e: Exception) {
            SyncResult.Error(
                message = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Couldn't reach GitHub. Showing your cached shelf."
            )
        }
    }

    suspend fun addCustomRepo(owner: String, repo: String): Result<TrackedAppEntity> = withContext(Dispatchers.IO) {
        try {
            var usedFallback = false
            val dto = run {
                val repoResp = runCatching { network.api.getRepo(owner, repo) }.getOrNull()
                when {
                    repoResp?.isSuccessful == true -> repoResp.body()
                    repoResp?.code() == 404 -> {
                        return@withContext Result.failure(IllegalStateException("Repository $owner/$repo not found on GitHub"))
                    }
                    else -> {
                        usedFallback = true
                        network.webFallback.fetchSingleRepo(owner, repo)
                    }
                }
            } ?: return@withContext Result.failure(IllegalStateException("Couldn't load $owner/$repo from GitHub"))

            val currentPrefs = prefs.prefs.first()
            val releases = if (!usedFallback) {
                val relResp = runCatching { network.api.getRepoReleases(dto.owner.login, dto.name, 12) }.getOrNull()
                when {
                    relResp?.isSuccessful == true -> relResp.body().orEmpty().filter { !it.draft }
                    else -> network.webFallback.fetchReleasesFromAtom(dto.owner.login, dto.name)
                }
            } else {
                network.webFallback.fetchReleasesFromAtom(dto.owner.login, dto.name)
            }

            val releaseEntities = releases.map { rel ->
                ReleaseEntity(
                    id = rel.id,
                    repoFullName = dto.fullName,
                    repoName = dto.name,
                    owner = dto.owner.login,
                    ownerAvatarUrl = dto.owner.avatarUrl.orEmpty(),
                    tagName = rel.tagName,
                    releaseName = rel.name?.takeIf { it.isNotBlank() } ?: rel.tagName,
                    body = rel.body.orEmpty(),
                    isPrerelease = rel.prerelease,
                    htmlUrl = rel.htmlUrl,
                    publishedAtMillis = VersionUtils.parseIsoToMillis(rel.publishedAt ?: rel.createdAt),
                    assetsJson = runCatching { assetListAdapter.toJson(rel.assets) }.getOrDefault("[]"),
                    totalDownloads = rel.assets.sumOf { it.downloadCount },
                    hasApkAsset = rel.assets.any { VersionUtils.isApkAsset(it.name) },
                    authorLogin = rel.author?.login ?: dto.owner.login
                )
            }
            if (releaseEntities.isNotEmpty()) {
                dao.deleteReleasesForRepo(dto.fullName)
                dao.upsertReleases(releaseEntities)
            }

            val filtered = if (currentPrefs.includePrereleases) releases else releases.filter { !it.prerelease }.ifEmpty { releases }
            val latest = filtered.maxByOrNull { VersionUtils.parseIsoToMillis(it.publishedAt ?: it.createdAt) }
            val preferredAsset = latest?.let { pickPreferredAsset(it.assets, currentPrefs.abiPreference) }
            val existing = dao.getApp(dto.fullName)

            val entity = TrackedAppEntity(
                fullName = dto.fullName,
                repoId = dto.id,
                owner = dto.owner.login,
                name = dto.name,
                ownerAvatarUrl = dto.owner.avatarUrl.orEmpty(),
                description = dto.description.orEmpty(),
                htmlUrl = dto.htmlUrl,
                homepage = dto.homepage.orEmpty(),
                language = dto.language.orEmpty(),
                stars = dto.stargazersCount,
                forks = dto.forksCount,
                watchers = dto.watchersCount,
                openIssues = dto.openIssuesCount,
                defaultBranch = dto.defaultBranch,
                topicsCsv = dto.topics.joinToString(","),
                licenseName = dto.license?.spdxId ?: dto.license?.name.orEmpty(),
                isArchived = dto.archived,
                isFork = dto.fork,
                isPrivate = dto.private,
                pushedAtMillis = VersionUtils.parseIsoToMillis(dto.pushedAt),
                updatedAtMillis = VersionUtils.parseIsoToMillis(dto.updatedAt),
                createdAtMillis = VersionUtils.parseIsoToMillis(dto.createdAt),
                lastSyncedAtMillis = System.currentTimeMillis(),
                latestTagName = latest?.tagName,
                latestReleaseName = latest?.name?.takeIf { it.isNotBlank() } ?: latest?.tagName,
                latestReleaseBody = latest?.body,
                latestReleaseUrl = latest?.htmlUrl,
                latestReleasePublishedAtMillis = latest?.let { VersionUtils.parseIsoToMillis(it.publishedAt ?: it.createdAt) } ?: 0L,
                latestIsPrerelease = latest?.prerelease ?: false,
                hasApkAsset = latest?.assets?.any { VersionUtils.isApkAsset(it.name) } ?: false,
                hasReleaseAsset = latest?.assets?.isNotEmpty() ?: false,
                primaryAssetName = preferredAsset?.name,
                primaryAssetUrl = preferredAsset?.browserDownloadUrl,
                primaryAssetSize = preferredAsset?.size ?: 0L,
                primaryAssetDownloads = preferredAsset?.downloadCount ?: 0,
                releaseCount = releases.size,
                fallbackTagName = null,
                installedVersionTag = existing?.installedVersionTag,
                installedAtMillis = existing?.installedAtMillis ?: 0L,
                isPinned = existing?.isPinned ?: false,
                isFavorite = existing?.isFavorite ?: true,
                isCustomSource = true,
                isHidden = false,
                userNote = existing?.userNote ?: ""
            )
            dao.upsertApp(entity)
            dao.insertActivity(
                ActivityLogEntity(
                    repoFullName = entity.fullName,
                    actionType = "SOURCE",
                    title = "Added ${entity.fullName}",
                    subtitle = if (latest != null) "Latest release ${latest.tagName}" else "Tracking repository updates"
                )
            )
            Result.success(entity)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun removeCustomApp(fullName: String) {
        dao.deleteReleasesForRepo(fullName)
        dao.deleteApp(fullName)
        dao.insertActivity(
            ActivityLogEntity(
                repoFullName = fullName,
                actionType = "SOURCE",
                title = "Removed $fullName",
                subtitle = "No longer tracked in your shelf"
            )
        )
    }

    suspend fun markVersionInstalled(app: TrackedAppEntity, versionTag: String?) {
        val now = if (versionTag != null) System.currentTimeMillis() else 0L
        dao.updateInstalledVersion(app.fullName, versionTag, now)
        dao.insertActivity(
            ActivityLogEntity(
                repoFullName = app.fullName,
                actionType = "INSTALL",
                title = if (versionTag != null) "Installed ${app.name} $versionTag" else "Cleared installed status for ${app.name}",
                subtitle = app.fullName
            )
        )
    }

    suspend fun markVersionInstalledByFullName(fullName: String, versionTag: String) {
        val app = dao.getApp(fullName) ?: return
        markVersionInstalled(app, versionTag)
    }

    suspend fun logDownloadOpened(app: TrackedAppEntity, assetOrReleaseLabel: String) {
        dao.insertActivity(
            ActivityLogEntity(
                repoFullName = app.fullName,
                actionType = "DOWNLOAD",
                title = assetOrReleaseLabel,
                subtitle = app.fullName
            )
        )
    }

    suspend fun logDownloadByFullName(fullName: String, label: String) {
        val app = dao.getApp(fullName) ?: return
        logDownloadOpened(app, label)
    }

    suspend fun getLatestReleaseForRepo(fullName: String): ReleaseEntity? = withContext(Dispatchers.IO) {
        dao.observeReleasesForRepo(fullName).first().firstOrNull()
    }

    suspend fun togglePinned(app: TrackedAppEntity) {
        val newValue = !app.isPinned
        dao.updatePinned(app.fullName, newValue)
        dao.insertActivity(
            ActivityLogEntity(
                repoFullName = app.fullName,
                actionType = "PIN",
                title = if (newValue) "Pinned ${app.name}" else "Unpinned ${app.name}",
                subtitle = if (newValue) "Update alerts paused for this app" else "Update alerts resumed"
            )
        )
    }

    suspend fun toggleFavorite(app: TrackedAppEntity) {
        dao.updateFavorite(app.fullName, !app.isFavorite)
    }

    suspend fun saveUserNote(app: TrackedAppEntity, note: String) {
        dao.updateUserNote(app.fullName, note.trim())
        if (note.isNotBlank()) {
            dao.insertActivity(
                ActivityLogEntity(
                    repoFullName = app.fullName,
                    actionType = "NOTE",
                    title = "Updated note on ${app.name}",
                    subtitle = note.trim().take(60)
                )
            )
        }
    }

    suspend fun updateGithubUsername(newUsername: String) {
        val cleaned = newUsername.trim()
        if (cleaned.isNotEmpty()) {
            prefs.setGithubUsername(cleaned)
            dao.clearOldOwnerRepos(cleaned)
        }
    }

    suspend fun updateGithubToken(token: String) = prefs.setGithubToken(token)
    suspend fun updateIncludePrereleases(include: Boolean) = prefs.setIncludePrereleases(include)
    suspend fun updateNotifyNewReleases(notify: Boolean) = prefs.setNotifyNewReleases(notify)
    suspend fun updateCheckIntervalMinutes(minutes: Int) = prefs.setCheckIntervalMinutes(minutes)

    suspend fun getSampleUpdateForNotification(): DetectedUpdate? = withContext(Dispatchers.IO) {
        val apps = dao.getAllAppsSnapshot()
        val candidate = apps.firstOrNull {
            VersionUtils.isUpdateAvailable(it.latestTagName, it.installedVersionTag, it.isPinned)
        } ?: apps.firstOrNull { !it.latestTagName.isNullOrBlank() }
        ?: return@withContext null

        DetectedUpdate(
            repoFullName = candidate.fullName,
            repoName = candidate.name,
            installedVersion = candidate.installedVersionTag,
            newVersion = candidate.latestTagName ?: "latest",
            releaseTitle = candidate.latestReleaseName ?: candidate.latestTagName ?: candidate.name,
            publishedAtMillis = candidate.latestReleasePublishedAtMillis.takeIf { it > 0L }
                ?: candidate.pushedAtMillis,
            releaseBody = candidate.latestReleaseBody.orEmpty(),
            downloadUrl = candidate.primaryAssetUrl ?: candidate.latestReleaseUrl ?: candidate.htmlUrl,
            releasePageUrl = candidate.latestReleaseUrl ?: candidate.htmlUrl,
            assetName = candidate.primaryAssetName,
            assetSizeBytes = candidate.primaryAssetSize,
            hasApkAsset = candidate.hasApkAsset,
            isPrerelease = candidate.latestIsPrerelease
        )
    }
    suspend fun updateThemeMode(mode: ThemeMode) = prefs.setThemeMode(mode)
    suspend fun updateAbiPreference(abi: AbiPreference) = prefs.setAbiPreference(abi)
    suspend fun updateIncludeForks(include: Boolean) = prefs.setIncludeForks(include)
    suspend fun updateShowReposWithoutReleases(show: Boolean) = prefs.setShowReposWithoutReleases(show)

    suspend fun clearActivityLog() = dao.clearActivityLog()

    suspend fun clearCache() {
        dao.clearReleases()
        dao.clearActivityLog()
        prefs.setLastSyncMillis(0L)
    }

    suspend fun buildExportJson(): String = withContext(Dispatchers.IO) {
        val currentPrefs = prefs.prefs.first()
        val apps = dao.getAllAppsSnapshot()
        val root = JSONObject()
        root.put("exportedFrom", "PatchBox")
        root.put("githubUsername", currentPrefs.githubUsername)
        root.put("exportedAt", System.currentTimeMillis())
        val array = JSONArray()
        apps.forEach { app ->
            val obj = JSONObject()
            obj.put("fullName", app.fullName)
            obj.put("url", app.htmlUrl)
            obj.put("latestTag", app.latestTagName ?: JSONObject.NULL)
            obj.put("installedVersion", app.installedVersionTag ?: JSONObject.NULL)
            obj.put("isPinned", app.isPinned)
            obj.put("isFavorite", app.isFavorite)
            obj.put("isCustomSource", app.isCustomSource)
            obj.put("note", app.userNote)
            array.put(obj)
        }
        root.put("apps", array)
        root.toString(2)
    }

    private fun rateLimitMessage(): String {
        val info = network.rateLimit.value
        val resetSec = info.resetEpochSeconds
        return if (resetSec != null && resetSec > 0) {
            val mins = ((resetSec * 1000L - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1L)
            "GitHub API rate limit reached. Resets in ~${mins} min, or add a personal token in Settings."
        } else {
            "GitHub API rate limit reached. Add a personal token in Settings for 5,000 requests/hr."
        }
    }
}

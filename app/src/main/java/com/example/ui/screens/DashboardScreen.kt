package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.install.ApkInstallState
import com.example.data.local.ReleaseEntity
import com.example.data.local.TrackedAppEntity
import com.example.domain.VersionUtils
import com.example.ui.PatchBoxUiState
import com.example.ui.components.AppGlyphAvatar
import com.example.ui.components.AppVersionStatusBadge
import com.example.ui.components.EmptyShelfState
import com.example.ui.components.ErrorNoticeBanner
import com.example.ui.components.LanguageDot
import com.example.ui.components.MarkdownLiteText
import com.example.ui.components.StatusPill
import com.example.ui.components.UpdateDetailsBreakdownCard
import com.example.ui.theme.LocalPatchBoxColors
import com.example.ui.theme.SpaceGroteskFamily
import com.example.util.ExternalIntents
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    uiState: PatchBoxUiState,
    installStates: Map<String, ApkInstallState>,
    onRefresh: () -> Unit,
    onDismissError: () -> Unit,
    onOpenAppDetail: (String) -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenReleases: () -> Unit,
    onOpenAddRepo: () -> Unit,
    onStartInternalUpdate: (TrackedAppEntity) -> Unit,
    onResumeInstall: (TrackedAppEntity, String, String, String) -> Unit,
    onCancelDownload: (String) -> Unit,
    onAllowUnknownSources: () -> Unit,
    onDownloadOpened: (TrackedAppEntity, String) -> Unit,
    onQuickMarkInstalled: (TrackedAppEntity, String) -> Unit
) {
    val context = LocalContext.current
    val ext = LocalPatchBoxColors.current
    val greeting = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    val updates = uiState.updatesReady
    val recentReleases = remember(uiState.releases) { uiState.releases.take(4) }
    val activeRepos = remember(uiState.apps) {
        uiState.apps.sortedByDescending { maxOf(it.latestReleasePublishedAtMillis, it.pushedAtMillis) }.take(6)
    }

    PullToRefreshBox(
        isRefreshing = uiState.isSyncing,
        onRefresh = onRefresh,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("dashboard_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar greeting + sync action
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = greeting,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "PatchBox",
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = onOpenAddRepo,
                            modifier = Modifier.testTag("dashboard_add_repo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add GitHub repository"
                            )
                        }
                        IconButton(
                            onClick = onRefresh,
                            enabled = !uiState.isSyncing,
                            modifier = Modifier.testTag("dashboard_sync_button")
                        ) {
                            if (uiState.isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Sync with GitHub"
                                )
                            }
                        }
                    }
                }
            }

            // Error banner if any
            item {
                AnimatedVisibility(visible = uiState.errorBanner != null) {
                    uiState.errorBanner?.let { msg ->
                        ErrorNoticeBanner(
                            message = msg,
                            onDismiss = onDismissError,
                            onRetry = onRefresh,
                            modifier = Modifier.widthIn(max = 840.dp)
                        )
                    }
                }
            }

            // Developer Shelf Hero Card
            item {
                val profile = uiState.ownerProfile
                val username = profile?.login ?: uiState.prefs.githubUsername
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp)
                        .testTag("hero_profile_card"),
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF14533C),
                    tonalElevation = 2.dp
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_hub_banner),
                            contentDescription = null,
                            modifier = Modifier.matchParentSize(),
                            contentScale = ContentScale.Crop
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color(0x88103D2C),
                                            Color(0xD60C2F22)
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                if (!profile?.avatarUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = profile?.avatarUrl,
                                        contentDescription = "$username avatar",
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(CircleShape)
                                            .background(Color(0x33FFFFFF)),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    AppGlyphAvatar(appName = username, size = 54.dp)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = profile?.displayName ?: username,
                                        fontFamily = SpaceGroteskFamily,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Color(0xFFF6F4EF),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "github.com/$username",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFB5F2D5)
                                    )
                                }
                                Surface(
                                    color = Color(0x2EFFFFFF),
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.clickable {
                                        ExternalIntents.openExternalUrl(context, "https://github.com/$username")
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "GitHub",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color(0xFFF6F4EF)
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                            contentDescription = "Open GitHub profile",
                                            tint = Color(0xFFF6F4EF),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }

                            if (!profile?.bio.isNullOrBlank()) {
                                Text(
                                    text = profile!!.bio,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFE0EFE8),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Stats strip
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HeroMetricPill(
                                    value = uiState.apps.size.toString(),
                                    label = "Repos",
                                    modifier = Modifier.weight(1f)
                                )
                                HeroMetricPill(
                                    value = uiState.installedApps.size.toString(),
                                    label = "Installed",
                                    modifier = Modifier.weight(1f)
                                )
                                HeroMetricPill(
                                    value = updates.size.toString(),
                                    label = "Updates",
                                    highlight = updates.isNotEmpty(),
                                    modifier = Modifier.weight(1f)
                                )
                                HeroMetricPill(
                                    value = VersionUtils.formatCompactCount(uiState.totalStars),
                                    label = "Stars",
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            // Subtle live sync footer
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val syncLabel = when {
                                    uiState.isSyncing -> "Checking GitHub releases…"
                                    uiState.prefs.lastSyncMillis > 0L && uiState.rateLimit.usingWebFallback ->
                                        "Synced via Web · ${VersionUtils.formatRelativeTime(uiState.prefs.lastSyncMillis)}"
                                    uiState.prefs.lastSyncMillis > 0L ->
                                        "Synced ${VersionUtils.formatRelativeTime(uiState.prefs.lastSyncMillis)}"
                                    uiState.errorBanner != null -> "Offline · waiting to sync"
                                    else -> "Ready to sync"
                                }
                                Text(
                                    text = syncLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFCDE9DC)
                                )
                                val rightBadge = when {
                                    uiState.rateLimit.usingWebFallback -> "Web mode · no limit"
                                    uiState.rateLimit.remaining != null -> "${uiState.rateLimit.remaining} API calls left"
                                    else -> null
                                }
                                if (rightBadge != null) {
                                    Text(
                                        text = rightBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xB3F6F4EF)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Empty initial state (only when no cached apps and not loading)
            if (uiState.apps.isEmpty() && !uiState.isSyncing) {
                item {
                    EmptyShelfState(
                        title = "Your shelf is warming up",
                        subtitle = "We couldn't load repositories for @${uiState.prefs.githubUsername} yet. Pull down to refresh or add a GitHub repo directly.",
                        actionLabel = "Add Repository",
                        onAction = onOpenAddRepo
                    )
                }
            }

            // Updates Ready Section
            if (updates.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Updates Ready (${updates.size})",
                        actionLabel = "See All",
                        onAction = onOpenLibrary,
                        modifier = Modifier.widthIn(max = 840.dp)
                    )
                }
                items(updates, key = { "update_${it.fullName}" }) { app ->
                    UpdateReadyCard(
                        app = app,
                        installState = installStates[app.fullName] ?: ApkInstallState.Idle,
                        onOpenDetail = { onOpenAppDetail(app.fullName) },
                        onGetUpdate = {
                            if (app.hasApkAsset) {
                                onStartInternalUpdate(app)
                            } else {
                                val url = app.latestReleaseUrl ?: app.htmlUrl
                                onDownloadOpened(app, "${app.name} ${app.latestTagName.orEmpty()}")
                                ExternalIntents.openExternalUrl(context, url)
                            }
                        },
                        onResumeInstall = { path, asset, ver ->
                            onResumeInstall(app, path, asset, ver)
                        },
                        onCancelDownload = { onCancelDownload(app.fullName) },
                        onAllowUnknownSources = onAllowUnknownSources,
                        onMarkUpdated = {
                            app.latestTagName?.let { onQuickMarkInstalled(app, it) }
                        },
                        modifier = Modifier.widthIn(max = 840.dp)
                    )
                }
            } else if (uiState.installedApps.isNotEmpty()) {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 840.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = ext.upToDateBg,
                        border = BorderStroke(1.dp, ext.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = ext.upToDateFg,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Everything tracked is up to date",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = ext.upToDateFg
                                )
                                Text(
                                    text = "${uiState.installedApps.size} installed app(s) checked against latest GitHub releases.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.upToDateFg.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
            }

            // Active Shelf Horizontal Carousel
            if (activeRepos.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "On Your Shelf",
                        actionLabel = "Library",
                        onAction = onOpenLibrary,
                        modifier = Modifier.widthIn(max = 840.dp)
                    )
                }
                item {
                    LazyRow(
                        modifier = Modifier.widthIn(max = 840.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(activeRepos, key = { "shelf_${it.fullName}" }) { app ->
                            ShelfAppMiniCard(
                                app = app,
                                onClick = { onOpenAppDetail(app.fullName) }
                            )
                        }
                    }
                }
            }

            // Recent Release Notes Feed Preview
            if (recentReleases.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Latest Release Notes",
                        actionLabel = "Full Feed",
                        onAction = onOpenReleases,
                        modifier = Modifier.widthIn(max = 840.dp)
                    )
                }
                items(recentReleases, key = { "dash_rel_${it.id}" }) { release ->
                    ReleasePreviewCard(
                        release = release,
                        onOpenDetail = { onOpenAppDetail(release.repoFullName) },
                        modifier = Modifier.widthIn(max = 840.dp)
                    )
                }
            } else if (uiState.apps.isNotEmpty()) {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 840.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, ext.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "No published GitHub Releases yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "All ${uiState.apps.size} repositories from @${uiState.prefs.githubUsername} are already in your Library. Whenever you publish a GitHub Release with an APK or changelog, it will appear right here automatically.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = onOpenAddRepo,
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("Track another repo")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroMetricPill(
    value: String,
    label: String,
    highlight: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = if (highlight) Color(0xFFD97E2A) else Color(0x22FFFFFF),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontFamily = SpaceGroteskFamily,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
                color = Color(0xFFF6F4EF),
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xDCF6F4EF),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        TextButton(onClick = onAction) {
            Text(actionLabel)
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun UpdateReadyCard(
    app: TrackedAppEntity,
    installState: ApkInstallState,
    onOpenDetail: () -> Unit,
    onGetUpdate: () -> Unit,
    onResumeInstall: (String, String, String) -> Unit,
    onCancelDownload: () -> Unit,
    onAllowUnknownSources: () -> Unit,
    onMarkUpdated: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenDetail)
    ) {
        UpdateDetailsBreakdownCard(
            app = app,
            installState = installState,
            onUpdateNow = onGetUpdate,
            onResumeInstall = onResumeInstall,
            onCancelDownload = onCancelDownload,
            onAllowUnknownSources = onAllowUnknownSources,
            onMarkInstalled = onMarkUpdated,
            compactPreview = true
        )
    }
}

@Composable
private fun ShelfAppMiniCard(
    app: TrackedAppEntity,
    onClick: () -> Unit
) {
    val ext = LocalPatchBoxColors.current
    val hasUpdate = VersionUtils.isUpdateAvailable(app.latestTagName, app.installedVersionTag, app.isPinned)
    Surface(
        modifier = Modifier
            .width(172.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                AppGlyphAvatar(appName = app.name, size = 44.dp, hasApk = app.hasApkAsset)
                if (app.stars > 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = VersionUtils.formatCompactCount(app.stars),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = VersionUtils.formatPrettyRepoName(app.name),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.latestTagName
                        ?: app.fallbackTagName
                        ?: "Updated ${VersionUtils.formatRelativeTime(app.pushedAtMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(modifier = Modifier.height(24.dp), contentAlignment = Alignment.CenterStart) {
                when {
                    hasUpdate || !app.installedVersionTag.isNullOrBlank() || app.isPinned || app.hasApkAsset -> {
                        AppVersionStatusBadge(
                            hasUpdate = hasUpdate,
                            isInstalled = !app.installedVersionTag.isNullOrBlank(),
                            isPinned = app.isPinned,
                            isPrerelease = app.latestIsPrerelease,
                            hasApk = app.hasApkAsset
                        )
                    }
                    app.language.isNotBlank() -> LanguageDot(language = app.language)
                }
            }
        }
    }
}

@Composable
private fun ReleasePreviewCard(
    release: ReleaseEntity,
    onOpenDetail: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalPatchBoxColors.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenDetail),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AppGlyphAvatar(appName = release.repoName, size = 38.dp, hasApk = release.hasApkAsset)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = VersionUtils.formatPrettyRepoName(release.repoName),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${release.tagName} · ${VersionUtils.formatRelativeTime(release.publishedAtMillis)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (release.isPrerelease) {
                    StatusPill(
                        label = "Pre",
                        containerColor = ext.updateBadgeBg,
                        contentColor = ext.updateBadgeFg
                    )
                }
            }
            MarkdownLiteText(markdown = release.body, maxBlocks = 2)
        }
    }
}

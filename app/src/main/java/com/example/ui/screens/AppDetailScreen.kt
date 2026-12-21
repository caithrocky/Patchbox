package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.ForkRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.install.ApkInstallState
import com.example.data.local.ReleaseEntity
import com.example.data.local.TrackedAppEntity
import com.example.data.model.GitHubAssetDto
import com.example.domain.VersionUtils
import com.example.ui.components.AppGlyphAvatar
import com.example.ui.components.AppVersionStatusBadge
import com.example.ui.components.LanguageDot
import com.example.ui.components.MarkdownLiteText
import com.example.ui.components.MarkInstalledDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.UpdateDetailsBreakdownCard
import com.example.ui.theme.LocalPatchBoxColors
import com.example.ui.theme.MonoCodeStyle
import com.example.util.ExternalIntents

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDetailScreen(
    app: TrackedAppEntity?,
    releases: List<ReleaseEntity>,
    installState: ApkInstallState,
    decodeAssets: (String) -> List<GitHubAssetDto>,
    onBack: () -> Unit,
    onStartInternalUpdate: (TrackedAppEntity, GitHubAssetDto?) -> Unit,
    onResumeInstall: (TrackedAppEntity, String, String, String) -> Unit,
    onCancelDownload: () -> Unit,
    onAllowUnknownSources: () -> Unit,
    onMarkInstalled: (TrackedAppEntity, String?) -> Unit,
    onDownloadOpened: (TrackedAppEntity, String) -> Unit,
    onTogglePinned: (TrackedAppEntity) -> Unit,
    onToggleFavorite: (TrackedAppEntity) -> Unit,
    onSaveNote: (TrackedAppEntity, String) -> Unit,
    onRemoveCustom: (TrackedAppEntity) -> Unit
) {
    val context = LocalContext.current
    val ext = LocalPatchBoxColors.current

    var showInstalledDialog by remember { mutableStateOf(false) }
    var showNoteDialog by remember { mutableStateOf(false) }
    var showRemoveConfirm by remember { mutableStateOf(false) }
    var expandedHistoryId by remember { mutableStateOf<Long?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Text(
                        text = app?.let { VersionUtils.formatPrettyRepoName(it.name) } ?: "App Details",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    if (app != null) {
                        IconButton(
                            onClick = {
                                val targetUrl = app.latestReleaseUrl ?: app.htmlUrl
                                ExternalIntents.shareText(
                                    context,
                                    app.name,
                                    "${app.fullName}${app.latestTagName?.let { " $it" }.orEmpty()}\n$targetUrl"
                                )
                            },
                            modifier = Modifier.testTag("detail_share_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share link")
                        }
                        IconButton(
                            onClick = { ExternalIntents.openExternalUrl(context, app.htmlUrl) },
                            modifier = Modifier.testTag("detail_github_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open on GitHub")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (app == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Repository not found in local shelf",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(onClick = onBack) { Text("Go Back") }
            }
            return@Scaffold
        }

        val hasUpdate = VersionUtils.isUpdateAvailable(app.latestTagName, app.installedVersionTag, app.isPinned)
        val latestRelease = releases.firstOrNull { it.tagName == app.latestTagName } ?: releases.firstOrNull()
        val latestAssets = remember(latestRelease?.assetsJson) {
            latestRelease?.let { decodeAssets(it.assetsJson) }.orEmpty()
        }
        val topics = remember(app.topicsCsv) {
            app.topicsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Repo Header Card
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        AppGlyphAvatar(appName = app.name, size = 64.dp, hasApk = app.hasApkAsset)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = VersionUtils.formatPrettyRepoName(app.name),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = app.fullName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AppVersionStatusBadge(
                                    hasUpdate = hasUpdate,
                                    isInstalled = !app.installedVersionTag.isNullOrBlank(),
                                    isPinned = app.isPinned,
                                    isPrerelease = app.latestIsPrerelease,
                                    hasApk = app.hasApkAsset
                                )
                                if (app.isArchived) {
                                    StatusPill(
                                        label = "Archived",
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (app.description.isNotBlank()) {
                        Text(
                            text = app.description,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Metrics row
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, ext.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (app.language.isNotBlank()) {
                                LanguageDot(language = app.language)
                            }
                            MetricBadge(Icons.Rounded.Star, VersionUtils.formatCompactCount(app.stars), "stars")
                            MetricBadge(Icons.Rounded.ForkRight, VersionUtils.formatCompactCount(app.forks), "forks")
                            MetricBadge(Icons.Rounded.BugReport, VersionUtils.formatCompactCount(app.openIssues), "issues")
                            if (app.licenseName.isNotBlank()) {
                                Text(
                                    text = app.licenseName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (topics.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            topics.forEach { topic ->
                                StatusPill(
                                    label = "#$topic",
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Dedicated Full Update Breakdown (version jump, exact timestamp, improved features, fixes, breaking changes)
            if (hasUpdate || latestRelease != null) {
                item {
                    val downloadUrl = app.primaryAssetUrl ?: app.latestReleaseUrl ?: app.htmlUrl
                    UpdateDetailsBreakdownCard(
                        app = app,
                        installState = installState,
                        onUpdateNow = {
                            if (app.hasApkAsset) {
                                onStartInternalUpdate(app, null)
                            } else {
                                onDownloadOpened(app, "${app.name} ${app.latestTagName.orEmpty()}")
                                ExternalIntents.openExternalUrl(context, downloadUrl)
                            }
                        },
                        onResumeInstall = { path, asset, ver ->
                            onResumeInstall(app, path, asset, ver)
                        },
                        onCancelDownload = onCancelDownload,
                        onAllowUnknownSources = onAllowUnknownSources,
                        onMarkInstalled = {
                            val tag = app.latestTagName ?: latestRelease?.tagName
                            if (!tag.isNullOrBlank()) {
                                onMarkInstalled(app, tag)
                            } else {
                                showInstalledDialog = true
                            }
                        },
                        compactPreview = false,
                        modifier = Modifier.widthIn(max = 840.dp)
                    )
                }
            }

            // Version Status & Actions Card
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (hasUpdate) ext.updateBadgeBg else ext.cardBorder
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            VersionCompareBox(
                                label = "Installed",
                                version = app.installedVersionTag ?: "Not tracked",
                                highlighted = false,
                                modifier = Modifier.weight(1f)
                            )
                            VersionCompareBox(
                                label = "Latest on GitHub",
                                version = app.latestTagName ?: app.fallbackTagName ?: "No release",
                                highlighted = hasUpdate,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        val downloadUrl = app.primaryAssetUrl ?: app.latestReleaseUrl ?: app.htmlUrl
                        val primaryLabel = when {
                            hasUpdate && app.hasApkAsset -> "Get Update APK (${VersionUtils.formatFileSize(app.primaryAssetSize)})"
                            hasUpdate -> "Open Update Release"
                            app.hasApkAsset -> "Download APK (${VersionUtils.formatFileSize(app.primaryAssetSize)})"
                            app.latestReleaseUrl != null -> "Open Latest Release"
                            else -> "Open Repository on GitHub"
                        }

                        Button(
                            onClick = {
                                if (app.hasApkAsset) {
                                    onStartInternalUpdate(app, null)
                                } else {
                                    onDownloadOpened(app, app.primaryAssetName ?: "${app.name} ${app.latestTagName.orEmpty()}")
                                    ExternalIntents.openExternalUrl(context, downloadUrl)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("detail_primary_action")
                        ) {
                            Icon(
                                imageVector = if (app.hasApkAsset || hasUpdate) Icons.Rounded.Download else Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(primaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { showInstalledDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("detail_mark_installed_button")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (app.installedVersionTag.isNullOrBlank()) "Mark Installed" else "Change Version",
                                    maxLines = 1
                                )
                            }
                            if (app.homepage.isNotBlank() && ExternalIntents.isSafeHttpsUrl(app.homepage)) {
                                OutlinedButton(
                                    onClick = { ExternalIntents.openExternalUrl(context, app.homepage) }
                                ) {
                                    Text("Website")
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = app.isPinned,
                                onClick = { onTogglePinned(app) },
                                label = { Text(if (app.isPinned) "Pinned" else "Pin Version") },
                                leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.testTag("detail_pin_chip")
                            )
                            FilterChip(
                                selected = app.isFavorite,
                                onClick = { onToggleFavorite(app) },
                                label = { Text(if (app.isFavorite) "Favorited" else "Favorite") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (app.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("detail_favorite_chip")
                            )
                            FilterChip(
                                selected = app.userNote.isNotBlank(),
                                onClick = { showNoteDialog = true },
                                label = { Text(if (app.userNote.isNotBlank()) "Edit Note" else "Add Note") },
                                leadingIcon = { Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.testTag("detail_note_chip")
                            )
                            if (app.isCustomSource) {
                                FilterChip(
                                    selected = false,
                                    onClick = { showRemoveConfirm = true },
                                    label = { Text("Remove") },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                )
                            }
                        }

                        // Subtle transparent note about compliant browser handoff
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    MaterialTheme.colorScheme.surfaceContainerLow,
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "APK updates download directly inside PatchBox, verify SHA-256 checksums when provided, and install via Android PackageInstaller.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Personal Note Card
            if (app.userNote.isNotBlank()) {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 840.dp)
                            .clickable { showNoteDialog = true },
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, ext.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Your Note",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = app.userNote,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Downloadable Release Assets
            if (latestAssets.isNotEmpty()) {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 840.dp),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, ext.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Release Assets (${latestAssets.size})",
                                style = MaterialTheme.typography.titleMedium
                            )
                            latestAssets.forEachIndexed { idx, asset ->
                                if (idx > 0) HorizontalDivider(color = ext.cardBorder)
                                AssetRow(
                                    asset = asset,
                                    onOpenDownload = {
                                        if (VersionUtils.isApkAsset(asset.name)) {
                                            onStartInternalUpdate(app, asset)
                                        } else {
                                            onDownloadOpened(app, asset.name)
                                            ExternalIntents.openExternalUrl(context, asset.browserDownloadUrl)
                                        }
                                    },
                                    onCopyHash = { hash ->
                                        ExternalIntents.copyToClipboard(context, "SHA-256", hash)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Latest Release Notes
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, ext.cardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "What's New",
                                style = MaterialTheme.typography.titleLarge
                            )
                            if (latestRelease != null) {
                                Text(
                                    text = "${latestRelease.tagName} · ${VersionUtils.formatFullDateTime(latestRelease.publishedAtMillis)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (latestRelease != null) {
                            MarkdownLiteText(markdown = latestRelease.body)
                        } else {
                            Text(
                                text = "This repository hasn't published any GitHub Releases yet. Last commit pushed ${VersionUtils.formatRelativeTime(app.pushedAtMillis)} on branch '${app.defaultBranch}'.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Older Release History
            if (releases.size > 1) {
                item {
                    Text(
                        text = "Release History (${releases.size})",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 840.dp)
                    )
                }
                items(releases.drop(1), key = { "hist_${it.id}" }) { rel ->
                    val expanded = expandedHistoryId == rel.id
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 840.dp)
                            .clickable { expandedHistoryId = if (expanded) null else rel.id },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, ext.cardBorder)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rel.releaseName,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${rel.tagName} · ${VersionUtils.formatShortDate(rel.publishedAtMillis)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (rel.isPrerelease) {
                                    StatusPill("Pre", ext.updateBadgeBg, ext.updateBadgeFg)
                                }
                                Icon(
                                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (expanded) "Collapse" else "Expand"
                                )
                            }
                            AnimatedVisibility(visible = expanded) {
                                Column(
                                    modifier = Modifier.padding(top = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    MarkdownLiteText(markdown = rel.body)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilledTonalButton(
                                            onClick = { onMarkInstalled(app, rel.tagName) }
                                        ) {
                                            Text("Mark ${rel.tagName} Installed")
                                        }
                                        OutlinedButton(
                                            onClick = { ExternalIntents.openExternalUrl(context, rel.htmlUrl) }
                                        ) {
                                            Text("Open")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showInstalledDialog && app != null) {
        MarkInstalledDialog(
            appName = VersionUtils.formatPrettyRepoName(app.name),
            currentInstalled = app.installedVersionTag,
            suggestedTag = app.latestTagName ?: app.fallbackTagName,
            onDismiss = { showInstalledDialog = false },
            onSave = { tag ->
                onMarkInstalled(app, tag)
                showInstalledDialog = false
            }
        )
    }

    if (showNoteDialog && app != null) {
        var noteText by remember(app.userNote) { mutableStateOf(app.userNote) }
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            title = { Text("Personal Note") },
            text = {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Note for ${app.name}") },
                    placeholder = { Text("e.g., Use arm64 build on Pixel") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onSaveNote(app, noteText)
                    showNoteDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showNoteDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showRemoveConfirm && app != null) {
        AlertDialog(
            onDismissRequest = { showRemoveConfirm = false },
            title = { Text("Remove ${app.name}?") },
            text = { Text("This stops tracking ${app.fullName} and deletes its cached release notes from PatchBox.") },
            confirmButton = {
                Button(onClick = {
                    onRemoveCustom(app)
                    showRemoveConfirm = false
                    onBack()
                }) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun MetricBadge(icon: androidx.compose.ui.graphics.vector.ImageVector, value: String, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
        Text(text = value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun VersionCompareBox(
    label: String,
    version: String,
    highlighted: Boolean,
    modifier: Modifier = Modifier
) {
    val ext = LocalPatchBoxColors.current
    Surface(
        modifier = modifier,
        color = if (highlighted) ext.updateBadgeBg else MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = if (highlighted) ext.updateBadgeFg else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = version,
                style = MonoCodeStyle,
                fontWeight = FontWeight.SemiBold,
                color = if (highlighted) ext.updateBadgeFg else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AssetRow(
    asset: GitHubAssetDto,
    onOpenDownload: () -> Unit,
    onCopyHash: (String) -> Unit
) {
    val abi = remember(asset.name) { VersionUtils.detectAbi(asset.name) }
    val isApk = remember(asset.name) { VersionUtils.isApkAsset(asset.name) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenDownload)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isApk) Icons.Rounded.Android else Icons.Rounded.Download,
                contentDescription = null,
                tint = if (isApk) LocalPatchBoxColors.current.success else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = asset.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$abi · ${VersionUtils.formatFileSize(asset.size)} · ${VersionUtils.formatCompactCount(asset.downloadCount)} dl",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!asset.digest.isNullOrBlank()) {
                IconButton(onClick = { onCopyHash(asset.digest) }) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy checksum",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

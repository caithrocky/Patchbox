package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ReleaseEntity
import com.example.data.model.GitHubAssetDto
import com.example.domain.VersionUtils
import com.example.ui.PatchBoxUiState
import com.example.ui.components.AppGlyphAvatar
import com.example.ui.components.EmptyShelfState
import com.example.ui.components.MarkdownLiteText
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalPatchBoxColors
import com.example.util.ExternalIntents

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReleasesScreen(
    uiState: PatchBoxUiState,
    decodeAssets: (String) -> List<GitHubAssetDto>,
    onRefresh: () -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleApkOnly: () -> Unit,
    onToggleHidePrereleases: () -> Unit,
    onStartInternalApkDownload: (repoFullName: String, asset: GitHubAssetDto) -> Unit,
    onOpenAppDetail: (String) -> Unit,
    onOpenAddRepo: () -> Unit
) {
    val context = LocalContext.current
    val releases = uiState.filteredReleases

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
                .testTag("releases_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp)
                ) {
                    Text(
                        text = "Releases",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Chronological changelogs across your tracked GitHub repos",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = uiState.releaseSearchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search version tags or release notes…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (uiState.releaseSearchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = LocalPatchBoxColors.current.cardBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp)
                        .testTag("releases_search_input")
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.releaseApkOnly,
                        onClick = onToggleApkOnly,
                        label = { Text("APK Assets Only") },
                        modifier = Modifier.testTag("releases_apk_filter")
                    )
                    FilterChip(
                        selected = uiState.hidePrereleasesInFeed,
                        onClick = onToggleHidePrereleases,
                        label = { Text("Stable Only") },
                        modifier = Modifier.testTag("releases_stable_filter")
                    )
                }
            }

            if (releases.isEmpty()) {
                item {
                    EmptyShelfState(
                        title = "No releases in timeline",
                        subtitle = "Track a GitHub repository that publishes Releases (or adjust your filters) to read changelogs here.",
                        actionLabel = "Track Repository",
                        onAction = onOpenAddRepo
                    )
                }
            } else {
                items(releases, key = { it.id }) { release ->
                    val assets = remember(release.assetsJson) { decodeAssets(release.assetsJson) }
                    ReleaseTimelineCard(
                        release = release,
                        assets = assets,
                        onOpenDetail = { onOpenAppDetail(release.repoFullName) },
                        onAssetClick = { asset ->
                            if (VersionUtils.isApkAsset(asset.name)) {
                                onStartInternalApkDownload(release.repoFullName, asset)
                            } else {
                                ExternalIntents.openExternalUrl(context, asset.browserDownloadUrl)
                            }
                        },
                        onOpenReleasePage = { ExternalIntents.openExternalUrl(context, release.htmlUrl) },
                        onShare = {
                            ExternalIntents.shareText(
                                context,
                                "${release.repoName} ${release.tagName}",
                                "${release.repoFullName} ${release.tagName}\n${release.htmlUrl}"
                            )
                        },
                        modifier = Modifier.widthIn(max = 840.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ReleaseTimelineCard(
    release: ReleaseEntity,
    assets: List<GitHubAssetDto>,
    onOpenDetail: () -> Unit,
    onAssetClick: (GitHubAssetDto) -> Unit,
    onOpenReleasePage: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalPatchBoxColors.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenDetail),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppGlyphAvatar(appName = release.repoName, size = 44.dp, hasApk = release.hasApkAsset)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = VersionUtils.formatPrettyRepoName(release.repoName),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${release.tagName} · ${VersionUtils.formatShortDate(release.publishedAtMillis)} (${VersionUtils.formatRelativeTime(release.publishedAtMillis)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (release.isPrerelease) {
                    StatusPill(
                        label = "Pre-release",
                        containerColor = ext.updateBadgeBg,
                        contentColor = ext.updateBadgeFg
                    )
                } else if (release.hasApkAsset) {
                    StatusPill(
                        label = "APK",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        icon = Icons.Rounded.Android
                    )
                }
            }

            if (release.releaseName.isNotBlank() && release.releaseName != release.tagName) {
                Text(
                    text = release.releaseName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            MarkdownLiteText(
                markdown = release.body,
                maxBlocks = 8
            )

            if (assets.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    assets.take(4).forEach { asset ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ext.cardBorder),
                            modifier = Modifier.clickable { onAssetClick(asset) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = "Open download",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "${VersionUtils.detectAbi(asset.name)} · ${VersionUtils.formatFileSize(asset.size)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (release.totalDownloads > 0) {
                        "${VersionUtils.formatCompactCount(release.totalDownloads)} downloads"
                    } else {
                        "by @${release.authorLogin}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onShare) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Share release",
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    FilledTonalButton(onClick = onOpenReleasePage) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("GitHub")
                    }
                }
            }
        }
    }
}

package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.install.ApkInstallState
import com.example.data.local.TrackedAppEntity
import com.example.domain.ReleaseNotesParser
import com.example.domain.VersionUtils
import com.example.ui.theme.LocalPatchBoxColors
import com.example.ui.theme.MonoCodeStyle

@Composable
fun UpdateDetailsBreakdownCard(
    app: TrackedAppEntity,
    installState: ApkInstallState = ApkInstallState.Idle,
    onUpdateNow: () -> Unit,
    onResumeInstall: (apkPath: String, assetName: String, versionTag: String) -> Unit = { _, _, _ -> },
    onCancelDownload: () -> Unit = {},
    onAllowUnknownSources: () -> Unit = {},
    onMarkInstalled: () -> Unit,
    compactPreview: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = LocalPatchBoxColors.current
    val parsed = remember(app.latestReleaseBody) { ReleaseNotesParser.parse(app.latestReleaseBody) }
    val abiLabel = remember(app.primaryAssetName) {
        app.primaryAssetName?.let { VersionUtils.detectAbi(it) }
    }
    val publishedMillis = app.latestReleasePublishedAtMillis.takeIf { it > 0L } ?: app.pushedAtMillis

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, ext.updateBadgeBg)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header banner: Version Jump + Badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ext.updateBadgeBg
                ) {
                    Box(
                        modifier = Modifier.padding(10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdateAlt,
                            contentDescription = null,
                            tint = ext.updateBadgeFg,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (!app.installedVersionTag.isNullOrBlank()) {
                            "Update Available · ${app.installedVersionTag} → ${app.latestTagName ?: "Latest"}"
                        } else {
                            "Latest Release · ${app.latestTagName ?: "New"}"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!app.latestReleaseName.isNullOrBlank() && app.latestReleaseName != app.latestTagName) {
                        Text(
                            text = app.latestReleaseName,
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.updateBadgeFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Metadata chips row: Exact Timestamp, Relative Time, File Size, ABI, Channel
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "${VersionUtils.formatFullDateTime(publishedMillis)} (${VersionUtils.formatRelativeTime(publishedMillis)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(
                        label = app.latestTagName ?: "Latest",
                        containerColor = ext.updateBadgeBg,
                        contentColor = ext.updateBadgeFg
                    )
                    if (app.primaryAssetSize > 0L) {
                        StatusPill(
                            label = VersionUtils.formatFileSize(app.primaryAssetSize),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (!abiLabel.isNullOrBlank()) {
                        StatusPill(
                            label = abiLabel,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    if (app.latestIsPrerelease) {
                        StatusPill(
                            label = "Pre-release",
                            containerColor = ext.updateBadgeBg,
                            contentColor = ext.updateBadgeFg
                        )
                    }
                }
            }

            HorizontalDivider(color = ext.cardBorder)

            // Structured highlights
            if (parsed.breakingChanges.isNotEmpty()) {
                HighlightGroup(
                    title = "Breaking Changes",
                    icon = Icons.Rounded.WarningAmber,
                    accentColor = MaterialTheme.colorScheme.error,
                    items = if (compactPreview) parsed.breakingChanges.take(2) else parsed.breakingChanges
                )
            }
            if (parsed.improvedFeatures.isNotEmpty()) {
                HighlightGroup(
                    title = "Improved & New Features",
                    icon = Icons.Rounded.AutoAwesome,
                    accentColor = MaterialTheme.colorScheme.primary,
                    items = if (compactPreview) parsed.improvedFeatures.take(3) else parsed.improvedFeatures
                )
            }
            if (parsed.bugFixes.isNotEmpty()) {
                HighlightGroup(
                    title = "Bug Fixes",
                    icon = Icons.Rounded.BugReport,
                    accentColor = MaterialTheme.colorScheme.secondary,
                    items = if (compactPreview) parsed.bugFixes.take(2) else parsed.bugFixes
                )
            }
            if (!compactPreview && parsed.otherNotes.isNotEmpty()) {
                HighlightGroup(
                    title = "Additional Notes",
                    icon = Icons.Rounded.CheckCircle,
                    accentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    items = parsed.otherNotes
                )
            }
            if (!parsed.hasStructuredHighlights && parsed.otherNotes.isEmpty()) {
                Text(
                    text = "No changelog text was attached to this release on GitHub.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Asset file name snippet when not compact
            if (!compactPreview && !app.primaryAssetName.isNullOrBlank()) {
                Surface(
                    color = ext.codeSurface,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = buildString {
                            append(app.primaryAssetName)
                            if (app.primaryAssetDownloads > 0) {
                                append("  ·  ")
                                append(VersionUtils.formatCompactCount(app.primaryAssetDownloads))
                                append(" downloads")
                            }
                        },
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Live Internal Download & Install Status Area
            InstallActionArea(
                installState = installState,
                primaryAssetSize = app.primaryAssetSize,
                hasApk = app.hasApkAsset,
                onUpdateNow = onUpdateNow,
                onResumeInstall = onResumeInstall,
                onCancelDownload = onCancelDownload,
                onAllowUnknownSources = onAllowUnknownSources,
                onLaunchConfirm = { intent -> runCatching { context.startActivity(intent) } },
                onMarkInstalled = onMarkInstalled
            )
        }
    }
}

@Composable
fun InstallActionArea(
    installState: ApkInstallState,
    primaryAssetSize: Long,
    hasApk: Boolean,
    onUpdateNow: () -> Unit,
    onResumeInstall: (apkPath: String, assetName: String, versionTag: String) -> Unit,
    onCancelDownload: () -> Unit,
    onAllowUnknownSources: () -> Unit,
    onLaunchConfirm: (android.content.Intent) -> Unit,
    onMarkInstalled: () -> Unit
) {
    val ext = LocalPatchBoxColors.current

    when (installState) {
        is ApkInstallState.Downloading -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (installState.totalBytes > 0L) {
                            "Downloading ${VersionUtils.formatFileSize(installState.bytesDownloaded)} / ${VersionUtils.formatFileSize(installState.totalBytes)}"
                        } else {
                            "Downloading ${VersionUtils.formatFileSize(installState.bytesDownloaded)}…"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (installState.speedBytesPerSec > 0L) {
                        Text(
                            text = "${VersionUtils.formatFileSize(installState.speedBytesPerSec)}/s",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (installState.progress >= 0f) {
                    LinearProgressIndicator(
                        progress = { installState.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(99.dp))
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(99.dp))
                    )
                }
                OutlinedButton(
                    onClick = onCancelDownload,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Cancel Download")
                }
            }
        }

        is ApkInstallState.Verifying -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Verifying APK integrity & SHA-256 checksum…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(99.dp))
                )
            }
        }

        is ApkInstallState.Installing -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Installing ${installState.versionTag} via Android PackageInstaller…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(99.dp))
                )
            }
        }

        is ApkInstallState.NeedsUnknownSourcePermission -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    color = ext.updateBadgeBg,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = ext.updateBadgeFg,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "APK downloaded! Allow 'Install unknown apps' for PatchBox once to finish installing.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.updateBadgeFg
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onAllowUnknownSources,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Allow Installs", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = {
                            onResumeInstall(
                                installState.apkFilePath,
                                installState.assetName,
                                installState.versionTag
                            )
                        }
                    ) {
                        Text("Install Now", maxLines = 1)
                    }
                }
            }
        }

        is ApkInstallState.AwaitingConfirmation -> {
            Button(
                onClick = { onLaunchConfirm(installState.confirmIntent) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Confirm Install (${installState.versionTag})", maxLines = 1)
            }
        }

        is ApkInstallState.Installed -> {
            Surface(
                color = ext.upToDateBg,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = ext.upToDateFg,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Installed ${installState.versionTag} successfully",
                        style = MaterialTheme.typography.titleSmall,
                        color = ext.upToDateFg
                    )
                }
            }
        }

        is ApkInstallState.Failed -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = installState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val cachedPath = installState.apkFilePath
                            val asset = installState.assetName
                            val ver = installState.versionTag
                            if (cachedPath != null && asset != null && ver != null) {
                                onResumeInstall(cachedPath, asset, ver)
                            } else {
                                onUpdateNow()
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (installState.apkFilePath != null) "Retry Install" else "Retry Download")
                    }
                    OutlinedButton(onClick = onUpdateNow) {
                        Text("Redownload")
                    }
                }
            }
        }

        ApkInstallState.Idle -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onUpdateNow,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (hasApk) Icons.Rounded.InstallMobile else Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            hasApk && primaryAssetSize > 0L -> "Install (${VersionUtils.formatFileSize(primaryAssetSize)})"
                            hasApk -> "Download & Install"
                            else -> "Open Release"
                        },
                        maxLines = 1
                    )
                }
                FilledTonalButton(onClick = onMarkInstalled) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Mark Updated", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun HighlightGroup(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    items: List<String>
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = accentColor
            )
        }
        items.forEach { bullet ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 7.dp)
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.75f))
                )
                Text(
                    text = bullet,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

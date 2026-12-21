package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "owner_profile")
data class OwnerProfileEntity(
    @PrimaryKey val login: String,
    val displayName: String,
    val avatarUrl: String,
    val htmlUrl: String,
    val bio: String,
    val publicRepos: Int,
    val followers: Int,
    val following: Int,
    val company: String,
    val location: String,
    val blog: String,
    val syncedAtMillis: Long
)

@Entity(tableName = "tracked_apps")
data class TrackedAppEntity(
    @PrimaryKey val fullName: String, // e.g. "caithrocky/my-app"
    val repoId: Long,
    val owner: String,
    val name: String,
    val ownerAvatarUrl: String,
    val description: String,
    val htmlUrl: String,
    val homepage: String,
    val language: String,
    val stars: Int,
    val forks: Int,
    val watchers: Int,
    val openIssues: Int,
    val defaultBranch: String,
    val topicsCsv: String,
    val licenseName: String,
    val isArchived: Boolean,
    val isFork: Boolean,
    val isPrivate: Boolean,
    val pushedAtMillis: Long,
    val updatedAtMillis: Long,
    val createdAtMillis: Long,
    val lastSyncedAtMillis: Long,
    // Release summary fields (derived from GitHub releases/tags)
    val latestTagName: String?,
    val latestReleaseName: String?,
    val latestReleaseBody: String?,
    val latestReleaseUrl: String?,
    val latestReleasePublishedAtMillis: Long,
    val latestIsPrerelease: Boolean,
    val hasApkAsset: Boolean,
    val hasReleaseAsset: Boolean,
    val primaryAssetName: String?,
    val primaryAssetUrl: String?,
    val primaryAssetSize: Long,
    val primaryAssetDownloads: Int,
    val releaseCount: Int,
    val fallbackTagName: String?,
    // User-managed local store fields (preserved across syncs)
    val installedVersionTag: String? = null,
    val installedAtMillis: Long = 0L,
    val isPinned: Boolean = false,
    val isFavorite: Boolean = false,
    val isCustomSource: Boolean = false,
    val isHidden: Boolean = false,
    val userNote: String = ""
)

@Entity(
    tableName = "releases",
    indices = [Index("repoFullName"), Index("publishedAtMillis")]
)
data class ReleaseEntity(
    @PrimaryKey val id: Long,
    val repoFullName: String,
    val repoName: String,
    val owner: String,
    val ownerAvatarUrl: String,
    val tagName: String,
    val releaseName: String,
    val body: String,
    val isPrerelease: Boolean,
    val htmlUrl: String,
    val publishedAtMillis: Long,
    val assetsJson: String,
    val totalDownloads: Int,
    val hasApkAsset: Boolean,
    val authorLogin: String
)

@Entity(tableName = "activity_log")
data class ActivityLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val repoFullName: String?,
    val actionType: String, // "SYNC", "DISCOVER", "DOWNLOAD", "INSTALL", "PIN", "SOURCE", "NOTE"
    val title: String,
    val subtitle: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PatchBoxDao {

    @Query("SELECT * FROM owner_profile ORDER BY syncedAtMillis DESC LIMIT 1")
    fun observeOwnerProfile(): Flow<OwnerProfileEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOwnerProfile(profile: OwnerProfileEntity)

    @Query("SELECT * FROM tracked_apps WHERE isHidden = 0 ORDER BY latestReleasePublishedAtMillis DESC, pushedAtMillis DESC")
    fun observeVisibleApps(): Flow<List<TrackedAppEntity>>

    @Query("SELECT * FROM tracked_apps ORDER BY fullName ASC")
    suspend fun getAllAppsSnapshot(): List<TrackedAppEntity>

    @Query("SELECT * FROM tracked_apps WHERE fullName = :fullName LIMIT 1")
    fun observeApp(fullName: String): Flow<TrackedAppEntity?>

    @Query("SELECT * FROM tracked_apps WHERE fullName = :fullName LIMIT 1")
    suspend fun getApp(fullName: String): TrackedAppEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertApps(apps: List<TrackedAppEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertApp(app: TrackedAppEntity)

    @Query("DELETE FROM tracked_apps WHERE fullName = :fullName")
    suspend fun deleteApp(fullName: String)

    @Query("DELETE FROM tracked_apps WHERE isCustomSource = 0 AND owner != :ownerLogin")
    suspend fun clearOldOwnerRepos(ownerLogin: String)

    @Query("DELETE FROM releases WHERE repoFullName = :fullName")
    suspend fun deleteReleasesForRepo(fullName: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReleases(releases: List<ReleaseEntity>)

    @Query("SELECT * FROM releases ORDER BY publishedAtMillis DESC LIMIT 150")
    fun observeAllReleases(): Flow<List<ReleaseEntity>>

    @Query("SELECT * FROM releases WHERE repoFullName = :fullName ORDER BY publishedAtMillis DESC")
    fun observeReleasesForRepo(fullName: String): Flow<List<ReleaseEntity>>

    @Query("UPDATE tracked_apps SET installedVersionTag = :versionTag, installedAtMillis = :installedAt WHERE fullName = :fullName")
    suspend fun updateInstalledVersion(fullName: String, versionTag: String?, installedAt: Long)

    @Query("UPDATE tracked_apps SET isPinned = :pinned WHERE fullName = :fullName")
    suspend fun updatePinned(fullName: String, pinned: Boolean)

    @Query("UPDATE tracked_apps SET isFavorite = :favorite WHERE fullName = :fullName")
    suspend fun updateFavorite(fullName: String, favorite: Boolean)

    @Query("UPDATE tracked_apps SET isHidden = :hidden WHERE fullName = :fullName")
    suspend fun updateHidden(fullName: String, hidden: Boolean)

    @Query("UPDATE tracked_apps SET userNote = :note WHERE fullName = :fullName")
    suspend fun updateUserNote(fullName: String, note: String)

    @Query("SELECT * FROM activity_log ORDER BY timestampMillis DESC LIMIT 80")
    fun observeActivityLog(): Flow<List<ActivityLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActivity(entry: ActivityLogEntity)

    @Query("DELETE FROM activity_log")
    suspend fun clearActivityLog()

    @Query("DELETE FROM releases")
    suspend fun clearReleases()
}

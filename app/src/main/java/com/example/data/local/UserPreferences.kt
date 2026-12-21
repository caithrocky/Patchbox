package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "patchbox_prefs")

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class AbiPreference(val label: String, val matchToken: String?) {
    AUTO("Any / Universal", null),
    ARM64("arm64-v8a", "arm64"),
    ARM32("armeabi-v7a", "armeabi"),
    X86_64("x86_64", "x86_64")
}

data class UserPrefs(
    val githubUsername: String = DEFAULT_USERNAME,
    val githubToken: String = "",
    val includePrereleases: Boolean = false,
    val notifyNewReleases: Boolean = true,
    val checkIntervalMinutes: Int = 60,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val abiPreference: AbiPreference = AbiPreference.AUTO,
    val lastSyncMillis: Long = 0L,
    val showReposWithoutReleases: Boolean = true,
    val includeForks: Boolean = false
) {
    companion object {
        const val DEFAULT_USERNAME = "caithrocky"
    }
}

class UserPreferences(private val context: Context) {

    private object Keys {
        val GITHUB_USERNAME = stringPreferencesKey("github_username")
        val GITHUB_TOKEN = stringPreferencesKey("github_token")
        val INCLUDE_PRERELEASES = booleanPreferencesKey("include_prereleases")
        val NOTIFY_NEW_RELEASES = booleanPreferencesKey("notify_new_releases")
        val CHECK_INTERVAL_MINUTES = intPreferencesKey("check_interval_minutes")
        val CHECK_INTERVAL_HOURS = intPreferencesKey("check_interval_hours")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ABI_PREFERENCE = stringPreferencesKey("abi_preference")
        val LAST_SYNC_MILLIS = longPreferencesKey("last_sync_millis")
        val SHOW_REPOS_WITHOUT_RELEASES = booleanPreferencesKey("show_repos_without_releases")
        val INCLUDE_FORKS = booleanPreferencesKey("include_forks")
    }

    val prefs: Flow<UserPrefs> = context.dataStore.data.map { p ->
        val theme = runCatching {
            ThemeMode.valueOf(p[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name)
        }.getOrDefault(ThemeMode.SYSTEM)
        val abi = runCatching {
            AbiPreference.valueOf(p[Keys.ABI_PREFERENCE] ?: AbiPreference.AUTO.name)
        }.getOrDefault(AbiPreference.AUTO)
        val intervalMinutes = p[Keys.CHECK_INTERVAL_MINUTES]
            ?: p[Keys.CHECK_INTERVAL_HOURS]?.let { it * 60 }
            ?: 60
        UserPrefs(
            githubUsername = p[Keys.GITHUB_USERNAME]?.ifBlank { UserPrefs.DEFAULT_USERNAME }
                ?: UserPrefs.DEFAULT_USERNAME,
            githubToken = p[Keys.GITHUB_TOKEN] ?: "",
            includePrereleases = p[Keys.INCLUDE_PRERELEASES] ?: false,
            notifyNewReleases = p[Keys.NOTIFY_NEW_RELEASES] ?: true,
            checkIntervalMinutes = intervalMinutes,
            themeMode = theme,
            abiPreference = abi,
            lastSyncMillis = p[Keys.LAST_SYNC_MILLIS] ?: 0L,
            showReposWithoutReleases = p[Keys.SHOW_REPOS_WITHOUT_RELEASES] ?: true,
            includeForks = p[Keys.INCLUDE_FORKS] ?: false
        )
    }

    suspend fun setGithubUsername(username: String) {
        context.dataStore.edit { it[Keys.GITHUB_USERNAME] = username.trim() }
    }

    suspend fun setGithubToken(token: String) {
        context.dataStore.edit { it[Keys.GITHUB_TOKEN] = token.trim() }
    }

    suspend fun setIncludePrereleases(include: Boolean) {
        context.dataStore.edit { it[Keys.INCLUDE_PRERELEASES] = include }
    }

    suspend fun setNotifyNewReleases(notify: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFY_NEW_RELEASES] = notify }
    }

    suspend fun setCheckIntervalMinutes(minutes: Int) {
        context.dataStore.edit { it[Keys.CHECK_INTERVAL_MINUTES] = minutes }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAbiPreference(abi: AbiPreference) {
        context.dataStore.edit { it[Keys.ABI_PREFERENCE] = abi.name }
    }

    suspend fun setLastSyncMillis(millis: Long) {
        context.dataStore.edit { it[Keys.LAST_SYNC_MILLIS] = millis }
    }

    suspend fun setShowReposWithoutReleases(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_REPOS_WITHOUT_RELEASES] = show }
    }

    suspend fun setIncludeForks(include: Boolean) {
        context.dataStore.edit { it[Keys.INCLUDE_FORKS] = include }
    }
}

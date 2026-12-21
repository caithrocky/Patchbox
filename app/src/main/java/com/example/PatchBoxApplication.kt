package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.data.install.InternalApkInstaller
import com.example.data.local.PatchBoxDatabase
import com.example.data.local.UserPreferences
import com.example.data.remote.GitHubNetwork
import com.example.data.repository.PatchBoxRepository
import com.example.data.sync.ReleaseCheckWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

class PatchBoxApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cachedToken = AtomicReference("")

    lateinit var userPreferences: UserPreferences
        private set
    lateinit var repository: PatchBoxRepository
        private set
    lateinit var apkInstaller: InternalApkInstaller
        private set

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()

        userPreferences = UserPreferences(this)
        val database = PatchBoxDatabase.getInstance(this)
        val network = GitHubNetwork(context = this, tokenProvider = { cachedToken.get() })
        repository = PatchBoxRepository(
            dao = database.dao(),
            prefs = userPreferences,
            network = network
        )
        apkInstaller = InternalApkInstaller(
            context = this,
            tokenProvider = { cachedToken.get() },
            onInstallSucceeded = { repoFullName, versionTag ->
                repository.markVersionInstalledByFullName(repoFullName, versionTag)
            },
            onDownloadLogged = { repoFullName, label ->
                repository.logDownloadByFullName(repoFullName, label)
            }
        )

        appScope.launch {
            userPreferences.prefs.collect { prefs ->
                cachedToken.set(prefs.githubToken)
            }
        }
        appScope.launch {
            val initial = userPreferences.prefs.first()
            ReleaseCheckWorker.schedule(this@PatchBoxApplication, initial.checkIntervalMinutes)
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_UPDATES,
                getString(R.string.notification_channel_updates_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.notification_channel_updates_desc)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_UPDATES = "patchbox_release_updates"
    }
}

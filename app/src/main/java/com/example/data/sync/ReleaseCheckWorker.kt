package com.example.data.sync

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.PatchBoxApplication
import com.example.R
import com.example.data.repository.DetectedUpdate
import com.example.data.repository.SyncResult
import com.example.domain.ReleaseNotesParser
import com.example.domain.VersionUtils
import com.example.util.ExternalIntents
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class ReleaseCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? PatchBoxApplication ?: return Result.failure()
        val prefs = app.repository.userPrefs.first()
        val result = app.repository.syncAll(isBackground = true)
        return when (result) {
            is SyncResult.Success -> {
                if (prefs.notifyNewReleases && result.newUpdatesDetected.isNotEmpty()) {
                    postUpdateNotifications(applicationContext, result.newUpdatesDetected)
                }
                Result.success()
            }
            is SyncResult.Error -> {
                if (result.isRateLimited) Result.success() else Result.retry()
            }
        }
    }

    companion object {
        private const val WORK_NAME = "patchbox_periodic_release_check"
        private const val IMMEDIATE_WORK_NAME = "patchbox_immediate_release_check"
        private const val GROUP_KEY_UPDATES = "com.example.patchbox.UPDATES"
        private const val SUMMARY_NOTIFICATION_ID = 2040

        const val EXTRA_OPEN_REPO_FULL_NAME = "extra_open_repo_full_name"
        const val EXTRA_FOCUS_UPDATE_DETAILS = "extra_focus_update_details"
        const val EXTRA_AUTO_INSTALL_REPO = "extra_auto_install_repo"

        fun schedule(context: Context, intervalMinutes: Int) {
            val workManager = WorkManager.getInstance(context)
            if (intervalMinutes <= 0) {
                workManager.cancelUniqueWork(WORK_NAME)
                return
            }
            val safeMinutes = intervalMinutes.coerceAtLeast(15).toLong()
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<ReleaseCheckWorker>(safeMinutes, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            workManager.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun runImmediateCheck(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<ReleaseCheckWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun canPostNotifications(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        fun postUpdateNotifications(context: Context, updates: List<DetectedUpdate>) {
            if (updates.isEmpty() || !canPostNotifications(context)) return
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            updates.take(5).forEach { update ->
                val notifId = 3000 + abs(update.repoFullName.hashCode() % 50000)
                val prettyName = VersionUtils.formatPrettyRepoName(update.repoName)
                val parsed = ReleaseNotesParser.parse(update.releaseBody)
                val versionLine = if (!update.installedVersion.isNullOrBlank()) {
                    "${update.installedVersion} → ${update.newVersion}"
                } else {
                    update.newVersion
                }
                val timeLine = if (update.publishedAtMillis > 0L) {
                    "Updated ${VersionUtils.formatFullDateTime(update.publishedAtMillis)}"
                } else {
                    "New release available on GitHub"
                }
                val sizeSuffix = if (update.assetSizeBytes > 0L) {
                    " · ${VersionUtils.formatFileSize(update.assetSizeBytes)}"
                } else {
                    ""
                }

                val expandedText = buildString {
                    append(timeLine)
                    append(sizeSuffix)
                    if (update.hasApkAsset) append(" · APK ready")
                    append("\n")
                    if (parsed.improvedFeatures.isNotEmpty()) {
                        append("\nImproved & New:\n")
                        parsed.improvedFeatures.take(3).forEach { append("• ").append(it).append("\n") }
                    }
                    if (parsed.bugFixes.isNotEmpty()) {
                        append("\nFixes:\n")
                        parsed.bugFixes.take(2).forEach { append("• ").append(it).append("\n") }
                    }
                    if (parsed.improvedFeatures.isEmpty() && parsed.bugFixes.isEmpty()) {
                        append(parsed.summarySnippet(240))
                    }
                }.trim()

                // Tap notification body or "View Details" -> deep-link into AppDetailScreen update breakdown
                val detailsIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(EXTRA_OPEN_REPO_FULL_NAME, update.repoFullName)
                    putExtra(EXTRA_FOCUS_UPDATE_DETAILS, true)
                }
                val detailsPendingIntent = PendingIntent.getActivity(
                    context,
                    notifId,
                    detailsIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                // "Update" button -> triggers internal download & PackageInstaller inside PatchBox
                val installIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(EXTRA_OPEN_REPO_FULL_NAME, update.repoFullName)
                    putExtra(EXTRA_AUTO_INSTALL_REPO, update.repoFullName)
                }
                val installPendingIntent = PendingIntent.getActivity(
                    context,
                    notifId + 100000,
                    installIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val builder = NotificationCompat.Builder(context, PatchBoxApplication.CHANNEL_UPDATES)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle("Update ready: $prettyName $versionLine")
                    .setContentText(parsed.summarySnippet(110))
                    .setSubText(
                        if (update.isPrerelease) "Pre-release$sizeSuffix" else if (update.hasApkAsset) "APK$sizeSuffix" else "Release$sizeSuffix"
                    )
                    .setStyle(NotificationCompat.BigTextStyle().bigText(expandedText).setSummaryText(timeLine))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
                    .setAutoCancel(true)
                    .setGroup(GROUP_KEY_UPDATES)
                    .setContentIntent(detailsPendingIntent)
                    .addAction(
                        android.R.drawable.stat_sys_download_done,
                        "Update",
                        installPendingIntent
                    )
                    .addAction(
                        android.R.drawable.ic_menu_info_details,
                        "View Details",
                        detailsPendingIntent
                    )

                manager.notify(notifId, builder.build())
            }

            if (updates.size > 1) {
                val summaryIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                val summaryPendingIntent = PendingIntent.getActivity(
                    context,
                    SUMMARY_NOTIFICATION_ID,
                    summaryIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val summaryText = updates.joinToString(" · ") { "${VersionUtils.formatPrettyRepoName(it.repoName)} ${it.newVersion}" }
                val summary = NotificationCompat.Builder(context, PatchBoxApplication.CHANNEL_UPDATES)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle("${updates.size} app updates available")
                    .setContentText(summaryText)
                    .setGroup(GROUP_KEY_UPDATES)
                    .setGroupSummary(true)
                    .setAutoCancel(true)
                    .setContentIntent(summaryPendingIntent)
                    .build()
                manager.notify(SUMMARY_NOTIFICATION_ID, summary)
            }
        }
    }
}

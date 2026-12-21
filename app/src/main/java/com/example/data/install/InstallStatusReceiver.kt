package com.example.data.install

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat
import com.example.PatchBoxApplication

class InstallStatusReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_STATUS) return
        val app = context.applicationContext as? PatchBoxApplication ?: return
        val installer = app.apkInstaller

        val repoFullName = intent.getStringExtra(EXTRA_REPO_FULL_NAME) ?: return
        val appName = intent.getStringExtra(EXTRA_APP_NAME) ?: repoFullName.substringAfter('/')
        val versionTag = intent.getStringExtra(EXTRA_VERSION_TAG).orEmpty()
        val assetName = intent.getStringExtra(EXTRA_ASSET_NAME).orEmpty()
        val apkPath = intent.getStringExtra(EXTRA_APK_PATH).orEmpty()

        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = IntentCompat.getParcelableExtra(
                    intent,
                    Intent.EXTRA_INTENT,
                    Intent::class.java
                )
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    installer.handleInstallPendingUserAction(
                        repoFullName = repoFullName,
                        apkFilePath = apkPath,
                        assetName = assetName,
                        versionTag = versionTag,
                        confirmIntent = confirmIntent
                    )
                    runCatching { context.startActivity(confirmIntent) }
                } else {
                    installer.handleInstallFailure(
                        repoFullName, appName, versionTag, assetName, apkPath,
                        "Confirmation prompt unavailable"
                    )
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                installer.handleInstallSuccess(repoFullName, appName, versionTag, apkPath)
            }

            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                installer.handleInstallFailure(
                    repoFullName, appName, versionTag, assetName, apkPath,
                    "Installation cancelled"
                )
            }

            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                installer.handleInstallFailure(
                    repoFullName, appName, versionTag, assetName, apkPath,
                    "Signature conflict with installed app"
                )
            }

            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                installer.handleInstallFailure(
                    repoFullName, appName, versionTag, assetName, apkPath,
                    "APK is incompatible with this device"
                )
            }

            PackageInstaller.STATUS_FAILURE_INVALID -> {
                installer.handleInstallFailure(
                    repoFullName, appName, versionTag, assetName, apkPath,
                    "Invalid APK package"
                )
            }

            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                installer.handleInstallFailure(
                    repoFullName, appName, versionTag, assetName, apkPath,
                    "Not enough storage space to install"
                )
            }

            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                    ?.takeIf { it.isNotBlank() }
                    ?: "Installation failed (status $status)"
                installer.handleInstallFailure(
                    repoFullName, appName, versionTag, assetName, apkPath, msg
                )
            }
        }
    }

    companion object {
        const val ACTION_INSTALL_STATUS = "com.example.patchbox.ACTION_INSTALL_STATUS"
        const val EXTRA_REPO_FULL_NAME = "extra_repo_full_name"
        const val EXTRA_APP_NAME = "extra_app_name"
        const val EXTRA_VERSION_TAG = "extra_version_tag"
        const val EXTRA_ASSET_NAME = "extra_asset_name"
        const val EXTRA_APK_PATH = "extra_apk_path"
    }
}

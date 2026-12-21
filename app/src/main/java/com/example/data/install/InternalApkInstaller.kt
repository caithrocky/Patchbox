package com.example.data.install

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.PatchBoxApplication
import com.example.R
import com.example.data.sync.ReleaseCheckWorker
import com.example.domain.VersionUtils
import com.example.util.ExternalIntents
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

sealed interface ApkInstallState {
    data object Idle : ApkInstallState
    data class Downloading(
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long,
        val assetName: String,
        val versionTag: String
    ) : ApkInstallState {
        val progress: Float
            get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else -1f
    }

    data class Verifying(val assetName: String, val versionTag: String) : ApkInstallState
    data class NeedsUnknownSourcePermission(
        val apkFilePath: String,
        val assetName: String,
        val versionTag: String
    ) : ApkInstallState

    data class Installing(val assetName: String, val versionTag: String) : ApkInstallState
    data class AwaitingConfirmation(
        val confirmIntent: Intent,
        val apkFilePath: String,
        val assetName: String,
        val versionTag: String
    ) : ApkInstallState

    data class Installed(val versionTag: String) : ApkInstallState
    data class Failed(
        val message: String,
        val apkFilePath: String? = null,
        val versionTag: String? = null,
        val assetName: String? = null
    ) : ApkInstallState
}

class InternalApkInstaller(
    private val context: Context,
    private val tokenProvider: () -> String,
    private val onInstallSucceeded: suspend (repoFullName: String, versionTag: String) -> Unit,
    private val onDownloadLogged: suspend (repoFullName: String, label: String) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _states = MutableStateFlow<Map<String, ApkInstallState>>(emptyMap())
    val states: StateFlow<Map<String, ApkInstallState>> = _states.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val _launchConfirmEvents = MutableSharedFlow<Intent>(extraBufferCapacity = 4)
    val launchConfirmEvents: SharedFlow<Intent> = _launchConfirmEvents.asSharedFlow()

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val apkDir: File
        get() = File(context.filesDir, "apks").apply { if (!exists()) mkdirs() }

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun buildManageUnknownSourcesIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun downloadAndInstall(
        repoFullName: String,
        appDisplayName: String,
        downloadUrl: String,
        assetName: String,
        versionTag: String,
        expectedSha256Digest: String? = null
    ) {
        if (!ExternalIntents.isSafeHttpsUrl(downloadUrl)) {
            setState(repoFullName, ApkInstallState.Failed("Invalid HTTPS download URL"))
            return
        }
        if (activeJobs[repoFullName]?.isActive == true) {
            _events.tryEmit("Already downloading $appDisplayName")
            return
        }

        val job = scope.launch {
            val safeFileName = sanitizeFileName("${repoFullName.replace('/', '_')}_${versionTag}_$assetName")
            val destFile = File(apkDir, safeFileName)
            val tempFile = File(apkDir, "$safeFileName.part")

            try {
                onDownloadLogged(repoFullName, "Internal download: $assetName")
                setState(
                    repoFullName,
                    ApkInstallState.Downloading(0L, -1L, 0L, assetName, versionTag)
                )
                postDownloadNotification(repoFullName, appDisplayName, versionTag, 0, -1, "Starting download…")

                val requestBuilder = Request.Builder()
                    .url(downloadUrl)
                    .header("User-Agent", "PatchBox-Android/1.0")
                    .header("Accept", "application/octet-stream")

                val token = tokenProvider().trim()
                if (token.isNotEmpty() && downloadUrl.contains("api.github.com")) {
                    requestBuilder.header("Authorization", "Bearer $token")
                }

                httpClient.newCall(requestBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Download failed (HTTP ${response.code})")
                    }
                    val body = response.body ?: throw IllegalStateException("Empty download response")
                    val totalBytes = body.contentLength()
                    var bytesReadTotal = 0L
                    var lastEmitTime = System.currentTimeMillis()
                    var bytesSinceLastEmit = 0L
                    val buffer = ByteArray(16 * 1024)

                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            while (isActive) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                bytesReadTotal += read
                                bytesSinceLastEmit += read

                                val now = System.currentTimeMillis()
                                val elapsed = now - lastEmitTime
                                if (elapsed >= 250L || (totalBytes > 0L && bytesReadTotal >= totalBytes)) {
                                    val speed = if (elapsed > 0L) (bytesSinceLastEmit * 1000L) / elapsed else 0L
                                    setState(
                                        repoFullName,
                                        ApkInstallState.Downloading(
                                            bytesDownloaded = bytesReadTotal,
                                            totalBytes = totalBytes,
                                            speedBytesPerSec = speed,
                                            assetName = assetName,
                                            versionTag = versionTag
                                        )
                                    )
                                    val pct = if (totalBytes > 0L) {
                                        ((bytesReadTotal * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                    } else {
                                        -1
                                    }
                                    val text = if (totalBytes > 0L) {
                                        "${VersionUtils.formatFileSize(bytesReadTotal)} / ${VersionUtils.formatFileSize(totalBytes)}"
                                    } else {
                                        "${VersionUtils.formatFileSize(bytesReadTotal)} downloaded"
                                    }
                                    postDownloadNotification(repoFullName, appDisplayName, versionTag, pct, 100, text)
                                    lastEmitTime = now
                                    bytesSinceLastEmit = 0L
                                }
                            }
                        }
                    }
                    if (!isActive) throw CancellationException("Cancelled by user")
                }

                // Verify APK magic header & optional SHA-256 digest
                setState(repoFullName, ApkInstallState.Verifying(assetName, versionTag))
                postDownloadNotification(repoFullName, appDisplayName, versionTag, 0, 0, "Verifying package…")

                if (!isValidApkFile(tempFile)) {
                    tempFile.delete()
                    throw IllegalStateException("Downloaded file is not a valid Android APK package.")
                }

                val expectedHex = expectedSha256Digest
                    ?.trim()
                    ?.removePrefix("sha256:")
                    ?.takeIf { it.length == 64 }
                if (expectedHex != null) {
                    val actualHex = computeSha256(tempFile)
                    if (!actualHex.equals(expectedHex, ignoreCase = true)) {
                        tempFile.delete()
                        throw IllegalStateException("SHA-256 checksum mismatch. File was discarded for safety.")
                    }
                }

                if (destFile.exists()) destFile.delete()
                if (!tempFile.renameTo(destFile)) {
                    tempFile.copyTo(destFile, overwrite = true)
                    tempFile.delete()
                }

                // Trigger internal PackageInstaller installation
                startInternalInstall(
                    repoFullName = repoFullName,
                    appDisplayName = appDisplayName,
                    apkFilePath = destFile.absolutePath,
                    assetName = assetName,
                    versionTag = versionTag
                )
            } catch (_: CancellationException) {
                tempFile.delete()
                clearNotification(repoFullName)
                setState(repoFullName, ApkInstallState.Idle)
                _events.tryEmit("Download cancelled")
            } catch (e: Exception) {
                tempFile.delete()
                val msg = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Download failed"
                postResultNotification(repoFullName, "Download failed: $appDisplayName", msg, isSuccess = false)
                setState(
                    repoFullName,
                    ApkInstallState.Failed(
                        message = msg,
                        apkFilePath = if (destFile.exists()) destFile.absolutePath else null,
                        versionTag = versionTag,
                        assetName = assetName
                    )
                )
                _events.tryEmit(msg)
            } finally {
                activeJobs.remove(repoFullName)
            }
        }
        activeJobs[repoFullName] = job
    }

    fun startInternalInstall(
        repoFullName: String,
        appDisplayName: String,
        apkFilePath: String,
        assetName: String,
        versionTag: String
    ) {
        val apkFile = File(apkFilePath)
        if (!apkFile.exists() || apkFile.length() == 0L) {
            setState(repoFullName, ApkInstallState.Failed("Downloaded APK is missing. Please download again."))
            return
        }

        if (!canRequestPackageInstalls()) {
            setState(
                repoFullName,
                ApkInstallState.NeedsUnknownSourcePermission(
                    apkFilePath = apkFilePath,
                    assetName = assetName,
                    versionTag = versionTag
                )
            )
            _events.tryEmit("Allow 'Install unknown apps' for PatchBox to finish installing")
            return
        }

        try {
            setState(repoFullName, ApkInstallState.Installing(assetName, versionTag))
            postDownloadNotification(repoFullName, appDisplayName, versionTag, 0, 0, "Preparing installer…")

            val packageInstaller = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setSize(apkFile.length())
                val archiveInfo = runCatching {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
                }.getOrNull()
                if (archiveInfo?.packageName != null) {
                    setAppPackageName(archiveInfo.packageName)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
            }

            val sessionId = packageInstaller.createSession(params)
            val session = packageInstaller.openSession(sessionId)

            session.openWrite(assetName, 0, apkFile.length()).use { out ->
                FileInputStream(apkFile).use { input ->
                    val buf = ByteArray(64 * 1024)
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        out.write(buf, 0, read)
                    }
                }
                session.fsync(out)
            }

            val callbackIntent = Intent(context, InstallStatusReceiver::class.java).apply {
                action = InstallStatusReceiver.ACTION_INSTALL_STATUS
                putExtra(InstallStatusReceiver.EXTRA_REPO_FULL_NAME, repoFullName)
                putExtra(InstallStatusReceiver.EXTRA_APP_NAME, appDisplayName)
                putExtra(InstallStatusReceiver.EXTRA_VERSION_TAG, versionTag)
                putExtra(InstallStatusReceiver.EXTRA_ASSET_NAME, assetName)
                putExtra(InstallStatusReceiver.EXTRA_APK_PATH, apkFilePath)
            }

            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                sessionId,
                callbackIntent,
                flags
            )

            session.commit(pendingIntent.intentSender)
            session.close()
        } catch (e: Exception) {
            val msg = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Could not start package installer"
            setState(
                repoFullName,
                ApkInstallState.Failed(
                    message = msg,
                    apkFilePath = apkFilePath,
                    versionTag = versionTag,
                    assetName = assetName
                )
            )
            postResultNotification(repoFullName, "Install failed: $appDisplayName", msg, isSuccess = false)
            _events.tryEmit(msg)
        }
    }

    fun cancelDownload(repoFullName: String) {
        activeJobs[repoFullName]?.cancel()
    }

    fun clearState(repoFullName: String) {
        setState(repoFullName, ApkInstallState.Idle)
    }

    fun handleInstallPendingUserAction(
        repoFullName: String,
        apkFilePath: String,
        assetName: String,
        versionTag: String,
        confirmIntent: Intent
    ) {
        setState(
            repoFullName,
            ApkInstallState.AwaitingConfirmation(
                confirmIntent = confirmIntent,
                apkFilePath = apkFilePath,
                assetName = assetName,
                versionTag = versionTag
            )
        )
        _launchConfirmEvents.tryEmit(confirmIntent)
    }

    fun handleInstallSuccess(
        repoFullName: String,
        appDisplayName: String,
        versionTag: String,
        apkFilePath: String
    ) {
        scope.launch {
            runCatching { File(apkFilePath).delete() }
            onInstallSucceeded(repoFullName, versionTag)
            setState(repoFullName, ApkInstallState.Installed(versionTag))
            postResultNotification(
                repoFullName = repoFullName,
                title = "Installed $appDisplayName",
                message = "Updated to $versionTag successfully.",
                isSuccess = true
            )
            _events.tryEmit("Installed $appDisplayName $versionTag")
        }
    }

    fun handleInstallFailure(
        repoFullName: String,
        appDisplayName: String,
        versionTag: String,
        assetName: String,
        apkFilePath: String,
        errorMessage: String
    ) {
        setState(
            repoFullName,
            ApkInstallState.Failed(
                message = errorMessage,
                apkFilePath = apkFilePath,
                versionTag = versionTag,
                assetName = assetName
            )
        )
        postResultNotification(repoFullName, "Install failed: $appDisplayName", errorMessage, isSuccess = false)
        _events.tryEmit("$appDisplayName: $errorMessage")
    }

    fun clearDownloadedApks(): Long {
        var freed = 0L
        apkDir.listFiles()?.forEach { file ->
            freed += file.length()
            file.delete()
        }
        return freed
    }

    fun totalCachedApkBytes(): Long {
        return apkDir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    private fun setState(repoFullName: String, state: ApkInstallState) {
        _states.update { current ->
            if (state is ApkInstallState.Idle) current - repoFullName
            else current + (repoFullName to state)
        }
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw.replace(Regex("[^A-Za-z0-9._-]"), "_").take(110)
        return if (cleaned.lowercase().endsWith(".apk")) cleaned else "$cleaned.apk"
    }

    private fun isValidApkFile(file: File): Boolean {
        if (!file.exists() || file.length() < 4L) return false
        return runCatching {
            val header = ByteArray(4)
            FileInputStream(file).use { it.read(header) }
            // APKs are ZIP archives starting with PK\x03\x04
            header[0] == 0x50.toByte() &&
                header[1] == 0x4B.toByte() &&
                header[2] == 0x03.toByte() &&
                header[3] == 0x04.toByte()
        }.getOrDefault(false)
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buffer = ByteArray(32 * 1024)
            var read: Int
            while (fis.read(buffer).also { read = it } != -1) {
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun notificationId(repoFullName: String): Int = 6000 + abs(repoFullName.hashCode() % 40000)

    private fun postDownloadNotification(
        repoFullName: String,
        appName: String,
        versionTag: String,
        progress: Int,
        max: Int,
        text: String
    ) {
        if (!ReleaseCheckWorker.canPostNotifications(context)) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(ReleaseCheckWorker.EXTRA_OPEN_REPO_FULL_NAME, repoFullName)
        }
        val pi = PendingIntent.getActivity(
            context,
            notificationId(repoFullName),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, PatchBoxApplication.CHANNEL_UPDATES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Updating $appName ($versionTag)")
            .setContentText(text)
            .setProgress(if (max <= 0) 0 else max, progress.coerceAtLeast(0), max <= 0 || progress < 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .build()
        manager.notify(notificationId(repoFullName), notif)
    }

    private fun postResultNotification(
        repoFullName: String,
        title: String,
        message: String,
        isSuccess: Boolean
    ) {
        if (!ReleaseCheckWorker.canPostNotifications(context)) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(ReleaseCheckWorker.EXTRA_OPEN_REPO_FULL_NAME, repoFullName)
        }
        val pi = PendingIntent.getActivity(
            context,
            notificationId(repoFullName) + 1000,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, PatchBoxApplication.CHANNEL_UPDATES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setAutoCancel(true)
            .setPriority(if (isSuccess) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pi)
            .build()
        manager.notify(notificationId(repoFullName), notif)
    }

    private fun clearNotification(repoFullName: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(notificationId(repoFullName))
    }
}

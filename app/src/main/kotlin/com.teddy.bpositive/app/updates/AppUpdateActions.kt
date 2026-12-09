package com.teddy.bpositive.app.updates

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.teddy.bpositive.data.UpdateRepository
import com.teddy.bpositive.model.UpdateMetadata
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppUpdateActions {

    fun checkForAppUpdates(
        context: Context,
        manualCheck: Boolean,
        onCheckingChanged: (Boolean) -> Unit,
        onInstalledVersionChanged: (String, Long) -> Unit,
        onMetadataChanged: (UpdateMetadata?) -> Unit,
        onStatusChanged: (String) -> Unit,
        onMandatoryChanged: (Boolean) -> Unit,
        onDialogVisibilityChanged: (Boolean) -> Unit
    ) {
        val checkStartedAt = android.os.SystemClock.elapsedRealtime()
        onCheckingChanged(true)
        onStatusChanged("Checking for updates...")

        UpdateRepository.check(context) { result ->
            val minimumLoadingTime = if (manualCheck) 1_200L else 0L
            val elapsed = android.os.SystemClock.elapsedRealtime() - checkStartedAt
            val remainingDelay = (minimumLoadingTime - elapsed).coerceAtLeast(0L)

            Handler(Looper.getMainLooper()).postDelayed({
                onCheckingChanged(false)
                onInstalledVersionChanged(result.installedVersionName, result.installedVersionCode)
                onMetadataChanged(result.metadata)
                onStatusChanged(result.message)

                val metadata = result.metadata
                val mandatory = metadata != null && metadata.enabled &&
                    result.installedVersionCode < metadata.minimumSupportedVersionCode
                val available = metadata != null && metadata.enabled &&
                    (result.installedVersionCode < metadata.latestVersionCode || mandatory)
                onMandatoryChanged(mandatory)

                if (available) {
                    val preferences = context.getSharedPreferences("teddy_settings", Context.MODE_PRIVATE)
                    val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    val laterVersion = preferences.getLong("update_later_version_code", -1L)
                    val laterDate = preferences.getString("update_later_date", "")
                    onDialogVisibilityChanged(
                        mandatory || manualCheck ||
                            laterVersion != metadata.latestVersionCode || laterDate != today
                    )
                } else {
                    onDialogVisibilityChanged(false)
                }
            }, remainingDelay)
        }
    }

    fun dismissOptionalUpdateForToday(
        context: Context,
        metadata: UpdateMetadata?,
        onDialogDismissed: () -> Unit
    ) {
        val versionCode = metadata?.latestVersionCode ?: return
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        context.getSharedPreferences("teddy_settings", Context.MODE_PRIVATE).edit()
            .putLong("update_later_version_code", versionCode)
            .putString("update_later_date", today)
            .apply()
        onDialogDismissed()
    }

    fun installVerifiedUpdate(
        context: Context,
        file: File,
        mandatory: Boolean,
        onVerifiedApkCleared: () -> Unit,
        onMessageChanged: (String) -> Unit,
        onDismissOptionalUpdate: () -> Unit
    ) {
        if (!file.exists()) {
            onVerifiedApkCleared()
            onMessageChanged("Verified APK is no longer available. Download it again.")
            return
        }
        if (android.os.Build.VERSION.SDK_INT >= 26 &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val settingsIntent = Intent(
                android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(settingsIntent)
            onMessageChanged("Allow app installs from this source, then tap Install update again.")
            return
        }
        try {
            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            if (!mandatory) onDismissOptionalUpdate()
        } catch (error: Exception) {
            onMessageChanged(error.message ?: "Could not start Android Package Installer.")
        }
    }

    fun openUpdateDownload(
        context: Context,
        metadata: UpdateMetadata?,
        cachedApk: File?,
        isDownloading: Boolean,
        mandatory: Boolean,
        onDownloadingChanged: (Boolean) -> Unit,
        onProgressChanged: (Float) -> Unit,
        onBytesChanged: (Long) -> Unit,
        onTotalBytesChanged: (Long) -> Unit,
        onMessageChanged: (String) -> Unit,
        onVerifiedApkChanged: (File?) -> Unit,
        onInstallVerifiedApk: (File) -> Unit
    ) {
        val update = metadata ?: return
        if (cachedApk != null && cachedApk.exists()) {
            onInstallVerifiedApk(cachedApk)
            return
        }
        if (isDownloading) return
        onDownloadingChanged(true)
        onProgressChanged(0f)
        onBytesChanged(0L)
        onTotalBytesChanged(0L)
        onMessageChanged("Preparing secure download...")
        UpdateRepository.downloadAndVerify(
            context = context,
            metadata = update,
            onProgress = { progress ->
                onBytesChanged(progress.downloadedBytes)
                onTotalBytesChanged(progress.totalBytes)
                onProgressChanged(progress.fraction)
                onMessageChanged("Downloading update...")
            },
            onComplete = { result ->
                onDownloadingChanged(false)
                result.onSuccess { file ->
                    onVerifiedApkChanged(file)
                    onProgressChanged(1f)
                    onMessageChanged("Download complete. SHA-256 verified.")
                    onInstallVerifiedApk(file)
                }.onFailure { error ->
                    onVerifiedApkChanged(null)
                    val message = error.message ?: "Update download failed."
                    onMessageChanged(message)
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                }
            }
        )
    }
}

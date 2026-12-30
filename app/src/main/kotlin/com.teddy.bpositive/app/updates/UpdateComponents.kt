package com.teddy.bpositive.app.updates

import android.app.job.JobParameters
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build

class UpdateCheckJobService : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        UpdateManager.backgroundCheck(this) { jobFinished(params, false) }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = false
}

/** Receives PackageInstaller results. */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                }
                confirm?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                UpdateManager.onInstallMessage("Confirm the installation to continue.")
            }
            PackageInstaller.STATUS_SUCCESS -> UpdateManager.onInstallMessage("Update installed.")
            PackageInstaller.STATUS_FAILURE_ABORTED ->
                UpdateManager.onInstallMessage("Installation cancelled. Tap Install to try again.")
            else -> UpdateManager.onInstallMessage(
                "Installation failed: " +
                    (intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "unknown error")
            )
        }
    }
}

package com.teddy.bpositive.data

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Reads UsageStats only after the user explicitly grants Android's special
 * Usage Access permission. No background collection or network upload occurs
 * here; the screen asks the user to import the selected day into their diary.
 */
object MyLifeUsageStats {
    data class Snapshot(
        val totalForegroundMs: Long,
        val topApps: List<Pair<String, Long>>,
        val sampledDate: String
    )

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        return appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        ) == AppOpsManager.MODE_ALLOWED
    }

    fun usageAccessSettingsIntent(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun readDay(context: Context, date: LocalDate): Snapshot? {
        if (!hasUsageAccess(context)) return null
        val zone = ZoneId.systemDefault()
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val usage = manager.queryAndAggregateUsageStats(start, end).orEmpty()
        val apps = usage.entries.mapNotNull { (packageName, stats) ->
            val duration = stats.totalTimeInForeground
            if (duration <= 0L || packageName == context.packageName) return@mapNotNull null
            val label = try {
                val info = context.packageManager.getApplicationInfo(packageName, 0)
                context.packageManager.getApplicationLabel(info).toString()
            } catch (_: Exception) {
                packageName
            }
            label to duration
        }.sortedByDescending { it.second }
        return Snapshot(
            totalForegroundMs = apps.sumOf { it.second },
            topApps = apps.take(5),
            sampledDate = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
        )
    }

    fun formatDuration(milliseconds: Long): String {
        val minutes = (milliseconds / 60_000L).coerceAtLeast(0L)
        val hours = minutes / 60L
        val remainder = minutes % 60L
        return if (hours > 0L) "${hours}h ${remainder}m" else "${remainder}m"
    }

    fun formatTopApps(apps: List<Pair<String, Long>>): String =
        apps.mapIndexed { index, (name, duration) ->
            "${index + 1}. $name — ${formatDuration(duration)}"
        }.joinToString("\n")
}

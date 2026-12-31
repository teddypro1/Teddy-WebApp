package com.teddy.bpositive.data

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.teddy.bpositive.MainActivity
import com.teddy.bpositive.R
import java.time.ZoneId
import java.time.ZonedDateTime

object NewYearNotificationScheduler {
    private const val PREFS = "teddy_new_year_notification"
    private const val KEY_SCHEDULED = "scheduled"
    private const val KEY_COMPLETED = "completed"
    private const val REQUEST_CODE = 20270101
    private val zone = ZoneId.of("Asia/Dhaka")

    fun schedule(context: Context, force: Boolean = false) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_COMPLETED, false)) return
        if (!force && prefs.getBoolean(KEY_SCHEDULED, false)) return

        val target = ZonedDateTime.of(2027, 1, 1, 0, 0, 0, 0, zone).toInstant()
        val triggerAt = target.toEpochMilli()
        if (triggerAt <= System.currentTimeMillis()) return

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, NewYearNotificationReceiver::class.java).setAction(ACTION_NEW_YEAR)
        val pendingIntent = PendingIntent.getBroadcast(
            context, REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                // Offline-capable fallback; Android may defer an inexact alarm.
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } else {
                alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
            prefs.edit().putBoolean(KEY_SCHEDULED, true).apply()
        } catch (_: SecurityException) {
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
                prefs.edit().putBoolean(KEY_SCHEDULED, true).apply()
            }
        }
    }

    fun markCompleted(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_COMPLETED, true).putBoolean(KEY_SCHEDULED, false).apply()
    }

    const val ACTION_NEW_YEAR = "com.teddy.bpositive.action.NEW_YEAR_2027"
}

class NewYearNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != NewYearNotificationScheduler.ACTION_NEW_YEAR) return
        NewYearNotificationScheduler.markCompleted(context)
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "teddy_new_year_2027"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(channelId, "New Year greetings", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "A scheduled New Year greeting from Teddy."
                }
            )
        }
        val openApp = PendingIntent.getActivity(
            context, 20270102,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_teddy)
            .setContentTitle("🎉 শুভ নববর্ষ ২০২৭!")
            .setContentText("নতুন বছরে তোমার প্রতিটি দিন হোক আনন্দে ভরা। Teddy-র সঙ্গে থেকো। 💛")
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                "নতুন বছরের প্রতিটি মুহূর্ত আনন্দ, ভালোবাসা আর সুন্দর স্মৃতিতে ভরে উঠুক। নতুন বছরে Teddy-র সঙ্গে থেকো। 💛"
            ))
            .setContentIntent(openApp).setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT).build()
        NotificationManagerCompat.from(context).notify(20270101, notification)
    }
}

class NewYearBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> NewYearNotificationScheduler.schedule(context, force = true)
        }
    }
}

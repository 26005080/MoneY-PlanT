package com.arafat.moneyplant.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.arafat.moneyplant.MoneyPlantApplication
import com.arafat.moneyplant.domain.AppSettings
import com.arafat.moneyplant.domain.ReminderFrequency
import com.example.MainActivity
import com.example.R
import java.time.Duration
import java.time.ZonedDateTime
import java.util.Locale
import java.util.concurrent.TimeUnit

class ReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? MoneyPlantApplication ?: return Result.success()
        val settings = app.settingsDataStore.getSettings()
        if (!settings.reminderEnabled || settings.reminderFrequency == ReminderFrequency.OFF) {
            return Result.success()
        }

        postNotification(settings.language)
        ReminderScheduler.scheduleNextOccurrence(applicationContext, settings, forceNextCycle = true)
        return Result.success()
    }

    private fun postNotification(language: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val config = Configuration(applicationContext.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(language))
        }
        val res = applicationContext.createConfigurationContext(config).resources

        ReminderScheduler.ensureNotificationChannel(applicationContext, res)

        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            1001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(applicationContext, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(res.getString(R.string.reminder_notification_title))
            .setContentText(res.getString(R.string.reminder_notification_body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(applicationContext).notify(ReminderScheduler.NOTIFICATION_ID, notification)
    }
}

object ReminderScheduler {
    const val CHANNEL_ID = "moneyplant_deposit_reminders"
    const val NOTIFICATION_ID = 2001
    private const val WORK_NAME = "moneyplant_deposit_reminder"

    fun ensureNotificationChannel(context: Context, localizedRes: android.content.res.Resources = context.resources) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            localizedRes.getString(R.string.reminder_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = localizedRes.getString(R.string.reminder_channel_desc)
        }
        manager.createNotificationChannel(channel)
    }

    fun scheduleOrCancel(context: Context, settings: AppSettings) {
        if (!settings.reminderEnabled || settings.reminderFrequency == ReminderFrequency.OFF) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
            return
        }
        ensureNotificationChannel(context)
        scheduleNextOccurrence(context, settings, forceNextCycle = false)
    }

    fun scheduleNextOccurrence(context: Context, settings: AppSettings, forceNextCycle: Boolean) {
        val now = ZonedDateTime.now()
        var next = now
            .withHour(settings.reminderHour.coerceIn(0, 23))
            .withMinute(settings.reminderMinute.coerceIn(0, 59))
            .withSecond(0)
            .withNano(0)

        if (forceNextCycle) {
            next = when (settings.reminderFrequency) {
                ReminderFrequency.DAILY -> next.plusDays(1)
                ReminderFrequency.WEEKLY -> next.plusDays(7)
                ReminderFrequency.OFF -> return
            }
        } else if (!next.isAfter(now)) {
            next = next.plusDays(1)
        }

        val delayMillis = Duration.between(now, next).toMillis().coerceAtLeast(60_000L)
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .build()

        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }
}

package com.uncamporojo.hipatia.data.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.uncamporojo.hipatia.R
import com.uncamporojo.hipatia.ui.model.ClubEventUiModel
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/**
 * Gestor central de canales, permisos y programación de notificaciones locales de Hipatia.
 */
object HipatiaNotificationManager {

    const val CHANNEL_CLUB_EVENTS = "club_events"
    const val CHANNEL_CLUB_ACTIVITY = "club_activity"

    private const val TAG_CLUB_EVENT_REMINDER = "hipatia_club_event_reminder"
    private const val UNIQUE_WORK_PREFIX = "hipatia_club_event_"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val appContext = context.applicationContext
        val notificationManager = appContext.getSystemService(NotificationManager::class.java) ?: return

        val eventsChannel = NotificationChannel(
            CHANNEL_CLUB_EVENTS,
            "Sesiones del club",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Recordatorios de próximas sesiones y citas de tu club de lectura"
        }

        val activityChannel = NotificationChannel(
            CHANNEL_CLUB_ACTIVITY,
            "Actividad del club",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Avisos de nuevas encuestas y respuestas en tu club de lectura"
        }

        notificationManager.createNotificationChannels(listOf(eventsChannel, activityChannel))
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun scheduleEventReminders(
        context: Context,
        clubName: String?,
        events: List<ClubEventUiModel>,
        notifyClubSessions: Boolean
    ) {
        val appContext = context.applicationContext
        ensureChannels(appContext)

        val workManager = runCatching { WorkManager.getInstance(appContext) }.getOrNull() ?: return
        workManager.cancelAllWorkByTag(TAG_CLUB_EVENT_REMINDER)

        if (!notifyClubSessions) return

        val plannedReminders = ReminderSchedulePlanner.computeRemindersToSchedule(
            events = events,
            now = LocalDateTime.now(),
            notifyClubSessions = true,
            clubName = clubName
        )

        plannedReminders.forEach { reminder ->
            val inputData = workDataOf(
                ClubReminderWorker.KEY_EVENT_ID to reminder.eventId,
                ClubReminderWorker.KEY_TITLE to reminder.title,
                ClubReminderWorker.KEY_BODY to reminder.body,
                ClubReminderWorker.KEY_CHANNEL_ID to CHANNEL_CLUB_EVENTS,
                ClubReminderWorker.KEY_NOTIFICATION_ID to reminder.eventId.hashCode()
            )
            val request = OneTimeWorkRequestBuilder<ClubReminderWorker>()
                .setInitialDelay(reminder.delayMillis, TimeUnit.MILLISECONDS)
                .setInputData(inputData)
                .addTag(TAG_CLUB_EVENT_REMINDER)
                .build()

            workManager.enqueueUniqueWork(
                "$UNIQUE_WORK_PREFIX${reminder.eventId}",
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }

    fun notifyIfPermitted(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String
    ) {
        val appContext = context.applicationContext
        ensureChannels(appContext)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val notificationManager = NotificationManagerCompat.from(appContext)
        if (!notificationManager.areNotificationsEnabled()) return

        val builder = NotificationCompat.Builder(appContext, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)

        appContext.packageManager.getLaunchIntentForPackage(appContext.packageName)?.let { launchIntent ->
            val pendingIntent = PendingIntent.getActivity(
                appContext,
                notificationId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.setContentIntent(pendingIntent)
        }

        try {
            notificationManager.notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // El usuario revocó el permiso de notificaciones en tiempo de ejecución.
        }
    }
}

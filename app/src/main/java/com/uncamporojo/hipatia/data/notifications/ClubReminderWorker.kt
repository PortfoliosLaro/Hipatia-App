package com.uncamporojo.hipatia.data.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * Worker encargado de emitir recordatorios programados de sesiones y eventos del club.
 */
class ClubReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val eventId = inputData.getString(KEY_EVENT_ID).orEmpty()
        val title = inputData.getString(KEY_TITLE).orEmpty()
        val body = inputData.getString(KEY_BODY).orEmpty()
        if (title.isBlank() || body.isBlank()) {
            return Result.success()
        }

        val channelId = inputData.getString(KEY_CHANNEL_ID)
            ?.takeIf { it.isNotBlank() }
            ?: HipatiaNotificationManager.CHANNEL_CLUB_EVENTS
        val defaultNotificationId = if (eventId.isNotBlank()) eventId.hashCode() else title.hashCode()
        val notificationId = inputData.getInt(KEY_NOTIFICATION_ID, defaultNotificationId)

        HipatiaNotificationManager.ensureChannels(applicationContext)
        HipatiaNotificationManager.notifyIfPermitted(
            context = applicationContext,
            channelId = channelId,
            notificationId = notificationId,
            title = title,
            body = body
        )
        return Result.success()
    }

    companion object {
        const val KEY_EVENT_ID = "event_id"
        const val KEY_TITLE = "title"
        const val KEY_BODY = "body"
        const val KEY_CHANNEL_ID = "channel_id"
        const val KEY_NOTIFICATION_ID = "notification_id"
    }
}

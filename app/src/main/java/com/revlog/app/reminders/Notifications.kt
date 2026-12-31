package com.revlog.app.reminders

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.revlog.app.MainActivity
import com.revlog.app.R

object Notifications {
    private const val CHANNEL = "due"

    fun setUp(context: Context) = context.getSystemService(NotificationManager::class.java).createNotificationChannel(
        NotificationChannel(CHANNEL, "Service reminders", NotificationManager.IMPORTANCE_DEFAULT),
    )

    fun allowed(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        // The user can turn off the whole app or only this channel.
        return manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    /** [silent] refreshes the words without making a sound again. */
    fun post(context: Context, id: Int, title: String, lines: List<String>, silent: Boolean) {
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(lines.first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setSilent(silent)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(id, notification)
    }

    /** The reminders on screen now, by id. */
    fun showing(context: Context): List<Int> = context.getSystemService(NotificationManager::class.java)
        .activeNotifications.filter { it.notification.channelId == CHANNEL }.map { it.id }

    fun remove(context: Context, id: Int) = context.getSystemService(NotificationManager::class.java).cancel(id)
}

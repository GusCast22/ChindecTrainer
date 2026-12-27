package com.chindec.trainer.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.chindec.trainer.MainActivity
import com.chindec.trainer.R

/** The app's two notification channels and posting to them. */
object Notifier {
    const val CHANNEL_STREAK = "streak"
    const val CHANNEL_REWARDS = "rewards"

    fun createChannels(context: Context) {
        try {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannels(
                listOf(
                    NotificationChannel(CHANNEL_STREAK, context.getString(R.string.channel_streak), NotificationManager.IMPORTANCE_DEFAULT)
                        .apply { description = context.getString(R.string.channel_streak_desc) },
                    NotificationChannel(CHANNEL_REWARDS, context.getString(R.string.channel_rewards), NotificationManager.IMPORTANCE_DEFAULT)
                        .apply { description = context.getString(R.string.channel_rewards_desc) },
                ),
            )
        } catch (e: Exception) {
            // No notifications on this device: the app works without them.
        }
    }

    /** Notifications are on for this app (Android 13+: the permission was granted). */
    fun allowed(context: Context): Boolean = try {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    } catch (e: Exception) {
        false
    }

    fun post(context: Context, id: Int, channel: String, title: String, text: String, subText: String? = null) {
        if (!allowed(context)) return
        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            context,
            id,
            open,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
        if (subText != null) builder.setSubText(subText)
        try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        } catch (e: SecurityException) {
            // Permission withdrawn meanwhile.
        }
    }
}

package com.quikoseva.quikosevapartner.core.notifications

import android.app.Notification
import android.media.AudioAttributes
import android.net.Uri
import android.media.RingtoneManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.quikoseva.quikosevapartner.MainActivity

/** Notification channel and builder. Push messages arrive through [PartnerMessagingService]. */
object NotificationHelper {
    /** Keep these IDs in sync with the backend Android FCM channel selection. */
    const val CHANNEL_PUSH = "booking_updates"
    const val CHANNEL_REQUEST = "booking_requests_v1"

    /** Intent extra carrying the notification target (e.g. `booking:<id>`), set by FCM and by [showPush]. */
    const val EXTRA_TARGET = "target"

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_PUSH, "Booking updates", NotificationManager.IMPORTANCE_HIGH).apply {
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            },
        )
        val sound = requestSound(context)
        val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REQUEST, "New visit requests", NotificationManager.IMPORTANCE_HIGH).apply {
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                setSound(sound, attributes)
            },
        )
    }

    // Use a short installed notification tone different from the user's usual alert.
    private fun requestSound(context: Context): Uri {
        val fallback = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        return runCatching {
            val normal = RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_NOTIFICATION)
            val tones = RingtoneManager(context).apply { setType(RingtoneManager.TYPE_NOTIFICATION) }
            tones.cursor.use { cursor ->
                (0 until cursor.count).asSequence().mapNotNull { tones.getRingtoneUri(it) }
                    .firstOrNull { it != normal && it.authority == "media" && it.path?.startsWith("/internal/") == true }
            }
        }.getOrNull() ?: fallback
    }

    /** Shows a push received while the app is in the foreground (the system shows background ones itself). */
    fun showPush(context: Context, id: Int, title: String, text: String, target: String, request: Boolean = false) {
        val channel = if (request) CHANNEL_REQUEST else CHANNEL_PUSH
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_TARGET, target)
        }
        val pending = PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val publicVersion = NotificationCompat.Builder(context, channel)
            .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("QuikoSeva Partner").setContentText("You have a new update").build()
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending).setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(publicVersion)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS revoked between the check and the call.
        }
    }
}

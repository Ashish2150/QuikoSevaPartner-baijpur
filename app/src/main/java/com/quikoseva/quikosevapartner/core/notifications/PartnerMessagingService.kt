package com.quikoseva.quikosevapartner.core.notifications

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.quikoseva.quikosevapartner.data.remote.SyncEvents
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Receives FCM messages. Messages are sent by the backend only, after it stored the notification, so this service
 * trusts the payload for routing only: the booking itself is always re-fetched from the API.
 */
@AndroidEntryPoint
class PartnerMessagingService : FirebaseMessagingService() {
    @Inject lateinit var registrar: DeviceRegistrar
    @Inject lateinit var syncEvents: SyncEvents
    @Inject @com.quikoseva.quikosevapartner.core.common.ApplicationScope lateinit var appScope: CoroutineScope

    /** Firebase rotated the token: send the new one to the backend (ignored while signed out). */
    override fun onNewToken(token: String) {
        appScope.launch { registrar.register(token) }
    }

    /** Called for every message while the app is in the foreground (the system shows background ones itself). */
    override fun onMessageReceived(message: RemoteMessage) {
        val target = message.data[NotificationHelper.EXTRA_TARGET].orEmpty()
        if (target.startsWith("booking:")) syncEvents.bookingsChanged()
        val title = message.notification?.title ?: message.data["title"] ?: return
        val body = message.notification?.body ?: message.data["body"].orEmpty()
        val id = (message.data["notificationId"] ?: message.messageId ?: title).hashCode()
        val request = message.notification?.channelId == NotificationHelper.CHANNEL_REQUEST ||
            (message.data["category"] == "BOOKING" && target.startsWith("booking:") && title == "New visit request")
        NotificationHelper.showPush(applicationContext, id, title, body, target, request)
    }
}

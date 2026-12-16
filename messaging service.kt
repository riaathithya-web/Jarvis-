
package com.jarvis.app

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.app.Notification

class MessagingService : NotificationListenerService() {

    companion object {
        @Volatile
        var latestMessage: String? = null

        private val allowedApps = setOf(
            "com.whatsapp",
            "com.google.android.apps.messaging",
            "com.instagram.android",
            "org.telegram.messenger"
        )
    }

    override fun onNotificationPosted(
        sbn: StatusBarNotification
    ) {
        if (sbn.packageName !in allowedApps) return

        val extras = sbn.notification.extras

        val title = extras.getCharSequence(
            Notification.EXTRA_TITLE
        )?.toString()

        val message = extras.getCharSequence(
            Notification.EXTRA_BIG_TEXT
        )?.toString()
            ?: extras.getCharSequence(
                Notification.EXTRA_TEXT
            )?.toString()

        if (title.isNullOrBlank() || message.isNullOrBlank()) {
            return
        }

        latestMessage =
            "${sbn.packageName.substringAfterLast(".")}: $title says $message"
    }

    override fun onNotificationRemoved(
        sbn: StatusBarNotification
    ) {
        // No message history is stored.
    }
}

package com.jarvis.app

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject

class JarvisNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(notification: StatusBarNotification) {
        val extras = notification.notification.extras
        val title = extras.getCharSequence("android.title")?.toString().orEmpty()
        val text = extras.getCharSequence("android.text")?.toString().orEmpty()
        if (title.isEmpty() && text.isEmpty()) return

        val prefs = getSharedPreferences("jarvis", MODE_PRIVATE)
        val saved = prefs.getString("notifications", "[]") ?: "[]"
        val list = try { JSONArray(saved) } catch (_: Exception) { JSONArray() }
        list.put(JSONObject().put("package", notification.packageName).put("title", title).put("text", text))
        while (list.length() > 100) list.remove(0)
        prefs.edit().putString("notifications", list.toString()).apply()
    }

    override fun onNotificationRemoved(notification: StatusBarNotification) = Unit
}

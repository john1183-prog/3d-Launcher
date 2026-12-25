package com.example

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object ActiveNotificationRegistry {
  private val _activePackages = MutableStateFlow<Set<String>>(emptySet())
  val activePackages: StateFlow<Set<String>> = _activePackages.asStateFlow()

  fun update(packages: Set<String>) {
    _activePackages.value = packages
  }

  fun isListenerEnabled(context: Context): Boolean {
    return runCatching {
      val flat = Settings.Secure.getString(
        context.contentResolver,
        "enabled_notification_listeners",
      ) ?: return false
      val target = ComponentName(context, AtriumNotificationListener::class.java).flattenToString()
      val shortTarget = "${context.packageName}/${AtriumNotificationListener::class.java.name}"
      flat.split(':').any { entry ->
        val trimmed = entry.trim()
        trimmed.equals(target, ignoreCase = true) ||
          trimmed.equals(shortTarget, ignoreCase = true) ||
          trimmed.endsWith("/.${AtriumNotificationListener::class.java.simpleName}", ignoreCase = true)
      }
    }.getOrDefault(false)
  }
}

class AtriumNotificationListener : NotificationListenerService() {

  override fun onListenerConnected() {
    super.onListenerConnected()
    publishActivePackages()
  }

  override fun onNotificationPosted(sbn: StatusBarNotification?) {
    super.onNotificationPosted(sbn)
    publishActivePackages()
  }

  override fun onNotificationRemoved(sbn: StatusBarNotification?) {
    super.onNotificationRemoved(sbn)
    publishActivePackages()
  }

  override fun onListenerDisconnected() {
    ActiveNotificationRegistry.update(emptySet())
    super.onListenerDisconnected()
  }

  private fun publishActivePackages() {
    val pkgs = runCatching {
      activeNotifications
        ?.asSequence()
        ?.filter { !it.isOngoing }
        ?.mapNotNull { it.packageName }
        ?.toSet()
        ?: emptySet()
    }.getOrDefault(emptySet())
    ActiveNotificationRegistry.update(pkgs)
  }
}

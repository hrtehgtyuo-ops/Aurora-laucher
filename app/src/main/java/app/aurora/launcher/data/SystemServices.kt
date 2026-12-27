package app.aurora.launcher.data

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.UserManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Only performs the two global actions behind gestures; it reads no screen content. */
class GestureService : AccessibilityService() {
    override fun onServiceConnected() { instance = this }
    override fun onUnbind(intent: Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    companion object {
        private var instance: GestureService? = null

        /** Performs the action, or sends the user to enable the service first. */
        fun perform(context: Context, action: Int) {
            val service = instance
            if (service != null) {
                service.performGlobalAction(action)
                return
            }
            Toast.makeText(context, "Включите службу Aurora в специальных возможностях", Toast.LENGTH_LONG).show()
            runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
    }
}

/** Keeps only which packages have a notification, never the content. */
class DotsService : NotificationListenerService() {
    override fun onListenerConnected() = publish()
    override fun onListenerDisconnected() { _packages.value = emptySet() }
    override fun onNotificationPosted(sbn: StatusBarNotification?) = publish()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = publish()

    private fun publish() {
        val users = getSystemService(UserManager::class.java)
        val ranking = Ranking()
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        _packages.value = active
            .filter { it.isClearable && currentRanking.getRanking(it.key, ranking) && ranking.canShowBadge() }
            .map { "${it.packageName}#${users.getSerialNumberForUser(it.user)}" }
            .toSet()
    }

    companion object {
        private val _packages = MutableStateFlow<Set<String>>(emptySet())
        val packages = _packages.asStateFlow()

        fun enabled(context: Context) = context.getSystemService(android.app.NotificationManager::class.java)
            .isNotificationListenerAccessGranted(ComponentName(context, DotsService::class.java))
    }
}

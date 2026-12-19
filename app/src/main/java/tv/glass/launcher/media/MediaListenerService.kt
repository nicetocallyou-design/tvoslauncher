package tv.glass.launcher.media

import android.service.notification.NotificationListenerService

/**
 * Never reads notifications. Android only lets an app list active media sessions once it has a
 * notification-listener component enabled, so this empty service exists for that single purpose.
 */
class MediaListenerService : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        MediaMonitor.start(applicationContext)
    }
}

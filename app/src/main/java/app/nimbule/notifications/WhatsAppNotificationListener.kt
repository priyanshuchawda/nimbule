package app.nimbule.notifications

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.app.Notification
import androidx.glance.appwidget.updateAll
import app.nimbule.data.WhatsAppPreviewParser
import app.nimbule.data.WhatsAppRepository
import app.nimbule.widgets.GlanceCapsuleWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class WhatsAppNotificationListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || !WhatsAppPreviewParser.isWhatsAppPackage(sbn.packageName)) return
        if (sbn.isOngoing) return
        val n = sbn.notification ?: return
        val extras = n.extras
        val preview = WhatsAppPreviewParser.fromNotification(
            title = extras.getCharSequence(Notification.EXTRA_TITLE),
            text = extras.getCharSequence(Notification.EXTRA_TEXT),
            bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT),
            postedAtEpochMs = sbn.postTime,
        ) ?: return
        scope.launch {
            WhatsAppRepository(applicationContext).save(preview)
            GlanceCapsuleWidget().updateAll(applicationContext)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null || !WhatsAppPreviewParser.isWhatsAppPackage(sbn.packageName)) return
        // Keep last preview for a while; only clear if no active WhatsApp notifications remain
        scope.launch {
            val active = try {
                activeNotifications?.any { WhatsAppPreviewParser.isWhatsAppPackage(it.packageName) } == true
            } catch (_: SecurityException) {
                true
            }
            if (!active) {
                WhatsAppRepository(applicationContext).clear()
                GlanceCapsuleWidget().updateAll(applicationContext)
            }
        }
    }
}

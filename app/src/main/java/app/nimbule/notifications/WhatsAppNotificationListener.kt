package app.nimbule.notifications

import android.app.Notification
import android.content.ComponentName
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.glance.appwidget.updateAll
import app.nimbule.data.MusicRepository
import app.nimbule.data.MusicSessionReader
import app.nimbule.data.WhatsAppPreviewParser
import app.nimbule.data.WhatsAppRepository
import app.nimbule.widgets.GlanceCapsuleWidget
import app.nimbule.widgets.MusicCardWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Notification access powers WhatsApp previews and MediaSession reads for the music card.
 */
class WhatsAppNotificationListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mediaListener: MediaSessionManager.OnActiveSessionsChangedListener? = null
    private var activeController: MediaController? = null
    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: android.media.MediaMetadata?) = publishMusic()
        override fun onPlaybackStateChanged(state: PlaybackState?) = publishMusic()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        registerMediaSessions()
        publishMusic()
    }

    override fun onListenerDisconnected() {
        unregisterMediaSessions()
        super.onListenerDisconnected()
    }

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
            app.nimbule.widgets.NowWidget().updateAll(applicationContext)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null || !WhatsAppPreviewParser.isWhatsAppPackage(sbn.packageName)) return
        scope.launch {
            val active = try {
                activeNotifications?.any { WhatsAppPreviewParser.isWhatsAppPackage(it.packageName) } == true
            } catch (_: SecurityException) {
                true
            }
            if (!active) {
                WhatsAppRepository(applicationContext).clear()
                GlanceCapsuleWidget().updateAll(applicationContext)
                app.nimbule.widgets.NowWidget().updateAll(applicationContext)
            }
        }
    }

    private fun registerMediaSessions() {
        val manager = getSystemService(MediaSessionManager::class.java) ?: return
        val listenerComponent = ComponentName(this, WhatsAppNotificationListener::class.java)
        val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            bindController(controllers?.firstOrNull())
            publishMusic()
        }
        mediaListener = sessionsListener
        try {
            manager.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent)
            bindController(manager.getActiveSessions(listenerComponent).firstOrNull())
        } catch (_: SecurityException) {
            // Notification access not granted yet
        }
    }

    private fun unregisterMediaSessions() {
        mediaListener?.let { listener ->
            getSystemService(MediaSessionManager::class.java)
                ?.removeOnActiveSessionsChangedListener(listener)
        }
        mediaListener = null
        activeController?.unregisterCallback(controllerCallback)
        activeController = null
    }

    private fun bindController(controller: MediaController?) {
        activeController?.unregisterCallback(controllerCallback)
        activeController = controller
        controller?.registerCallback(controllerCallback)
    }

    private fun publishMusic() {
        scope.launch {
            val track = MusicSessionReader.readActive(applicationContext)
            val repo = MusicRepository(applicationContext)
            if (track == null || !track.isPlaying) {
                repo.clear()
                app.nimbule.data.MusicArtStore.clear(applicationContext)
            } else {
                repo.save(track)
            }
            MusicCardWidget().updateAll(applicationContext)
            app.nimbule.widgets.NowWidget().updateAll(applicationContext)
        }
    }
}

package app.nimbule.notifications

import android.content.ComponentName
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.glance.appwidget.updateAll
import app.nimbule.data.MusicArtStore
import app.nimbule.data.MusicRepository
import app.nimbule.data.MusicSessionReader
import app.nimbule.data.WhatsAppPreviewParser
import app.nimbule.data.WhatsAppRepository
import app.nimbule.widgets.GlanceCapsuleWidget
import app.nimbule.widgets.MusicCardWidget
import app.nimbule.widgets.NowWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Notification access powers WhatsApp previews and MediaSession reads for the music card.
 * WhatsApp Context mirrors the shade: swipe the notification away → preview clears.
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
        scope.launch { syncWhatsAppFromShade() }
    }

    override fun onListenerDisconnected() {
        unregisterMediaSessions()
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || !WhatsAppPreviewParser.isWhatsAppPackage(sbn.packageName)) return
        scope.launch { syncWhatsAppFromShade() }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null || !WhatsAppPreviewParser.isWhatsAppPackage(sbn.packageName)) return
        // Swiped / dismissed → re-read shade so Context drops that chat immediately
        scope.launch { syncWhatsAppFromShade() }
    }

    /**
     * Source of truth = notifications still in the status bar.
     * No active incoming chat notification → clear widget preview.
     */
    private suspend fun syncWhatsAppFromShade() {
        val repo = WhatsAppRepository(applicationContext)
        val active = try {
            activeNotifications
        } catch (_: SecurityException) {
            null
        }
        val preview = WhatsAppPreviewParser.pickActivePreview(active)
        if (preview == null) {
            repo.clear()
        } else {
            repo.save(preview)
        }
        GlanceCapsuleWidget().updateAll(applicationContext)
        NowWidget().updateAll(applicationContext)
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
                MusicArtStore.clear(applicationContext)
            } else {
                repo.save(track)
            }
            MusicCardWidget().updateAll(applicationContext)
            NowWidget().updateAll(applicationContext)
        }
    }
}

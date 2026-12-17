package app.nimbule.notifications

import android.content.ComponentName
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.nimbule.data.MediaNotificationTracker
import app.nimbule.data.MusicArtLoader
import app.nimbule.data.MusicPublisher
import app.nimbule.data.WhatsAppPreviewParser
import app.nimbule.data.WhatsAppRepository
import app.nimbule.data.SmartGlanceState
import app.nimbule.data.MissedCallRepository
import app.nimbule.data.shouldCommitNotificationSnapshot
import app.nimbule.widgets.MusicTicker
import app.nimbule.widgets.WidgetRefresh
import app.nimbule.widgets.WidgetRefreshReason
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import java.util.concurrent.atomic.AtomicLong

/**
 * Notification access powers WhatsApp previews and MediaSession reads for the music card.
 * WhatsApp Context mirrors the shade: swipe the notification away → preview clears.
 */
class WhatsAppNotificationListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val notificationRefresh = Channel<Unit>(Channel.CONFLATED)
    private val connectionEpoch = AtomicLong()
    private val eventRevision = AtomicLong()
    @Volatile private var listenerConnected = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private var mediaListener: MediaSessionManager.OnActiveSessionsChangedListener? = null
    private val boundControllers = mutableListOf<MediaController>()
    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: android.media.MediaMetadata?) {
            MusicArtLoader.invalidateMetadataCache()
            MusicPublisher.request(applicationContext, refreshArtwork = true)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            MusicPublisher.request(applicationContext)
        }

        override fun onQueueChanged(queue: MutableList<android.media.session.MediaSession.QueueItem>?) {
            MusicPublisher.request(applicationContext, immediate = true)
        }

        override fun onSessionDestroyed() {
            MusicArtLoader.invalidateMetadataCache()
            MusicPublisher.request(applicationContext, force = true, immediate = true, refreshArtwork = true)
        }
    }

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            for (ignored in notificationRefresh) {
                try {
                    syncNotificationSignals()
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    WhatsAppRepository(applicationContext).markFailed()
                    WidgetRefresh.request(applicationContext, WidgetRefreshReason.SMART_GLANCE_SIGNAL_CHANGED)
                }
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        listenerConnected = true
        NotificationListenerRuntime.snapshotReady = false
        connectionEpoch.incrementAndGet()
        registerMediaSessions()
        try {
            MediaNotificationTracker.sync(activeNotifications)
        } catch (_: SecurityException) {
        }
        MusicPublisher.request(applicationContext, force = true, immediate = true, refreshArtwork = true)
        requestNotificationSync()
    }

    override fun onListenerDisconnected() {
        listenerConnected = false
        NotificationListenerRuntime.snapshotReady = false
        connectionEpoch.incrementAndGet()
        unregisterMediaSessions()
        MusicTicker.cancel(applicationContext)
        scope.launch {
            WhatsAppRepository(applicationContext).markDisconnected()
            WidgetRefresh.request(applicationContext, WidgetRefreshReason.SMART_GLANCE_SIGNAL_CHANGED)
        }
        super.onListenerDisconnected()
        requestRebind(ComponentName(this, WhatsAppNotificationListener::class.java))
    }

    override fun onDestroy() {
        listenerConnected = false
        NotificationListenerRuntime.snapshotReady = false
        unregisterMediaSessions()
        scope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (MediaNotificationTracker.isMedia(sbn)) {
            MediaNotificationTracker.add(sbn.packageName)
            val generation = MusicPublisher.reserveNotificationUpdate()
            val nTitle = sbn.notification.extras
                ?.getCharSequence(android.app.Notification.EXTRA_TITLE)
                ?.toString()
                ?.trim()
                .orEmpty()
            val nArtist = sbn.notification.extras
                ?.getCharSequence(android.app.Notification.EXTRA_TEXT)
                ?.toString()
                ?.trim()
                .orEmpty()
            MusicArtLoader.invalidateMetadataCache()
            scope.launch {
                MusicArtLoader.fromNotification(applicationContext, sbn)?.let { bmp ->
                    MusicPublisher.saveNotificationArtworkIfCurrent(
                        applicationContext,
                        sbn.packageName,
                        nTitle,
                        nArtist,
                        bmp,
                        generation,
                    )
                }
                MusicPublisher.request(applicationContext, refreshArtwork = true)
            }
        }
        if (WhatsAppPreviewParser.isWhatsAppPackage(sbn.packageName) ||
            sbn.notification.category == android.app.Notification.CATEGORY_MISSED_CALL
        ) requestNotificationSync()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (MediaNotificationTracker.isMedia(sbn)) {
            MediaNotificationTracker.remove(sbn.packageName)
            MusicPublisher.request(applicationContext, immediate = true, refreshArtwork = true)
        }
        if (WhatsAppPreviewParser.isWhatsAppPackage(sbn.packageName) ||
            sbn.notification.category == android.app.Notification.CATEGORY_MISSED_CALL
        ) requestNotificationSync()
    }

    private fun requestNotificationSync() {
        eventRevision.incrementAndGet()
        NotificationListenerRuntime.snapshotReady = false
        notificationRefresh.trySend(Unit)
    }

    private suspend fun syncNotificationSignals() {
        val repo = WhatsAppRepository(applicationContext)
        val capturedEpoch = connectionEpoch.get()
        val capturedRevision = eventRevision.get()
        if (!listenerConnected) return
        val active = try {
            activeNotifications
        } catch (_: SecurityException) {
            repo.markFailed()
            WidgetRefresh.request(applicationContext, WidgetRefreshReason.SMART_GLANCE_SIGNAL_CHANGED)
            return
        }
        if (active == null) {
            repo.markFailed()
            WidgetRefresh.request(applicationContext, WidgetRefreshReason.SMART_GLANCE_SIGNAL_CHANGED)
            return
        }
        // If events arrived during acquisition, discard this snapshot and read the newest set.
        if (!shouldCommitNotificationSnapshot(
                listenerConnected, capturedEpoch, connectionEpoch.get(), capturedRevision, eventRevision.get(),
            )
        ) return
        repo.saveAll(WhatsAppPreviewParser.pickActivePreviews(active))
        MissedCallRepository(applicationContext).sync(active)
        if (!shouldCommitNotificationSnapshot(
                listenerConnected, capturedEpoch, connectionEpoch.get(), capturedRevision, eventRevision.get(),
            )
        ) return
        NotificationListenerRuntime.snapshotReady = true
        if (SmartGlanceState.whatsappCardsEnabled(applicationContext) ||
            SmartGlanceState.missedCallCardsEnabled(applicationContext)
        ) WidgetRefresh.request(applicationContext, WidgetRefreshReason.SMART_GLANCE_SIGNAL_CHANGED)
    }

    private fun registerMediaSessions() {
        val manager = getSystemService(MediaSessionManager::class.java) ?: return
        val listenerComponent = ComponentName(this, WhatsAppNotificationListener::class.java)
        val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            bindAllControllers(controllers.orEmpty())
            MusicArtLoader.invalidateMetadataCache()
            MusicPublisher.request(applicationContext, immediate = true, refreshArtwork = true)
        }
        mediaListener = sessionsListener
        try {
            manager.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent)
            bindAllControllers(manager.getActiveSessions(listenerComponent))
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
        clearBoundControllers()
    }

    private fun clearBoundControllers() {
        boundControllers.forEach { ctrl ->
            try {
                ctrl.unregisterCallback(controllerCallback)
            } catch (_: Exception) {
            }
        }
        boundControllers.clear()
    }

    /** Listen to every active session on the main looper (required for reliable callbacks). */
    private fun bindAllControllers(controllers: List<MediaController>) {
        clearBoundControllers()
        controllers.forEach { ctrl ->
            try {
                ctrl.registerCallback(controllerCallback, mainHandler)
                boundControllers += ctrl
            } catch (_: Exception) {
            }
        }
    }
}

/** Process-local signal avoids trusting a persisted CONNECTED flag after process recreation. */
object NotificationListenerRuntime {
    @Volatile var snapshotReady: Boolean = false
        internal set
}

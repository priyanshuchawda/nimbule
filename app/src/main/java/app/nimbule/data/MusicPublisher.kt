package app.nimbule.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import app.nimbule.widgets.MusicCardWidget
import app.nimbule.widgets.MusicHeroWidget
import app.nimbule.widgets.MusicPosterWidget
import app.nimbule.widgets.MusicRichWidget
import app.nimbule.widgets.MusicTicker
import app.nimbule.widgets.NowWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * MediaSession → DataStore + Glance Preferences → widget redraw.
 * Preference [revisionKey] bumps on every real change so Glance cannot skip a redraw.
 */
object MusicPublisher {
    val titleKey = stringPreferencesKey("music_title")
    val artistKey = stringPreferencesKey("music_artist")
    val appKey = stringPreferencesKey("music_app")
    val playingKey = booleanPreferencesKey("music_playing")
    val updatedKey = longPreferencesKey("music_updated")
    val modeKey = stringPreferencesKey("music_mode") // playing|paused|bare
    val deviceNameKey = stringPreferencesKey("music_device")
    val deviceDetailKey = stringPreferencesKey("music_device_detail")
    val deviceBatteryKey = intPreferencesKey("music_device_battery")
    val packageKey = stringPreferencesKey("music_package")
    val artHashKey = stringPreferencesKey("music_art_hash")
    val revisionKey = intPreferencesKey("music_revision")

    private val musicWidgets: List<GlanceAppWidget> = listOf(
        MusicCardWidget(),
        MusicHeroWidget(),
        MusicPosterWidget(),
        MusicRichWidget(),
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private var debounceJob: Job? = null
    private var lastFingerprint: String? = null

    fun request(context: Context, force: Boolean = false, immediate: Boolean = false) {
        val app = context.applicationContext
        debounceJob?.cancel()
        debounceJob = scope.launch {
            if (!immediate) delay(50)
            pushNow(app, force = force)
        }
    }

    /** Read session and write Glance state for one id — safe to call from provideGlance (no update()). */
    suspend fun writeStateFor(context: Context, glanceId: GlanceId) {
        val app = context.applicationContext
        val snap = capture(app)
        persistRepo(app, snap)
        updateAppWidgetState(app, glanceId) { prefs ->
            writeSnapshot(prefs, snap)
        }
        MusicTicker.schedule(
            app,
            keepAlive = snap.track != null || snap.device != null,
            burst = snap.track != null,
        )
    }

    suspend fun pushNow(context: Context, force: Boolean = false) = mutex.withLock {
        val app = context.applicationContext
        val snap = capture(app)
        val fingerprint = snap.fingerprint
        if (!force && fingerprint == lastFingerprint) {
            MusicTicker.schedule(app, keepAlive = snap.track != null || snap.device != null)
            return
        }
        lastFingerprint = fingerprint
        persistRepo(app, snap)
        ensureArt(app, snap.track)

        val manager = GlanceAppWidgetManager(app)
        var anyPlaced = false
        for (widget in musicWidgets) {
            val ids = glanceIds(manager, widget)
            if (ids.isNotEmpty()) anyPlaced = true
            for (id in ids) {
                updateAppWidgetState(app, id) { prefs -> writeSnapshot(prefs, snap) }
                widget.update(app, id)
            }
        }
        if (!anyPlaced) {
            musicWidgets.forEach { it.updateAll(app) }
        }
        NowWidget().updateAll(app)
        MusicTicker.schedule(
            app,
            keepAlive = snap.track != null || snap.device != null,
            burst = snap.track != null,
        )
    }

    /** Extra pushes after skip — album art often arrives after the title. */
    fun burstRefresh(context: Context) {
        val app = context.applicationContext
        scope.launch {
            listOf(90L, 180L, 320L, 520L, 800L, 1_200L).forEach { wait ->
                delay(wait)
                pushNow(app, force = true)
            }
        }
    }

    suspend fun pushOptimistic(
        context: Context,
        track: MusicNowPlaying,
        isPlaying: Boolean = track.isPlaying,
    ) {
        val app = context.applicationContext
        val adjusted = track.copy(isPlaying = isPlaying, updatedAtEpochMs = System.currentTimeMillis())
        val snap = Snapshot(
            mode = if (isPlaying) "playing" else "paused",
            track = adjusted,
            device = AudioDeviceReader.connectedHeadset(app),
        )
        lastFingerprint = null
        persistRepo(app, snap)
        val manager = GlanceAppWidgetManager(app)
        for (widget in musicWidgets) {
            for (id in glanceIds(manager, widget)) {
                updateAppWidgetState(app, id) { prefs -> writeSnapshot(prefs, snap) }
                widget.update(app, id)
            }
        }
        NowWidget().updateAll(app)
    }

    private suspend fun glanceIds(manager: GlanceAppWidgetManager, widget: GlanceAppWidget) =
        try {
            when (widget) {
                is MusicCardWidget -> manager.getGlanceIds(MusicCardWidget::class.java)
                is MusicHeroWidget -> manager.getGlanceIds(MusicHeroWidget::class.java)
                is MusicPosterWidget -> manager.getGlanceIds(MusicPosterWidget::class.java)
                is MusicRichWidget -> manager.getGlanceIds(MusicRichWidget::class.java)
                else -> emptyList()
            }
        } catch (_: Exception) {
            emptyList()
        }

    private data class Snapshot(
        val mode: String,
        val track: MusicNowPlaying?,
        val device: ConnectedAudioDevice?,
    ) {
        val fingerprint: String
            get() = listOf(
                mode,
                track?.title.orEmpty(),
                track?.artist.orEmpty(),
                track?.isPlaying?.toString().orEmpty(),
                track?.artUri.orEmpty(),
                track?.artHash.orEmpty(),
                if (track?.isPlaying == true) (System.currentTimeMillis() / 1800L).toString() else "still",
                device?.name.orEmpty(),
                device?.batteryPercent?.toString().orEmpty(),
            ).joinToString("|")
    }

    private fun capture(app: Context): Snapshot {
        val track = MusicSessionReader.readActive(app)
        val device = AudioDeviceReader.connectedHeadset(app)
        val mode = when {
            track != null && track.isPlaying -> "playing"
            track != null -> "paused"
            else -> "bare"
        }
        return Snapshot(mode, track, device)
    }

    private suspend fun persistRepo(app: Context, snap: Snapshot) {
        val repo = MusicRepository(app)
        when {
            snap.track != null -> repo.save(snap.track)
            else -> {
                repo.clear()
                if (snap.device == null) MusicArtStore.clear(app)
            }
        }
    }

    private fun ensureArt(app: Context, track: MusicNowPlaying?) {
        if (track == null) return
        if (MusicArtStore.load(app) != null) return
        // Last resort only — never overwrite a real thumbnail with the app icon.
        val pkg = track.packageName.ifBlank { return }
        MusicArtLoader.appIcon(app, pkg)?.let { MusicArtStore.save(app, it) }
    }

    private fun writeSnapshot(prefs: MutablePreferences, snap: Snapshot) {
        prefs[modeKey] = snap.mode
        prefs[revisionKey] = (prefs[revisionKey] ?: 0) + 1
        prefs[updatedKey] = System.currentTimeMillis()
        val track = snap.track
        if (track != null) {
            prefs[titleKey] = track.title
            prefs[artistKey] = track.artist
            prefs[appKey] = track.appLabel
            prefs[playingKey] = track.isPlaying
            prefs[packageKey] = track.packageName
            prefs[artHashKey] = track.artHash
        } else {
            prefs.remove(titleKey)
            prefs.remove(artistKey)
            prefs.remove(appKey)
            prefs.remove(playingKey)
            prefs.remove(packageKey)
            prefs.remove(artHashKey)
        }
        writeDevice(prefs, snap.device)
    }

    private fun writeDevice(prefs: MutablePreferences, device: ConnectedAudioDevice?) {
        if (device == null) {
            prefs.remove(deviceNameKey)
            prefs.remove(deviceDetailKey)
            prefs.remove(deviceBatteryKey)
            return
        }
        prefs[deviceNameKey] = device.name
        prefs[deviceDetailKey] = device.detailLine()
        val batt = device.batteryPercent
        if (batt != null && batt in 0..100) {
            prefs[deviceBatteryKey] = batt
        } else {
            prefs.remove(deviceBatteryKey)
        }
    }
}

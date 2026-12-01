package app.nimbule.data

import android.content.Context
import android.os.SystemClock
import app.nimbule.M1Trace
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import android.graphics.Bitmap
import app.nimbule.widgets.MusicCardWidget
import app.nimbule.widgets.MusicHeroWidget
import app.nimbule.widgets.MusicPosterWidget
import app.nimbule.widgets.MusicRichWidget
import app.nimbule.widgets.MusicTicker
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
    val mediaIdKey = stringPreferencesKey("music_media_id")
    val artHashKey = stringPreferencesKey("music_art_hash")
    val artIdentityKey = stringPreferencesKey("music_art_identity")
    val artFallbackIdentityKey = stringPreferencesKey("music_art_fallback_identity")
    val revisionKey = intPreferencesKey("music_revision")

    private val musicWidgets: List<GlanceAppWidget> = listOf(
        MusicCardWidget(),
        MusicHeroWidget(),
        MusicPosterWidget(),
        MusicRichWidget(),
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private val publicationGate = MusicPublicationGate()
    private var debounceJob: Job? = null
    private var preparedSnapshot: PreparedSnapshot? = null
    private data class PreparedSnapshot(
        val generation: Long,
        val capturedAtElapsedMs: Long,
        val snapshot: Snapshot,
    )

    fun request(context: Context, force: Boolean = false, immediate: Boolean = false) {
        val app = context.applicationContext
        val generation = publicationGate.begin()
        debounceJob?.cancel()
        debounceJob = scope.launch {
            if (!immediate) delay(50)
            pushNow(app, force = force, generation = generation)
        }
    }

    /** Read session and write Glance state for one id — safe to call from provideGlance (no update()). */
    suspend fun writeStateFor(context: Context, glanceId: GlanceId) {
        val app = context.applicationContext
        mutex.withLock {
            val generation = publicationGate.current()
            val snap = cachedSnapshot(generation)
                ?: prepareForWidgetInitialization(app, generation)
                ?: return@withLock
            if (!publicationGate.isCurrent(generation)) return@withLock
            if (publicationGate.shouldPublish(generation, snap.fingerprint, force = false)) {
                publicationGate.markDirty(generation)
            }
            updateAppWidgetState(app, glanceId) { prefs ->
                writeSnapshot(prefs, snap)
            }
        }
    }

    suspend fun pushNow(context: Context, force: Boolean = false) =
        pushNow(context, force, publicationGate.begin())

    private suspend fun pushNow(context: Context, force: Boolean, generation: Long) =
        M1Trace.asyncSpan("MusicPublisher.pushNow") {
        mutex.withLock {
            if (!publicationGate.isCurrent(generation)) return@withLock
            val app = context.applicationContext
            if (!MusicTicker.hasAnyMusicWidget(app)) {
                MusicTicker.schedule(app, keepAlive = false)
                return@withLock
            }
            val captured = capture(app)
            if (!publicationGate.isCurrent(generation)) return@withLock
            val fingerprint = captured.fingerprint
            if (!publicationGate.shouldPublish(generation, fingerprint, force)) {
                rememberSnapshot(generation, captured.copy(artwork = null))
                MusicTicker.schedule(app, keepAlive = captured.track != null)
                return@withLock
            }
            if (!publicationGate.markDirty(generation)) return@withLock
            val snap = publicationGate.runIfCurrent(generation) {
                prepareSnapshot(app, captured)
            } ?: return@withLock
            persistRepo(app, snap)
            if (!publicationGate.isCurrent(generation)) return@withLock
            rememberSnapshot(generation, snap)

            val manager = GlanceAppWidgetManager(app)
            var anyPlaced = false
            for (widget in musicWidgets) {
                if (!publicationGate.isCurrent(generation)) return@withLock
                val ids = glanceIds(manager, widget)
                if (ids.isNotEmpty()) anyPlaced = true
                for (id in ids) {
                    if (!publicationGate.isCurrent(generation)) return@withLock
                    M1Trace.asyncSpan("MusicPublisher.update.${widget.javaClass.simpleName}") {
                        updateAppWidgetState(app, id) { prefs -> writeSnapshot(prefs, snap) }
                        widget.update(app, id)
                    }
                }
            }
            if (!publicationGate.isCurrent(generation)) return@withLock
            if (!publicationGate.complete(generation, fingerprint)) return@withLock
            rememberSnapshot(generation, snap)
            MusicTicker.schedule(
                app,
                keepAlive = anyPlaced && snap.track != null,
            )
        }
        }

    /** Extra pushes after skip — album art often arrives after the title. */
    fun burstRefresh(context: Context) {
        val app = context.applicationContext
        scope.launch {
            delay(700L)
            pushNow(app)
        }
    }

    suspend fun pushOptimistic(
        context: Context,
        track: MusicNowPlaying,
        isPlaying: Boolean = track.isPlaying,
    ) {
        val app = context.applicationContext
        val generation = publicationGate.begin()
        val adjusted = track.copy(isPlaying = isPlaying, updatedAtEpochMs = System.currentTimeMillis())
        pushOptimisticSnapshot(
            app,
            adjusted,
            M1Trace.section("MusicPublisher.audioDeviceRead") {
                AudioDeviceReader.connectedHeadset(app)
            },
            generation,
        )
    }

    /** Benchmark-only deterministic track path; it never reads active media or Bluetooth state. */
    internal suspend fun pushSyntheticForBenchmark(
        context: Context,
        track: MusicNowPlaying,
    ) {
        val app = context.applicationContext
        check(app.packageName == "app.nimbule.m0bench") {
            "Synthetic music updates are restricted to the isolated benchmark package"
        }
        val generation = publicationGate.begin()
        val adjusted = track.copy(updatedAtEpochMs = System.currentTimeMillis())
        pushOptimisticSnapshot(app, adjusted, device = null, generation = generation)
    }

    private suspend fun pushOptimisticSnapshot(
        app: Context,
        adjusted: MusicNowPlaying,
        device: ConnectedAudioDevice?,
        generation: Long,
    ) = M1Trace.asyncSpan("MusicPublisher.pushOptimistic") {
        mutex.withLock {
            if (!publicationGate.isCurrent(generation)) return@withLock
            val snap = Snapshot(
                mode = if (adjusted.isPlaying) "playing" else "paused",
                track = adjusted,
                device = device,
            )
            if (!publicationGate.markDirty(generation)) return@withLock
            persistRepo(app, snap)
            if (!publicationGate.isCurrent(generation)) return@withLock
            rememberSnapshot(generation, snap)
            val manager = GlanceAppWidgetManager(app)
            for (widget in musicWidgets) {
                if (!publicationGate.isCurrent(generation)) return@withLock
                for (id in glanceIds(manager, widget)) {
                    if (!publicationGate.isCurrent(generation)) return@withLock
                    M1Trace.asyncSpan("MusicPublisher.optimisticUpdate.${widget.javaClass.simpleName}") {
                        updateAppWidgetState(app, id) { prefs -> writeSnapshot(prefs, snap) }
                        widget.update(app, id)
                    }
                }
            }
            if (publicationGate.complete(generation, null, rememberFingerprint = false)) {
                rememberSnapshot(generation, snap)
            }
        }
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
        val artwork: Bitmap? = null,
    ) {
        val fingerprint: String
            get() = listOf(
                mode,
                track?.title.orEmpty(),
                track?.artist.orEmpty(),
                track?.packageName.orEmpty(),
                track?.mediaId.orEmpty(),
                track?.isPlaying?.toString().orEmpty(),
                track?.artUri.orEmpty(),
                track?.artHash.orEmpty(),
                device?.name.orEmpty(),
                device?.batteryPercent?.toString().orEmpty(),
            ).joinToString("|")
    }

    private fun capture(app: Context): Snapshot {
        val media = MusicSessionReader.readActiveSnapshot(app)
        val track = media?.track
        val device = AudioDeviceReader.connectedHeadset(app)
        val mode = when {
            track != null && track.isPlaying -> "playing"
            track != null -> "paused"
            else -> "bare"
        }
        return Snapshot(mode, track, device, media?.artwork)
    }

    private fun prepareSnapshot(app: Context, captured: Snapshot): Snapshot {
        val track = captured.track
        if (track == null) return captured.copy(artwork = null)
        val artwork = captured.artwork
        if (artwork != null) {
            val hash = MusicArtStore.save(
                app,
                artwork,
                identity = MusicArtIdentity.forTrack(track),
                fallbackIdentity = MusicArtIdentity.forNotification(
                    track.packageName,
                    track.title,
                    track.artist,
                ),
            )
            return captured.copy(track = track.copy(artHash = hash), artwork = null)
        }
        ensureArt(app, track)
        return captured.copy(artwork = null)
    }

    private fun cachedSnapshot(generation: Long): Snapshot? {
        val cached = preparedSnapshot ?: return null
        return cached.snapshot.takeIf {
            cached.generation == generation &&
                SystemClock.elapsedRealtime() - cached.capturedAtElapsedMs <= SNAPSHOT_REUSE_WINDOW_MS
        }
    }

    private suspend fun prepareForWidgetInitialization(app: Context, generation: Long): Snapshot? {
        val captured = capture(app)
        if (!publicationGate.isCurrent(generation)) return null
        val prepared = publicationGate.runIfCurrent(generation) {
            prepareSnapshot(app, captured)
        } ?: return null
        persistRepo(app, prepared)
        if (!publicationGate.isCurrent(generation)) return null
        rememberSnapshot(generation, prepared)
        MusicTicker.schedule(app, keepAlive = prepared.track != null)
        return prepared
    }

    private fun rememberSnapshot(generation: Long, snapshot: Snapshot) {
        preparedSnapshot = PreparedSnapshot(
            generation = generation,
            capturedAtElapsedMs = SystemClock.elapsedRealtime(),
            snapshot = snapshot.copy(artwork = null),
        )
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
        if (MusicArtStore.load(app, MusicArtIdentity.acceptableFor(track)) != null) return
        // Last resort only — never overwrite a real thumbnail with the app icon.
        val pkg = track.packageName.ifBlank { return }
        MusicArtLoader.appIcon(app, pkg)?.let {
            MusicArtStore.save(
                app,
                it,
                identity = MusicArtIdentity.forTrack(track),
                fallbackIdentity = MusicArtIdentity.forNotification(
                    track.packageName,
                    track.title,
                    track.artist,
                ),
            )
        }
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
            prefs[mediaIdKey] = track.mediaId
            prefs[artHashKey] = track.artHash
            prefs[artIdentityKey] = MusicArtIdentity.forTrack(track)
            prefs[artFallbackIdentityKey] = MusicArtIdentity.forNotification(
                track.packageName,
                track.title,
                track.artist,
            )
        } else {
            prefs.remove(titleKey)
            prefs.remove(artistKey)
            prefs.remove(appKey)
            prefs.remove(playingKey)
            prefs.remove(packageKey)
            prefs.remove(mediaIdKey)
            prefs.remove(artHashKey)
            prefs.remove(artIdentityKey)
            prefs.remove(artFallbackIdentityKey)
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

    private const val SNAPSHOT_REUSE_WINDOW_MS = 5_000L
}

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
import app.nimbule.widgets.MusicRichWidget
import app.nimbule.widgets.MusicTicker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

    private val musicWidgets: List<GlanceAppWidget> = listOf(MusicRichWidget())

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    /** Serializes only artwork manifest mutations; image loading never holds the state publisher lock. */
    private val artworkMutex = Mutex()
    private val publicationGate = MusicPublicationGate()
    private val requestLock = Any()
    private var debounceJob: Job? = null
    private var artworkJob: Job? = null
    private var preparedSnapshot: PreparedSnapshot? = null
    private data class PreparedSnapshot(
        val generation: Long,
        val capturedAtElapsedMs: Long,
        val snapshot: Snapshot,
    )
    private data class SnapshotPreparation(
        val snapshot: Snapshot,
        val artwork: MusicArtStore.PreparedArt?,
    )

    fun request(context: Context, force: Boolean = false, immediate: Boolean = false) {
        val app = context.applicationContext
        synchronized(requestLock) {
            val generation = publicationGate.begin(force)
            debounceJob?.cancel()
            debounceJob = scope.launch {
                if (!immediate) delay(50)
                pushNow(app, force = force, generation = generation)
            }
        }
    }

    /** Reserve ordering at notification arrival, before artwork extraction runs asynchronously. */
    fun reserveNotificationUpdate(): Long = synchronized(requestLock) {
        publicationGate.begin().also {
            debounceJob?.cancel()
            debounceJob = null
        }
    }

    /** Store notification artwork only when it still describes the active MediaSession track. */
    suspend fun saveNotificationArtworkIfCurrent(
        context: Context,
        packageName: String,
        title: String,
        artist: String,
        artwork: Bitmap,
        generation: Long,
    ): Boolean {
        val app = context.applicationContext
        if (!publicationGate.isCurrent(generation)) return false
        val activeTrack = MusicSessionReader.readActive(app) ?: return false
        val notificationIdentity = MusicArtIdentity.forNotification(packageName, title, artist)
        if (MusicArtIdentity.forNotification(
                activeTrack.packageName,
                activeTrack.title,
                activeTrack.artist,
        ) != notificationIdentity
        ) return false
        val exactIdentity = MusicArtIdentity.forTrack(activeTrack)
        val prepared = withContext(Dispatchers.IO) {
            MusicArtStore.prepare(
                app,
                artwork,
                identity = notificationIdentity,
                fallbackIdentity = null,
            )
        }
        val committed = artworkMutex.withLock {
            publicationGate.runIfCurrent(generation) {
                if (MusicArtStore.hasPrimaryArtForIdentity(app, exactIdentity) ||
                    MusicArtStore.hasPrimaryArtForIdentity(app, notificationIdentity)
                ) {
                    false
                } else {
                    MusicArtStore.commit(app, prepared)
                    true
                }
            }
        } ?: false
        if (!committed) MusicArtStore.discard(app, prepared)
        return committed
    }

    /** Read session and write Glance state for one id — safe to call from provideGlance (no update()). */
    suspend fun writeStateFor(context: Context, glanceId: GlanceId) {
        val app = context.applicationContext
        var snapshotForArtwork: Snapshot? = null
        var generationForArtwork = 0L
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
            snapshotForArtwork = snap
            generationForArtwork = generation
        }
        snapshotForArtwork?.let { scheduleArtworkEnrichment(app, it.track, generationForArtwork) }
    }

    suspend fun pushNow(context: Context, force: Boolean = false) =
        pushNow(context, force, publicationGate.begin(force))

    private suspend fun pushNow(context: Context, force: Boolean, generation: Long) =
        M1Trace.asyncSpan("MusicPublisher.pushNow") {
        val app = context.applicationContext
        if (!publicationGate.isCurrent(generation)) return@asyncSpan
        if (!MusicTicker.hasAnyMusicWidget(app)) {
            MusicTicker.schedule(app, keepAlive = false)
            return@asyncSpan
        }

        // Capture only playback/metadata state on the fast lane. URI art, decoding, hashing and
        // encoding run in scheduleArtworkEnrichment after this snapshot is visible to the widget.
        val captured = captureFast(app)
        if (!publicationGate.isCurrent(generation)) return@asyncSpan
        val fingerprint = captured.fingerprint
        val shouldPublish = mutex.withLock {
            if (!publicationGate.isCurrent(generation)) return@withLock false
            if (!publicationGate.shouldPublish(generation, fingerprint, force)) {
                rememberSnapshot(generation, captured)
                MusicTicker.schedule(app, keepAlive = captured.track != null)
                return@withLock false
            }
            if (!publicationGate.markDirty(generation)) return@withLock false
            persistRepo(app, captured)
            if (!publicationGate.isCurrent(generation)) return@withLock false
            if (!clearArtIfEmpty(app, captured, generation)) return@withLock false
            rememberSnapshot(generation, captured)

            val manager = GlanceAppWidgetManager(app)
            var anyPlaced = false
            for (widget in musicWidgets) {
                if (!publicationGate.isCurrent(generation)) return@withLock false
                val ids = glanceIds(manager, widget)
                if (ids.isNotEmpty()) anyPlaced = true
                for (id in ids) {
                    if (!publicationGate.isCurrent(generation)) return@withLock false
                    M1Trace.asyncSpan("MusicPublisher.update.${widget.javaClass.simpleName}") {
                        updateAppWidgetState(app, id) { prefs -> writeSnapshot(prefs, captured) }
                        widget.update(app, id)
                    }
                }
            }
            if (!publicationGate.isCurrent(generation)) return@withLock false
            if (!publicationGate.complete(generation, fingerprint)) return@withLock false
            rememberSnapshot(generation, captured)
            MusicTicker.schedule(app, keepAlive = anyPlaced && captured.track != null)
            true
        }
        // Even if the visible metadata was unchanged, retry missing artwork when a new source
        // event arrives. This job cannot hold the publisher mutex or block later metadata.
        if (captured.track != null && publicationGate.isCurrent(generation)) {
            scheduleArtworkEnrichment(app, captured.track, generation)
        }
        if (!shouldPublish) return@asyncSpan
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
        when (widget) {
            is MusicRichWidget -> manager.getGlanceIds(MusicRichWidget::class.java)
            else -> emptyList()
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

    private fun captureFast(app: Context): Snapshot {
        val media = MusicSessionReader.readActiveSnapshot(app, includeArtwork = false)
        val rawTrack = media?.track
        val track = rawTrack?.copy(artHash = MusicArtStore.hashForTrack(app, rawTrack).orEmpty())
        val device = AudioDeviceReader.connectedHeadset(app)
        val mode = when {
            track != null && track.isPlaying -> "playing"
            track != null -> "paused"
            else -> "bare"
        }
        return Snapshot(mode, track, device)
    }

    private fun scheduleArtworkEnrichment(app: Context, track: MusicNowPlaying?, generation: Long) {
        track ?: return
        if (!publicationGate.isCurrent(generation) || MusicArtStore.hasArtworkForTrack(app, track)) return
        synchronized(requestLock) {
            artworkJob?.cancel()
            artworkJob = scope.launch(Dispatchers.IO) {
                artworkMutex.withLock {
                    if (!publicationGate.isCurrent(generation)) return@withLock
                    val active = MusicSessionReader.readActiveSnapshot(app, includeArtwork = true)
                        ?: return@withLock
                    if (MusicArtIdentity.forTrack(active.track) != MusicArtIdentity.forTrack(track)) {
                        return@withLock
                    }
                    val bitmap = active.artwork ?: MusicArtLoader.appIcon(app, track.packageName)
                        ?: return@withLock
                    val prepared = withContext(Dispatchers.Default) {
                        MusicArtStore.prepare(
                            app,
                            bitmap,
                            identity = MusicArtIdentity.forTrack(track),
                            fallbackIdentity = MusicArtIdentity.forNotification(
                                track.packageName,
                                track.title,
                                track.artist,
                            ),
                            knownFingerprint = active.track.artHash.takeIf(String::isNotBlank),
                        )
                    }
                    val currentTrack = MusicSessionReader.readActive(app)
                    val stillSameTrack = currentTrack != null &&
                        MusicArtIdentity.forTrack(currentTrack) == MusicArtIdentity.forTrack(track)
                    val committed = if (stillSameTrack) {
                        publicationGate.runIfCurrent(generation) {
                            MusicArtStore.commit(app, prepared)
                            true
                        } ?: false
                    } else {
                        false
                    }
                    if (committed) {
                        // Re-read the lightweight snapshot so the artwork hash becomes part of
                        // the widget fingerprint and triggers one redraw with the new asset.
                        request(app, force = true, immediate = true)
                    } else {
                        MusicArtStore.discard(app, prepared)
                    }
                }
            }
        }
    }

    private fun prepareSnapshot(app: Context, captured: Snapshot): SnapshotPreparation {
        val track = captured.track
        if (track == null) return SnapshotPreparation(captured.copy(artwork = null), null)
        val artwork = captured.artwork
        if (artwork != null) {
            val identity = MusicArtIdentity.forTrack(track)
            val fallbackIdentity = MusicArtIdentity.forNotification(
                track.packageName,
                track.title,
                track.artist,
            )
            val prepared = MusicArtStore.prepare(
                app,
                artwork,
                identity = identity,
                fallbackIdentity = fallbackIdentity,
                knownFingerprint = track.artHash,
            )
            return SnapshotPreparation(
                captured.copy(track = track.copy(artHash = prepared.hash), artwork = null),
                prepared,
            )
        }
        val prepared = prepareFallbackArt(app, track)
        val updatedTrack = if (prepared == null) track else track.copy(artHash = prepared.hash)
        return SnapshotPreparation(captured.copy(track = updatedTrack, artwork = null), prepared)
    }

    private fun cachedSnapshot(generation: Long): Snapshot? {
        val cached = preparedSnapshot ?: return null
        return cached.snapshot.takeIf {
            cached.generation == generation &&
                SystemClock.elapsedRealtime() - cached.capturedAtElapsedMs <= SNAPSHOT_REUSE_WINDOW_MS
        }
    }

    private suspend fun prepareForWidgetInitialization(app: Context, generation: Long): Snapshot? {
        val captured = captureFast(app)
        if (!publicationGate.isCurrent(generation)) return null
        persistRepo(app, captured)
        if (!publicationGate.isCurrent(generation)) return null
        if (!clearArtIfEmpty(app, captured, generation)) return null
        rememberSnapshot(generation, captured)
        MusicTicker.schedule(app, keepAlive = captured.track != null)
        return captured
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
            else -> repo.clear()
        }
    }

    private fun prepareFallbackArt(app: Context, track: MusicNowPlaying): MusicArtStore.PreparedArt? {
        if (MusicArtStore.loadForTrack(app, track) != null) return null
        // Last resort only — never overwrite a real thumbnail with the app icon.
        val pkg = track.packageName.ifBlank { return null }
        val bitmap = MusicArtLoader.appIcon(app, pkg) ?: return null
        return MusicArtStore.prepare(
            app,
            bitmap,
            identity = MusicArtIdentity.forTrack(track),
            fallbackIdentity = MusicArtIdentity.forNotification(track.packageName, track.title, track.artist),
        )
    }

    private fun clearArtIfEmpty(app: Context, snap: Snapshot, generation: Long): Boolean {
        if (snap.track != null || snap.device != null) return publicationGate.isCurrent(generation)
        return publicationGate.runIfCurrent(generation) {
            MusicArtStore.clear(app)
            true
        } ?: false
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

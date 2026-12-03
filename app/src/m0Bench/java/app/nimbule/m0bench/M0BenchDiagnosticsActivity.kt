package app.nimbule.m0bench

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.ContentUris
import android.provider.MediaStore
import android.os.Bundle
import android.os.Debug
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.util.Log
import android.widget.TextView
import app.nimbule.M1Trace
import app.nimbule.data.BusPlace
import app.nimbule.data.BusPlaces
import app.nimbule.data.LatestPhoto
import app.nimbule.data.LatestPhotoReader
import app.nimbule.data.MusicNowPlaying
import app.nimbule.data.MusicPublisher
import app.nimbule.data.MusicArtLoader
import app.nimbule.data.MusicSessionReader
import app.nimbule.widgets.BusLineCycleReceiver
import app.nimbule.widgets.BusLineFastPush
import app.nimbule.widgets.BusLineReceiver
import app.nimbule.widgets.BusLineRenderer
import app.nimbule.widgets.GlanceCapsuleWidget
import app.nimbule.widgets.MusicCardWidget
import app.nimbule.widgets.MusicHeroWidget
import app.nimbule.widgets.MusicPosterWidget
import app.nimbule.widgets.MusicRichWidget
import app.nimbule.widgets.NowWidget
import app.nimbule.widgets.PolaroidFastPush
import app.nimbule.widgets.PolaroidRenderer
import app.nimbule.widgets.ScallopClockFastPush
import app.nimbule.widgets.WeatherBubbleWidget
import app.nimbule.widgets.WidgetRefresh
import app.nimbule.widgets.WidgetRefreshReason
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/** Shell-invoked, isolated M1 workload runner. It never reads personal media. */
class M0BenchDiagnosticsActivity : Activity() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var report: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        report = TextView(this)
        report.text = "Running isolated M1 workload…"
        setContentView(report)
        M1Trace.initialize(this)
        when (intent.getStringExtra(EXTRA_ACTION)) {
            ACTION_FIXTURE_ON -> finishWith("synthetic-photo-fixture=enabled") {
                M1Trace.enableSyntheticPhotoFixture(this, true)
            }
            ACTION_FIXTURE_OFF -> finishWith("synthetic-photo-fixture=disabled") {
                M1Trace.enableSyntheticPhotoFixture(this, false)
            }
            ACTION_BUS_CYCLE -> runBusCycle(intent.getIntExtra(EXTRA_ITERATIONS, 20).coerceIn(1, 200))
            ACTION_POLAROID_SHUFFLE -> runPolaroidShuffle(intent.getIntExtra(EXTRA_ITERATIONS, 30).coerceIn(1, 100))
            ACTION_BUS_RENDER -> runBusRender(intent.getIntExtra(EXTRA_ITERATIONS, 100).coerceIn(1, 500))
            ACTION_MEMORY -> runMemory(intent.getIntExtra(EXTRA_ITERATIONS, 100).coerceIn(1, 500))
            ACTION_MUSIC_SYNTHETIC -> runSyntheticMusic(intent.getIntExtra(EXTRA_ITERATIONS, 20).coerceIn(1, 100))
            ACTION_MUSIC_SESSION_SYNTHETIC -> runSyntheticMediaSession()
            ACTION_MUSIC_ART_DECODE -> runMusicArtDecode(
                intent.getIntExtra(EXTRA_ITERATIONS, 5).coerceIn(1, 10),
                intent.getStringExtra(EXTRA_FIXTURE),
            )
            ACTION_UPDATE_ALL -> runProviderUpdates(intent.getIntExtra(EXTRA_ITERATIONS, 20).coerceIn(1, 100))
            ACTION_UPDATE_PROVIDER -> runIsolatedProviderUpdates(
                intent.getStringExtra(EXTRA_PROVIDER).orEmpty(),
                intent.getIntExtra(EXTRA_ITERATIONS, 20).coerceIn(1, 100),
            )
            ACTION_WIDGET_MEMORY -> runWidgetUpdateMemory(
                intent.getIntExtra(EXTRA_ITERATIONS, 100).coerceIn(1, 100),
                intent.getStringExtra(EXTRA_PROVIDER) ?: "bus",
                intent.getStringExtra(EXTRA_RUN_ID) ?: SystemClock.elapsedRealtimeNanos().toString(),
            )
            ACTION_EMPTY_GALLERY_CHECK -> runEmptyGalleryCheck()
            ACTION_PHOTO_DECODE -> runPhotoDecode(
                intent.getIntExtra(EXTRA_ITERATIONS, 5).coerceIn(1, 20),
                intent.getStringExtra(EXTRA_FIXTURE),
                useThumbnailCache = false,
            )
            ACTION_PHOTO_CACHE -> runPhotoDecode(
                intent.getIntExtra(EXTRA_ITERATIONS, 10).coerceIn(2, 20),
                intent.getStringExtra(EXTRA_FIXTURE),
                useThumbnailCache = true,
            )
            ACTION_MEDIA_STORE_PHOTO -> runMediaStorePhotoValidation()
            ACTION_MEDIA_STORE_SHUFFLE -> runMediaStoreShuffle(
                intent.getIntExtra(EXTRA_ITERATIONS, 3).coerceIn(1, 10),
            )
            ACTION_MEDIA_STORE_RESTORE -> runMediaStoreRestore()
            ACTION_MEDIA_STORE_FIXTURE_MODE -> {
                val enabled = intent.getBooleanExtra(EXTRA_ENABLED, false)
                M1Trace.enableMediaStorePhotoFixture(this, enabled)
                finishWith("media-store-fixture-only=${enabled}")
            }
            ACTION_PHOTO_STATE -> finishWith(JSONObject()
                .put("scenario", "benchmark-photo-state")
                .put("displayedIdentity", LatestPhotoReader.lastDisplayedIdentity(this)?.let {
                    JSONObject().put("volume", it.volumeName).put("id", it.id)
                })
                .put("mediaStoreFixtureOnly", M1Trace.usesMediaStorePhotoFixture(this)))
            ACTION_REFRESH_BURST -> runRefreshBurst(intent.getIntExtra(EXTRA_ITERATIONS, 20).coerceIn(1, 100))
            else -> finishWith("unknown action; use fixture-on, fixture-off, bus-cycle, polaroid-shuffle, bus-render, memory, music-synthetic, update-all, update-provider, widget-memory, empty-gallery-check, photo-decode, photo-cache, media-store-photo, media-store-shuffle, media-store-restore, media-store-fixture-mode, photo-state, refresh-burst")
        }
    }

    private fun runBusCycle(iterations: Int) {
        val samples = ArrayList<Long>(iterations)
        fun next() {
            if (samples.size == iterations) {
                finishWith(result(
                    "bus-cycle-ordered-broadcast",
                    samples,
                    "Direct app-originated ordered broadcast result elapsed realtime; not launcher-tap or visible-update latency.",
                ))
                return
            }
            val startNs = SystemClock.elapsedRealtimeNanos()
            val request = Intent(this, BusLineCycleReceiver::class.java)
                .setAction(BusLineReceiver.ACTION_CYCLE)
            sendOrderedBroadcast(request, null, object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    samples += SystemClock.elapsedRealtimeNanos() - startNs
                    next()
                }
            }, mainHandler, 0, null, null)
        }
        next()
    }

    private fun runRefreshBurst(iterations: Int) {
        val intervalMs = intent.getLongExtra(EXTRA_INTERVAL_MS, 0L).coerceIn(0L, 5_000L)
        M1Trace.enableSyntheticPhotoFixture(this, true)
        ioScope.launch {
            repeat(iterations) { index ->
                M1Trace.section("refreshBurst.submitEquivalentPair") {
                    WidgetRefresh.request(this@M0BenchDiagnosticsActivity, WidgetRefreshReason.WALLPAPER_APPLIED)
                    WidgetRefresh.request(this@M0BenchDiagnosticsActivity, WidgetRefreshReason.WALLPAPER_COLORS_CHANGED)
                }
                if (intervalMs > 0L && index < iterations - 1) kotlinx.coroutines.delay(intervalMs)
            }
            kotlinx.coroutines.delay(6_000L)
            mainHandler.post {
                finishWith(
                    JSONObject()
                        .put("scenario", "simulated-wallpaper-refresh-burst")
                        .put("simulatedEvents", iterations * 2)
                        .put("iterations", iterations)
                        .put("intervalMs", intervalMs)
                        .put("waitedMs", 6_000)
                        .put("note", "No wallpaper was changed. Synthetic Polaroid fixture was enabled; inspect request and target trace spans for coalescing and executed targets."),
                    beforeFinish = { M1Trace.enableSyntheticPhotoFixture(this@M0BenchDiagnosticsActivity, false) },
                )
            }
        }
    }

    private fun runPolaroidShuffle(iterations: Int) {
        M1Trace.enableSyntheticPhotoFixture(this, true)
        val samples = ArrayList<Long>(iterations)
        val outcomes = JSONArray()
        fun next() {
            if (samples.size == iterations) {
                M1Trace.enableSyntheticPhotoFixture(this, false)
                finishWith(result(
                    "polaroid-synthetic-shuffle-direct",
                    samples,
                    "Direct app-call elapsed realtime through renderer and RemoteViews update request callback; not launcher-tap or visible-update latency.",
                ).put("terminalOutcomes", outcomes))
                return
            }
            val startNs = SystemClock.elapsedRealtimeNanos()
            PolaroidFastPush.show(this, shuffle = true, onComplete = {
                samples += SystemClock.elapsedRealtimeNanos() - startNs
                mainHandler.post(::next)
            }, onOutcome = { outcomes.put(it.name) })
        }
        next()
    }

    private fun runEmptyGalleryCheck() {
        M1Trace.enableSyntheticPhotoFixture(this, false)
        M1Trace.enableEmptyPhotoFixture(this, true)
        ioScope.launch {
            val done = kotlinx.coroutines.CompletableDeferred<PolaroidFastPush.Outcome>()
            try {
                PolaroidFastPush.show(
                    this@M0BenchDiagnosticsActivity,
                    shuffle = false,
                    onOutcome = { done.complete(it) },
                )
                val outcome = done.await()
                mainHandler.post {
                    M1Trace.enableEmptyPhotoFixture(this@M0BenchDiagnosticsActivity, false)
                    finishWith(JSONObject()
                        .put("scenario", "isolated-empty-gallery-placeholder")
                        .put("outcome", outcome.name)
                        .put("placeholderPublished", outcome == PolaroidFastPush.Outcome.PUBLISHED_EMPTY_PLACEHOLDER)
                        .put("personalMediaAccessed", false))
                }
            } catch (error: Exception) {
                M1Trace.enableEmptyPhotoFixture(this@M0BenchDiagnosticsActivity, false)
                mainHandler.post { finishWith("empty gallery check failed: ${error.message}") }
            }
        }
    }

    private fun runPhotoDecode(iterations: Int, fixtureFilter: String?, useThumbnailCache: Boolean) {
        ioScope.launch {
            val fixtures = JSONArray()
            try {
                LatestPhotoReader.clearThumbnailCache()
                LatestPhotoReader.resetThumbnailCacheStats()
                val requestedFixtures = fixtureFilter?.let { listOf(it) }
                    ?: M0BenchSyntheticPhotoProvider.fixtureIds()
                require(requestedFixtures.all { it in M0BenchSyntheticPhotoProvider.fixtureIds() }) {
                    "Unknown synthetic fixture: $fixtureFilter"
                }
                for (fixtureId in requestedFixtures) {
                    val metadata = M0BenchSyntheticPhotoProvider.metadata(fixtureId)
                    val fixtureFile = File(requireNotNull(getExternalFilesDir("m1-fixtures")), metadata.fileName)
                    check(fixtureFile.isFile) { "Missing fixture file ${metadata.fileName}" }
                    val uri = M0BenchSyntheticPhotoProvider.uri(this@M0BenchDiagnosticsActivity, fixtureId)
                    val cacheStart = LatestPhotoReader.thumbnailCacheStats()
                    val photo = LatestPhoto(
                        id = fixtureId.hashCode().toLong(),
                        takenEpochMs = 1L,
                        generationModified = 1L,
                        modifiedAtEpochSec = 1L,
                        volumeName = "m0bench-synthetic",
                        mediaStoreVersion = "fixture-v1",
                    )
                    val samples = JSONArray()
                    val cacheDecodeSamples = JSONArray()
                    repeat(iterations) { index ->
                        val nativeBefore = Debug.getNativeHeapAllocatedSize()
                        val decodeStarted = SystemClock.elapsedRealtimeNanos()
                        val decoded = requireNotNull(
                            LatestPhotoReader.thumbnail(
                                this@M0BenchDiagnosticsActivity,
                                uri,
                                512,
                                photo.takeIf { useThumbnailCache },
                            ),
                        ) { "Thumbnail decode returned null for $fixtureId" }
                        val decodeNs = SystemClock.elapsedRealtimeNanos() - decodeStarted
                        if (useThumbnailCache) cacheDecodeSamples.put(decodeNs)
                        val decodedWidth = decoded.width
                        val decodedHeight = decoded.height
                        val decodedBytes = decoded.allocationByteCount
                        val nativeAfterDecode = Debug.getNativeHeapAllocatedSize()
                        val cacheStats = LatestPhotoReader.thumbnailCacheStats()
                        check(cacheStats.retainedBytes <= cacheStats.maxBytes) {
                            "Thumbnail cache exceeded its byte budget: ${cacheStats.retainedBytes}/${cacheStats.maxBytes}"
                        }
                        val renderStarted = SystemClock.elapsedRealtimeNanos()
                        val rendered = PolaroidRenderer.render(
                            this@M0BenchDiagnosticsActivity,
                            decoded,
                            "M1 fixture",
                            512,
                        )
                        val renderNs = SystemClock.elapsedRealtimeNanos() - renderStarted
                        if (!useThumbnailCache) samples.put(JSONObject()
                            .put("iteration", index + 1)
                            .put("decodeElapsedNs", decodeNs)
                            .put("renderElapsedNs", renderNs)
                            .put("decodedWidth", decodedWidth)
                            .put("decodedHeight", decodedHeight)
                            .put("decodedBitmapBytes", decodedBytes)
                            .put("nativeHeapSnapshotDeltaThroughDecodeBytes", nativeAfterDecode - nativeBefore)
                            .put("cacheHits", cacheStats.hits)
                            .put("cacheMisses", cacheStats.misses)
                            .put("cacheRetainedBytes", cacheStats.retainedBytes))
                        decoded.recycle()
                        rendered.recycle()
                    }
                    fixtures.put(JSONObject()
                        .put("fixture", fixtureId)
                        .put("mimeType", metadata.mimeType)
                        .put("sourceWidth", metadata.width)
                        .put("sourceHeight", metadata.height)
                        .put("sourcePixels", metadata.width.toLong() * metadata.height)
                        .put("sourceBytes", fixtureFile.length())
                        .put("targetThumbnailPx", 512)
                        .put("thumbnailCacheEnabled", useThumbnailCache)
                        .put("thumbnailCache", LatestPhotoReader.thumbnailCacheStats().let { stats ->
                            JSONObject()
                                .put("hits", stats.hits - cacheStart.hits)
                                .put("misses", stats.misses - cacheStart.misses)
                                .put("evictions", stats.evictions - cacheStart.evictions)
                                .put("retainedBytes", stats.retainedBytes)
                                .put("entryCount", stats.entryCount)
                                .put("maxBytes", stats.maxBytes)
                        })
                        .put("samples", if (useThumbnailCache) cacheDecodeSamples else samples))
                }
                val summary = JSONObject()
                    .put("scenario", if (useThumbnailCache) "synthetic-contentresolver-thumbnail-cache" else "synthetic-contentresolver-thumbnail-and-polaroid-render")
                    .put("iterationsPerFixture", iterations)
                    .put("fixtures", fixtures)
                    .put("finalThumbnailCache", LatestPhotoReader.thumbnailCacheStats().let { stats ->
                        JSONObject()
                            .put("hits", stats.hits)
                            .put("misses", stats.misses)
                            .put("evictions", stats.evictions)
                            .put("retainedBytes", stats.retainedBytes)
                            .put("entryCount", stats.entryCount)
                            .put("maxBytes", stats.maxBytes)
                    })
                    .put("personalMediaAccessed", false)
                    .put("widgetPublicationPerformed", false)
                    .put("note", "LatestPhotoReader.thumbnail uses ContentResolver.loadThumbnail. Decode and software Canvas render are timed separately; native heap deltas are noisy snapshots, not allocation attribution.")
                LatestPhotoReader.disableThumbnailCacheStats()
                mainHandler.post { finishWith(summary) }
            } catch (error: Exception) {
                LatestPhotoReader.disableThumbnailCacheStats()
                mainHandler.post { finishWith("synthetic photo decode failed: ${error.message}") }
            }
        }
    }

    /** Queries only the three named synthetic fixtures; it never enumerates personal gallery items. */
    private fun runMediaStorePhotoValidation() {
        ioScope.launch {
            try {
                LatestPhotoReader.clearThumbnailCache()
                LatestPhotoReader.resetThumbnailCacheStats()
                LatestPhotoReader.resetMediaQueryStats()
                val volume = MediaStore.VOLUME_EXTERNAL_PRIMARY
                val collection = MediaStore.Images.Media.getContentUri(volume)
                val rows = ArrayList<Pair<LatestPhoto, android.net.Uri>>()
                val queryStarted = SystemClock.elapsedRealtimeNanos()
                val cursor = contentResolver.query(
                    collection,
                    arrayOf(
                        MediaStore.Images.Media._ID,
                        MediaStore.Images.Media.DATE_TAKEN,
                        MediaStore.Images.Media.DATE_ADDED,
                        MediaStore.MediaColumns.DATE_MODIFIED,
                        MediaStore.MediaColumns.GENERATION_MODIFIED,
                        MediaStore.MediaColumns.VOLUME_NAME,
                    ),
                    "${MediaStore.Images.Media.DISPLAY_NAME} LIKE ? AND ${MediaStore.Images.Media.RELATIVE_PATH} = ? AND ${MediaStore.Images.Media.IS_PENDING} = 0",
                    arrayOf("NimbuleM23Synthetic_%", "Pictures/NimbuleM23Fixtures/"),
                    "${MediaStore.Images.Media.DATE_TAKEN} ASC",
                ) ?: error("MediaStore returned a null cursor for the synthetic fixture selection")
                cursor.use {
                    val idIndex = it.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                    val takenIndex = it.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
                    val addedIndex = it.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                    val modifiedIndex = it.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                    val generationIndex = it.getColumnIndexOrThrow(MediaStore.MediaColumns.GENERATION_MODIFIED)
                    val volumeIndex = it.getColumnIndexOrThrow(MediaStore.MediaColumns.VOLUME_NAME)
                    while (it.moveToNext()) {
                        val id = it.getLong(idIndex)
                        val actualVolume = it.getString(volumeIndex).orEmpty()
                        check(actualVolume == volume) { "Fixture resolved from unexpected MediaStore volume" }
                        val uri = ContentUris.withAppendedId(MediaStore.Images.Media.getContentUri(actualVolume), id)
                        rows += LatestPhoto(
                            id = id,
                            takenEpochMs = it.getLong(takenIndex).takeIf { taken -> taken > 0L }
                                ?: it.getLong(addedIndex) * 1000L,
                            generationModified = it.getLong(generationIndex),
                            modifiedAtEpochSec = it.getLong(modifiedIndex),
                            volumeName = actualVolume,
                            mediaStoreVersion = MediaStore.getVersion(this@M0BenchDiagnosticsActivity, actualVolume),
                        ) to uri
                    }
                }
                val selectionElapsedNs = SystemClock.elapsedRealtimeNanos() - queryStarted
                check(rows.isNotEmpty()) {
                    "No synthetic fixtures are visible. Grant M0Bench access to the three NimbuleM23Synthetic images only."
                }

                val outputs = JSONArray()
                rows.forEach { (photo, uri) ->
                    LatestPhotoReader.clearThumbnailCache()
                    val coldStarted = SystemClock.elapsedRealtimeNanos()
                    val cold = requireNotNull(LatestPhotoReader.thumbnail(this@M0BenchDiagnosticsActivity, uri, 384, photo))
                    val coldNs = SystemClock.elapsedRealtimeNanos() - coldStarted
                    val width = cold.width
                    val height = cold.height
                    val bytes = cold.allocationByteCount
                    cold.recycle()

                    val warmStarted = SystemClock.elapsedRealtimeNanos()
                    val warm = requireNotNull(LatestPhotoReader.thumbnail(this@M0BenchDiagnosticsActivity, uri, 384, photo))
                    val warmNs = SystemClock.elapsedRealtimeNanos() - warmStarted
                    warm.recycle()
                    outputs.put(JSONObject()
                        .put("photoId", photo.id)
                        .put("volume", photo.volumeName)
                        .put("coldElapsedNs", coldNs)
                        .put("warmElapsedNs", warmNs)
                        .put("thumbnailWidth", width)
                        .put("thumbnailHeight", height)
                        .put("callerBitmapBytes", bytes))
                }
                val cache = LatestPhotoReader.thumbnailCacheStats()
                val queryStats = LatestPhotoReader.mediaQueryStats()
                LatestPhotoReader.disableThumbnailCacheStats()
                LatestPhotoReader.disableMediaQueryStats()
                mainHandler.post {
                    finishWith(JSONObject()
                        .put("scenario", "real-mediastore-owned-synthetic-fixtures")
                        .put("fixtureCount", rows.size)
                        .put("fixtureSelectionElapsedNs", selectionElapsedNs)
                        .put("validationQueryCount", queryStats.count)
                        .put("fixtures", outputs)
                        .put("cacheHits", cache.hits)
                        .put("cacheMisses", cache.misses)
                        .put("cacheEvictions", cache.evictions)
                        .put("cacheRetainedBytes", cache.retainedBytes)
                        .put("cacheBudgetBytes", cache.maxBytes)
                        .put("personalMediaQueried", false)
                        .put("widgetPublicationPerformed", false)
                        .put("note", "Fixture selection is constrained by generated DISPLAY_NAME prefix and dedicated relative path; retrieval uses the app's actual MediaStore URI, loadThumbnail and metadata revalidation path."))
                }
            } catch (error: Exception) {
                LatestPhotoReader.disableThumbnailCacheStats()
                LatestPhotoReader.disableMediaQueryStats()
                mainHandler.post { finishWith("MediaStore synthetic fixture validation failed: ${error.message}") }
            }
        }
    }

    /** Publishes only from the OS-selected synthetic media set and records the displayed fixture id. */
    private fun runMediaStoreShuffle(iterations: Int) {
        val restoreFixtureMode = M1Trace.usesMediaStorePhotoFixture(this)
        M1Trace.enableSyntheticPhotoFixture(this, false)
        M1Trace.enableEmptyPhotoFixture(this, false)
        M1Trace.enableMediaStorePhotoFixture(this, true)
        ioScope.launch {
            val rows = ArrayList<JSONObject>(iterations)
            try {
                repeat(iterations) { index ->
                    val previous = LatestPhotoReader.lastDisplayedIdentity(this@M0BenchDiagnosticsActivity)
                    val outcome = kotlinx.coroutines.withTimeout(20_000L) {
                        val result = kotlinx.coroutines.CompletableDeferred<PolaroidFastPush.Outcome>()
                        PolaroidFastPush.show(
                            this@M0BenchDiagnosticsActivity,
                            shuffle = true,
                            onOutcome = { result.complete(it) },
                        )
                        result.await()
                    }
                    val current = LatestPhotoReader.lastDisplayedIdentity(this@M0BenchDiagnosticsActivity)
                    val expected = outcome == PolaroidFastPush.Outcome.PUBLISHED_SUCCESSFULLY &&
                        current != null && (previous == null || current != previous)
                    rows += JSONObject()
                        .put("iteration", index + 1)
                        .put("outcome", outcome.name)
                        .put("fixtureId", current?.id)
                        .put("volume", current?.volumeName)
                        .put("changedFromPrevious", previous == null || current != previous)
                        .put("accepted", expected)
                    check(expected) { "MediaStore shuffle $index did not publish a different selected synthetic photo: $outcome" }
                }
                mainHandler.post {
                    finishWith(JSONObject()
                        .put("scenario", "media-store-selected-synthetic-widget-shuffle")
                        .put("iterations", iterations)
                        .put("results", JSONArray(rows))
                        .put("personalMediaAccessed", false)
                        .put("note", "M0Bench temporarily constrains production queryRecent to the NimbuleM23Synthetic filename prefix and dedicated fixture folder, regardless of whether Android grants full or selected-photo access. Every accepted result means app publication succeeded and its saved MediaStore identity changed; visible rendering still requires screenshot confirmation."))
                }
            } catch (error: Exception) {
                mainHandler.post { finishWith("Selected synthetic MediaStore shuffle failed: ${error.message}") }
            } finally {
                M1Trace.enableMediaStorePhotoFixture(this@M0BenchDiagnosticsActivity, restoreFixtureMode)
            }
        }
    }

    /** Exercises the production non-shuffle restore path against only generated MediaStore fixtures. */
    private fun runMediaStoreRestore() {
        val restoreFixtureMode = M1Trace.usesMediaStorePhotoFixture(this)
        M1Trace.enableMediaStorePhotoFixture(this, true)
        LatestPhotoReader.resetThumbnailCacheStats()
        LatestPhotoReader.resetMediaQueryStats()
        ioScope.launch {
            val before = LatestPhotoReader.lastDisplayedIdentity(this@M0BenchDiagnosticsActivity)
            val started = SystemClock.elapsedRealtimeNanos()
            try {
                val outcome = kotlinx.coroutines.withTimeout(20_000L) {
                    val result = kotlinx.coroutines.CompletableDeferred<PolaroidFastPush.Outcome>()
                    PolaroidFastPush.show(
                        this@M0BenchDiagnosticsActivity,
                        shuffle = false,
                        onOutcome = { result.complete(it) },
                    )
                    result.await()
                }
                val elapsedNs = SystemClock.elapsedRealtimeNanos() - started
                val after = LatestPhotoReader.lastDisplayedIdentity(this@M0BenchDiagnosticsActivity)
                val cache = LatestPhotoReader.thumbnailCacheStats()
                val queries = LatestPhotoReader.mediaQueryStats()
                mainHandler.post {
                    finishWith(JSONObject()
                        .put("scenario", "mediastore-synthetic-fixture-restore")
                        .put("outcome", outcome.name)
                        .put("elapsedNs", elapsedNs)
                        .put("identityBefore", before?.let { JSONObject().put("volume", it.volumeName).put("id", it.id) })
                        .put("identityAfter", after?.let { JSONObject().put("volume", it.volumeName).put("id", it.id) })
                        .put("mediaStoreQueryCount", queries.count)
                        .put("cacheHits", cache.hits)
                        .put("cacheMisses", cache.misses)
                        .put("cacheEvictions", cache.evictions)
                        .put("cacheRetainedBytes", cache.retainedBytes)
                        .put("personalMediaAccessed", false))
                }
            } catch (error: Exception) {
                mainHandler.post { finishWith("Synthetic MediaStore restore failed: ${error.message}") }
            } finally {
                LatestPhotoReader.disableThumbnailCacheStats()
                LatestPhotoReader.disableMediaQueryStats()
                M1Trace.enableMediaStorePhotoFixture(
                    this@M0BenchDiagnosticsActivity,
                    restoreFixtureMode,
                )
            }
        }
    }

    private fun runBusRender(iterations: Int) {
        val samples = LongArray(iterations)
        val allocationBytes = ArrayList<Long>(iterations)
        val glance = BusPlaces.glance(BusPlace.MANAPA)
        val width = 760
        val height = 250
        repeat(iterations) { index ->
            val before = Debug.getNativeHeapAllocatedSize()
            val started = SystemClock.elapsedRealtimeNanos()
            val bitmap = BusLineRenderer.render(this, width, height, glance)
            samples[index] = SystemClock.elapsedRealtimeNanos() - started
            allocationBytes += (Debug.getNativeHeapAllocatedSize() - before).coerceAtLeast(0)
            check(bitmap.width == width && bitmap.height == height)
            bitmap.recycle()
        }
        val summary = result("bus-render-synthetic-input", samples.toList())
            .put("bitmapWidth", width)
            .put("bitmapHeight", height)
            .put("sumPositiveNativeHeapDeltasBytes", allocationBytes.sum())
            .put("note", "Per-iteration heap delta is a noisy process snapshot, not allocation attribution.")
        finishWith(summary)
    }

    private fun runMemory(iterations: Int) {
        val checkpoints = JSONArray()
        val glance = BusPlaces.glance(BusPlace.HOME)
        val sizes = (listOf(10, 25, 50, 100).filter { it <= iterations } + iterations).distinct()
        var completed = 0
        for (i in 1..iterations) {
            val bitmap = BusLineRenderer.render(this, 760, 250, glance)
            bitmap.recycle()
            completed = i
            if (i in sizes) checkpoints.put(memorySnapshot(i))
        }
        System.gc()
        checkpoints.put(memorySnapshot(completed).put("phase", "after-explicit-gc"))
        finishWith(JSONObject()
            .put("scenario", "repeated-bus-render-memory")
            .put("iterations", iterations)
            .put("checkpoints", checkpoints)
            .put("note", "Explicit-GC snapshot is a diagnostic endpoint; compare it separately from natural idle behavior."))
    }

    private fun runWidgetUpdateMemory(iterations: Int, provider: String, runId: String) {
        if (provider !in MEMORY_PROVIDERS) {
            finishWith("invalid memory provider '$provider'; allowed: ${MEMORY_PROVIDERS.joinToString()}")
            return
        }
        if (provider == "polaroid") M1Trace.enableSyntheticPhotoFixture(this, true)
        ioScope.launch {
            val checkpoints = JSONArray()
            val checkpointsAt = setOf(10, 25, 50, 100).filter { it <= iterations }.toSet() + iterations
            for (i in 1..iterations) {
                updateProviderOnce(provider)
                if (i in checkpointsAt) {
                    val snapshot = memorySnapshot(i)
                    checkpoints.put(snapshot)
                    Log.i(TAG, "M1_MEMORY_CHECKPOINT runId=$runId provider=$provider snapshot=$snapshot")
                }
            }
            mainHandler.post {
                if (provider == "polaroid") M1Trace.enableSyntheticPhotoFixture(this@M0BenchDiagnosticsActivity, false)
                finishWith(JSONObject()
                    .put("scenario", "actual-m0bench-widget-publication-memory")
                    .put("provider", provider)
                    .put("iterations", iterations)
                    .put("checkpoints", checkpoints)
                    .put("runId", runId)
                    .put("note", "Actual isolated M0Bench widget provider updates. App heap/PSS snapshots are not launcher memory attribution; capture MIUI Home separately with external dumpsys meminfo. No explicit GC is used."))
            }
        }
    }

    private fun runIsolatedProviderUpdates(provider: String, iterations: Int) {
        if (provider !in PROVIDERS) {
            finishWith("invalid provider '$provider'; allowed: ${PROVIDERS.joinToString()}")
            return
        }
        if (provider == "polaroid") M1Trace.enableSyntheticPhotoFixture(this, true)
        ioScope.launch {
            val samples = JSONArray()
            repeat(iterations) { index ->
                val started = SystemClock.elapsedRealtimeNanos()
                updateProviderOnce(provider)
                samples.put(JSONObject().put("iteration", index + 1).put("elapsedNs", SystemClock.elapsedRealtimeNanos() - started))
            }
            mainHandler.post {
                if (provider == "polaroid") M1Trace.enableSyntheticPhotoFixture(this@M0BenchDiagnosticsActivity, false)
                finishWith(JSONObject()
                    .put("scenario", "isolated-provider-update-direct")
                    .put("provider", provider)
                    .put("iterations", iterations)
                    .put("samples", samples)
                    .put("note", "Direct provider update request elapsed time, not confirmed visible launcher latency. Music Rich updateAll targets both installed M0Bench instances."))
            }
        }
    }

    private suspend fun updateProviderOnce(provider: String) {
        when (provider) {
            "clock" -> ScallopClockFastPush.show(this@M0BenchDiagnosticsActivity)
            "bus" -> BusLineFastPush.show(this@M0BenchDiagnosticsActivity)
            "polaroid" -> {
                val done = kotlinx.coroutines.CompletableDeferred<PolaroidFastPush.Outcome>()
                PolaroidFastPush.show(
                    this@M0BenchDiagnosticsActivity,
                    shuffle = false,
                    onOutcome = { done.complete(it) },
                )
                val outcome = done.await()
                check(outcome in PUBLISHED_POLAROID_OUTCOMES) { "Polaroid provider update ended as $outcome" }
            }
            else -> updateGlanceProvider(provider)
        }
    }

    private suspend fun updateGlanceProvider(provider: String) {
        when (provider) {
            "capsule" -> M1Trace.asyncSpan("Glance.update.Capsule") { GlanceCapsuleWidget().updateAll(this) }
            "music-card" -> M1Trace.asyncSpan("Glance.update.MusicCard") { MusicCardWidget().updateAll(this) }
            "music-hero" -> M1Trace.asyncSpan("Glance.update.MusicHero") { MusicHeroWidget().updateAll(this) }
            "music-poster" -> M1Trace.asyncSpan("Glance.update.MusicPoster") { MusicPosterWidget().updateAll(this) }
            "music-rich" -> M1Trace.asyncSpan("Glance.update.MusicRich") { MusicRichWidget().updateAll(this) }
            "now" -> M1Trace.asyncSpan("Glance.update.Now") { NowWidget().updateAll(this) }
            "weather" -> M1Trace.asyncSpan("Glance.update.Weather") { WeatherBubbleWidget().updateAll(this) }
        }
    }

    private fun runSyntheticMusic(iterations: Int) {
        ioScope.launch {
            val samples = JSONArray()
            repeat(iterations) { index ->
                val track = MusicNowPlaying(
                    title = "M1 synthetic track ${index + 1}",
                    artist = "Nimbule benchmark fixture",
                    appLabel = "M0Bench",
                    isPlaying = true,
                    updatedAtEpochMs = System.currentTimeMillis(),
                    packageName = packageName,
                )
                val started = SystemClock.elapsedRealtimeNanos()
                MusicPublisher.pushSyntheticForBenchmark(this@M0BenchDiagnosticsActivity, track)
                samples.put(JSONObject()
                    .put("iteration", index + 1)
                    .put("elapsedNs", SystemClock.elapsedRealtimeNanos() - started))
            }
            mainHandler.post {
                finishWith(JSONObject()
                    .put("scenario", "synthetic-music-metadata-update-direct")
                    .put("iterations", iterations)
                    .put("samples", samples)
                    .put("note", "Isolated M0Bench metadata only; does not read MediaSession, album art, or Bluetooth state."))
            }
        }
    }

    /** Exercises an app-owned synthetic MediaSession; it never enumerates other apps or plays audio. */
    private fun runSyntheticMediaSession() {
        val session = MediaSession(this, "M0Bench synthetic media session")
        val trackIndex = AtomicInteger(0)
        val pendingCallback = AtomicReference<CountDownLatch?>(null)
        val callbackEvents = java.util.Collections.synchronizedList(mutableListOf<String>())
        val artUri = M0BenchSyntheticPhotoProvider.uri(this, "jpeg-1080p").toString()

        fun publishSessionState(playing: Boolean) {
            val index = trackIndex.get()
            session.setMetadata(MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, "Synthetic session track ${index + 1}")
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "M0Bench fixture")
                .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, "m0bench-track-$index")
                .putString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI, artUri)
                .build())
            val actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS
            session.setPlaybackState(PlaybackState.Builder()
                .setActions(actions)
                .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, 0L, if (playing) 1f else 0f)
                .build())
        }

        fun recordCallback(name: String) {
            callbackEvents += name
            pendingCallback.getAndSet(null)?.countDown()
        }

        session.setCallback(object : MediaSession.Callback() {
            override fun onPlay() {
                publishSessionState(true)
                recordCallback("play")
            }

            override fun onPause() {
                publishSessionState(false)
                recordCallback("pause")
            }

            override fun onSkipToNext() {
                trackIndex.incrementAndGet()
                publishSessionState(true)
                recordCallback("next")
            }

            override fun onSkipToPrevious() {
                trackIndex.updateAndGet { (it - 1).coerceAtLeast(0) }
                publishSessionState(true)
                recordCallback("previous")
            }
        }, mainHandler)
        publishSessionState(playing = true)
        session.isActive = true

        ioScope.launch {
            val snapshots = JSONArray()
            var failure: String? = null
            try {
                val controller = MediaController(this@M0BenchDiagnosticsActivity, session.sessionToken)
                suspend fun captureAndPublish(label: String, expectedIndex: Int, expectedPlaying: Boolean) {
                    val readStarted = SystemClock.elapsedRealtimeNanos()
                    val track = requireNotNull(MusicSessionReader.fromController(this@M0BenchDiagnosticsActivity, controller)) {
                        "Synthetic MediaSession metadata was not read for $label"
                    }
                    val readElapsed = SystemClock.elapsedRealtimeNanos() - readStarted
                    check(track.mediaId == "m0bench-track-$expectedIndex") {
                        "$label read stale media id ${track.mediaId}"
                    }
                    check(track.isPlaying == expectedPlaying) { "$label read stale playback state" }
                    val publishStarted = SystemClock.elapsedRealtimeNanos()
                    MusicPublisher.pushSyntheticForBenchmark(this@M0BenchDiagnosticsActivity, track)
                    snapshots.put(JSONObject()
                        .put("event", label)
                        .put("mediaId", track.mediaId)
                        .put("title", track.title)
                        .put("isPlaying", track.isPlaying)
                        .put("artworkHashPresent", track.artHash.isNotBlank())
                        .put("sessionReadElapsedNs", readElapsed)
                        .put("providerPublishDispatchElapsedNs", SystemClock.elapsedRealtimeNanos() - publishStarted))
                }

                captureAndPublish("initial", expectedIndex = 0, expectedPlaying = true)
                suspend fun sendAndCapture(label: String, expectedIndex: Int, expectedPlaying: Boolean, command: () -> Unit) {
                    val latch = CountDownLatch(1)
                    pendingCallback.set(latch)
                    command()
                    check(latch.await(3, TimeUnit.SECONDS)) { "MediaSession $label callback timed out" }
                    captureAndPublish(label, expectedIndex, expectedPlaying)
                }
                sendAndCapture("pause", 0, false) { controller.transportControls.pause() }
                sendAndCapture("play", 0, true) { controller.transportControls.play() }
                sendAndCapture("next", 1, true) { controller.transportControls.skipToNext() }
                sendAndCapture("previous", 0, true) { controller.transportControls.skipToPrevious() }
            } catch (error: Exception) {
                failure = "${error.javaClass.simpleName}: ${error.message}"
            } finally {
                withContext(kotlinx.coroutines.Dispatchers.Main) {
                    session.isActive = false
                    session.release()
                }
            }
            mainHandler.post {
                finishWith(JSONObject()
                    .put("scenario", "m0bench-owned-synthetic-media-session")
                    .put("callbackEvents", JSONArray(callbackEvents.toList()))
                    .put("snapshots", snapshots)
                    .put("personalMediaOrExternalSessionsRead", false)
                    .put("audioPlayed", false)
                    .put("failure", failure))
            }
        }
    }

    /** Decodes only named, app-private synthetic fixtures through the production music-art URI loader. */
    private fun runMusicArtDecode(iterations: Int, fixtureFilter: String?) {
        ioScope.launch {
            val fixtures = JSONArray()
            try {
                val requested = fixtureFilter?.let(::listOf) ?: listOf(
                    "jpeg-1080p", "jpeg-48mp", "png-1080p", "png-48mp",
                )
                require(requested.isNotEmpty() && requested.all { it in M0BenchSyntheticPhotoProvider.fixtureIds() }) {
                    "Unknown synthetic music artwork fixture: $fixtureFilter"
                }
                for (fixtureId in requested) {
                    val metadata = M0BenchSyntheticPhotoProvider.metadata(fixtureId)
                    val file = File(requireNotNull(getExternalFilesDir("m1-fixtures")), metadata.fileName)
                    check(file.isFile) { "Missing synthetic fixture file ${metadata.fileName}" }
                    val uri = M0BenchSyntheticPhotoProvider.uri(this@M0BenchDiagnosticsActivity, fixtureId)
                    val samples = JSONArray()
                    repeat(iterations) { index ->
                        val pssBeforeKb = Debug.getPss()
                        val nativeBeforeBytes = Debug.getNativeHeapAllocatedSize()
                        val started = SystemClock.elapsedRealtimeNanos()
                        val bitmap = requireNotNull(MusicArtLoader.loadFromUri(this@M0BenchDiagnosticsActivity, uri)) {
                            "Music artwork decode returned null for $fixtureId"
                        }
                        val elapsedNs = SystemClock.elapsedRealtimeNanos() - started
                        samples.put(JSONObject()
                            .put("iteration", index + 1)
                            .put("decodeElapsedNs", elapsedNs)
                            .put("outputWidth", bitmap.width)
                            .put("outputHeight", bitmap.height)
                            .put("bitmapAllocationBytes", bitmap.allocationByteCount)
                            .put("nativeHeapSnapshotDeltaBytes", Debug.getNativeHeapAllocatedSize() - nativeBeforeBytes)
                            .put("pssSnapshotDeltaKb", Debug.getPss() - pssBeforeKb))
                        bitmap.recycle()
                    }
                    fixtures.put(JSONObject()
                        .put("fixture", fixtureId)
                        .put("mimeType", metadata.mimeType)
                        .put("sourceWidth", metadata.width)
                        .put("sourceHeight", metadata.height)
                        .put("sourceBytes", file.length())
                        .put("targetMaximumDimensionPx", 512)
                        .put("samples", samples))
                }
                mainHandler.post {
                    finishWith(JSONObject()
                        .put("scenario", "synthetic-music-art-uri-decode")
                        .put("iterationsPerFixture", iterations)
                        .put("fixtures", fixtures)
                        .put("personalMediaAccessed", false)
                        .put("networkAccessed", false)
                        .put("mediaSessionAccessed", false)
                        .put("widgetPublicationPerformed", false)
                        .put("note", "Production MusicArtLoader content-URI decode over app-private synthetic fixtures only. Bitmap allocation is exact output allocation; PSS/native deltas are noisy snapshots, not peak-memory attribution."))
                }
            } catch (error: Exception) {
                mainHandler.post { finishWith("synthetic music artwork decode failed: ${error.message}") }
            }
        }
    }

    private fun memorySnapshot(iteration: Int): JSONObject {
        val info = Debug.MemoryInfo()
        Debug.getMemoryInfo(info)
        val runtime = Runtime.getRuntime()
        val memoryStats = info.memoryStats
        return JSONObject()
            .put("iteration", iteration)
            .put("pssKb", info.totalPss)
            .put("dalvikPssKb", info.dalvikPss)
            .put("nativePssKb", info.nativePss)
            .put("swapPssKb", memoryStats["summary.total-swap"] ?: "unavailable")
            .put("javaUsedBytes", runtime.totalMemory() - runtime.freeMemory())
            .put("javaTotalBytes", runtime.totalMemory())
            .put("nativeHeapAllocatedBytes", Debug.getNativeHeapAllocatedSize())
            .put("nativeHeapFreeBytes", Debug.getNativeHeapFreeSize())
    }

    private fun runProviderUpdates(iterations: Int) {
        M1Trace.enableSyntheticPhotoFixture(this, true)
        ioScope.launch {
            val samples = JSONArray()
            repeat(iterations) { index ->
                val started = SystemClock.elapsedRealtimeNanos()
                ScallopClockFastPush.show(this@M0BenchDiagnosticsActivity)
                BusLineFastPush.show(this@M0BenchDiagnosticsActivity)
                updateGlanceProviders()
                val polaroidDone = kotlinx.coroutines.CompletableDeferred<PolaroidFastPush.Outcome>()
                PolaroidFastPush.show(
                    this@M0BenchDiagnosticsActivity,
                    shuffle = false,
                    onOutcome = { polaroidDone.complete(it) },
                )
                val outcome = polaroidDone.await()
                check(outcome in setOf(
                    PolaroidFastPush.Outcome.PUBLISHED_SUCCESSFULLY,
                    PolaroidFastPush.Outcome.PUBLISHED_EMPTY_PLACEHOLDER,
                )) { "Polaroid update did not publish: $outcome" }
                samples.put(JSONObject()
                    .put("iteration", index + 1)
                    .put("elapsedNs", SystemClock.elapsedRealtimeNanos() - started))
            }
            mainHandler.post {
                M1Trace.enableSyntheticPhotoFixture(this@M0BenchDiagnosticsActivity, false)
                finishWith(JSONObject()
                    .put("scenario", "all-present-widget-provider-updates-direct")
                    .put("iterations", iterations)
                    .put("samples", samples)
                    .put("includes", JSONArray(listOf("clock", "bus", "polaroid", "capsule", "music-card", "music-hero", "music-poster", "music-rich", "now", "weather")))
                    .put("note", "Direct provider path, not a launcher interaction; Music Rich has two installed instances."))
            }
        }
    }

    private suspend fun updateGlanceProviders() {
        M1Trace.asyncSpan("Glance.update.Capsule") { GlanceCapsuleWidget().updateAll(this) }
        M1Trace.asyncSpan("Glance.update.MusicCard") { MusicCardWidget().updateAll(this) }
        M1Trace.asyncSpan("Glance.update.MusicHero") { MusicHeroWidget().updateAll(this) }
        M1Trace.asyncSpan("Glance.update.MusicPoster") { MusicPosterWidget().updateAll(this) }
        M1Trace.asyncSpan("Glance.update.MusicRich") { MusicRichWidget().updateAll(this) }
        M1Trace.asyncSpan("Glance.update.Now") { NowWidget().updateAll(this) }
        M1Trace.asyncSpan("Glance.update.Weather") { WeatherBubbleWidget().updateAll(this) }
    }

    private fun result(
        scenario: String,
        samples: List<Long>,
        timingMeaning: String? = null,
    ): JSONObject = JSONObject()
        .put("scenario", scenario)
        .put("samplesNs", JSONArray(samples))
        .put("sampleCount", samples.size)
        .apply { timingMeaning?.let { put("timingMeaning", it) } }

    private fun finishWith(value: String, beforeFinish: (() -> Unit)? = null) =
        finishWith(JSONObject().put("result", value), beforeFinish)

    private fun finishWith(value: JSONObject, beforeFinish: (() -> Unit)? = null) {
        beforeFinish?.invoke()
        val payload = value.put("capturedAtElapsedRealtimeNs", SystemClock.elapsedRealtimeNanos())
        Log.i(TAG, "M1_RESULT ${payload}")
        report.text = payload.toString(2)
        mainHandler.postDelayed({ finish() }, 300)
    }

    private companion object {
        const val TAG = "NimbuleM1"
        const val EXTRA_ACTION = "m1.action"
        const val EXTRA_ITERATIONS = "m1.iterations"
        const val EXTRA_INTERVAL_MS = "m1.intervalMs"
        const val ACTION_FIXTURE_ON = "fixture-on"
        const val ACTION_FIXTURE_OFF = "fixture-off"
        const val ACTION_BUS_CYCLE = "bus-cycle"
        const val ACTION_POLAROID_SHUFFLE = "polaroid-shuffle"
        const val ACTION_BUS_RENDER = "bus-render"
        const val ACTION_MEMORY = "memory"
        const val ACTION_MUSIC_SYNTHETIC = "music-synthetic"
        const val ACTION_MUSIC_SESSION_SYNTHETIC = "music-session-synthetic"
        const val ACTION_MUSIC_ART_DECODE = "music-art-decode"
        const val ACTION_UPDATE_ALL = "update-all"
        const val ACTION_UPDATE_PROVIDER = "update-provider"
        const val ACTION_WIDGET_MEMORY = "widget-memory"
        const val ACTION_EMPTY_GALLERY_CHECK = "empty-gallery-check"
        const val ACTION_PHOTO_DECODE = "photo-decode"
        const val ACTION_PHOTO_CACHE = "photo-cache"
        const val ACTION_MEDIA_STORE_PHOTO = "media-store-photo"
        const val ACTION_MEDIA_STORE_SHUFFLE = "media-store-shuffle"
        const val ACTION_MEDIA_STORE_RESTORE = "media-store-restore"
        const val ACTION_MEDIA_STORE_FIXTURE_MODE = "media-store-fixture-mode"
        const val ACTION_PHOTO_STATE = "photo-state"
        const val ACTION_REFRESH_BURST = "refresh-burst"
        const val EXTRA_ENABLED = "m1.enabled"
        const val EXTRA_PROVIDER = "m1.provider"
        const val EXTRA_FIXTURE = "m1.fixture"
        const val EXTRA_RUN_ID = "m1.runId"
        val PROVIDERS = setOf("clock", "bus", "polaroid", "capsule", "music-card", "music-hero", "music-poster", "music-rich", "now", "weather")
        val MEMORY_PROVIDERS = setOf("bus", "polaroid", "music-rich")
        val PUBLISHED_POLAROID_OUTCOMES = setOf(
            PolaroidFastPush.Outcome.PUBLISHED_SUCCESSFULLY,
            PolaroidFastPush.Outcome.PUBLISHED_EMPTY_PLACEHOLDER,
        )
    }
}

package app.nimbule.m0bench

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Debug
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.widget.TextView
import app.nimbule.M1Trace
import app.nimbule.data.BusPlace
import app.nimbule.data.BusPlaceStore
import app.nimbule.data.BusPlaces
import app.nimbule.data.MusicNowPlaying
import app.nimbule.data.MusicPublisher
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
import app.nimbule.widgets.ScallopClockFastPush
import app.nimbule.widgets.WeatherBubbleWidget
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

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
            ACTION_UPDATE_ALL -> runProviderUpdates(intent.getIntExtra(EXTRA_ITERATIONS, 20).coerceIn(1, 100))
            else -> finishWith("unknown action; use one of: fixture-on, fixture-off, bus-cycle, polaroid-shuffle, bus-render, memory, music-synthetic, update-all")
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

    private fun runPolaroidShuffle(iterations: Int) {
        M1Trace.enableSyntheticPhotoFixture(this, true)
        val samples = ArrayList<Long>(iterations)
        fun next() {
            if (samples.size == iterations) {
                M1Trace.enableSyntheticPhotoFixture(this, false)
                finishWith(result(
                    "polaroid-synthetic-shuffle-direct",
                    samples,
                    "Direct app-call elapsed realtime through renderer and RemoteViews update request callback; not launcher-tap or visible-update latency.",
                ))
                return
            }
            val startNs = SystemClock.elapsedRealtimeNanos()
            PolaroidFastPush.show(this, shuffle = true) {
                samples += SystemClock.elapsedRealtimeNanos() - startNs
                mainHandler.post(::next)
            }
        }
        next()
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

    private fun memorySnapshot(iteration: Int): JSONObject {
        val info = Debug.MemoryInfo()
        Debug.getMemoryInfo(info)
        val runtime = Runtime.getRuntime()
        val memoryStats = info.memoryStats
        return JSONObject()
            .put("iteration", iteration)
            .put("pssKb", info.totalPss)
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
                BusLineFastPush.show(this@M0BenchDiagnosticsActivity, BusPlaceStore.get(this@M0BenchDiagnosticsActivity))
                updateGlanceProviders()
                val polaroidDone = kotlinx.coroutines.CompletableDeferred<Unit>()
                PolaroidFastPush.show(this@M0BenchDiagnosticsActivity, shuffle = false) { polaroidDone.complete(Unit) }
                polaroidDone.await()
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
        const val ACTION_FIXTURE_ON = "fixture-on"
        const val ACTION_FIXTURE_OFF = "fixture-off"
        const val ACTION_BUS_CYCLE = "bus-cycle"
        const val ACTION_POLAROID_SHUFFLE = "polaroid-shuffle"
        const val ACTION_BUS_RENDER = "bus-render"
        const val ACTION_MEMORY = "memory"
        const val ACTION_MUSIC_SYNTHETIC = "music-synthetic"
        const val ACTION_UPDATE_ALL = "update-all"
    }
}

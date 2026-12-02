package app.nimbule

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Trace
import java.util.concurrent.atomic.AtomicInteger

/** Trace and fixture hooks are active only in the isolated M0Bench package while tracing is on. */
object M1Trace {
    class Span internal constructor(val name: String, val cookie: Int)

    private val nextCookie = AtomicInteger(1)

    @Volatile
    private var isolatedBenchProcess = false

    @Volatile
    private var syntheticPhotoFixtureEnabled = false

    @Volatile
    private var mediaStorePhotoFixtureEnabled = false

    @Volatile
    private var emptyPhotoFixtureEnabled = false

    fun initialize(context: Context) {
        val app = context.applicationContext
        isolatedBenchProcess = app.packageName == BENCH_PACKAGE
        syntheticPhotoFixtureEnabled = isolatedBenchProcess &&
            app.getSharedPreferences(FIXTURE_PREFS, Context.MODE_PRIVATE)
                .getBoolean(FIXTURE_ENABLED, false)
        mediaStorePhotoFixtureEnabled = isolatedBenchProcess &&
            app.getSharedPreferences(FIXTURE_PREFS, Context.MODE_PRIVATE)
                .getBoolean(MEDIA_STORE_FIXTURE_ENABLED, false)
        emptyPhotoFixtureEnabled = false
    }

    fun enableSyntheticPhotoFixture(context: Context, enabled: Boolean) {
        check(context.applicationContext.packageName == BENCH_PACKAGE) {
            "Synthetic photo fixtures are restricted to the isolated benchmark package"
        }
        syntheticPhotoFixtureEnabled = enabled
        check(
            context.applicationContext
                .getSharedPreferences(FIXTURE_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(FIXTURE_ENABLED, enabled)
                .commit(),
        ) { "Unable to persist isolated synthetic fixture setting" }
    }

    fun usesSyntheticPhotoFixture(context: Context): Boolean =
        isolatedBenchProcess && context.applicationContext.packageName == BENCH_PACKAGE &&
            syntheticPhotoFixtureEnabled

    /** Restricts MediaStore-backed Polaroid selection to generated M2.3 test images in M0Bench. */
    fun enableMediaStorePhotoFixture(context: Context, enabled: Boolean) {
        val app = context.applicationContext
        check(app.packageName == BENCH_PACKAGE) {
            "MediaStore photo fixtures are restricted to the isolated benchmark package"
        }
        mediaStorePhotoFixtureEnabled = enabled
        check(app.getSharedPreferences(FIXTURE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(MEDIA_STORE_FIXTURE_ENABLED, enabled)
            .commit()) { "Unable to persist isolated MediaStore fixture mode" }
    }

    fun usesMediaStorePhotoFixture(context: Context): Boolean =
        isolatedBenchProcess && context.applicationContext.packageName == BENCH_PACKAGE &&
            mediaStorePhotoFixtureEnabled

    fun benchEvent(context: Context, event: String, detail: String) {
        if (isolatedBenchProcess && context.applicationContext.packageName == BENCH_PACKAGE) {
            android.util.Log.i("NimbuleM1", "M1_EVENT event=$event detail=$detail")
        }
    }

    fun isBenchmarkPackage(context: Context): Boolean =
        context.applicationContext.packageName == BENCH_PACKAGE

    fun enableEmptyPhotoFixture(context: Context, enabled: Boolean) {
        check(context.applicationContext.packageName == BENCH_PACKAGE) {
            "Empty-gallery fixtures are restricted to the isolated benchmark package"
        }
        emptyPhotoFixtureEnabled = enabled
    }

    fun usesEmptyPhotoFixture(context: Context): Boolean =
        isolatedBenchProcess && context.applicationContext.packageName == BENCH_PACKAGE &&
            emptyPhotoFixtureEnabled

    fun <T> section(name: String, block: () -> T): T {
        if (!active()) return block()
        Trace.beginSection("NimbuleM1.$name")
        try {
            return block()
        } finally {
            Trace.endSection()
        }
    }

    suspend fun <T> asyncSpan(name: String, block: suspend () -> T): T {
        val span = beginAsync(name)
        try {
            return block()
        } finally {
            endAsync(span)
        }
    }

    fun beginAsync(name: String): Span? {
        if (!active()) return null
        val safeName = "NimbuleM1.$name"
        val cookie = nextCookie.getAndIncrement()
        Trace.beginAsyncSection(safeName, cookie)
        return Span(safeName, cookie)
    }

    fun endAsync(span: Span?) {
        if (span != null) Trace.endAsyncSection(span.name, span.cookie)
    }

    fun <T> relatedAsync(name: String, parent: Span?, block: () -> T): T {
        if (!active() || parent == null) return block()
        val safeName = "NimbuleM1.$name"
        Trace.beginAsyncSection(safeName, parent.cookie)
        try {
            return block()
        } finally {
            Trace.endAsyncSection(safeName, parent.cookie)
        }
    }

    fun <T> asyncSection(name: String, block: () -> T): T {
        val span = beginAsync(name)
        try {
            return block()
        } finally {
            endAsync(span)
        }
    }

    fun markRelated(name: String, parent: Span?) {
        if (parent == null || !active()) return
        val safeName = "NimbuleM1.$name"
        Trace.beginAsyncSection(safeName, parent.cookie)
        Trace.endAsyncSection(safeName, parent.cookie)
    }

    fun syntheticPhoto(sizePx: Int, sequence: Int): Bitmap {
        val size = sizePx.coerceIn(96, 1024)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val colors = intArrayOf(0xff1f5673.toInt(), 0xffb54c38.toInt(), 0xff536b3f.toInt(), 0xff604a80.toInt())
        val color = colors[Math.floorMod(sequence, colors.size)]
        canvas.drawColor(color)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0x99ffffff.toInt() }
        val inset = size * 0.12f
        canvas.drawRoundRect(
            RectF(inset, inset, size - inset, size - inset),
            size * 0.08f,
            size * 0.08f,
            paint,
        )
        paint.color = 0xfff2d18c.toInt()
        canvas.drawCircle(size * (0.28f + (sequence % 3) * 0.1f), size * 0.38f, size * 0.12f, paint)
        paint.color = 0xff203b50.toInt()
        canvas.drawRect(0f, size * 0.70f, size.toFloat(), size.toFloat(), paint)
        return bitmap
    }

    private fun active(): Boolean = isolatedBenchProcess && Trace.isEnabled()

    private const val BENCH_PACKAGE = "app.nimbule.m0bench"
    private const val FIXTURE_PREFS = "m1_benchmark_only"
    private const val FIXTURE_ENABLED = "synthetic_photo_fixture"
    private const val MEDIA_STORE_FIXTURE_ENABLED = "media_store_photo_fixture"
}

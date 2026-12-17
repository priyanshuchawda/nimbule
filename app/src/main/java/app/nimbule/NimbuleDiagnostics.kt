package app.nimbule

import android.content.ComponentCallbacks2
import android.util.Log

/** Small diagnostics that report operational state without recording user content. */
internal object NimbuleDiagnostics {
    fun shouldTrimRebuildableCaches(level: Int): Boolean =
        level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND

    fun logBackgroundTrim(level: Int, cachedBitmapBytesDropped: Long) {
        if (!BuildConfig.DEBUG) return
        Log.i(
            "NimbuleMemory",
            "event=background_cache_trim level=$level cachedBitmapBytesDropped=$cachedBitmapBytesDropped",
        )
    }

    fun privacySafeFailure(event: String, error: Throwable): String =
        "event=$event failureType=${error.javaClass.simpleName.ifBlank { "Failure" }}"

    fun logFailure(tag: String, event: String, error: Throwable) {
        Log.w(tag, privacySafeFailure(event, error))
    }
}

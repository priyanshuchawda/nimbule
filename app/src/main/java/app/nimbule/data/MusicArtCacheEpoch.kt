package app.nimbule.data

/** Prevents a decode started before invalidation from restoring an obsolete cache entry. */
internal class MusicArtCacheEpoch {
    private var value = 0L

    @Synchronized
    fun capture(): Long = value

    @Synchronized
    fun invalidate(): Long = ++value

    @Synchronized
    fun isCurrent(captured: Long): Boolean = captured == value
}

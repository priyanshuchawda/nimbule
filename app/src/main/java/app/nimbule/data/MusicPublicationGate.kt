package app.nimbule.data

/** Tracks the newest request and whether all widget instances match one completed snapshot. */
internal class MusicPublicationGate {
    private val lock = Any()
    private var latest = 0L
    private var dirty = true
    private var completedFingerprint: String? = null
    private var forcedRefreshPending = false

    fun begin(force: Boolean = false): Long = synchronized(lock) {
        forcedRefreshPending = forcedRefreshPending || force
        ++latest
    }

    fun current(): Long = synchronized(lock) { latest }

    fun isCurrent(generation: Long): Boolean = synchronized(lock) {
        generation == latest
    }

    fun shouldPublish(generation: Long, fingerprint: String, force: Boolean): Boolean =
        synchronized(lock) {
            generation == latest &&
                (dirty || force || forcedRefreshPending || completedFingerprint != fingerprint)
        }

    fun markDirty(generation: Long): Boolean = synchronized(lock) {
        if (generation != latest) return@synchronized false
        dirty = true
        true
    }

    fun complete(generation: Long, fingerprint: String?, rememberFingerprint: Boolean = true): Boolean =
        synchronized(lock) {
            if (generation != latest) {
                dirty = true
                return@synchronized false
            }
            completedFingerprint = fingerprint.takeIf { rememberFingerprint }
            dirty = false
            if (rememberFingerprint) forcedRefreshPending = false
            true
        }

    fun isDirty(): Boolean = synchronized(lock) { dirty }

    /** Runs a synchronous shared-state mutation only while its snapshot is still newest. */
    fun <T : Any> runIfCurrent(generation: Long, action: () -> T): T? = synchronized(lock) {
        if (generation != latest) return@synchronized null
        action()
    }
}

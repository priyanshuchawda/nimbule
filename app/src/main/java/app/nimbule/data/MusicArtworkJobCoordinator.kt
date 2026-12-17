package app.nimbule.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.launch

/** Keeps slow artwork enrichment off the caller and coalesces/cancels work by track identity. */
internal class MusicArtworkJobCoordinator(
    private val scope: CoroutineScope,
    private val context: CoroutineContext = EmptyCoroutineContext,
) {
    private val lock = Any()
    private var identity: String? = null
    private var job: Job? = null

    /** Returns false when an equivalent job is already running. */
    fun request(trackIdentity: String, work: suspend () -> Unit): Boolean = synchronized(lock) {
        if (job?.isActive == true && identity == trackIdentity) return@synchronized false
        job?.cancel()
        identity = trackIdentity
        lateinit var scheduled: Job
        scheduled = scope.launch(context, start = CoroutineStart.LAZY) {
            try {
                work()
            } finally {
                synchronized(lock) {
                    if (job === scheduled) {
                        job = null
                        identity = null
                    }
                }
            }
        }
        job = scheduled
        scheduled.start()
        true
    }

    fun cancel() = synchronized(lock) {
        job?.cancel()
        job = null
        identity = null
    }

    fun isCurrent(trackIdentity: String): Boolean = synchronized(lock) {
        identity == trackIdentity && job?.isActive == true
    }
}

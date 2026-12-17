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
    internal data class Request(val identity: String, val sequence: Long)

    private var request: Request? = null
    private var job: Job? = null
    private var nextSequence = 0L

    /** Same-track callbacks coalesce unless metadata explicitly requests artwork revalidation. */
    fun request(
        trackIdentity: String,
        restart: Boolean = false,
        work: suspend (Request) -> Unit,
    ): Request = synchronized(lock) {
        if (job?.isActive == true && request?.identity == trackIdentity && !restart) {
            return@synchronized request!!
        }
        job?.cancel()
        val token = Request(trackIdentity, ++nextSequence)
        request = token
        lateinit var scheduled: Job
        scheduled = scope.launch(context, start = CoroutineStart.LAZY) {
            try {
                work(token)
            } finally {
                synchronized(lock) {
                    if (job === scheduled && request == token) {
                        job = null
                        request = null
                    }
                }
            }
        }
        job = scheduled
        scheduled.start()
        token
    }

    fun cancel() = synchronized(lock) {
        job?.cancel()
        job = null
        request = null
    }

    fun isCurrent(token: Request): Boolean = synchronized(lock) {
        request == token && job?.isActive == true
    }
}

package app.nimbule.data

import java.util.concurrent.atomic.AtomicBoolean

/** Process-local ownership for staged, content-addressed artwork files. */
internal class ArtworkFileLeases {
    class Lease internal constructor(val fileName: String, private val owner: ArtworkFileLeases) {
        private val released = AtomicBoolean(false)
        fun release(): Boolean = released.compareAndSet(false, true) && owner.release(fileName)
        val isReleased: Boolean get() = released.get()
    }

    private val lock = Any()
    private val references = mutableMapOf<String, Int>()

    fun acquire(fileName: String): Lease = synchronized(lock) {
        references[fileName] = (references[fileName] ?: 0) + 1
        Lease(fileName, this)
    }

    fun referenceCount(fileName: String): Int = synchronized(lock) { references[fileName] ?: 0 }

    private fun release(fileName: String): Boolean = synchronized(lock) {
        val current = references[fileName] ?: return@synchronized false
        if (current <= 1) references.remove(fileName) else references[fileName] = current - 1
        true
    }
}

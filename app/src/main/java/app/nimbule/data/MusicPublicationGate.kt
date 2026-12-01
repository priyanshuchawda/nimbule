package app.nimbule.data

import java.util.concurrent.atomic.AtomicLong

/** Marks queued snapshots stale when a newer music event arrives before publication. */
internal class MusicPublicationGate {
    private val latest = AtomicLong()

    fun begin(): Long = latest.incrementAndGet()

    fun current(): Long = latest.get()

    fun isCurrent(generation: Long): Boolean = generation == latest.get()
}

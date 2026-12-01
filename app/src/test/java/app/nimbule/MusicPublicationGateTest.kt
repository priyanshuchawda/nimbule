package app.nimbule

import app.nimbule.data.MusicPublicationGate
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MusicPublicationGateTest {
    @Test
    fun newerEventSupersedesAnOlderQueuedSnapshot() {
        val gate = MusicPublicationGate()
        val older = gate.begin()
        val newer = gate.begin()

        assertThat(gate.isCurrent(older)).isFalse()
        assertThat(gate.isCurrent(newer)).isTrue()
    }

    @Test
    fun noNewEventKeepsCurrentSnapshotEligible() {
        val gate = MusicPublicationGate()
        val generation = gate.begin()

        assertThat(gate.isCurrent(generation)).isTrue()
    }
}

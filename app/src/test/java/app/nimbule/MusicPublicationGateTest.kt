package app.nimbule

import app.nimbule.data.MusicPublicationGate
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MusicPublicationGateTest {
    @Test
    fun partialBPublicationKeepsAtoBtoAReconciliationDirty() {
        val gate = MusicPublicationGate()
        val initialA = gate.begin()
        assertThat(gate.shouldPublish(initialA, "A", force = false)).isTrue()
        assertThat(gate.markDirty(initialA)).isTrue()
        assertThat(gate.complete(initialA, "A")).isTrue()
        assertThat(gate.isDirty()).isFalse()

        val partialB = gate.begin()
        assertThat(gate.shouldPublish(partialB, "B", force = false)).isTrue()
        assertThat(gate.markDirty(partialB)).isTrue()
        // Some widget instances have been updated to B, then a new A request supersedes B.
        val returnToA = gate.begin()
        assertThat(gate.shouldPublish(returnToA, "A", force = false)).isTrue()
        assertThat(gate.complete(returnToA, "A")).isTrue()
        assertThat(gate.isDirty()).isFalse()
        assertThat(gate.shouldPublish(gate.current(), "A", force = false)).isFalse()
    }

    @Test
    fun supersededSnapshotCannotCommitArtworkSideEffects() {
        val gate = MusicPublicationGate()
        val stale = gate.begin()
        val current = gate.begin()
        var commits = 0

        assertThat(gate.runIfCurrent(stale) { ++commits }).isNull()
        assertThat(gate.runIfCurrent(current) { ++commits }).isEqualTo(1)
        assertThat(commits).isEqualTo(1)
    }

    @Test
    fun interruptionDoesNotRecordFingerprintAsFullyPublished() {
        val gate = MusicPublicationGate()
        val first = gate.begin()
        gate.markDirty(first)
        val newer = gate.begin()

        assertThat(gate.complete(first, "track-A")).isFalse()
        assertThat(gate.isDirty()).isTrue()
        assertThat(gate.shouldPublish(newer, "track-A", force = false)).isTrue()
    }

    @Test
    fun forcedRefreshPublishesAnOtherwiseUnchangedSnapshot() {
        val gate = MusicPublicationGate()
        val generation = gate.begin()
        gate.markDirty(generation)
        gate.complete(generation, "same")
        val refresh = gate.begin()

        assertThat(gate.shouldPublish(refresh, "same", force = true)).isTrue()
    }

    @Test
    fun forcedRefreshIntentSurvivesSupersedingDebouncedRequest() {
        val gate = MusicPublicationGate()
        val forced = gate.begin(force = true)
        val latest = gate.begin(force = false)

        assertThat(gate.shouldPublish(forced, "same", force = false)).isFalse()
        assertThat(gate.shouldPublish(latest, "same", force = false)).isTrue()
        assertThat(gate.markDirty(latest)).isTrue()
        assertThat(gate.complete(latest, "same")).isTrue()

        val next = gate.begin()
        assertThat(gate.shouldPublish(next, "same", force = false)).isFalse()
    }
}

package app.nimbule

import app.nimbule.data.MusicArtworkJobCoordinator
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MusicArtworkJobCoordinatorTest {
    @Test
    fun slowArtworkRunsOffRequestCallerAndSameTrackRequestsCoalesce() = runTest {
        val coordinator = MusicArtworkJobCoordinator(this)
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var loads = 0
        var fastMetadataPublished = false

        val first = coordinator.request("track-a") { _ ->
            loads++
            started.complete(Unit)
            release.await()
        }
        fastMetadataPublished = true
        val duplicate = coordinator.request("track-a") { _ -> loads++ }
        assertThat(duplicate).isEqualTo(first)

        runCurrent()
        assertThat(started.isCompleted).isTrue()
        assertThat(fastMetadataPublished).isTrue()
        assertThat(loads).isEqualTo(1)
        release.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun newerTrackCancelsOldArtworkAndOnlyNewTrackCanCommit() = runTest {
        val coordinator = MusicArtworkJobCoordinator(this)
        val oldStarted = CompletableDeferred<Unit>()
        val releaseOld = CompletableDeferred<Unit>()
        val committed = mutableListOf<String>()

        coordinator.request("old") { _ ->
            oldStarted.complete(Unit)
            try {
                releaseOld.await()
                committed += "old"
            } finally {
                committed += "old-cleanup"
            }
        }
        runCurrent()
        assertThat(oldStarted.isCompleted).isTrue()

        coordinator.request("new") { _ -> committed += "new" }
        runCurrent()

        assertThat(committed).contains("old-cleanup")
        assertThat(committed).contains("new")
        assertThat(committed).doesNotContain("old")
    }

    @Test
    fun explicitCancellationRunsArtworkCleanup() = runTest {
        val coordinator = MusicArtworkJobCoordinator(this)
        val started = CompletableDeferred<Unit>()
        var cleaned = false
        coordinator.request("track") { _ ->
            started.complete(Unit)
            try {
                CompletableDeferred<Unit>().await()
            } finally {
                cleaned = true
            }
        }
        runCurrent()
        assertThat(started.isCompleted).isTrue()

        coordinator.cancel()
        runCurrent()
        assertThat(cleaned).isTrue()
    }

    @Test
    fun requestTokenPreventsOldATaskFromMasqueradingAsNewAAfterABA() = runTest {
        val coordinator = MusicArtworkJobCoordinator(this)
        val oldAStarted = CompletableDeferred<Unit>()
        val oldA = coordinator.request("A") { token ->
            oldAStarted.complete(Unit)
            try {
                kotlinx.coroutines.awaitCancellation()
            } finally {
                assertThat(coordinator.isCurrent(token)).isFalse()
            }
        }
        runCurrent()
        assertThat(oldAStarted.isCompleted).isTrue()

        coordinator.request("B") { kotlinx.coroutines.awaitCancellation() }
        val newA = coordinator.request("A", restart = true) { kotlinx.coroutines.awaitCancellation() }
        runCurrent()

        assertThat(newA.identity).isEqualTo(oldA.identity)
        assertThat(newA.sequence).isGreaterThan(oldA.sequence)
        assertThat(coordinator.isCurrent(oldA)).isFalse()
        assertThat(coordinator.isCurrent(newA)).isTrue()
        coordinator.cancel()
        runCurrent()
    }
}

package app.nimbule

import app.nimbule.widgets.WidgetRefreshBatch
import app.nimbule.widgets.WidgetRefreshBatchAccumulator
import app.nimbule.widgets.WidgetRefreshReason
import app.nimbule.widgets.WidgetRefreshTarget
import app.nimbule.widgets.WidgetRefreshActor
import app.nimbule.widgets.WidgetRefreshExecutionResult
import app.nimbule.widgets.executeRefreshTargets
import app.nimbule.widgets.applicationInitializationReasons
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WidgetRefreshPlanTest {
    @Test
    fun duplicateWallpaperTriggersMergeIntoOneTargetSet() {
        val batch = WidgetRefreshBatch.forReason(WidgetRefreshReason.WALLPAPER_APPLIED)
            .merge(WidgetRefreshReason.WALLPAPER_COLORS_CHANGED)
            .merge(WidgetRefreshReason.WALLPAPER_APPLIED)

        assertThat(batch.reasons).containsExactly(
            WidgetRefreshReason.WALLPAPER_APPLIED,
            WidgetRefreshReason.WALLPAPER_COLORS_CHANGED,
        )
        assertThat(batch.targets).containsExactlyElementsIn(WidgetRefreshTarget.entries)
        assertThat(batch.immediate).isFalse()
    }

    @Test
    fun permissionRefreshesOnlyTargetAffectedWidgets() {
        val photo = WidgetRefreshBatch.forReason(WidgetRefreshReason.PHOTO_PERMISSION_CHANGED)
        assertThat(photo.targets).containsExactly(WidgetRefreshTarget.POLAROID)
        assertThat(photo.immediate).isTrue()

        val bluetooth = WidgetRefreshBatch.forReason(WidgetRefreshReason.BLUETOOTH_PERMISSION_CHANGED)
        assertThat(bluetooth.targets).containsExactly(
            WidgetRefreshTarget.CAPSULE,
            WidgetRefreshTarget.MUSIC,
            WidgetRefreshTarget.NOW,
        )
        assertThat(bluetooth.targets).doesNotContain(WidgetRefreshTarget.BUS)
        assertThat(bluetooth.targets).doesNotContain(WidgetRefreshTarget.POLAROID)
    }

    @Test
    fun processInitializationRefreshesOnlyPlacedPhotoAndMusicConsumers() {
        assertThat(applicationInitializationReasons(false, false)).isEmpty()
        assertThat(applicationInitializationReasons(true, false))
            .containsExactly(WidgetRefreshReason.POLAROID_PROCESS_INITIALIZATION)
        assertThat(applicationInitializationReasons(false, true))
            .containsExactly(WidgetRefreshReason.MUSIC_PROCESS_INITIALIZATION)
        assertThat(applicationInitializationReasons(true, true)).containsExactly(
            WidgetRefreshReason.POLAROID_PROCESS_INITIALIZATION,
            WidgetRefreshReason.MUSIC_PROCESS_INITIALIZATION,
        )

        assertThat(WidgetRefreshBatch.forReason(WidgetRefreshReason.POLAROID_PROCESS_INITIALIZATION).targets)
            .containsExactly(WidgetRefreshTarget.POLAROID)
        assertThat(WidgetRefreshBatch.forReason(WidgetRefreshReason.MUSIC_PROCESS_INITIALIZATION).targets)
            .containsExactly(WidgetRefreshTarget.MUSIC)
    }

    @Test
    fun explicitRefreshMakesMergedBatchImmediateWithoutDroppingEarlierReasons() {
        val batch = WidgetRefreshBatch.forReason(WidgetRefreshReason.PHOTO_PERMISSION_CHANGED)
            .merge(WidgetRefreshReason.EXPLICIT_REFRESH_ALL)

        assertThat(batch.immediate).isTrue()
        assertThat(batch.reasons).containsExactly(
            WidgetRefreshReason.PHOTO_PERMISSION_CHANGED,
            WidgetRefreshReason.EXPLICIT_REFRESH_ALL,
        )
        assertThat(batch.targets).containsExactlyElementsIn(WidgetRefreshTarget.entries)
    }

    @Test
    fun concurrentRequestsAreMergedWithoutLosingReasonsOrTargets() {
        val accumulator = WidgetRefreshBatchAccumulator()
        val start = CountDownLatch(1)
        val finished = CountDownLatch(8)
        val reasons = listOf(
            WidgetRefreshReason.WALLPAPER_APPLIED,
            WidgetRefreshReason.PHOTO_PERMISSION_CHANGED,
            WidgetRefreshReason.BLUETOOTH_PERMISSION_CHANGED,
            WidgetRefreshReason.POLAROID_PROCESS_INITIALIZATION,
            WidgetRefreshReason.MUSIC_PROCESS_INITIALIZATION,
        )
        repeat(8) { worker ->
            thread {
                start.await()
                repeat(100) { index -> accumulator.add(reasons[(worker + index) % reasons.size], null) }
                finished.countDown()
            }
        }
        start.countDown()

        assertThat(finished.await(5, TimeUnit.SECONDS)).isTrue()
        val batch = accumulator.take()?.batch
        assertThat(batch).isNotNull()
        assertThat(batch!!.reasons).containsExactlyElementsIn(reasons)
        assertThat(batch.targets).containsExactlyElementsIn(WidgetRefreshTarget.entries)
        assertThat(batch.immediate).isTrue()
        assertThat(accumulator.take()).isNull()
    }

    @Test
    fun actorCoalescesDuplicateWallpaperEventsWithinOneWindow() = runTest {
        val batches = mutableListOf<WidgetRefreshBatch>()
        val actor = WidgetRefreshActor(
            scope = backgroundScope,
            coalescingWindowMs = 350L,
            nowMs = { testScheduler.currentTime },
            processBatch = { batch ->
                batches += batch
                WidgetRefreshExecutionResult()
            },
            onBatchFailure = { _, _ -> error("Unexpected batch failure") },
        )

        val applied = actor.submit(WidgetRefreshReason.WALLPAPER_APPLIED)
        runCurrent()
        val colors = actor.submit(WidgetRefreshReason.WALLPAPER_COLORS_CHANGED)
        runCurrent()
        advanceTimeBy(350L)
        runCurrent()

        assertThat(batches).hasSize(1)
        assertThat(batches.single().reasons).containsExactly(
            WidgetRefreshReason.WALLPAPER_APPLIED,
            WidgetRefreshReason.WALLPAPER_COLORS_CHANGED,
        )
        assertThat(applied.isCompleted).isTrue()
        assertThat(colors.isCompleted).isTrue()
    }

    @Test
    fun actorSeparatesEventsArrivingAfterTheCoalescingDeadline() = runTest {
        val batches = mutableListOf<WidgetRefreshBatch>()
        val actor = WidgetRefreshActor(
            backgroundScope,
            coalescingWindowMs = 350L,
            nowMs = { testScheduler.currentTime },
            processBatch = { batches += it; WidgetRefreshExecutionResult() },
            onBatchFailure = { _, _ -> error("Unexpected batch failure") },
        )

        actor.submit(WidgetRefreshReason.WALLPAPER_APPLIED)
        runCurrent()
        advanceTimeBy(350L)
        runCurrent()
        actor.submit(WidgetRefreshReason.WALLPAPER_COLORS_CHANGED)
        runCurrent()
        advanceTimeBy(350L)
        runCurrent()

        assertThat(batches).hasSize(2)
        assertThat(batches[0].reasons).containsExactly(WidgetRefreshReason.WALLPAPER_APPLIED)
        assertThat(batches[1].reasons).containsExactly(WidgetRefreshReason.WALLPAPER_COLORS_CHANGED)
    }

    @Test
    fun immediateRequestEndsPendingWallpaperCoalescingWindow() = runTest {
        val batches = mutableListOf<WidgetRefreshBatch>()
        val actor = WidgetRefreshActor(
            backgroundScope,
            coalescingWindowMs = 350L,
            nowMs = { testScheduler.currentTime },
            processBatch = { batches += it; WidgetRefreshExecutionResult() },
            onBatchFailure = { _, _ -> error("Unexpected batch failure") },
        )

        actor.submit(WidgetRefreshReason.WALLPAPER_APPLIED)
        runCurrent()
        actor.submit(WidgetRefreshReason.PHOTO_PERMISSION_CHANGED)
        runCurrent()

        assertThat(batches).hasSize(1)
        assertThat(batches.single().immediate).isTrue()
        assertThat(batches.single().targets).containsExactlyElementsIn(WidgetRefreshTarget.entries)
    }

    @Test
    fun explicitRefreshDuringWallpaperWindowExecutesImmediatelyWithoutLosingEitherReason() = runTest {
        val batches = mutableListOf<WidgetRefreshBatch>()
        val actor = WidgetRefreshActor(
            backgroundScope,
            coalescingWindowMs = 350L,
            nowMs = { testScheduler.currentTime },
            processBatch = { batches += it; WidgetRefreshExecutionResult() },
            onBatchFailure = { _, _ -> error("Unexpected batch failure") },
        )

        actor.submit(WidgetRefreshReason.WALLPAPER_APPLIED)
        runCurrent()
        val explicit = actor.submit(WidgetRefreshReason.EXPLICIT_REFRESH_ALL)
        runCurrent()

        assertThat(batches).hasSize(1)
        assertThat(batches.single().immediate).isTrue()
        assertThat(batches.single().reasons).containsExactly(
            WidgetRefreshReason.WALLPAPER_APPLIED,
            WidgetRefreshReason.EXPLICIT_REFRESH_ALL,
        )
        assertThat(batches.single().targets).containsExactlyElementsIn(WidgetRefreshTarget.entries)
        assertThat(explicit.isCompleted).isTrue()
    }

    @Test
    fun requestDuringActiveBatchIsRetainedForASecondBatch() = runTest {
        val batches = mutableListOf<WidgetRefreshBatch>()
        val firstStarted = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        var calls = 0
        val actor = WidgetRefreshActor(
            backgroundScope,
            coalescingWindowMs = 350L,
            nowMs = { testScheduler.currentTime },
            processBatch = { batch ->
                batches += batch
                if (++calls == 1) {
                    firstStarted.complete(Unit)
                    releaseFirst.await()
                }
                WidgetRefreshExecutionResult()
            },
            onBatchFailure = { _, _ -> error("Unexpected batch failure") },
        )

        val first = actor.submit(WidgetRefreshReason.WALLPAPER_APPLIED)
        runCurrent()
        advanceTimeBy(350L)
        runCurrent()
        assertThat(firstStarted.isCompleted).isTrue()

        val late = actor.submit(WidgetRefreshReason.BLUETOOTH_PERMISSION_CHANGED)
        runCurrent()
        assertThat(late.isCompleted).isFalse()
        releaseFirst.complete(Unit)
        runCurrent()
        advanceTimeBy(350L)
        runCurrent()

        assertThat(batches).hasSize(2)
        assertThat(batches[1].reasons).containsExactly(WidgetRefreshReason.BLUETOOTH_PERMISSION_CHANGED)
        assertThat(first.isCompleted).isTrue()
        assertThat(late.isCompleted).isTrue()
    }

    @Test
    fun awaitingRequestCompletesOnlyAfterItsBatchFinishes() = runTest {
        val release = CompletableDeferred<Unit>()
        val actor = WidgetRefreshActor(
            backgroundScope,
            coalescingWindowMs = 350L,
            nowMs = { testScheduler.currentTime },
            processBatch = {
                release.await()
                WidgetRefreshExecutionResult()
            },
            onBatchFailure = { _, _ -> error("Unexpected batch failure") },
        )

        val completion = actor.submit(WidgetRefreshReason.PHOTO_PERMISSION_CHANGED)
        runCurrent()
        assertThat(completion.isCompleted).isFalse()
        release.complete(Unit)
        runCurrent()
        assertThat(completion.isCompleted).isTrue()
        assertThat(completion.await().batchFailed).isFalse()
    }

    @Test
    fun actorCancellationCompletesPendingReceiverWaitExceptionally() = runTest {
        val actorScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val actor = WidgetRefreshActor(
            actorScope,
            coalescingWindowMs = 350L,
            nowMs = { testScheduler.currentTime },
            processBatch = { WidgetRefreshExecutionResult() },
            onBatchFailure = { _, _ -> error("Unexpected batch failure") },
        )

        val completion = actor.submit(WidgetRefreshReason.WALLPAPER_APPLIED)
        runCurrent()
        actorScope.cancel()
        runCurrent()

        assertThat(completion.isCancelled).isTrue()
    }

    @Test
    fun targetFailureDoesNotPreventOtherProvidersFromRunning() = runTest {
        val batch = WidgetRefreshBatch.forReason(WidgetRefreshReason.EXPLICIT_REFRESH_ALL)
        val attempted = mutableListOf<WidgetRefreshTarget>()
        val failures = mutableListOf<WidgetRefreshTarget>()

        val failed = executeRefreshTargets(
            batch = batch,
            executeTarget = { target ->
                attempted += target
                if (target == WidgetRefreshTarget.BUS) error("simulated Bus failure")
            },
            onFailure = { target, _ -> failures += target },
        )

        assertThat(attempted).containsExactlyElementsIn(WidgetRefreshTarget.entries).inOrder()
        assertThat(failures).containsExactly(WidgetRefreshTarget.BUS)
        assertThat(failed).containsExactly(WidgetRefreshTarget.BUS)
    }

    @Test
    fun unexpectedBatchFailureIsReportedToAwaitingReceiver() = runTest {
        val errors = mutableListOf<String>()
        val actor = WidgetRefreshActor(
            backgroundScope,
            coalescingWindowMs = 350L,
            nowMs = { testScheduler.currentTime },
            processBatch = { error("simulated coordinator failure") },
            onBatchFailure = { _, error -> errors += error.message.orEmpty() },
        )

        val completion = actor.submit(WidgetRefreshReason.PHOTO_PERMISSION_CHANGED)
        runCurrent()

        assertThat(completion.await().batchFailed).isTrue()
        assertThat(errors).containsExactly("simulated coordinator failure")
    }

    @Test
    fun requestArrivingAfterBatchWasTakenIsRetainedForNextBatch() {
        val accumulator = WidgetRefreshBatchAccumulator()
        accumulator.add(WidgetRefreshReason.WALLPAPER_APPLIED, null)
        val activeBatch = accumulator.take()

        accumulator.add(WidgetRefreshReason.BLUETOOTH_PERMISSION_CHANGED, null)
        val nextBatch = accumulator.take()

        assertThat(activeBatch?.batch?.reasons)
            .containsExactly(WidgetRefreshReason.WALLPAPER_APPLIED)
        assertThat(nextBatch?.batch?.reasons)
            .containsExactly(WidgetRefreshReason.BLUETOOTH_PERMISSION_CHANGED)
        assertThat(nextBatch?.batch?.targets).containsExactly(
            WidgetRefreshTarget.CAPSULE,
            WidgetRefreshTarget.MUSIC,
            WidgetRefreshTarget.NOW,
        )
        assertThat(nextBatch?.batch?.immediate).isTrue()
        assertThat(accumulator.take()).isNull()
    }
}

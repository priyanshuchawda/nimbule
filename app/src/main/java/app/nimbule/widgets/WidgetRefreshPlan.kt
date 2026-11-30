package app.nimbule.widgets

private val allRefreshTargets = setOf(
    WidgetRefreshTarget.CLOCK,
    WidgetRefreshTarget.BUS,
    WidgetRefreshTarget.POLAROID,
    WidgetRefreshTarget.CAPSULE,
    WidgetRefreshTarget.MUSIC,
    WidgetRefreshTarget.NOW,
    WidgetRefreshTarget.WEATHER,
)

enum class WidgetRefreshTarget {
    CLOCK,
    BUS,
    POLAROID,
    CAPSULE,
    MUSIC,
    NOW,
    WEATHER,
}

/** Reasons describe which source changed; targets describe the widgets that need new state. */
enum class WidgetRefreshReason(
    val targets: Set<WidgetRefreshTarget>,
    val immediate: Boolean,
) {
    WALLPAPER_APPLIED(allRefreshTargets, immediate = false),
    WALLPAPER_COLORS_CHANGED(allRefreshTargets, immediate = false),
    APPLICATION_INITIALIZATION(
        setOf(WidgetRefreshTarget.POLAROID, WidgetRefreshTarget.MUSIC),
        immediate = false,
    ),
    PHOTO_PERMISSION_CHANGED(setOf(WidgetRefreshTarget.POLAROID), immediate = true),
    BLUETOOTH_PERMISSION_CHANGED(
        setOf(WidgetRefreshTarget.CAPSULE, WidgetRefreshTarget.MUSIC, WidgetRefreshTarget.NOW),
        immediate = true,
    ),
    EARBUD_STATUS_REFRESH(
        setOf(WidgetRefreshTarget.CAPSULE, WidgetRefreshTarget.MUSIC, WidgetRefreshTarget.NOW),
        immediate = true,
    ),
    EXPLICIT_REFRESH_ALL(allRefreshTargets, immediate = true),
}

data class WidgetRefreshBatch(
    val reasons: Set<WidgetRefreshReason>,
    val targets: Set<WidgetRefreshTarget>,
    val immediate: Boolean,
) {
    fun merge(reason: WidgetRefreshReason): WidgetRefreshBatch = WidgetRefreshBatch(
        reasons = reasons + reason,
        targets = targets + reason.targets,
        immediate = immediate || reason.immediate,
    )

    companion object {
        fun forReason(reason: WidgetRefreshReason): WidgetRefreshBatch = WidgetRefreshBatch(
            reasons = setOf(reason),
            targets = reason.targets,
            immediate = reason.immediate,
        )
    }
}

/** Synchronized request coalescing used by the process-local refresh actor. */
internal class WidgetRefreshBatchAccumulator {
    private var pending: PendingWidgetRefresh? = null

    @Synchronized
    fun add(reason: WidgetRefreshReason, traceSpan: app.nimbule.M1Trace.Span?) {
        val current = pending
        pending = if (current == null) {
            PendingWidgetRefresh(WidgetRefreshBatch.forReason(reason), listOfNotNull(traceSpan))
        } else {
            PendingWidgetRefresh(
                batch = current.batch.merge(reason),
                traceSpans = current.traceSpans + listOfNotNull(traceSpan),
            )
        }
    }

    @Synchronized
    fun take(): PendingWidgetRefresh? = pending.also { pending = null }

    @Synchronized
    fun hasPending(): Boolean = pending != null
}

internal data class PendingWidgetRefresh(
    val batch: WidgetRefreshBatch,
    val traceSpans: List<app.nimbule.M1Trace.Span>,
)

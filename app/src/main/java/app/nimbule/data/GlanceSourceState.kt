package app.nimbule.data

/** Availability of a source used to decide whether Glance may make an empty-state claim. */
enum class GlanceSourceState {
    DISABLED,
    ACCESS_REQUIRED,
    CONNECTING,
    DISCONNECTED,
    FRESH_EMPTY,
    FRESH_ITEMS,
    STALE,
    FAILED,
}

internal fun resolveGlanceSourceState(
    enabled: Boolean,
    accessGranted: Boolean,
    syncing: Boolean,
    connected: Boolean,
    failed: Boolean,
    lastSuccessEpochMs: Long,
    itemCount: Int,
    nowEpochMs: Long,
    freshForMs: Long,
): GlanceSourceState = when {
    !enabled -> GlanceSourceState.DISABLED
    !accessGranted -> GlanceSourceState.ACCESS_REQUIRED
    failed -> GlanceSourceState.FAILED
    !connected && lastSuccessEpochMs > 0L -> GlanceSourceState.DISCONNECTED
    syncing && lastSuccessEpochMs <= 0L -> GlanceSourceState.CONNECTING
    lastSuccessEpochMs <= 0L -> GlanceSourceState.CONNECTING
    nowEpochMs < lastSuccessEpochMs || nowEpochMs - lastSuccessEpochMs > freshForMs -> GlanceSourceState.STALE
    itemCount > 0 -> GlanceSourceState.FRESH_ITEMS
    else -> GlanceSourceState.FRESH_EMPTY
}

internal fun canClaimCaughtUp(
    calendar: GlanceSourceState,
    notifications: GlanceSourceState,
): Boolean = calendar == GlanceSourceState.FRESH_EMPTY && notifications == GlanceSourceState.FRESH_EMPTY

internal fun shouldCommitNotificationSnapshot(
    connected: Boolean,
    capturedConnectionEpoch: Long,
    currentConnectionEpoch: Long,
    capturedRevision: Long,
    currentRevision: Long,
): Boolean = connected &&
    capturedConnectionEpoch == currentConnectionEpoch &&
    capturedRevision == currentRevision

internal fun notificationGlanceState(
    enabled: Boolean,
    accessGranted: Boolean,
    status: NotificationSnapshotStatus,
    listenerConnected: Boolean,
    lastSuccessEpochMs: Long,
    itemCount: Int,
    nowEpochMs: Long,
): GlanceSourceState = resolveGlanceSourceState(
    enabled = enabled,
    accessGranted = accessGranted,
    syncing = status == NotificationSnapshotStatus.CONNECTED && lastSuccessEpochMs <= 0L,
    connected = status == NotificationSnapshotStatus.CONNECTED && listenerConnected,
    failed = status == NotificationSnapshotStatus.FAILED,
    lastSuccessEpochMs = lastSuccessEpochMs,
    itemCount = itemCount,
    nowEpochMs = nowEpochMs,
    freshForMs = if (listenerConnected) Long.MAX_VALUE else 30L * 60_000L,
)

/** Expiring dismissal ledger. It prunes only by expiry, never because a card was filtered out. */
internal object DismissedCardLedger {
    private const val SEPARATOR = '|'
    private const val LEGACY_RETENTION_MS = 6L * 60 * 60_000L
    private const val MAX_ENTRIES = 256

    fun activeIds(encoded: Set<String>, nowEpochMs: Long): Set<String> =
        encoded.mapNotNullTo(mutableSetOf()) { decode(it, nowEpochMs)?.takeIf { entry -> entry.expiresAt > nowEpochMs }?.id }

    fun pruneExpired(encoded: Set<String>, nowEpochMs: Long): Set<String> =
        encoded.mapNotNull { value -> decode(value, nowEpochMs)?.takeIf { it.expiresAt > nowEpochMs } }
            .distinctBy { it.id }
            .sortedBy { it.expiresAt }
            .takeLast(MAX_ENTRIES)
            .mapTo(linkedSetOf()) { it.encode() }

    fun dismiss(encoded: Set<String>, id: String, nowEpochMs: Long, ttlMs: Long): Set<String> {
        val entries = pruneExpired(encoded, nowEpochMs).toMutableSet()
        entries.removeAll { decode(it, nowEpochMs)?.id == id }
        entries += Entry(id, nowEpochMs + ttlMs.coerceAtLeast(1L)).encode()
        return entries.toList().takeLast(MAX_ENTRIES).toSet()
    }

    private data class Entry(val id: String, val expiresAt: Long) {
        fun encode(): String = "$expiresAt$SEPARATOR$id"
    }

    private fun decode(raw: String, nowEpochMs: Long): Entry? {
        val split = raw.indexOf(SEPARATOR)
        if (split < 0) return raw.takeIf(String::isNotBlank)?.let { Entry(it, nowEpochMs + LEGACY_RETENTION_MS) }
        val expiry = raw.substring(0, split).toLongOrNull() ?: return null
        val id = raw.substring(split + 1)
        return id.takeIf(String::isNotBlank)?.let { Entry(it, expiry) }
    }
}

internal object GlanceCarouselPolicy {
    fun cards(
        orderedPages: List<GlancePage>,
        maxCards: Int,
        heldPageId: String? = null,
        pinnedPageId: String? = null,
        selectedPageId: String? = null,
    ): List<GlancePage> {
        if (orderedPages.isEmpty() || maxCards <= 0) return emptyList()
        heldPageId?.let { held -> orderedPages.firstOrNull { it.id == held }?.let { return listOf(it) } }
        val result = orderedPages.take(maxCards).toMutableList()
        val protectedId = pinnedPageId ?: selectedPageId
        val protected = orderedPages.firstOrNull { it.id == protectedId }
        if (protected != null && result.none { it.id == protected.id }) {
            if (result.isEmpty()) result += protected else result[result.lastIndex] = protected
        }
        return result
    }
}

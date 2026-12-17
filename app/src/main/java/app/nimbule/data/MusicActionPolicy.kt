package app.nimbule.data

/** Small, Android-free policy helpers for user initiated media actions. */
internal data class MusicCustomActionDescriptor(
    val action: String,
    val label: String,
)

internal object MusicActionPolicy {
    fun shuffleAction(actions: List<MusicCustomActionDescriptor>): MusicCustomActionDescriptor? =
        actions.firstOrNull { candidate ->
            val action = candidate.action.lowercase().replace('-', '_').replace('.', '_')
            val label = candidate.label.lowercase().replace(Regex("[^a-z]+"), " ").trim()
            action.split('_').windowed(2).any { it == listOf("shuffle", "toggle") || it == listOf("toggle", "shuffle") } ||
                label == "toggle shuffle" || label == "toggle shuffle mode"
        }

    fun compatibleShuffleTargetMode(
        advertisedActions: Long,
        shuffleActionFlag: Long,
        currentMode: Int,
        invalidMode: Int,
        noneMode: Int,
        allMode: Int,
    ): Int? {
        if (advertisedActions and shuffleActionFlag == 0L || currentMode == invalidMode) return null
        return if (currentMode == noneMode) allMode else noneMode
    }

    /** Ensures publication scheduling can never precede the actual player command. */
    inline fun <T> dispatchThenRefresh(dispatch: () -> T, refresh: () -> Unit): T {
        val result = dispatch()
        refresh()
        return result
    }
}

package app.nimbule.data

data class LatestPhoto(
    val id: Long,
    val takenEpochMs: Long,
)

object LatestPhotoCopy {
    fun dateStamp(epochMs: Long): String =
        NimbuleTime.format("d MMM", epochMs).uppercase(NimbuleTime.locale)

    fun emptyLabel(): String = "snap something"

    fun isScreenshotPath(path: String): Boolean =
        path.contains("Screenshot", ignoreCase = true)
}

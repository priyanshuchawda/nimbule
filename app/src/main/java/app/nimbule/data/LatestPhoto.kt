package app.nimbule.data

data class LatestPhoto(
    val id: Long,
    val takenEpochMs: Long,
    val generationModified: Long = 0L,
    val modifiedAtEpochSec: Long = 0L,
)

internal data class PhotoThumbnailCacheKey(
    val source: String,
    val photoId: Long,
    val generationModified: Long,
    val modifiedAtEpochSec: Long,
    val targetSizePx: Int,
)

internal fun photoThumbnailCacheKey(
    source: String,
    photo: LatestPhoto,
    targetSizePx: Int,
): PhotoThumbnailCacheKey? {
    if (photo.generationModified <= 0L && photo.modifiedAtEpochSec <= 0L) return null
    if (targetSizePx !in 1..640) return null
    return PhotoThumbnailCacheKey(
        source = source,
        photoId = photo.id,
        generationModified = photo.generationModified,
        modifiedAtEpochSec = photo.modifiedAtEpochSec,
        targetSizePx = targetSizePx,
    )
}

internal fun shouldRetainPhotoThumbnail(bytes: Int, maxBytes: Int): Boolean =
    bytes in 1..maxBytes

object LatestPhotoCopy {
    fun dateStamp(epochMs: Long): String =
        NimbuleTime.format("d MMM", epochMs).uppercase(NimbuleTime.locale)

    fun emptyLabel(): String = "snap something"

    fun isScreenshotPath(path: String): Boolean =
        path.contains("Screenshot", ignoreCase = true)
}

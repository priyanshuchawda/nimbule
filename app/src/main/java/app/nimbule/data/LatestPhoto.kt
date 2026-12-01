package app.nimbule.data

data class LatestPhoto(
    val id: Long,
    val takenEpochMs: Long,
    val generationModified: Long = 0L,
    val modifiedAtEpochSec: Long = 0L,
    val volumeName: String = "",
    val mediaStoreVersion: String? = null,
    val recentPoolToken: String? = null,
)

data class PhotoIdentity(val volumeName: String, val id: Long)

internal fun LatestPhoto.identity(): PhotoIdentity = PhotoIdentity(volumeName, id)

internal data class PhotoThumbnailCacheKey(
    val source: String,
    val photoId: Long,
    val volumeName: String,
    val mediaStoreVersion: String,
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
    if (photo.volumeName.isBlank() || photo.mediaStoreVersion.isNullOrBlank()) return null
    if (targetSizePx !in 1..640) return null
    return PhotoThumbnailCacheKey(
        source = source,
        photoId = photo.id,
        volumeName = photo.volumeName,
        mediaStoreVersion = photo.mediaStoreVersion,
        generationModified = photo.generationModified,
        modifiedAtEpochSec = photo.modifiedAtEpochSec,
        targetSizePx = targetSizePx,
    )
}

internal fun shouldRetainPhotoThumbnail(bytes: Int, maxBytes: Int): Boolean =
    bytes in 1..maxBytes

enum class PhotoAccessLevel { FULL, PARTIAL_OR_TRANSIENT, DENIED }

internal fun classifyPhotoAccess(
    readMediaImagesGranted: Boolean,
    visualUserSelectedGranted: Boolean,
): PhotoAccessLevel = when {
    !readMediaImagesGranted && !visualUserSelectedGranted -> PhotoAccessLevel.DENIED
    visualUserSelectedGranted -> PhotoAccessLevel.PARTIAL_OR_TRANSIENT
    else -> PhotoAccessLevel.FULL
}

internal fun canReuseRecentPool(
    access: PhotoAccessLevel,
    savedToken: String?,
    currentToken: String?,
): Boolean = access == PhotoAccessLevel.FULL &&
    !savedToken.isNullOrBlank() && savedToken == currentToken

internal fun photoPoolSnapshotToken(volumes: List<Triple<String, String, Long>>): String? =
    volumes.takeIf { it.isNotEmpty() }?.sortedBy { it.first }
        ?.joinToString("|") { (volume, version, generation) -> "$volume:$version:$generation" }

object LatestPhotoCopy {
    fun dateStamp(epochMs: Long): String =
        NimbuleTime.format("d MMM", epochMs).uppercase(NimbuleTime.locale)

    fun emptyLabel(): String = "snap something"

    fun isScreenshotPath(path: String): Boolean =
        path.contains("Screenshot", ignoreCase = true)
}

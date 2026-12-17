package app.nimbule.data

import android.Manifest
import android.content.ClipData
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.CancellationSignal
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import android.util.Size
import android.util.Log
import androidx.core.content.ContextCompat
import app.nimbule.M1Trace
import app.nimbule.NimbuleDiagnostics

object LatestPhotoReader {
    private const val PREFS = "nimbule_polaroid"
    private const val KEY_ID = "photo_id"
    private const val KEY_VOLUME = "photo_volume"
    private const val KEY_POOL_TOKEN = "photo_pool_token"
    private const val POOL = 80
    private const val THUMBNAIL_CACHE_MAX_BYTES = 2 * 1024 * 1024
    private val thumbnailCache = object : LinkedHashMap<PhotoThumbnailCacheKey, Bitmap>(8, 0.75f, true) {}
    private var thumbnailCacheBytes = 0
    private var thumbnailCacheHits = 0
    private var thumbnailCacheMisses = 0
    private var thumbnailCacheEvictions = 0
    private var thumbnailCacheGeneration = 0L
    @Volatile private var thumbnailCacheMetricsEnabled = false
    @Volatile private var mediaQueryMetricsEnabled = false
    private var mediaQueryCount = 0
    private val GALLERY_TARGETS = listOf(
        "com.miui.gallery" to "com.miui.gallery.activity.ExternalPhotoPageActivity",
        "com.google.android.apps.photos" to
            "com.google.android.apps.photos.pager.HostPhotoPagerActivity",
    )
    private val GALLERY_PACKAGES = listOf(
        "com.miui.gallery",
        "com.google.android.apps.photos",
    )

    data class PhotoQuery(val photos: List<Pair<LatestPhoto, Uri>>, val succeeded: Boolean)
    data class CurrentPhotoQuery(val photo: Pair<LatestPhoto, Uri>?, val succeeded: Boolean, val galleryEmpty: Boolean)
    enum class StoredPhotoAccess { NO_SELECTION, AVAILABLE, UNAVAILABLE, UNKNOWN }

    fun accessLevel(context: Context): PhotoAccessLevel = classifyPhotoAccess(
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) ==
            PackageManager.PERMISSION_GRANTED,
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        ) == PackageManager.PERMISSION_GRANTED,
    )

    fun hasPermission(context: Context): Boolean = accessLevel(context) != PhotoAccessLevel.DENIED

    fun permissionsToRequest(): Array<String> = arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
    )

    fun current(context: Context): Pair<LatestPhoto, Uri>? {
        return currentForRestore(context).photo
    }

    fun currentForRestore(context: Context): CurrentPhotoQuery {
        val id = lastId(context)
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val savedVolume = prefs.getString(KEY_VOLUME, null)
        val savedToken = prefs.getString(KEY_POOL_TOKEN, null)
        val access = accessLevel(context)
        val token = mediaStoreSnapshot(context)?.token
        val fixtureOnly = M1Trace.usesMediaStorePhotoFixture(context)
        if (id > 0L && !fixtureOnly && canReuseRecentPool(access, savedToken, token)) {
            when (val result = lookup(context, id, savedVolume, token)) {
                is LookupResult.Found -> {
                    if (token == mediaStoreSnapshot(context)?.token) {
                        return CurrentPhotoQuery(result.photo, succeeded = true, galleryEmpty = false)
                    }
                }
                LookupResult.ProviderFailure -> return CurrentPhotoQuery(null, succeeded = false, galleryEmpty = false)
                LookupResult.Missing -> Unit
            }
        }
        val query = queryRecent(context)
        if (!query.succeeded) return CurrentPhotoQuery(null, succeeded = false, galleryEmpty = false)
        val selected = query.photos.firstOrNull { it.first.id == id && it.first.volumeName == savedVolume }
            ?: query.photos.firstOrNull()
        return CurrentPhotoQuery(selected, succeeded = true, galleryEmpty = query.photos.isEmpty())
    }

    /** Revalidates the previously displayed item when the activity returns to the foreground. */
    fun storedPhotoAccess(context: Context): StoredPhotoAccess {
        val app = context.applicationContext
        val id = lastId(app)
        if (id <= 0L) return StoredPhotoAccess.NO_SELECTION
        if (accessLevel(app) == PhotoAccessLevel.DENIED) return StoredPhotoAccess.UNAVAILABLE
        if (M1Trace.usesMediaStorePhotoFixture(app)) {
            val fixtures = queryRecent(app)
            if (!fixtures.succeeded) return StoredPhotoAccess.UNKNOWN
            val volume = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_VOLUME, null)
            return if (fixtures.photos.any { (photo, _) -> photo.id == id && photo.volumeName == volume }) {
                StoredPhotoAccess.AVAILABLE
            } else {
                StoredPhotoAccess.UNAVAILABLE
            }
        }
        val volume = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_VOLUME, null)
            ?: return StoredPhotoAccess.UNKNOWN
        val uri = ContentUris.withAppendedId(MediaStore.Images.Media.getContentUri(volume), id)
        return try {
            recordMediaQuery()
            val cursor = app.contentResolver.query(uri, arrayOf(MediaStore.Images.Media._ID), null, null, null)
                ?: return StoredPhotoAccess.UNKNOWN
            cursor.use { if (it.moveToFirst()) StoredPhotoAccess.AVAILABLE else StoredPhotoAccess.UNAVAILABLE }
        } catch (error: SecurityException) {
            if (accessLevel(app) == PhotoAccessLevel.DENIED) StoredPhotoAccess.UNAVAILABLE
            else StoredPhotoAccess.UNKNOWN
        } catch (error: RuntimeException) {
            NimbuleDiagnostics.logFailure("NimbulePolaroid", "photo_access_revalidation_failed", error)
            StoredPhotoAccess.UNKNOWN
        }
    }

    fun clearDisplayed(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(KEY_ID)
            .remove(KEY_VOLUME)
            .remove(KEY_POOL_TOKEN)
            .apply()
    }

    /** Selects the next photo without advancing the displayed-photo marker until rendering succeeds. */
    fun nextRandom(context: Context): Pair<LatestPhoto, Uri>? {
        val pool = recent(context)
        if (pool.isEmpty()) return null
        val avoid = lastDisplayedIdentity(context)
        return pool.filter { it.first.identity() != avoid }.ifEmpty { pool }.random()
    }

    fun lastDisplayedId(context: Context): Long = lastId(context)

    fun lastDisplayedIdentity(context: Context): PhotoIdentity? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = prefs.getLong(KEY_ID, 0L)
        val volume = prefs.getString(KEY_VOLUME, null)
        return if (id > 0L && !volume.isNullOrBlank()) PhotoIdentity(volume, id) else null
    }

    fun recent(context: Context, limit: Int = POOL): List<Pair<LatestPhoto, Uri>> =
        queryRecent(context, limit).photos

    fun queryRecent(context: Context, limit: Int = POOL): PhotoQuery {
        if (!hasPermission(context)) {
            clearThumbnailCache()
            return PhotoQuery(emptyList(), succeeded = true)
        }
        val snapshotBefore = mediaStoreSnapshot(context)
        val volumeVersions = snapshotBefore?.versions.orEmpty()
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaColumns.DATE_MODIFIED,
            MediaColumns.GENERATION_MODIFIED,
            MediaColumns.VOLUME_NAME,
        )
        val sort = "${MediaStore.Images.Media.DATE_TAKEN} DESC"
        val fixtureOnly = M1Trace.usesMediaStorePhotoFixture(context)
        M1Trace.benchEvent(context, "media_query", "fixtureOnly=$fixtureOnly")
        val selection = if (fixtureOnly) {
            "${MediaStore.Images.Media.DISPLAY_NAME} LIKE ? AND ${MediaStore.Images.Media.RELATIVE_PATH} = ? AND ${MediaStore.Images.Media.IS_PENDING} = 0"
        } else {
            null
        }
        val selectionArgs = if (fixtureOnly) {
            arrayOf("NimbuleM23Synthetic_%", "Pictures/NimbuleM23Fixtures/")
        } else {
            null
        }
        val out = ArrayList<Pair<LatestPhoto, Uri>>(limit)
        try {
        recordMediaQuery()
        val cursor = context.contentResolver.query(collection, projection, selection, selectionArgs, sort)
            ?: return PhotoQuery(emptyList(), succeeded = false)
        cursor.use {
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val takenCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
            val addedCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val pathCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.RELATIVE_PATH)
            val modifiedCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
            val generationCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.GENERATION_MODIFIED)
            val volumeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.VOLUME_NAME)
            while (cursor.moveToNext() && out.size < limit) {
                val path = cursor.getString(pathCol).orEmpty()
                if (LatestPhotoCopy.isScreenshotPath(path)) continue
                val id = cursor.getLong(idCol)
                val taken = cursor.getLong(takenCol).takeIf { it > 0L }
                    ?: cursor.getLong(addedCol) * 1000L
                val volumeName = cursor.getString(volumeCol).orEmpty()
                if (volumeName.isBlank()) continue
                val uri = ContentUris.withAppendedId(MediaStore.Images.Media.getContentUri(volumeName), id)
                out.add(
                    LatestPhoto(
                        id = id,
                        takenEpochMs = taken,
                        generationModified = cursor.getLong(generationCol),
                        modifiedAtEpochSec = cursor.getLong(modifiedCol),
                        volumeName = volumeName,
                        mediaStoreVersion = volumeVersions[volumeName],
                    ) to uri,
                )
            }
        }
        } catch (error: SecurityException) {
            NimbuleDiagnostics.logFailure("NimbulePolaroid", "media_query_access_revoked", error)
            clearThumbnailCache()
            return PhotoQuery(emptyList(), succeeded = false)
        } catch (error: RuntimeException) {
            NimbuleDiagnostics.logFailure("NimbulePolaroid", "media_query_failed", error)
            return PhotoQuery(emptyList(), succeeded = false)
        }
        val snapshotAfter = mediaStoreSnapshot(context)
        val stableToken = snapshotBefore?.token?.takeIf { it == snapshotAfter?.token }
        if (stableToken != null) pruneThumbnailCache(out.associate { (photo, uri) -> uri.toString() to photo })
        return PhotoQuery(out.map { (photo, uri) -> photo.copy(recentPoolToken = stableToken) to uri }, succeeded = true)
    }

    private sealed interface LookupResult {
        data class Found(val photo: Pair<LatestPhoto, Uri>) : LookupResult
        data object Missing : LookupResult
        data object ProviderFailure : LookupResult
    }

    private fun lookup(context: Context, id: Long, volumeName: String?, poolToken: String?): LookupResult {
        if (accessLevel(context) == PhotoAccessLevel.DENIED || volumeName.isNullOrBlank()) {
            return LookupResult.Missing
        }
        val uri = ContentUris.withAppendedId(MediaStore.Images.Media.getContentUri(volumeName), id)
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.GENERATION_MODIFIED,
            MediaStore.MediaColumns.VOLUME_NAME,
        )
        try {
            recordMediaQuery()
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return LookupResult.Missing
                val takenCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
                val addedCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val modifiedCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                val generationCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.GENERATION_MODIFIED)
                val volumeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.VOLUME_NAME)
                val actualVolume = cursor.getString(volumeCol).orEmpty()
                if (actualVolume != volumeName) return LookupResult.Missing
                val taken = cursor.getLong(takenCol).takeIf { it > 0L }
                    ?: cursor.getLong(addedCol) * 1000L
                val photo = LatestPhoto(
                    id = id,
                    takenEpochMs = taken,
                    generationModified = cursor.getLong(generationCol),
                    modifiedAtEpochSec = cursor.getLong(modifiedCol),
                    volumeName = actualVolume,
                    mediaStoreVersion = runCatching { MediaStore.getVersion(context, actualVolume) }.getOrNull(),
                    recentPoolToken = poolToken,
                )
                return LookupResult.Found(photo to uri)
            }
        } catch (error: SecurityException) {
            NimbuleDiagnostics.logFailure("NimbulePolaroid", "media_lookup_access_revoked", error)
            clearThumbnailCache()
            return LookupResult.ProviderFailure
        } catch (error: RuntimeException) {
            NimbuleDiagnostics.logFailure("NimbulePolaroid", "media_lookup_failed", error)
            return LookupResult.ProviderFailure
        }
        return LookupResult.Missing
    }

    private data class MediaStoreSnapshot(val token: String, val versions: Map<String, String>)

    private fun mediaStoreSnapshot(context: Context): MediaStoreSnapshot? = runCatching {
        val volumes = MediaStore.getExternalVolumeNames(context).sorted()
        val versions = LinkedHashMap<String, String>(volumes.size)
        val values = volumes.map { volume ->
            val version = MediaStore.getVersion(context, volume)
            versions[volume] = version
            Triple(volume, version, MediaStore.getGeneration(context, volume))
        }
        photoPoolSnapshotToken(values)?.let { MediaStoreSnapshot(it, versions) }
    }.getOrNull()

    private fun pruneThumbnailCache(allowedPhotos: Map<String, LatestPhoto>) {
        synchronized(thumbnailCache) {
            var removed = false
            val iterator = thumbnailCache.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                val photo = allowedPhotos[entry.key.source]
                if (photo == null || entry.key.photoId != photo.id ||
                    entry.key.volumeName != photo.volumeName ||
                    entry.key.mediaStoreVersion != photo.mediaStoreVersion ||
                    entry.key.generationModified != photo.generationModified ||
                    entry.key.modifiedAtEpochSec != photo.modifiedAtEpochSec
                ) {
                    thumbnailCacheBytes -= entry.value.allocationByteCount
                    if (!entry.value.isRecycled) entry.value.recycle()
                    iterator.remove()
                    removed = true
                }
            }
            if (removed) thumbnailCacheGeneration++
        }
    }

    private fun mediaItemStillValid(context: Context, uri: Uri, photo: LatestPhoto): Boolean {
        if (uri.authority != MediaStore.AUTHORITY) return true
        if (accessLevel(context) == PhotoAccessLevel.DENIED) return false
        return try {
            recordMediaQuery()
            context.contentResolver.query(
                uri,
                arrayOf(
                    MediaStore.MediaColumns.GENERATION_MODIFIED,
                    MediaStore.MediaColumns.DATE_MODIFIED,
                    MediaStore.MediaColumns.VOLUME_NAME,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return false
                val generation = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.GENERATION_MODIFIED))
                val modified = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED))
                val volume = cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.VOLUME_NAME))
                val version = runCatching { MediaStore.getVersion(context, volume) }.getOrNull()
                volume == photo.volumeName && version == photo.mediaStoreVersion &&
                    generation == photo.generationModified && modified == photo.modifiedAtEpochSec
            } ?: false
        } catch (error: SecurityException) {
            clearThumbnailCache()
            false
        } catch (error: RuntimeException) {
            NimbuleDiagnostics.logFailure("NimbulePolaroid", "media_item_validation_failed", error)
            false
        }
    }

    fun isPhotoStillAccessible(context: Context, uri: Uri, photo: LatestPhoto): Boolean =
        mediaItemStillValid(context.applicationContext, uri, photo)

    fun viewIntent(context: Context, uri: Uri?): Intent {
        val target = uri ?: MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(target, "image/*")
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP,
            )
            clipData = ClipData.newRawUri("photo", target)
        }
        return lockToGallery(context, intent)
    }

    private fun lockToGallery(context: Context, intent: Intent): Intent {
        for ((pkg, cls) in GALLERY_TARGETS) {
            val locked = Intent(intent).apply {
                component = ComponentName(pkg, cls)
                `package` = pkg
            }
            if (locked.resolveActivity(context.packageManager) != null) {
                return locked
            }
        }
        for (pkg in GALLERY_PACKAGES) {
            val locked = Intent(intent).apply { `package` = pkg }
            if (locked.resolveActivity(context.packageManager) != null) {
                return locked
            }
        }
        return intent
    }

    data class ThumbnailCacheStats(
        val hits: Int,
        val misses: Int,
        val evictions: Int,
        val retainedBytes: Int,
        val entryCount: Int,
        val maxBytes: Int,
    )

    /** Returns a caller-owned bitmap. Cached entries are process-only and bounded to 2 MiB. */
    fun thumbnail(context: Context, uri: Uri, sizePx: Int = 512, photo: LatestPhoto? = null): Bitmap? {
        val app = context.applicationContext
        if (!hasPermission(app) && uri.authority == MediaStore.AUTHORITY) {
            clearThumbnailCache()
            return null
        }
        if (uri.authority == MediaStore.AUTHORITY && (photo == null || !mediaItemStillValid(app, uri, photo))) {
            evictThumbnailSource(uri.toString())
            return null
        }
        val key = photo?.let { photoThumbnailCacheKey(uri.toString(), it, sizePx) }
        val cacheGeneration = synchronized(thumbnailCache) {
            thumbnailCacheGeneration
        }
        if (key != null) {
            synchronized(thumbnailCache) {
                val cached = thumbnailCache[key]
                if (cached != null && !cached.isRecycled) {
                    val copy = runCatching {
                        cached.copy(cached.config ?: Bitmap.Config.ARGB_8888, false)
                    }.getOrNull()
                    if (copy != null) {
                        val stillCurrent = synchronized(thumbnailCache) {
                            cacheGeneration == thumbnailCacheGeneration
                        }
                        if (!stillCurrent || (uri.authority == MediaStore.AUTHORITY &&
                                (accessLevel(app) == PhotoAccessLevel.DENIED ||
                                    !mediaItemStillValid(app, uri, photo)))
                        ) {
                            copy.recycle()
                            if (uri.authority == MediaStore.AUTHORITY) evictThumbnailSource(uri.toString())
                            return null
                        }
                        if (thumbnailCacheMetricsEnabled) thumbnailCacheHits++
                        return copy
                    }
                    thumbnailCache.remove(key)
                    thumbnailCacheBytes -= cached.allocationByteCount
                    if (!cached.isRecycled) cached.recycle()
                }
                if (thumbnailCacheMetricsEnabled) thumbnailCacheMisses++
            }
        }
        val decoded = try {
            app.contentResolver.loadThumbnail(
                uri,
                Size(sizePx, sizePx),
                CancellationSignal(),
            )
        } catch (_: Exception) {
            Log.w("LatestPhotoReader", "Unable to decode selected gallery thumbnail")
            if (uri.authority == MediaStore.AUTHORITY) clearThumbnailCache()
            return null
        }
        val cacheAllowed = uri.authority != MediaStore.AUTHORITY ||
            (hasPermission(app) && photo != null && mediaItemStillValid(app, uri, photo))
        val generationIsCurrent = synchronized(thumbnailCache) {
            cacheGeneration == thumbnailCacheGeneration
        }
        if (uri.authority == MediaStore.AUTHORITY && (!cacheAllowed || !generationIsCurrent)) {
            decoded.recycle()
            evictThumbnailSource(uri.toString())
            return null
        }
        if (key != null && cacheAllowed && generationIsCurrent) {
            retainThumbnail(key, decoded, cacheGeneration)
        }
        return decoded
    }

    private fun retainThumbnail(key: PhotoThumbnailCacheKey, bitmap: Bitmap, cacheGeneration: Long) {
        val copy = runCatching { bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, false) }
            .getOrNull() ?: return
        if (!shouldRetainPhotoThumbnail(copy.allocationByteCount, THUMBNAIL_CACHE_MAX_BYTES)) {
            copy.recycle()
            return
        }
        synchronized(thumbnailCache) {
            if (cacheGeneration != thumbnailCacheGeneration) {
                copy.recycle()
                return
            }
            thumbnailCache.remove(key)?.let { old ->
                thumbnailCacheBytes -= old.allocationByteCount
                if (!old.isRecycled) old.recycle()
            }
            while (thumbnailCacheBytes + copy.allocationByteCount > THUMBNAIL_CACHE_MAX_BYTES) {
                val eldest = thumbnailCache.entries.iterator()
                if (!eldest.hasNext()) break
                val entry = eldest.next()
                thumbnailCacheBytes -= entry.value.allocationByteCount
                entry.value.recycle()
                eldest.remove()
                if (thumbnailCacheMetricsEnabled) thumbnailCacheEvictions++
            }
            thumbnailCache[key] = copy
            thumbnailCacheBytes += copy.allocationByteCount
        }
    }

    fun thumbnailCacheStats(): ThumbnailCacheStats = synchronized(thumbnailCache) {
        ThumbnailCacheStats(
            hits = thumbnailCacheHits,
            misses = thumbnailCacheMisses,
            evictions = thumbnailCacheEvictions,
            retainedBytes = thumbnailCacheBytes,
            entryCount = thumbnailCache.size,
            maxBytes = THUMBNAIL_CACHE_MAX_BYTES,
        )
    }

    fun clearThumbnailCache() {
        synchronized(thumbnailCache) {
            clearThumbnailCacheLocked()
        }
    }

    private fun clearThumbnailCacheLocked(): Int {
        val bytes = thumbnailCacheBytes
        thumbnailCacheGeneration++
        thumbnailCache.values.forEach { if (!it.isRecycled) it.recycle() }
        thumbnailCache.clear()
        thumbnailCacheBytes = 0
        return bytes
    }

    private fun evictThumbnailSource(source: String) {
        synchronized(thumbnailCache) {
            var removed = false
            val iterator = thumbnailCache.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (entry.key.source == source) {
                    thumbnailCacheBytes -= entry.value.allocationByteCount
                    if (!entry.value.isRecycled) entry.value.recycle()
                    iterator.remove()
                    removed = true
                }
            }
            if (removed) thumbnailCacheGeneration++
        }
    }

    /** Resets only benchmark counters; it does not change production cache invalidation. */
    fun resetThumbnailCacheStats() {
        synchronized(thumbnailCache) {
            thumbnailCacheHits = 0
            thumbnailCacheMisses = 0
            thumbnailCacheEvictions = 0
            thumbnailCacheMetricsEnabled = true
        }
    }

    fun disableThumbnailCacheStats() {
        thumbnailCacheMetricsEnabled = false
    }

    data class MediaQueryStats(val count: Int)

    fun resetMediaQueryStats() {
        synchronized(thumbnailCache) {
            mediaQueryCount = 0
            mediaQueryMetricsEnabled = true
        }
    }

    fun mediaQueryStats(): MediaQueryStats = synchronized(thumbnailCache) {
        MediaQueryStats(mediaQueryCount)
    }

    fun disableMediaQueryStats() {
        mediaQueryMetricsEnabled = false
    }

    private fun recordMediaQuery() {
        if (mediaQueryMetricsEnabled) synchronized(thumbnailCache) { mediaQueryCount++ }
    }

    /** Clears process-only thumbnail copies and returns their cached allocation bytes. */
    fun trimMemory(): Int = synchronized(thumbnailCache) {
        clearThumbnailCacheLocked()
    }

    fun rememberDisplayed(context: Context, photo: LatestPhoto?) {
        if (photo != null) {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong(KEY_ID, photo.id)
                .putString(KEY_VOLUME, photo.volumeName)
                .putString(KEY_POOL_TOKEN, photo.recentPoolToken)
                .apply()
        }
    }

    private fun lastId(context: Context): Long =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_ID, 0L)

}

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
import android.util.Size
import android.util.Log
import androidx.core.content.ContextCompat

object LatestPhotoReader {
    private const val PREFS = "nimbule_polaroid"
    private const val KEY_ID = "photo_id"
    private const val POOL = 80
    private const val THUMBNAIL_CACHE_MAX_BYTES = 2 * 1024 * 1024
    private val thumbnailCache = object : LinkedHashMap<PhotoThumbnailCacheKey, Bitmap>(8, 0.75f, true) {}
    private var thumbnailCacheBytes = 0
    private var thumbnailCacheHits = 0
    private var thumbnailCacheMisses = 0
    private var thumbnailCacheEvictions = 0
    private var thumbnailCacheGeneration = 0L
    @Volatile private var thumbnailCacheMetricsEnabled = false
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

    fun hasPermission(context: Context): Boolean {
        if (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_IMAGES,
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            return true
        }
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun permissionsToRequest(): Array<String> = arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
    )

    fun current(context: Context): Pair<LatestPhoto, Uri>? {
        val id = lastId(context)
        if (id > 0L) {
            lookup(context, id)?.let { return it }
        }
        return nextRandom(context)
    }

    /** Selects the next photo without advancing the displayed-photo marker until rendering succeeds. */
    fun nextRandom(context: Context): Pair<LatestPhoto, Uri>? {
        val pool = recent(context)
        if (pool.isEmpty()) return null
        val avoid = lastId(context)
        return pool.filter { it.first.id != avoid }.ifEmpty { pool }.random()
    }

    fun lastDisplayedId(context: Context): Long = lastId(context)

    fun recent(context: Context, limit: Int = POOL): List<Pair<LatestPhoto, Uri>> =
        queryRecent(context, limit).photos

    fun queryRecent(context: Context, limit: Int = POOL): PhotoQuery {
        if (!hasPermission(context)) {
            clearThumbnailCache()
            return PhotoQuery(emptyList(), succeeded = true)
        }
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.GENERATION_MODIFIED,
        )
        val sort = "${MediaStore.Images.Media.DATE_TAKEN} DESC"
        val out = ArrayList<Pair<LatestPhoto, Uri>>(limit)
        try {
        context.contentResolver.query(collection, projection, null, null, sort)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val takenCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
            val addedCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val pathCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.RELATIVE_PATH)
            val modifiedCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
            val generationCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.GENERATION_MODIFIED)
            while (cursor.moveToNext() && out.size < limit) {
                val path = cursor.getString(pathCol).orEmpty()
                if (LatestPhotoCopy.isScreenshotPath(path)) continue
                val id = cursor.getLong(idCol)
                val taken = cursor.getLong(takenCol).takeIf { it > 0L }
                    ?: cursor.getLong(addedCol) * 1000L
                val uri = ContentUris.withAppendedId(collection, id)
                out.add(
                    LatestPhoto(
                        id = id,
                        takenEpochMs = taken,
                        generationModified = cursor.getLong(generationCol),
                        modifiedAtEpochSec = cursor.getLong(modifiedCol),
                    ) to uri,
                )
            }
        }
        } catch (error: SecurityException) {
            Log.w("NimbulePolaroid", "Media access was revoked during photo query", error)
            clearThumbnailCache()
            return PhotoQuery(emptyList(), succeeded = false)
        } catch (error: RuntimeException) {
            Log.w("NimbulePolaroid", "Media provider photo query failed", error)
            return PhotoQuery(emptyList(), succeeded = false)
        }
        return PhotoQuery(out, succeeded = true)
    }

    private fun lookup(context: Context, id: Long): Pair<LatestPhoto, Uri>? {
        if (!hasPermission(context)) return null
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val uri = ContentUris.withAppendedId(collection, id)
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.GENERATION_MODIFIED,
        )
        try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return null
                val takenCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
                val addedCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val modifiedCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                val generationCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.GENERATION_MODIFIED)
                val taken = cursor.getLong(takenCol).takeIf { it > 0L }
                    ?: cursor.getLong(addedCol) * 1000L
                return LatestPhoto(
                    id = id,
                    takenEpochMs = taken,
                    generationModified = cursor.getLong(generationCol),
                    modifiedAtEpochSec = cursor.getLong(modifiedCol),
                ) to uri
            }
        } catch (error: SecurityException) {
            Log.w("NimbulePolaroid", "Media access was revoked during photo lookup", error)
            clearThumbnailCache()
        } catch (error: RuntimeException) {
            Log.w("NimbulePolaroid", "Media provider photo lookup failed", error)
        }
        return null
    }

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
        val key = photo?.let { photoThumbnailCacheKey(uri.toString(), it, sizePx) }
        val cacheGeneration = if (key == null) 0L else synchronized(thumbnailCache) {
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
        val cacheAllowed = uri.authority != MediaStore.AUTHORITY || hasPermission(app)
        val generationIsCurrent = synchronized(thumbnailCache) {
            cacheGeneration == thumbnailCacheGeneration
        }
        if (key != null && cacheAllowed && generationIsCurrent) {
            retainThumbnail(key, decoded, cacheGeneration)
        }
        return decoded
    }

    private fun retainThumbnail(key: PhotoThumbnailCacheKey, bitmap: Bitmap, cacheGeneration: Long) {
        val bytes = bitmap.allocationByteCount
        if (!shouldRetainPhotoThumbnail(bytes, THUMBNAIL_CACHE_MAX_BYTES)) return
        val copy = runCatching { bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, false) }
            .getOrNull() ?: return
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
            thumbnailCacheGeneration++
            thumbnailCache.values.forEach { if (!it.isRecycled) it.recycle() }
            thumbnailCache.clear()
            thumbnailCacheBytes = 0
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

    fun rememberDisplayed(context: Context, photo: LatestPhoto?) {
        if (photo != null) saveId(context, photo.id)
    }

    private fun lastId(context: Context): Long =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_ID, 0L)

    private fun saveId(context: Context, id: Long) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_ID, id)
            .apply()
    }
}

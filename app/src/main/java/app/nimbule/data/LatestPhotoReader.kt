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
        if (!hasPermission(context)) return PhotoQuery(emptyList(), succeeded = true)
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.RELATIVE_PATH,
        )
        val sort = "${MediaStore.Images.Media.DATE_TAKEN} DESC"
        val out = ArrayList<Pair<LatestPhoto, Uri>>(limit)
        try {
        context.contentResolver.query(collection, projection, null, null, sort)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val takenCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
            val addedCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val pathCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.RELATIVE_PATH)
            while (cursor.moveToNext() && out.size < limit) {
                val path = cursor.getString(pathCol).orEmpty()
                if (LatestPhotoCopy.isScreenshotPath(path)) continue
                val id = cursor.getLong(idCol)
                val taken = cursor.getLong(takenCol).takeIf { it > 0L }
                    ?: cursor.getLong(addedCol) * 1000L
                val uri = ContentUris.withAppendedId(collection, id)
                out.add(LatestPhoto(id, taken) to uri)
            }
        }
        } catch (error: SecurityException) {
            Log.w("NimbulePolaroid", "Media access was revoked during photo query", error)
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
        )
        try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return null
                val takenCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
                val addedCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val taken = cursor.getLong(takenCol).takeIf { it > 0L }
                    ?: cursor.getLong(addedCol) * 1000L
                return LatestPhoto(id, taken) to uri
            }
        } catch (error: SecurityException) {
            Log.w("NimbulePolaroid", "Media access was revoked during photo lookup", error)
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

    fun thumbnail(context: Context, uri: Uri, sizePx: Int = 512): Bitmap? = try {
        context.contentResolver.loadThumbnail(
            uri,
            Size(sizePx, sizePx),
            CancellationSignal(),
        )
    } catch (_: Exception) {
        Log.w("LatestPhotoReader", "Unable to decode selected gallery thumbnail")
        null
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

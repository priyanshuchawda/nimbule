package app.nimbule.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.provider.MediaStore
import android.util.Size
import androidx.core.content.ContextCompat

object LatestPhotoReader {
    private const val PREFS = "nimbule_polaroid"
    private const val KEY_ID = "photo_id"
    private const val POOL = 80

    fun hasPermission(context: Context): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED) {
            return true
        }
        if (Build.VERSION.SDK_INT >= 34) {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            ) == PackageManager.PERMISSION_GRANTED
        }
        return false
    }

    fun permissionToRequest(): String =
        if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    fun current(context: Context): Pair<LatestPhoto, Uri>? {
        val id = lastId(context)
        if (id > 0L) {
            recent(context).firstOrNull { it.first.id == id }?.let { return it }
        }
        return random(context)
    }

    fun random(context: Context): Pair<LatestPhoto, Uri>? {
        val pool = recent(context)
        if (pool.isEmpty()) return null
        val avoid = lastId(context)
        val pick = pool.filter { it.first.id != avoid }.ifEmpty { pool }.random()
        saveId(context, pick.first.id)
        return pick
    }

    fun recent(context: Context, limit: Int = POOL): List<Pair<LatestPhoto, Uri>> {
        if (!hasPermission(context)) return emptyList()
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.RELATIVE_PATH,
        )
        val sort = "${MediaStore.Images.Media.DATE_TAKEN} DESC"
        val out = ArrayList<Pair<LatestPhoto, Uri>>(limit)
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
        return out
    }

    fun viewIntent(uri: Uri?): Intent {
        val intent = if (uri != null) {
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "image/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_VIEW, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        }
        return intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun thumbnail(context: Context, uri: Uri, sizePx: Int = 512): Bitmap? = try {
        context.contentResolver.loadThumbnail(
            uri,
            Size(sizePx, sizePx),
            CancellationSignal(),
        )
    } catch (_: Exception) {
        null
    }

    private fun lastId(context: Context): Long =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_ID, 0L)

    private fun saveId(context: Context, id: Long) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_ID, id)
            .commit()
    }
}

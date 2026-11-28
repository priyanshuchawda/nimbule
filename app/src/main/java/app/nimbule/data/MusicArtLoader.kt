package app.nimbule.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.net.Uri
import android.service.notification.StatusBarNotification
import androidx.core.os.BundleCompat
import androidx.core.graphics.drawable.toBitmap
import java.net.HttpURLConnection
import java.net.URL

/** Album art from MediaMetadata bitmaps, URIs, notifications, or app icon. */
object MusicArtLoader {
    private var cachedMetadataUri: String? = null
    private var cachedMetadataArt: Bitmap? = null

    fun extractAndSave(context: Context, meta: MediaMetadata, packageName: String? = null) {
        val bmp = loadFromMetadata(context, meta) ?: packageName?.let { appIcon(context, it) }
        MusicArtStore.save(context, bmp)
    }

    fun fromNotification(context: Context, sbn: StatusBarNotification): Bitmap? {
        val n = sbn.notification
        n.getLargeIcon()?.let { icon ->
            icon.loadDrawable(context)?.toBitmapOrNull()?.let { return it }
        }
        val extras = n.extras
        extras?.let {
            BundleCompat.getParcelable(it, android.app.Notification.EXTRA_PICTURE, Bitmap::class.java)?.let { bmp ->
                return bmp
            }
            // Keep reading legacy raw-bitmap large icons after checking Notification.getLargeIcon().
            BundleCompat.getParcelable(it, "android.largeIcon", Bitmap::class.java)?.let { bmp ->
                return bmp
            }
        }
        return null
    }

    fun loadFromMetadata(context: Context, meta: MediaMetadata): Bitmap? {
        meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)?.let { return it }
        meta.getBitmap(MediaMetadata.METADATA_KEY_ART)?.let { return it }
        meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)?.let { return it }

        val uri = meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: meta.getString(MediaMetadata.METADATA_KEY_ART_URI)
            ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
        if (uri != null) {
            synchronized(this) {
                if (cachedMetadataUri == uri && cachedMetadataArt != null) {
                    return cachedMetadataArt
                }
            }
            val loaded = loadFromUri(context, uri)
            synchronized(this) {
                cachedMetadataUri = uri
                cachedMetadataArt = loaded
            }
            return loaded
        }
        return null
    }

    fun appIcon(context: Context, packageName: String): Bitmap? {
        return try {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            drawable.toBitmapOrNull(256, 256)
        } catch (_: Exception) {
            null
        }
    }

    private fun loadFromUri(context: Context, uriStr: String): Bitmap? {
        return try {
            val parsed = Uri.parse(uriStr)
            when (parsed.scheme?.lowercase()) {
                "content", "file", "android.resource" -> {
                    val busted = parsed.buildUpon()
                        .appendQueryParameter("_nb", System.nanoTime().toString())
                        .build()
                    context.contentResolver.openInputStream(busted)?.use { decode(it) }
                        ?: context.contentResolver.openInputStream(parsed)?.use { decode(it) }
                }
                "http", "https" -> download(uriStr)
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun download(url: String): Bitmap? {
        return try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4_000
                readTimeout = 4_000
                instanceFollowRedirects = true
                useCaches = false
                setRequestProperty("Cache-Control", "no-cache")
            }
            conn.inputStream.use { decode(it) }
        } catch (_: Exception) {
            null
        }
    }

    private fun decode(stream: java.io.InputStream): Bitmap? =
        BitmapFactory.decodeStream(stream)

    private fun Drawable.toBitmapOrNull(width: Int = intrinsicWidth.coerceAtLeast(1), height: Int = intrinsicHeight.coerceAtLeast(1)): Bitmap? {
        return try {
            if (this is BitmapDrawable && bitmap != null) return bitmap
            val w = if (width > 0) width else 128
            val h = if (height > 0) height else 128
            toBitmap(w, h, Bitmap.Config.ARGB_8888)
        } catch (_: Exception) {
            null
        }
    }
}

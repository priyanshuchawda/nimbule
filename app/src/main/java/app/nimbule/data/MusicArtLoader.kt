package app.nimbule.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.net.Uri
import android.service.notification.StatusBarNotification
import androidx.core.os.BundleCompat
import androidx.core.graphics.drawable.toBitmap
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

/** Album art from MediaMetadata bitmaps, URIs, notifications, or app icon. */
object MusicArtLoader {
    private const val MAX_ART_DIMENSION_PX = 512
    private var cachedMetadataUri: String? = null
    private var cachedMetadataArt: Bitmap? = null

    fun extractAndSave(context: Context, meta: MediaMetadata, packageName: String? = null) {
        val bmp = loadFromMetadata(context, meta) ?: packageName?.let { appIcon(context, it) }
        MusicArtStore.save(context, bmp)
    }

    fun fromNotification(context: Context, sbn: StatusBarNotification): Bitmap? {
        val n = sbn.notification
        n.getLargeIcon()?.let { icon ->
            icon.loadDrawable(context)?.toBitmapOrNull()?.let { return bound(it) }
        }
        val extras = n.extras
        extras?.let {
            BundleCompat.getParcelable(it, android.app.Notification.EXTRA_PICTURE, Bitmap::class.java)?.let { bmp ->
                return bound(bmp)
            }
            // Keep reading legacy raw-bitmap large icons after checking Notification.getLargeIcon().
            BundleCompat.getParcelable(it, "android.largeIcon", Bitmap::class.java)?.let { bmp ->
                return bound(bmp)
            }
        }
        return null
    }

    fun loadFromMetadata(context: Context, meta: MediaMetadata): Bitmap? {
        meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)?.let { return bound(it) }
        meta.getBitmap(MediaMetadata.METADATA_KEY_ART)?.let { return bound(it) }
        meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)?.let { return bound(it) }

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
                    decodeUri(context, busted) ?: decodeUri(context, parsed)
                }
                "http", "https" -> download(uriStr)
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun download(url: String): Bitmap? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4_000
                readTimeout = 4_000
                instanceFollowRedirects = true
                useCaches = false
                setRequestProperty("Cache-Control", "no-cache")
            }
            conn.inputStream.use { bound(BitmapFactory.decodeStream(it)) }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun decodeUri(context: Context, uri: Uri): Bitmap? = try {
        val source = when (uri.scheme?.lowercase()) {
            "file" -> uri.path?.let { ImageDecoder.createSource(File(it)) }
            "content", "android.resource" -> ImageDecoder.createSource(context.contentResolver, uri)
            else -> null
        } ?: return null
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val size = boundedArtDimensions(info.size.width, info.size.height)
            decoder.setTargetSize(size.first, size.second)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } catch (_: Exception) {
        null
    }

    internal fun bound(bitmap: Bitmap?): Bitmap? {
        bitmap ?: return null
        val size = boundedArtDimensions(bitmap.width, bitmap.height)
        if (size.first == bitmap.width && size.second == bitmap.height) return bitmap
        return try {
            Bitmap.createScaledBitmap(bitmap, size.first, size.second, true)
        } catch (_: Exception) {
            bitmap
        }
    }

    internal fun boundedArtDimensions(width: Int, height: Int): Pair<Int, Int> {
        require(width > 0 && height > 0)
        val scale = minOf(1f, MAX_ART_DIMENSION_PX.toFloat() / maxOf(width, height))
        return (width * scale).roundToInt().coerceAtLeast(1) to
            (height * scale).roundToInt().coerceAtLeast(1)
    }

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

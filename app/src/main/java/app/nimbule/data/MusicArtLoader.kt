package app.nimbule.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.net.Uri
import android.service.notification.StatusBarNotification
import androidx.core.os.BundleCompat
import androidx.core.graphics.drawable.toBitmap
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

/** Album art from MediaMetadata bitmaps, URIs, notifications, or app icon. */
object MusicArtLoader {
    private const val MAX_ART_DIMENSION_PX = 512
    private const val MAX_ENCODED_ART_BYTES = 16 * 1024 * 1024
    private var cachedMetadataKey: String? = null
    private var cachedMetadataArt: Bitmap? = null
    private val metadataCacheEpoch = MusicArtCacheEpoch()

    fun extractAndSave(context: Context, meta: MediaMetadata, packageName: String? = null) {
        val sessionArtwork = loadFromMetadata(context, meta, packageName)
        val bmp = sessionArtwork ?: packageName?.let { appIcon(context, it) }
        val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty()
        val artUri = meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: meta.getString(MediaMetadata.METADATA_KEY_ART_URI)
            ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI).orEmpty()
        val pkg = packageName.orEmpty()
        MusicArtStore.save(
            context,
            bmp,
            identity = MusicArtIdentity.forMetadata(
                pkg,
                meta.getString(MediaMetadata.METADATA_KEY_MEDIA_ID).orEmpty(),
                title,
                artist,
                artUri,
            ),
            fallbackIdentity = MusicArtIdentity.forNotification(pkg, title, artist),
            source = if (sessionArtwork != null) MusicArtStore.Source.SESSION else MusicArtStore.Source.APP_ICON,
        )
    }

    fun fromNotification(context: Context, sbn: StatusBarNotification): Bitmap? {
        val n = sbn.notification
        n.getLargeIcon()?.let { icon ->
            icon.loadDrawable(context)?.toBitmapOrNull()?.let { bound(it)?.let { bounded -> return bounded } }
        }
        val extras = n.extras
        extras?.let {
            BundleCompat.getParcelable(it, android.app.Notification.EXTRA_PICTURE, Bitmap::class.java)?.let { bmp ->
                bound(bmp)?.let { bounded -> return bounded }
            }
            // Keep reading legacy raw-bitmap large icons after checking Notification.getLargeIcon().
            BundleCompat.getParcelable(it, "android.largeIcon", Bitmap::class.java)?.let { bmp ->
                bound(bmp)?.let { bounded -> return bounded }
            }
        }
        return null
    }

    fun loadFromMetadata(
        context: Context,
        meta: MediaMetadata,
        sourcePackage: String? = null,
    ): Bitmap? {
        listOf(
            MediaMetadata.METADATA_KEY_ALBUM_ART,
            MediaMetadata.METADATA_KEY_ART,
            MediaMetadata.METADATA_KEY_DISPLAY_ICON,
        ).forEach { key ->
            meta.getBitmap(key)?.let { bitmap -> bound(bitmap)?.let { return it } }
        }

        val uri = meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: meta.getString(MediaMetadata.METADATA_KEY_ART_URI)
            ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
        if (uri != null) {
            val cacheKey = listOf(
                sourcePackage.orEmpty(),
                uri,
                meta.getString(MediaMetadata.METADATA_KEY_MEDIA_ID).orEmpty(),
                meta.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(),
                meta.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
                meta.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty(),
            ).joinToString("\u0000")
            val cacheGeneration = synchronized(this) {
                if (cachedMetadataKey == cacheKey && cachedMetadataArt != null) {
                    return cachedMetadataArt
                }
                metadataCacheEpoch.capture()
            }
            val loaded = loadFromUri(context, Uri.parse(uri))
            synchronized(this) {
                if (metadataCacheEpoch.isCurrent(cacheGeneration)) {
                    cachedMetadataKey = cacheKey
                    cachedMetadataArt = loaded
                }
            }
            return loaded
        }
        return null
    }

    fun invalidateMetadataCache() {
        trimMemory()
    }

    /** Drops the one decoded metadata image retained for reuse; callers may still hold it. */
    fun trimMemory(): Int {
        synchronized(this) {
            val bytes = cachedMetadataArt?.allocationByteCount ?: 0
            metadataCacheEpoch.invalidate()
            cachedMetadataKey = null
            cachedMetadataArt = null
            return bytes
        }
    }

    fun appIcon(context: Context, packageName: String): Bitmap? {
        return try {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            drawable.toBitmapOrNull(256, 256)
        } catch (_: Exception) {
            null
        }
    }

    internal fun loadFromUri(context: Context, uri: Uri): Bitmap? {
        return try {
            when (uri.scheme?.lowercase()) {
                "content", "file", "android.resource" -> {
                    val busted = uri.buildUpon()
                        .appendQueryParameter("_nb", System.nanoTime().toString())
                        .build()
                    decodeUri(context, busted) ?: decodeUri(context, uri)
                }
                "http", "https" -> download(uri.toString())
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
            if (conn.contentLengthLong > MAX_ENCODED_ART_BYTES) return null
            val bytes = conn.inputStream.use(::readBounded)
            decodeBytes(bytes)
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    internal fun decodeUri(context: Context, uri: Uri): Bitmap? = try {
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
            null
        }
    }

    private class BoundedArtworkOutputStream : ByteArrayOutputStream(16 * 1024) {
        fun asByteBuffer(): ByteBuffer = ByteBuffer.wrap(buf, 0, count).slice()
    }

    private fun readBounded(input: java.io.InputStream): ByteBuffer {
        val output = BoundedArtworkOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > MAX_ENCODED_ART_BYTES) throw IOException("Artwork exceeds encoded-size limit")
            output.write(buffer, 0, count)
        }
        return output.asByteBuffer()
    }

    private fun decodeBytes(bytes: ByteBuffer): Bitmap? = try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(bytes)) { decoder, info, _ ->
            val size = boundedArtDimensions(info.size.width, info.size.height)
            decoder.setTargetSize(size.first, size.second)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } catch (_: Exception) {
        null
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

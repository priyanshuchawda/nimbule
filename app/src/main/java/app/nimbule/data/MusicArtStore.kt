package app.nimbule.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import java.io.File
import java.io.FileOutputStream

/** Latest album art on disk — unique filename per hash so Glance cannot reuse a stale bitmap. */
object MusicArtStore {
    private const val POINTER = "nimbule_album_art_pointer.txt"
    private const val TITLE_POINTER = "nimbule_album_art_title.txt"
    private const val LEGACY = "nimbule_album_art.jpg"
    @Volatile private var cachedName: String? = null
    @Volatile private var cachedBitmap: Bitmap? = null

    @Synchronized
    fun save(context: Context, bitmap: Bitmap?, title: String? = null): String {
        if (bitmap == null) {
            clear(context)
            return ""
        }
        val hash = fingerprint(bitmap)
        val dest = File(context.filesDir, "nimbule_art_$hash.jpg")
        val alreadyCurrent = currentFile(context)?.name == dest.name &&
            (title.isNullOrBlank() || boundTitle(context) == title)
        if (alreadyCurrent && dest.exists()) return hash
        if (!dest.exists()) {
            val scaled = if (bitmap.width > 512 || bitmap.height > 512) {
                val s = 512f / maxOf(bitmap.width, bitmap.height)
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * s).toInt().coerceAtLeast(1),
                    (bitmap.height * s).toInt().coerceAtLeast(1),
                    true,
                )
            } else {
                bitmap
            }
            FileOutputStream(dest).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            if (scaled !== bitmap) scaled.recycle()
        }
        pointerFile(context).writeText(dest.name)
        if (!title.isNullOrBlank()) bindTitle(context, title)
        File(context.filesDir, LEGACY).delete()
        pruneOld(context, keep = dest.name)
        if (cachedName != dest.name) clearCache()
        return hash
    }

    fun bindTitle(context: Context, title: String) {
        titleFile(context).writeText(title)
    }

    fun boundTitle(context: Context): String {
        val f = titleFile(context)
        if (!f.exists()) return ""
        return f.readText().trim()
    }

    /** Cheap notification-art guard that avoids decoding the same title repeatedly. */
    fun hasCurrentArtForTitle(context: Context, title: String): Boolean {
        if (currentFile(context) == null) return false
        return title.isBlank() || boundTitle(context) == title
    }

    /** Load current art only when it belongs to [expectedTitle] (avoids last-track thumb on skip). */
    @Synchronized
    fun load(context: Context, expectedTitle: String? = null): Bitmap? {
        if (expectedTitle != null) {
            val bound = boundTitle(context)
            if (bound.isNotBlank() && bound != expectedTitle) return null
        }
        val named = currentFile(context) ?: File(context.filesDir, LEGACY).takeIf { it.exists() }
        if (named == null || !named.exists()) return null
        if (cachedName == named.name) return cachedBitmap
        val decoded = BitmapFactory.decodeFile(named.absolutePath)
        cachedName = named.name
        cachedBitmap = decoded
        return decoded
    }

    fun currentHash(context: Context): String {
        val name = currentFile(context)?.name ?: return ""
        return name.removePrefix("nimbule_art_").removeSuffix(".jpg")
    }

    fun clear(context: Context) {
        clearCache()
        pointerFile(context).delete()
        titleFile(context).delete()
        File(context.filesDir, LEGACY).delete()
        context.filesDir.listFiles { f -> f.name.startsWith("nimbule_art_") }?.forEach { it.delete() }
    }

    private fun clearCache() {
        cachedName = null
        cachedBitmap = null
    }

    fun fingerprint(bitmap: Bitmap): String {
        val w = bitmap.width
        val h = bitmap.height
        var acc = w * 31L + h
        val stepX = (w / 8).coerceAtLeast(1)
        val stepY = (h / 8).coerceAtLeast(1)
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                acc = acc * 31 + (AndroidColor.red(bitmap.getPixel(x, y)) and 0xFF)
                acc = acc * 31 + (AndroidColor.green(bitmap.getPixel(x, y)) and 0xFF)
                acc = acc * 31 + (AndroidColor.blue(bitmap.getPixel(x, y)) and 0xFF)
                x += stepX
            }
            y += stepY
        }
        return acc.toULong().toString(16)
    }

    private fun currentFile(context: Context): File? {
        val pointer = pointerFile(context)
        if (!pointer.exists()) return null
        val name = pointer.readText().trim()
        if (name.isBlank()) return null
        return File(context.filesDir, name).takeIf { it.exists() }
    }

    private fun pointerFile(context: Context) = File(context.filesDir, POINTER)

    private fun titleFile(context: Context) = File(context.filesDir, TITLE_POINTER)

    private fun pruneOld(context: Context, keep: String) {
        context.filesDir.listFiles { f ->
            f.name.startsWith("nimbule_art_") && f.name != keep
        }?.forEach { it.delete() }
    }
}

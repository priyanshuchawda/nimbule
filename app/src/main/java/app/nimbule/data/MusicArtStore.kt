package app.nimbule.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream

object MusicArtStore {
    private fun file(context: Context) = File(context.filesDir, "nimbule_album_art.jpg")

    fun save(context: Context, bitmap: Bitmap?) {
        val f = file(context)
        if (bitmap == null) {
            if (f.exists()) f.delete()
            return
        }
        val scaled = if (bitmap.width > 512 || bitmap.height > 512) {
            val s = 512f / maxOf(bitmap.width, bitmap.height)
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * s).toInt().coerceAtLeast(1),
                (bitmap.height * s).toInt().coerceAtLeast(1),
                true,
            )
        } else bitmap
        FileOutputStream(f).use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
        }
        if (scaled !== bitmap) scaled.recycle()
    }

    fun load(context: Context): Bitmap? {
        val f = file(context)
        if (!f.exists()) return null
        return BitmapFactory.decodeFile(f.absolutePath)
    }

    fun clear(context: Context) {
        val f = file(context)
        if (f.exists()) f.delete()
    }
}

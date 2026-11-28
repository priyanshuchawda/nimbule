package app.nimbule.ui

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.annotation.SuppressLint
import kotlin.math.max

/**
 * Samples the live wallpaper so widgets can pick a glass family (light/dark)
 * and a faint tint. The last applied Nimbule wallpaper is remembered so Glance
 * does not wait on WallpaperManager.
 */
object WallpaperProbe {
    data class Sample(
        val luminance: Float,
        val tint: Int,
        val saturation: Float,
    )

    @Volatile
    var last: Sample? = null
        private set

    @Volatile
    var lastWallpaperId: String? = null
        private set

    fun remember(bitmap: Bitmap, context: Context? = null, wallpaperId: String? = null) {
        val sampled = sample(bitmap)
        last = sampled
        if (wallpaperId != null) lastWallpaperId = wallpaperId
        if (context != null) persist(context, sampled, wallpaperId ?: lastWallpaperId)
    }

    fun rememberWallpaperId(context: Context, id: String) {
        lastWallpaperId = id
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("id", id)
            .commit()
    }

    fun wallpaperId(context: Context): String? {
        lastWallpaperId?.let { return it }
        val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("id", null)
        lastWallpaperId = stored
        return stored
    }

    fun current(context: Context): Sample {
        last?.let { return it }
        load(context)?.let {
            last = it
            return it
        }
        val live = sampleLive(context)
        if (live != null) {
            last = live
            persist(context, live, lastWallpaperId)
            return live
        }
        return Sample(luminance = 0.52f, tint = 0xFF8A9098.toInt(), saturation = 0.08f)
    }

    private fun persist(context: Context, sample: Sample, wallpaperId: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putFloat("lum", sample.luminance)
            .putInt("tint", sample.tint)
            .putFloat("sat", sample.saturation)
            .apply {
                if (wallpaperId != null) putString("id", wallpaperId)
            }
            .commit()
    }

    private fun load(context: Context): Sample? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.contains("lum")) return null
        return Sample(
            luminance = prefs.getFloat("lum", 0.5f),
            tint = prefs.getInt("tint", 0xFF808080.toInt()),
            saturation = prefs.getFloat("sat", 0f),
        )
    }

    private const val PREFS = "nimbule_wallpaper_probe"

    fun sample(bitmap: Bitmap): Sample {
        val w = 24
        val h = 48
        val scaled = Bitmap.createScaledBitmap(bitmap, w, h, true)
        var ySum = 0.0
        var rSum = 0.0
        var gSum = 0.0
        var bSum = 0.0
        var weightSum = 0.0
        for (x in 2 until w - 2) {
            for (y in 2 until h - 2) {
                val c = scaled.getPixel(x, y)
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val fy = y / h.toFloat()
                // Widgets sit in the upper-middle of the home page.
                val weight = when {
                    fy in 0.12f..0.62f -> 2.4
                    else -> 1.0
                }
                ySum += WallpaperTone.luminance(c) * weight
                rSum += r * weight
                gSum += g * weight
                bSum += b * weight
                weightSum += weight
            }
        }
        if (scaled !== bitmap) scaled.recycle()
        if (weightSum <= 0.0) {
            return Sample(0.5f, 0xFF808080.toInt(), 0f)
        }
        val lum = (ySum / weightSum).toFloat()
        val r = (rSum / weightSum).toInt().coerceIn(0, 255)
        val g = (gSum / weightSum).toInt().coerceIn(0, 255)
        val b = (bSum / weightSum).toInt().coerceIn(0, 255)
        val maxC = max(r, max(g, b))
        val minC = minOf(r, g, b)
        val sat = if (maxC == 0) 0f else (maxC - minC) / maxC.toFloat()
        val tint = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        return Sample(lum, tint, sat)
    }

    // Reading the active wallpaper is best-effort; protected devices are handled below.
    @SuppressLint("MissingPermission")
    private fun sampleLive(context: Context): Sample? {
        return try {
            val wm = WallpaperManager.getInstance(context)
            val drawable = wm.drawable ?: return null
            val bmp = drawableToBitmap(drawable) ?: return null
            try {
                sample(bmp)
            } finally {
                if (bmp !== (drawable as? BitmapDrawable)?.bitmap) bmp.recycle()
            }
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun drawableToBitmap(drawable: Drawable): Bitmap? {
        if (drawable is BitmapDrawable && drawable.bitmap != null) return drawable.bitmap
        val w = drawable.intrinsicWidth.coerceAtLeast(8)
        val h = drawable.intrinsicHeight.coerceAtLeast(8)
        val bmp = Bitmap.createBitmap(w.coerceAtMost(256), h.coerceAtMost(512), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bmp
    }
}

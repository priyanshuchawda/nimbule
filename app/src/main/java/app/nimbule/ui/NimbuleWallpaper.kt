package app.nimbule.ui

import android.app.WallpaperManager
import android.content.Context
import android.graphics.BitmapFactory
import app.nimbule.R

data class WallpaperOption(
    val id: String,
    val title: String,
    val blurb: String,
    val drawableRes: Int,
)

object NimbuleWallpaper {
    val pack: List<WallpaperOption> = listOf(
        WallpaperOption(
            id = "botanical",
            title = "Botanical",
            blurb = "Pale leaves · dark glass cards · top-left info zone",
            drawableRes = R.drawable.wallpaper_botanical,
        ),
        WallpaperOption(
            id = "futuristic",
            title = "Futuristic",
            blurb = "Deep space · neon orb · white text on black glass",
            drawableRes = R.drawable.wallpaper_futuristic,
        ),
        WallpaperOption(
            id = "evening",
            title = "Evening petals",
            blurb = "Purple florals · clear mid band for the clock",
            drawableRes = R.drawable.wallpaper_evening,
        ),
        WallpaperOption(
            id = "dusk",
            title = "Dusk",
            blurb = "Warm horizon · soft purple/orange mood",
            drawableRes = R.drawable.wallpaper_dusk,
        ),
    )

    fun apply(context: Context, drawableRes: Int): Boolean {
        return try {
            val bmp = BitmapFactory.decodeResource(context.resources, drawableRes) ?: return false
            WallpaperManager.getInstance(context).setBitmap(bmp)
            true
        } catch (_: Exception) {
            false
        }
    }

    @Deprecated("Use apply with pack option")
    fun applySoftAbstract(context: Context): Boolean =
        apply(context, R.drawable.wallpaper_evening)
}

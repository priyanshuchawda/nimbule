package app.nimbule.ui

import android.app.WallpaperManager
import android.content.Context
import android.graphics.BitmapFactory

data class WallpaperOption(
    val id: String,
    val title: String,
    val blurb: String,
    /** Path under assets/, e.g. wallpapers/pixel_garden.jpg */
    val assetPath: String,
)

/**
 * Curated real Pixel wallpapers (from ~/Pixel-Wallpapers) chosen for widget composition:
 * calm info zones + strong Material You color extraction.
 */
object NimbuleWallpaper {
    val pack: List<WallpaperOption> = listOf(
        WallpaperOption(
            id = "pixel_garden",
            title = "Pixel Garden",
            blurb = "Cream leaves · quiet center · dark text on light glass",
            assetPath = "wallpapers/pixel_garden.jpg",
        ),
        WallpaperOption(
            id = "pixel_floral_soft",
            title = "Soft Floral",
            blurb = "Classic Pixel macro · pale top-left · orange/purple accents",
            assetPath = "wallpapers/pixel_floral_soft.jpg",
        ),
        WallpaperOption(
            id = "pixel_floral_blue",
            title = "Blue Bloom",
            blurb = "Peach on cobalt · dark glass along the sides",
            assetPath = "wallpapers/pixel_floral_blue.jpg",
        ),
        WallpaperOption(
            id = "pixel_floral_night",
            title = "Floral Night",
            blurb = "Same flower, dark · white ink · neon accents",
            assetPath = "wallpapers/pixel_floral_night.jpg",
        ),
        WallpaperOption(
            id = "pixel_dunes",
            title = "Indigo Dunes",
            blurb = "Purple sky for glance · warm dunes below the fold",
            assetPath = "wallpapers/pixel_dunes.jpg",
        ),
        WallpaperOption(
            id = "pixel_ink",
            title = "Liquid Ink",
            blurb = "Black void top-left · night glass + icy accents",
            assetPath = "wallpapers/pixel_ink.jpg",
        ),
        WallpaperOption(
            id = "pixel_motif",
            title = "Pieces of G",
            blurb = "Motif geometry · empty sides for cards",
            assetPath = "wallpapers/pixel_motif.jpg",
        ),
        WallpaperOption(
            id = "pixel_chlorophyll",
            title = "Chlorophyll",
            blurb = "Deep botanical · dark glass · lime accents",
            assetPath = "wallpapers/pixel_chlorophyll.jpg",
        ),
    )

    fun apply(context: Context, option: WallpaperOption): Boolean =
        applyAsset(context, option.assetPath)

    fun applyAsset(context: Context, assetPath: String): Boolean {
        return try {
            context.assets.open(assetPath).use { stream ->
                val bmp = BitmapFactory.decodeStream(stream) ?: return false
                WallpaperManager.getInstance(context).setBitmap(bmp)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    @Deprecated("Use pack options")
    fun applySoftAbstract(context: Context): Boolean =
        apply(context, pack.first { it.id == "pixel_floral_soft" })
}

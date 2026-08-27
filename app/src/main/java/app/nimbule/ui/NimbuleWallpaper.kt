package app.nimbule.ui

import android.app.WallpaperManager
import android.content.Context
import android.graphics.BitmapFactory

data class WallpaperOption(
    val id: String,
    val title: String,
    val blurb: String,
    val assetPath: String,
)

/**
 * Curated Pixel wallpapers — botanical light first (dark glass contrast),
 * then landscapes / motif / night.
 */
object NimbuleWallpaper {
    val pack: List<WallpaperOption> = listOf(
        WallpaperOption("pixel_moth_orchid", "Moth Orchid", "Pixel 6 Pro botanical light · dark glass", "wallpapers/pixel_moth_orchid.jpg"),
        WallpaperOption("pixel_cattleya", "Cattleya Orchid", "Pixel 6 Pro · soft petals · dark glass", "wallpapers/pixel_cattleya.jpg"),
        WallpaperOption("pixel_hellebores", "Hellebores", "Pixel 6 Pro botanical light", "wallpapers/pixel_hellebores.jpg"),
        WallpaperOption("pixel_echeveria", "Echeveria", "Blue Prince · cool botanical", "wallpapers/pixel_echeveria.jpg"),
        WallpaperOption("pixel_protea", "Pincushion Protea", "Warm botanical light", "wallpapers/pixel_protea.jpg"),
        WallpaperOption("pixel_persian_lily", "Persian Lily", "Pixel 6 Pro botanical", "wallpapers/pixel_persian_lily.jpg"),
        WallpaperOption("pixel_soft", "Soft", "Pixel 6 landscape · cinematic calm", "wallpapers/pixel_soft.jpg"),
        WallpaperOption("pixel_dim", "Dim", "Landscape · soft blue hush", "wallpapers/pixel_dim.jpg"),
        WallpaperOption("pixel_rose", "Rose", "Landscape · warm dusk", "wallpapers/pixel_rose.jpg"),
        WallpaperOption("pixel_shadows", "Shadows", "Landscape · dramatic dark", "wallpapers/pixel_shadows.jpg"),
        WallpaperOption("pixel_la_mer", "La Mer", "Landscape · sea air", "wallpapers/pixel_la_mer.jpg"),
        WallpaperOption("pixel_garden", "Pixel Garden", "Abstract leaves · Material You", "wallpapers/pixel_garden.jpg"),
        WallpaperOption("pixel_floral_soft", "Soft Floral", "6a macro · pale top-left", "wallpapers/pixel_floral_soft.jpg"),
        WallpaperOption("pixel_floral_blue", "Blue Bloom", "Peach on cobalt", "wallpapers/pixel_floral_blue.jpg"),
        WallpaperOption("pixel_floral_night", "Floral Night", "Dark floral · white ink", "wallpapers/pixel_floral_night.jpg"),
        WallpaperOption("pixel_dunes", "Indigo Dunes", "Purple sky · warm dunes", "wallpapers/pixel_dunes.jpg"),
        WallpaperOption("pixel_ink", "Liquid Ink", "Black void · night glass", "wallpapers/pixel_ink.jpg"),
        WallpaperOption("pixel_motif", "Pieces of G", "Motif · empty sides", "wallpapers/pixel_motif.jpg"),
        WallpaperOption("pixel_chlorophyll", "Chlorophyll", "Deep botanical green", "wallpapers/pixel_chlorophyll.jpg"),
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
        apply(context, pack.first { it.id == "pixel_moth_orchid" })
}

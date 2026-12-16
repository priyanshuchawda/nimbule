package app.nimbule.ui

import android.content.Context
import android.graphics.BitmapFactory
import app.nimbule.BuildConfig

data class WallpaperOption(
    val id: String,
    val title: String,
    val blurb: String,
    val assetPath: String,
    val dayPart: DayPart? = null,
    val isDark: Boolean = false,
)

/**
 * Curated Pixel wallpapers — light botanicals for day, dark pairs for night,
 * landscapes for the landscape family.
 */
object NimbuleWallpaper {
    val pack: List<WallpaperOption> = listOf(
        // —— Morning / light botanical ——
        WallpaperOption(
            "pixel_moth_orchid", "Moth Orchid", "Morning · pale bloom · mauve glass",
            "wallpapers/pixel_moth_orchid.jpg", DayPart.MORNING,
        ),
        WallpaperOption(
            "pixel_hellebores", "Hellebores", "Morning botanical · soft green",
            "wallpapers/pixel_hellebores.jpg", DayPart.MORNING,
        ),
        WallpaperOption(
            "pixel_landscape_sun", "Sunrise", "Morning landscape · golden haze",
            "wallpapers/pixel_landscape_sun.jpg", DayPart.MORNING,
        ),
        // —— Afternoon ——
        WallpaperOption(
            "pixel_echeveria", "Echeveria", "Afternoon · cool blue-green",
            "wallpapers/pixel_echeveria.jpg", DayPart.AFTERNOON,
        ),
        WallpaperOption(
            "pixel_cattleya", "Cattleya Orchid", "Afternoon · soft coral petals",
            "wallpapers/pixel_cattleya.jpg", DayPart.AFTERNOON,
        ),
        WallpaperOption(
            "pixel_la_mer", "La Mer", "Day · sea air · teal glass",
            "wallpapers/pixel_la_mer.jpg", DayPart.DAY,
        ),
        WallpaperOption("pixel_soft", "Soft", "Landscape · cinematic calm", "wallpapers/pixel_soft.jpg"),
        // —— Evening ——
        WallpaperOption(
            "pixel_dim", "Dim", "Evening · blue hush · amber accents",
            "wallpapers/pixel_dim.jpg", DayPart.EVENING,
        ),
        WallpaperOption(
            "pixel_rose", "Rose", "Evening · warm dusk",
            "wallpapers/pixel_rose.jpg", DayPart.EVENING,
        ),
        WallpaperOption(
            "pixel_protea", "Pincushion Protea", "Evening · warm botanical",
            "wallpapers/pixel_protea.jpg", DayPart.EVENING,
        ),
        // —— Night / dark ——
        WallpaperOption(
            "pixel_moth_orchid_dark", "Moth Orchid (Night)", "Evening · violet bloom",
            "wallpapers/pixel_moth_orchid_dark.jpg", DayPart.EVENING, isDark = true,
        ),
        WallpaperOption(
            "pixel_hellebores_dark", "Hellebores (Night)", "Night botanical · deep shadow",
            "wallpapers/pixel_hellebores_dark.jpg", DayPart.NIGHT, isDark = true,
        ),
        WallpaperOption(
            "pixel_cattleya_dark", "Cattleya (Night)", "Night · muted orchid",
            "wallpapers/pixel_cattleya_dark.jpg", DayPart.NIGHT, isDark = true,
        ),
        WallpaperOption(
            "pixel_echeveria_dark", "Echeveria (Night)", "Night · cool succulent",
            "wallpapers/pixel_echeveria_dark.jpg", DayPart.NIGHT, isDark = true,
        ),
        WallpaperOption(
            "pixel_protea_dark", "Protea (Night)", "Night · warm ember",
            "wallpapers/pixel_protea_dark.jpg", DayPart.NIGHT, isDark = true,
        ),
        WallpaperOption(
            "pixel_landscape_night", "Night Sky", "Night landscape · indigo horizon",
            "wallpapers/pixel_landscape_night.jpg", DayPart.NIGHT, isDark = true,
        ),
        WallpaperOption(
            "pixel_floral_night", "Floral Night", "Dark floral · white ink",
            "wallpapers/pixel_floral_night.jpg", DayPart.NIGHT, isDark = true,
        ),
        WallpaperOption(
            "pixel_ink", "Liquid Ink", "Night void · neon accents",
            "wallpapers/pixel_ink.jpg", DayPart.NIGHT, isDark = true,
        ),
        WallpaperOption(
            "pixel_shadows", "Shadows", "Landscape · dramatic dark",
            "wallpapers/pixel_shadows.jpg", DayPart.NIGHT, isDark = true,
        ),
        // —— Extra manual picks ——
        WallpaperOption("pixel_persian_lily", "Persian Lily", "Pixel 6 Pro botanical", "wallpapers/pixel_persian_lily.jpg"),
        WallpaperOption("pixel_garden", "Pixel Garden", "Abstract leaves", "wallpapers/pixel_garden.jpg"),
        WallpaperOption("pixel_floral_soft", "Soft Floral", "6a macro · pale", "wallpapers/pixel_floral_soft.jpg"),
        WallpaperOption("pixel_floral_blue", "Blue Bloom", "Peach on cobalt", "wallpapers/pixel_floral_blue.jpg"),
        WallpaperOption("pixel_dunes", "Indigo Dunes", "Purple sky · warm dunes", "wallpapers/pixel_dunes.jpg"),
        WallpaperOption("pixel_motif", "Pieces of G", "Motif · empty sides", "wallpapers/pixel_motif.jpg"),
        WallpaperOption("pixel_chlorophyll", "Chlorophyll", "Deep botanical green", "wallpapers/pixel_chlorophyll.jpg"),
        WallpaperOption(
            "exp_jade", "Jade", "Afternoon · forest glass · lime hands",
            "wallpapers/exp_jade.jpg", DayPart.AFTERNOON,
        ),
        WallpaperOption(
            "exp_sunset", "Molokai Sunset", "Golden hour · warm charcoal glass",
            "wallpapers/exp_sunset.jpg", DayPart.SUNSET, isDark = true,
        ),
        WallpaperOption(
            "pixel_navy_night", "Navy Night", "Night · navy + muted violet",
            "wallpapers/pixel_navy_night.jpg", DayPart.NIGHT, isDark = true,
        ),
        // —— Off-cycle extras ——
        WallpaperOption("exp_sage", "Sage", "Experiment · muted green-gray", "wallpapers/exp_sage.jpg"),
        WallpaperOption("exp_peony", "Peony", "Occasional colorful state", "wallpapers/exp_peony.jpg"),
        WallpaperOption("exp_peony_light", "Peony Light", "Experiment · pale pink-gray", "wallpapers/exp_peony_light.jpg"),
        WallpaperOption("exp_night", "Night Dunes", "Off-cycle grey landscape", "wallpapers/exp_night.jpg"),
    )

    fun byId(id: String): WallpaperOption? = pack.firstOrNull { it.id == id }

    fun apply(
        context: Context,
        option: WallpaperOption,
        intent: WallpaperApplyIntent,
        automaticWallpaperEnabled: Boolean = false,
    ): Boolean {
        if (!WallpaperMutationPolicy.canApply(
                variantAllowsMutation = BuildConfig.WALLPAPER_MUTATIONS_ENABLED,
                intent = intent,
                automaticWallpaperEnabled = automaticWallpaperEnabled,
            )
        ) return false
        return applyAsset(context, option.assetPath, option.id)
    }

    private fun applyAsset(context: Context, assetPath: String, wallpaperId: String? = null): Boolean {
        return try {
            context.assets.open(assetPath).use { stream ->
                val bmp = BitmapFactory.decodeStream(stream) ?: return false
                android.app.WallpaperManager.getInstance(context).setBitmap(bmp)
                WallpaperProbe.remember(bmp, context, wallpaperId)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

}

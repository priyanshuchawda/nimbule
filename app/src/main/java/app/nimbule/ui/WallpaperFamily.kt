package app.nimbule.ui

/**
 * Curated day-part wallpaper sets — each pairing tested for dark-glass + white ink contrast.
 */
enum class WallpaperFamily(val label: String, val blurb: String) {
    HYBRID(
        "Hybrid",
        "Orchid morning → sea afternoon → cool dusk → dark orchid night.",
    ),
    BOTANICAL(
        "Botanical",
        "Andrew Zuckerman florals — light bloom by day, same flower in shadow at night.",
    ),
    LANDSCAPE(
        "Landscape",
        "Pixel 6 horizons — sun → sea → rose → night sky.",
    ),
    ;

    fun wallpaperIdFor(part: DayPart): String = when (this) {
        HYBRID -> when (part) {
            DayPart.MORNING -> "pixel_moth_orchid"
            DayPart.AFTERNOON -> "pixel_la_mer"
            DayPart.EVENING -> "pixel_soft"
            DayPart.NIGHT -> "pixel_moth_orchid_dark"
        }
        BOTANICAL -> when (part) {
            DayPart.MORNING -> "pixel_hellebores"
            DayPart.AFTERNOON -> "pixel_cattleya"
            DayPart.EVENING -> "pixel_protea"
            DayPart.NIGHT -> "pixel_hellebores_dark"
        }
        LANDSCAPE -> when (part) {
            DayPart.MORNING -> "pixel_landscape_sun"
            DayPart.AFTERNOON -> "pixel_la_mer"
            DayPart.EVENING -> "pixel_rose"
            DayPart.NIGHT -> "pixel_landscape_night"
        }
    }
}

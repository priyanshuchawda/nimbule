package app.nimbule.ui

/**
 * Curated day-part sets. Hybrid is the living color sequence.
 */
enum class WallpaperFamily(val label: String, val blurb: String) {
    HYBRID(
        "Hybrid",
        "Orchid → sea → jade → violet → sunset → navy → silent ink.",
    ),
    BOTANICAL(
        "Botanical",
        "Andrew Zuckerman florals — light bloom by day, same flower in shadow at night.",
    ),
    LANDSCAPE(
        "Landscape",
        "Pixel 6 horizons — sun → sea → rose → dusk → night sky.",
    ),
    ;

    fun wallpaperIdFor(part: DayPart): String = when (this) {
        HYBRID -> when (part) {
            DayPart.MORNING -> "pixel_moth_orchid"
            DayPart.DAY -> "pixel_la_mer"
            DayPart.AFTERNOON -> "exp_jade"
            DayPart.EVENING -> "pixel_moth_orchid_dark"
            DayPart.SUNSET -> "exp_sunset"
            DayPart.NIGHT -> "pixel_navy_night"
            DayPart.SILENT -> "pixel_ink"
        }
        BOTANICAL -> when (part) {
            DayPart.MORNING -> "pixel_hellebores"
            DayPart.DAY -> "pixel_cattleya"
            DayPart.AFTERNOON -> "pixel_echeveria"
            DayPart.EVENING -> "pixel_protea"
            DayPart.SUNSET -> "pixel_protea_dark"
            DayPart.NIGHT -> "pixel_hellebores_dark"
            DayPart.SILENT -> "pixel_ink"
        }
        LANDSCAPE -> when (part) {
            DayPart.MORNING -> "pixel_landscape_sun"
            DayPart.DAY -> "pixel_la_mer"
            DayPart.AFTERNOON -> "pixel_rose"
            DayPart.EVENING -> "pixel_dim"
            DayPart.SUNSET -> "pixel_dunes"
            DayPart.NIGHT -> "pixel_shadows"
            DayPart.SILENT -> "pixel_ink"
        }
    }
}

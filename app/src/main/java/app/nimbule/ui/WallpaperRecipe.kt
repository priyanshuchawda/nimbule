package app.nimbule.ui

/**
 * Curated glass + clock recipes keyed by wallpaper id — not by time of day.
 * Light Hybrid slots use dark same-hue glass (Pixel-style) so they never read white.
 * Experiments live here for testing; they are not on the Hybrid rotation.
 */
data class WallpaperRecipe(
    val light: Boolean,
    val face: Int,
    val ring: Int,
    val hands: Int,
    val date: Int,
    /** 0–255. Dark recipes stay translucent so the wallpaper can show through. */
    val faceAlpha: Int,
    /** Clock hands / pip. Same as [hands] unless a Material You pop. */
    val accent: Int = hands,
) {
    companion object {
        // Hybrid cycle — light wallpapers use dark same-hue glass (Pixel-style)
        val orchid = WallpaperRecipe(
            light = false,
            face = 0xFF3D2E38.toInt(),
            ring = 0xFF6A5360.toInt(),
            hands = 0xFFD9C8D2.toInt(),
            date = 0xFFF3E8EE.toInt(),
            faceAlpha = 214,
            accent = 0xFFE8B7D4.toInt(), // lilac
        )
        val laMer = WallpaperRecipe(
            light = false,
            face = 0xFF17343C.toInt(),
            ring = 0xFF2E5C66.toInt(),
            hands = 0xFFB7D0D3.toInt(),
            date = 0xFFE3F1F2.toInt(),
            faceAlpha = 214,
            accent = 0xFF6FDBD0.toInt(), // aqua
        )
        val soft = WallpaperRecipe(
            light = true,
            face = 0xFFE2E4E5.toInt(),
            ring = 0xFFBFC4C7.toInt(),
            hands = 0xFF252A30.toInt(),
            date = 0xFF353B40.toInt(),
            faceAlpha = 214, // 84% — more separation on snow
        )
        val orchidDark = WallpaperRecipe(
            light = false,
            face = 0xFF181C23.toInt(),
            ring = 0xFF343A45.toInt(),
            hands = 0xFFD8DCE2.toInt(),
            date = 0xFFE3E5E8.toInt(),
            faceAlpha = 196, // 77% — orchids show through
        )
        val navyNight = WallpaperRecipe(
            light = false,
            face = 0xFF1C2232.toInt(),
            ring = 0xFF3E4A62.toInt(),
            hands = 0xFFD8DCE8.toInt(),
            date = 0xFFE8EAF2.toInt(),
            faceAlpha = 210,
        )

        // Experiments — not on the Hybrid clock
        val jade = WallpaperRecipe(
            light = false,
            face = 0xFF1A3328.toInt(),
            ring = 0xFF3B6A4C.toInt(),
            hands = 0xFFC2D4C6.toInt(),
            date = 0xFFE7F0E4.toInt(),
            faceAlpha = 216,
            accent = 0xFFC5E84D.toInt(), // lime
        )
        val sage = WallpaperRecipe(
            light = true,
            face = 0xFFE6EBE8.toInt(),
            ring = 0xFFC6D0CB.toInt(),
            hands = 0xFF29332F.toInt(),
            date = 0xFF39433E.toInt(),
            faceAlpha = 204,
        )
        val peony = WallpaperRecipe(
            light = false,
            face = 0xFF29242C.toInt(),
            ring = 0xFF4A424D.toInt(),
            hands = 0xFFE0D9E1.toInt(),
            date = 0xFFE9E3EA.toInt(),
            faceAlpha = 214,
        )
        val peonyLight = WallpaperRecipe(
            light = true,
            face = 0xFFEEE9EC.toInt(),
            ring = 0xFFD4CBD1.toInt(),
            hands = 0xFF302C32.toInt(),
            date = 0xFF403A42.toInt(),
            faceAlpha = 200,
        )
        val sunset = WallpaperRecipe(
            light = false,
            face = 0xFF302B2B.toInt(),
            ring = 0xFF504747.toInt(),
            hands = 0xFFE5DFDC.toInt(),
            date = 0xFFEEE7E4.toInt(),
            faceAlpha = 214,
        )
        val dunes = WallpaperRecipe(
            light = false,
            face = 0xFF25282D.toInt(),
            ring = 0xFF444850.toInt(),
            hands = 0xFFD5D7DA.toInt(),
            date = 0xFFE2E3E5.toInt(),
            faceAlpha = 214,
        )

        private val byId: Map<String, WallpaperRecipe> = mapOf(
            "pixel_moth_orchid" to orchid,
            "pixel_la_mer" to laMer,
            "exp_jade" to jade,
            "pixel_moth_orchid_dark" to orchidDark,
            "exp_sunset" to sunset,
            "pixel_navy_night" to navyNight,
            "pixel_soft" to soft,
            "pixel_landscape_night" to dunes,
            "exp_sage" to sage,
            "exp_peony" to peony,
            "exp_peony_light" to peonyLight,
            "exp_night" to dunes,
        )

        fun forId(id: String?): WallpaperRecipe? = id?.let { byId[it] }
    }
}

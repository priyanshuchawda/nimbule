package app.nimbule.data

/**
 * Priority pages for the glance capsule. Higher ordinal = higher priority when present.
 */
enum class GlancePageKind {
    FALLBACK,
    GREETING,
    WEATHER,
    REMINDER,
    BIRTHDAY,
    WHATSAPP,
}

data class GlancePage(
    val kind: GlancePageKind,
    val title: String,
    val subtitle: String,
    val weatherTempLabel: String? = null,
)

object GlancePageRanker {
    /** Pick the best page to show right now given available candidates. */
    fun pickPrimary(pages: List<GlancePage>): GlancePage {
        require(pages.isNotEmpty()) { "pages must not be empty" }
        return pages.maxBy { it.kind.ordinal }
    }

    fun orderedForCarousel(pages: List<GlancePage>): List<GlancePage> =
        pages.sortedByDescending { it.kind.ordinal }
}

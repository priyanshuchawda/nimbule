package app.nimbule.data

/**
 * Priority pages for the glance capsule. Higher [priority] wins for "primary".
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
    /** Higher = more urgent / more worth showing. */
    val priority: Int = 0,
)

object GlancePageRanker {
    fun pickPrimary(pages: List<GlancePage>): GlancePage {
        require(pages.isNotEmpty()) { "pages must not be empty" }
        return pages.maxWith(compareBy({ it.priority }, { it.kind.ordinal }))
    }

    fun orderedForCarousel(pages: List<GlancePage>): List<GlancePage> =
        pages.sortedWith(compareByDescending<GlancePage> { it.priority }.thenByDescending { it.kind.ordinal })
}

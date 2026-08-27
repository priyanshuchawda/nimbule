package app.nimbule.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.glanceUiStore by preferencesDataStore("nimbule_glance_ui")

class GlanceCarouselStore(private val context: Context) {
    private val indexKey = intPreferencesKey("page_index")

    suspend fun index(): Int = context.glanceUiStore.data.first()[indexKey] ?: 0

    suspend fun cycle(pageCount: Int): Int {
        if (pageCount <= 0) return 0
        val next = (index() + 1) % pageCount
        context.glanceUiStore.edit { it[indexKey] = next }
        return next
    }

    suspend fun pick(pages: List<GlancePage>): GlancePage {
        if (pages.isEmpty()) {
            return GlancePage(GlancePageKind.FALLBACK, "Nimbule", "Add signals in settings")
        }
        val ordered = GlancePageRanker.orderedForCarousel(pages)
        val i = index().floorMod(ordered.size)
        return ordered[i]
    }
}

private fun Int.floorMod(m: Int): Int {
    val r = this % m
    return if (r < 0) r + m else r
}

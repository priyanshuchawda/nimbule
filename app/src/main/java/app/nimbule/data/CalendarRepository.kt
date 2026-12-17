package app.nimbule.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.calendarDataStore: DataStore<Preferences> by preferencesDataStore(name = "nimbule_calendar")

class CalendarRepository(private val context: Context) {
    private val itemsKey = stringPreferencesKey("items_lines_v3")
    private val itemsKeyV2 = stringPreferencesKey("items_lines_v2")
    private val countKey = intPreferencesKey("today_count")
    private val lastSuccessKey = longPreferencesKey("last_success_epoch_ms")

    suspend fun save(
        items: List<CalendarItem>,
        todayCount: Int,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val encoded = items.joinToString("\n") { item ->
            listOf(
                item.beginEpochMs.toString(),
                if (item.allDay) "1" else "0",
                if (item.isBirthday) "1" else "0",
                if (item.isHoliday) "1" else "0",
                item.calendarName.replace('\n', ' ').replace('|', '/'),
                item.endEpochMs.toString(),
                item.title.replace('\n', ' ').replace('|', '/'),
            ).joinToString("|")
        }
        var changed = false
        context.calendarDataStore.edit { prefs ->
            val previousSuccess = prefs[lastSuccessKey] ?: 0L
            val needsFreshnessPublication = previousSuccess <= 0L ||
                nowEpochMs < previousSuccess || nowEpochMs - previousSuccess > SOURCE_FRESHNESS_MS
            val contentChanged = prefs[itemsKey] != encoded || prefs[countKey] != todayCount
            changed = contentChanged || needsFreshnessPublication
            if (contentChanged) {
                prefs[itemsKey] = encoded
                prefs[countKey] = todayCount
            }
            prefs[lastSuccessKey] = nowEpochMs
        }
        return changed
    }

    suspend fun latestItems(): List<CalendarItem> {
        val prefs = context.calendarDataStore.data.first()
        val raw = prefs[itemsKey] ?: prefs[itemsKeyV2] ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.split('|')
            when {
                parts.size >= 7 -> CalendarItem(
                    title = parts.drop(6).joinToString("|"),
                    beginEpochMs = parts[0].toLongOrNull() ?: return@mapNotNull null,
                    allDay = parts[1] == "1",
                    isBirthday = parts[2] == "1",
                    calendarName = parts[4],
                    isHoliday = parts[3] == "1",
                    endEpochMs = parts[5].toLongOrNull() ?: 0L,
                )
                parts.size >= 6 -> CalendarItem(
                    title = parts[5],
                    beginEpochMs = parts[0].toLongOrNull() ?: return@mapNotNull null,
                    allDay = parts[1] == "1",
                    isBirthday = parts[2] == "1",
                    calendarName = parts[4],
                    isHoliday = parts[3] == "1",
                )
                else -> null
            }
        }.toList()
    }

    suspend fun todayCount(): Int =
        context.calendarDataStore.data.first()[countKey] ?: 0

    suspend fun lastSuccessfulSyncEpochMs(): Long =
        context.calendarDataStore.data.first()[lastSuccessKey] ?: 0L

    companion object {
        const val SOURCE_FRESHNESS_MS = 90L * 60_000L
    }
}

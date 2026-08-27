package app.nimbule.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.calendarDataStore: DataStore<Preferences> by preferencesDataStore(name = "nimbule_calendar")

class CalendarRepository(private val context: Context) {
    private val itemsKey = stringPreferencesKey("items_lines_v2")
    private val countKey = intPreferencesKey("today_count")

    suspend fun save(items: List<CalendarItem>, todayCount: Int) {
        val encoded = items.joinToString("\n") { item ->
            listOf(
                item.beginEpochMs.toString(),
                if (item.allDay) "1" else "0",
                if (item.isBirthday) "1" else "0",
                if (item.isHoliday) "1" else "0",
                item.calendarName.replace('\n', ' ').replace('|', '/'),
                item.title.replace('\n', ' ').replace('|', '/'),
            ).joinToString("|")
        }
        context.calendarDataStore.edit { prefs ->
            prefs[itemsKey] = encoded
            prefs[countKey] = todayCount
        }
    }

    suspend fun latestItems(): List<CalendarItem> {
        val raw = context.calendarDataStore.data.first()[itemsKey] ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.split('|', limit = 6)
            if (parts.size < 6) return@mapNotNull null
            CalendarItem(
                title = parts[5],
                beginEpochMs = parts[0].toLongOrNull() ?: return@mapNotNull null,
                allDay = parts[1] == "1",
                isBirthday = parts[2] == "1",
                calendarName = parts[4],
                isHoliday = parts[3] == "1",
            )
        }.toList()
    }

    suspend fun todayCount(): Int =
        context.calendarDataStore.data.first()[countKey] ?: 0
}

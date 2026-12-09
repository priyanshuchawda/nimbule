package app.nimbule.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.weatherDataStore: DataStore<Preferences> by preferencesDataStore(name = "nimbule_weather")

class WeatherRepository(private val context: Context) {
    private val tempKey = doublePreferencesKey("temp_c")
    private val codeKey = intPreferencesKey("weather_code")
    private val fetchedKey = longPreferencesKey("fetched_at")
    private val latKey = doublePreferencesKey("lat")
    private val lonKey = doublePreferencesKey("lon")
    private val forecastKey = stringPreferencesKey("hourly_forecast_v1")

    val snapshotFlow: Flow<WeatherSnapshot?> = context.weatherDataStore.data.map { prefs ->
        val temp = prefs[tempKey] ?: return@map null
        val code = prefs[codeKey] ?: return@map null
        val at = prefs[fetchedKey] ?: return@map null
        WeatherSnapshot(temp, code, at)
    }

    suspend fun latest(): WeatherSnapshot? = snapshotFlow.first()

    suspend fun latestForecast(): List<WeatherForecastHour> {
        val raw = context.weatherDataStore.data.first()[forecastKey] ?: return emptyList()
        return runCatching {
            val array = org.json.JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val row = array.optJSONObject(i) ?: continue
                    add(WeatherForecastHour(
                        timeLabel = row.optString("time"),
                        temperatureC = row.optDouble("temp", Double.NaN),
                        weatherCode = row.optInt("code", -1),
                        precipitationProbability = if (row.has("rain") && !row.isNull("rain")) row.optInt("rain").coerceIn(0, 100) else null,
                        timeEpochMs = row.optLong("epoch", 0L),
                    ).takeIf { it.temperatureC.isFinite() && it.weatherCode >= 0 } ?: continue)
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun save(snapshot: WeatherSnapshot): Boolean {
        val previous = latest()
        val displayChanged = previous == null || previous.temperatureC != snapshot.temperatureC || previous.weatherCode != snapshot.weatherCode
        context.weatherDataStore.edit { prefs ->
            prefs[tempKey] = snapshot.temperatureC
            prefs[codeKey] = snapshot.weatherCode
            prefs[fetchedKey] = snapshot.fetchedAtEpochMs
        }
        return displayChanged
    }

    suspend fun saveForecast(hours: List<WeatherForecastHour>): Boolean {
        val old = latestForecast()
        val changed = old != hours
        val array = org.json.JSONArray()
        hours.take(48).forEach { hour ->
            array.put(org.json.JSONObject().apply {
                put("time", hour.timeLabel)
                put("temp", hour.temperatureC)
                put("code", hour.weatherCode)
                put("epoch", hour.timeEpochMs)
                if (hour.precipitationProbability == null) put("rain", org.json.JSONObject.NULL)
                else put("rain", hour.precipitationProbability)
            })
        }
        if (changed) context.weatherDataStore.edit { it[forecastKey] = array.toString() }
        return changed
    }

    suspend fun saveCoords(latitude: Double, longitude: Double) {
        context.weatherDataStore.edit { prefs ->
            prefs[latKey] = latitude
            prefs[lonKey] = longitude
        }
    }

    suspend fun coordsOrNull(): Pair<Double, Double>? {
        val prefs = context.weatherDataStore.data.first()
        val lat = prefs[latKey] ?: return null
        val lon = prefs[lonKey] ?: return null
        return lat to lon
    }
}

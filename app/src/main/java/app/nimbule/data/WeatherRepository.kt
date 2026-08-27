package app.nimbule.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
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

    val snapshotFlow: Flow<WeatherSnapshot?> = context.weatherDataStore.data.map { prefs ->
        val temp = prefs[tempKey] ?: return@map null
        val code = prefs[codeKey] ?: return@map null
        val at = prefs[fetchedKey] ?: return@map null
        WeatherSnapshot(temp, code, at)
    }

    suspend fun latest(): WeatherSnapshot? = snapshotFlow.first()

    suspend fun save(snapshot: WeatherSnapshot) {
        context.weatherDataStore.edit { prefs ->
            prefs[tempKey] = snapshot.temperatureC
            prefs[codeKey] = snapshot.weatherCode
            prefs[fetchedKey] = snapshot.fetchedAtEpochMs
        }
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

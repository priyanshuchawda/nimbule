package app.nimbule.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.musicDataStore: DataStore<Preferences> by preferencesDataStore(name = "nimbule_music")

class MusicRepository(private val context: Context) {
    private val titleKey = stringPreferencesKey("title")
    private val artistKey = stringPreferencesKey("artist")
    private val appKey = stringPreferencesKey("app")
    private val playingKey = booleanPreferencesKey("playing")
    private val updatedKey = longPreferencesKey("updated")
    private val packageKey = stringPreferencesKey("package")
    private val mediaIdKey = stringPreferencesKey("media_id")

    suspend fun latest(): MusicNowPlaying? {
        val prefs = context.musicDataStore.data.first()
        val title = prefs[titleKey] ?: return null
        return MusicNowPlaying(
            title = title,
            artist = prefs[artistKey].orEmpty(),
            appLabel = prefs[appKey].orEmpty(),
            isPlaying = prefs[playingKey] ?: false,
            updatedAtEpochMs = prefs[updatedKey] ?: 0L,
            packageName = prefs[packageKey].orEmpty(),
            mediaId = prefs[mediaIdKey].orEmpty(),
        )
    }

    suspend fun save(track: MusicNowPlaying) {
        context.musicDataStore.edit { prefs ->
            prefs[titleKey] = track.title
            prefs[artistKey] = track.artist
            prefs[appKey] = track.appLabel
            prefs[playingKey] = track.isPlaying
            prefs[updatedKey] = track.updatedAtEpochMs
            prefs[packageKey] = track.packageName
            prefs[mediaIdKey] = track.mediaId
        }
    }

    suspend fun clear() {
        context.musicDataStore.edit { it.clear() }
        MusicArtStore.clear(context)
    }
}

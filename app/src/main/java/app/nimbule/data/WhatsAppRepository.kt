package app.nimbule.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.whatsappDataStore: DataStore<Preferences> by preferencesDataStore(name = "nimbule_whatsapp")

class WhatsAppRepository(private val context: Context) {
    private val senderKey = stringPreferencesKey("sender")
    private val bodyKey = stringPreferencesKey("body")
    private val postedKey = longPreferencesKey("posted_at")

    val previewFlow: Flow<WhatsAppPreview?> = context.whatsappDataStore.data.map { prefs ->
        val sender = prefs[senderKey] ?: return@map null
        val body = prefs[bodyKey] ?: return@map null
        val at = prefs[postedKey] ?: return@map null
        WhatsAppPreview(sender, body, at)
    }

    suspend fun latest(): WhatsAppPreview? = previewFlow.first()

    suspend fun save(preview: WhatsAppPreview) {
        context.whatsappDataStore.edit { prefs ->
            prefs[senderKey] = preview.sender
            prefs[bodyKey] = preview.body
            prefs[postedKey] = preview.postedAtEpochMs
        }
    }

    suspend fun clear() {
        context.whatsappDataStore.edit { it.clear() }
    }
}

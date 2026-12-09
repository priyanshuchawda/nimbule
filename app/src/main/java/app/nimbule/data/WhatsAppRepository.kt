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
import org.json.JSONArray
import org.json.JSONObject

private val Context.whatsappDataStore: DataStore<Preferences> by preferencesDataStore(name = "nimbule_whatsapp")

class WhatsAppRepository(private val context: Context) {
    private val senderKey = stringPreferencesKey("sender")
    private val bodyKey = stringPreferencesKey("body")
    private val postedKey = longPreferencesKey("posted_at")
    private val previewsKey = stringPreferencesKey("active_previews_v1")

    val previewFlow: Flow<WhatsAppPreview?> = context.whatsappDataStore.data.map { prefs ->
        val sender = prefs[senderKey] ?: return@map null
        val body = prefs[bodyKey] ?: return@map null
        val at = prefs[postedKey] ?: return@map null
        WhatsAppPreview(sender, body, at)
    }

    suspend fun latest(): WhatsAppPreview? = previewFlow.first()

    suspend fun latestAll(): List<WhatsAppPreview> {
        val prefs = context.whatsappDataStore.data.first()
        val raw = prefs[previewsKey] ?: return listOfNotNull(latest())
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val row = array.optJSONObject(i) ?: continue
                    val sender = row.optString("sender")
                    val body = row.optString("body")
                    val at = row.optLong("at")
                    if (sender.isNotBlank() && body.isNotBlank() && at > 0L) add(WhatsAppPreview(sender, body, at))
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun save(preview: WhatsAppPreview) {
        saveAll(listOf(preview))
    }

    suspend fun saveAll(previews: List<WhatsAppPreview>) {
        val array = JSONArray()
        previews.take(5).forEach { preview ->
            array.put(JSONObject().put("sender", preview.sender).put("body", preview.body).put("at", preview.postedAtEpochMs))
        }
        context.whatsappDataStore.edit { prefs ->
            prefs[previewsKey] = array.toString()
            previews.firstOrNull()?.let { preview ->
                prefs[senderKey] = preview.sender
                prefs[bodyKey] = preview.body
                prefs[postedKey] = preview.postedAtEpochMs
            } ?: run {
                prefs.remove(senderKey)
                prefs.remove(bodyKey)
                prefs.remove(postedKey)
            }
        }
    }

    suspend fun clear() {
        context.whatsappDataStore.edit {
            it.remove(senderKey); it.remove(bodyKey); it.remove(postedKey); it.remove(previewsKey)
        }
    }
}

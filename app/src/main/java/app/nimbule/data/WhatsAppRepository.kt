package app.nimbule.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.whatsappDataStore: DataStore<Preferences> by preferencesDataStore(name = "nimbule_whatsapp")

enum class NotificationSnapshotStatus { UNKNOWN, CONNECTED, DISCONNECTED, FAILED }

data class NotificationSnapshotInfo(
    val status: NotificationSnapshotStatus,
    val lastSuccessEpochMs: Long,
    val activePreviewCount: Int,
    val revision: Long,
)

class WhatsAppRepository(private val context: Context) {
    private val senderKey = stringPreferencesKey("sender")
    private val bodyKey = stringPreferencesKey("body")
    private val postedKey = longPreferencesKey("posted_at")
    private val previewsKey = stringPreferencesKey("active_previews_v1")
    private val statusKey = stringPreferencesKey("snapshot_status")
    private val lastSuccessKey = longPreferencesKey("snapshot_last_success")
    private val countKey = intPreferencesKey("snapshot_count")
    private val revisionKey = longPreferencesKey("snapshot_revision")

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
                    if (sender.isNotBlank() && body.isNotBlank() && at > 0L) {
                        add(WhatsAppPreview(
                            sender = sender,
                            body = body,
                            postedAtEpochMs = at,
                            conversationIdentity = row.optString("conversation").takeIf(String::isNotBlank).orEmpty(),
                            stableIdentity = row.optString("identity").takeIf(String::isNotBlank).orEmpty(),
                            sourcePackage = row.optString("package").takeIf(String::isNotBlank),
                        ))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun save(preview: WhatsAppPreview) {
        saveAll(listOf(preview))
    }

    suspend fun saveAll(previews: List<WhatsAppPreview>, nowEpochMs: Long = System.currentTimeMillis()) {
        val array = JSONArray()
        previews.take(5).forEach { preview ->
            array.put(JSONObject().put("sender", preview.sender).put("body", preview.body)
                .put("at", preview.postedAtEpochMs).put("identity", preview.stableIdentity)
                .put("conversation", preview.conversationIdentity)
                .put("package", preview.sourcePackage.orEmpty()))
        }
        context.whatsappDataStore.edit { prefs ->
            prefs[previewsKey] = array.toString()
            prefs[statusKey] = NotificationSnapshotStatus.CONNECTED.name
            prefs[lastSuccessKey] = nowEpochMs
            prefs[countKey] = previews.size.coerceAtMost(5)
            prefs[revisionKey] = (prefs[revisionKey] ?: 0L) + 1L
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

    suspend fun markDisconnected() {
        context.whatsappDataStore.edit { prefs ->
            prefs[statusKey] = NotificationSnapshotStatus.DISCONNECTED.name
        }
    }

    suspend fun markFailed() {
        context.whatsappDataStore.edit { prefs ->
            prefs[statusKey] = NotificationSnapshotStatus.FAILED.name
        }
    }

    suspend fun snapshotInfo(): NotificationSnapshotInfo {
        val prefs = context.whatsappDataStore.data.first()
        return NotificationSnapshotInfo(
            status = prefs[statusKey]?.let { value ->
                runCatching { NotificationSnapshotStatus.valueOf(value) }.getOrNull()
            } ?: NotificationSnapshotStatus.UNKNOWN,
            lastSuccessEpochMs = prefs[lastSuccessKey] ?: 0L,
            activePreviewCount = prefs[countKey] ?: 0,
            revision = prefs[revisionKey] ?: 0L,
        )
    }

    suspend fun clear() {
        context.whatsappDataStore.edit {
            it.remove(senderKey); it.remove(bodyKey); it.remove(postedKey); it.remove(previewsKey)
            it.remove(statusKey); it.remove(lastSuccessKey); it.remove(countKey); it.remove(revisionKey)
        }
    }
}

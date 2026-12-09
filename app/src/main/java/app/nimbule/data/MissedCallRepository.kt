package app.nimbule.data

import android.app.Notification
import android.content.Context
import android.service.notification.StatusBarNotification
import org.json.JSONObject

data class MissedCallSummary(val count: Int, val title: String, val postedAtEpochMs: Long)

/** Reads only visible active missed-call notifications; no call-log permission or polling. */
class MissedCallRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("smart_glance_missed_calls", Context.MODE_PRIVATE)

    fun latest(): MissedCallSummary? {
        val raw = prefs.getString("snapshot", null) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            MissedCallSummary(json.optInt("count"), json.optString("title"), json.optLong("at"))
                .takeIf { it.count > 0 && it.postedAtEpochMs > 0L }
        }.getOrNull()
    }

    fun sync(notifications: Array<StatusBarNotification>?) {
        val eligible = notifications.orEmpty().filter { sbn ->
            val notification = sbn.notification
            notification?.category == Notification.CATEGORY_MISSED_CALL && !sbn.isOngoing &&
                notification.flags and Notification.FLAG_GROUP_SUMMARY == 0
        }.distinctBy { "${it.packageName}:${it.tag}:${it.id}" }
        val latest = eligible.maxByOrNull { it.postTime }
        if (latest == null) {
            prefs.edit().remove("snapshot").apply()
            return
        }
        val title = latest.notification.extras?.getCharSequence(Notification.EXTRA_TITLE)
            ?.toString()?.trim().orEmpty().ifBlank { "Unknown caller" }
        prefs.edit().putString(
            "snapshot",
            JSONObject().put("count", maxOf(eligible.size, latest.notification.number.coerceAtLeast(0)))
                .put("title", title).put("at", latest.postTime).toString(),
        ).apply()
    }
}

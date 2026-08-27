package app.nimbule.data

import android.app.Notification
import android.service.notification.StatusBarNotification

data class WhatsAppPreview(
    val sender: String,
    val body: String,
    val postedAtEpochMs: Long,
)

object WhatsAppPreviewParser {
    private val packages = setOf("com.whatsapp", "com.whatsapp.w4b")

    fun isWhatsAppPackage(packageName: String?): Boolean =
        packageName != null && packageName in packages

    /** Outgoing / self notifications — never surface these on Context. */
    fun isOwnMessage(sender: String, body: String): Boolean {
        val s = sender.trim()
        val b = body.trim()
        if (s.equals("You", ignoreCase = true)) return true
        if (s.equals("Me", ignoreCase = true)) return true
        if (b.startsWith("You:", ignoreCase = true)) return true
        if (b.startsWith("You ：", ignoreCase = true)) return true
        return false
    }

    /**
     * Normalize notification title/text into a preview. Returns null if empty/noise/own send.
     */
    fun fromNotification(
        title: CharSequence?,
        text: CharSequence?,
        bigText: CharSequence?,
        postedAtEpochMs: Long,
    ): WhatsAppPreview? {
        val sender = title?.toString()?.trim().orEmpty()
        val body = sequenceOf(bigText, text)
            .mapNotNull { it?.toString()?.trim() }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()
        if (sender.isEmpty() && body.isEmpty()) return null
        if (sender.equals("WhatsApp", ignoreCase = true) && body.isEmpty()) return null
        if (isOwnMessage(sender, body)) return null
        // Generic inbox summaries aren't a chat to keep after dismiss
        if (sender.equals("WhatsApp", ignoreCase = true) &&
            body.contains("messages from", ignoreCase = true)
        ) {
            return null
        }
        return WhatsAppPreview(
            sender = sender.ifEmpty { "WhatsApp" },
            body = body.ifEmpty { "New message" },
            postedAtEpochMs = postedAtEpochMs,
        )
    }

    fun fromStatusBarNotification(sbn: StatusBarNotification): WhatsAppPreview? {
        if (!isWhatsAppPackage(sbn.packageName)) return null
        if (sbn.isOngoing) return null
        val n = sbn.notification ?: return null
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return null
        val extras = n.extras ?: return null
        return fromNotification(
            title = extras.getCharSequence(Notification.EXTRA_TITLE),
            text = extras.getCharSequence(Notification.EXTRA_TEXT),
            bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT),
            postedAtEpochMs = sbn.postTime,
        )
    }

    /** Newest valid incoming chat still in the shade — or null if all dismissed. */
    fun pickActivePreview(notifications: Array<StatusBarNotification>?): WhatsAppPreview? {
        if (notifications == null) return null
        return notifications
            .mapNotNull { fromStatusBarNotification(it) }
            .maxByOrNull { it.postedAtEpochMs }
    }

    fun isStale(preview: WhatsAppPreview, nowEpochMs: Long, maxAgeMs: Long = 6 * 60 * 60 * 1000L): Boolean =
        nowEpochMs - preview.postedAtEpochMs > maxAgeMs
}

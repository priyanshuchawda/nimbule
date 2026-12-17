package app.nimbule.data

import android.app.Notification
import android.app.Person
import android.os.Bundle
import android.service.notification.StatusBarNotification
import androidx.core.os.BundleCompat
import java.security.MessageDigest

data class WhatsAppPreview(
    val sender: String,
    val body: String,
    val postedAtEpochMs: Long,
    /** Opaque notification-record identity; never derived from a display name. */
    val conversationIdentity: String = "",
    /** Opaque content revision used for card identity and dismissal. */
    val stableIdentity: String = "",
    val sourcePackage: String? = null,
)

/** One MessagingStyle / inbox line from a WhatsApp shade notification. */
data class WhatsAppMessageLine(
    val sender: String,
    val text: String,
    val timestampMs: Long = 0L,
)

object WhatsAppPreviewParser {
    private val packages = setOf("com.whatsapp", "com.whatsapp.w4b")
    private val countOnly = Regex("""^\d+\s+new messages?$""", RegexOption.IGNORE_CASE)

    fun isWhatsAppPackage(packageName: String?): Boolean =
        packageName != null && packageName in packages

    internal fun notificationCardIdentity(
        packageName: String,
        notificationKey: String,
        revisionEpochMs: Long,
        shortcutId: String? = null,
    ): Pair<String, String> {
        val sourceIdentity = shortcutId?.takeIf(String::isNotBlank) ?: notificationKey
        val conversation = opaqueId("$packageName|$sourceIdentity")
        return conversation to opaqueId("$conversation|$revisionEpochMs")
    }

    fun isOwnSender(sender: String, selfDisplayName: String? = null): Boolean {
        val s = sender.trim()
        if (s.equals("You", ignoreCase = true)) return true
        if (s.equals("Me", ignoreCase = true)) return true
        val self = selfDisplayName?.trim().orEmpty()
        return self.isNotEmpty() && s.equals(self, ignoreCase = true)
    }

    /** Outgoing / self notifications — never surface these on Context. */
    fun isOwnMessage(sender: String, body: String): Boolean {
        val b = body.trim()
        if (isOwnSender(sender)) return true
        if (b.startsWith("You:", ignoreCase = true)) return true
        if (b.startsWith("You ：", ignoreCase = true)) return true
        return false
    }

    fun looksLikeCountOnly(body: String): Boolean {
        val b = body.trim()
        if (b.contains("messages from", ignoreCase = true)) return true
        return countOnly.matches(b)
    }

    /**
     * Normalize notification title/text into a preview. Returns null if empty/noise/own send.
     */
    fun fromNotification(
        title: CharSequence?,
        text: CharSequence?,
        bigText: CharSequence?,
        postedAtEpochMs: Long,
    ): WhatsAppPreview? = fromChatLines(
        title = title,
        text = text,
        bigText = bigText,
        postedAtEpochMs = postedAtEpochMs,
    )

    /**
     * Prefer the last incoming MessagingStyle line so a "You" title (last reply)
     * does not hide an unread chat still sitting in the shade.
     */
    fun fromChatLines(
        title: CharSequence?,
        text: CharSequence?,
        bigText: CharSequence?,
        postedAtEpochMs: Long,
        conversationTitle: CharSequence? = null,
        selfDisplayName: CharSequence? = null,
        lines: List<WhatsAppMessageLine> = emptyList(),
    ): WhatsAppPreview? {
        val self = selfDisplayName?.toString()
        val headline = title?.toString()?.trim().orEmpty()
        val fallbackText = text?.toString()?.trim().orEmpty()
        val incoming = lines.asReversed().firstOrNull { line ->
            if (line.text.isBlank()) return@firstOrNull false
            if (isOwnSender(line.sender, self) || isOwnMessage(line.sender, line.text)) return@firstOrNull false
            val emptyLooksOwn = line.sender.isBlank() &&
                isOwnSender(headline, self) &&
                fallbackText.isNotEmpty() &&
                line.text.equals(fallbackText, ignoreCase = true)
            !emptyLooksOwn
        }
        if (incoming != null) {
            val sender = chatSender(
                conversationTitle = conversationTitle,
                title = title,
                lineSender = incoming.sender,
                selfDisplayName = self,
            )
            val at = incoming.timestampMs.takeIf { it > 0L } ?: postedAtEpochMs
            return WhatsAppPreview(sender = sender, body = incoming.text, postedAtEpochMs = at)
        }

        val sender = title?.toString()?.trim().orEmpty()
        val body = sequenceOf(bigText, text)
            .mapNotNull { it?.toString()?.trim() }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()
        if (sender.isEmpty() && body.isEmpty()) return null
        if (sender.equals("WhatsApp", ignoreCase = true) && body.isEmpty()) return null
        if (isOwnMessage(sender, body)) return null
        if (sender.equals("WhatsApp", ignoreCase = true) && looksLikeCountOnly(body)) {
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
        val extras = n.extras ?: return null
        val parsed = fromChatLines(
            title = extras.getCharSequence(Notification.EXTRA_TITLE),
            text = extras.getCharSequence(Notification.EXTRA_TEXT),
            bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT),
            postedAtEpochMs = sbn.postTime,
            conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE),
            selfDisplayName = BundleCompat.getParcelable(
                extras,
                Notification.EXTRA_MESSAGING_PERSON,
                Person::class.java,
            )?.name
                ?: extras.getCharSequence("android.selfDisplayName"),
            lines = parseMessageLines(extras),
        )
        val (conversationId, stableIdentity) = notificationCardIdentity(
            packageName = sbn.packageName,
            notificationKey = sbn.key,
            revisionEpochMs = parsed?.postedAtEpochMs ?: sbn.postTime,
            shortcutId = n.shortcutId,
        )
        return parsed?.copy(
            conversationIdentity = conversationId,
            stableIdentity = stableIdentity,
            sourcePackage = sbn.packageName,
        )
    }

    /** Newest valid incoming chat still in the shade — or null if all dismissed. */
    fun pickActivePreview(notifications: Array<StatusBarNotification>?): WhatsAppPreview? {
        return pickActivePreviews(notifications).firstOrNull()
    }

    /** A small bounded snapshot of active conversations; dismissals are reflected immediately. */
    fun pickActivePreviews(notifications: Array<StatusBarNotification>?, limit: Int = 5): List<WhatsAppPreview> {
        if (notifications == null) return emptyList()
        val parsed = notifications.asSequence()
            .mapNotNull { sbn -> fromStatusBarNotification(sbn)?.let { sbn to it } }
            .toList()
        val childGroupsWithContent = parsed.asSequence()
            .filter { (sbn, _) -> (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 }
            .filterNot { (_, preview) -> looksLikeCountOnly(preview.body) }
            .map { (sbn, _) -> sbn.groupKey }
            .toSet()
        return parsed.asSequence()
            .filterNot { (sbn, _) ->
                (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0 && sbn.groupKey in childGroupsWithContent
            }
            .map { it.second }
            .filterNot { looksLikeCountOnly(it.body) }
            .sortedByDescending { it.postedAtEpochMs }
            .distinctBy { it.conversationIdentity.ifBlank { "legacy:${it.sender.lowercase()}" } }
            .take(limit.coerceIn(1, 10))
            .toList()
    }

    fun pickActivePreview(previews: List<WhatsAppPreview>): WhatsAppPreview? =
        previews
            .sortedByDescending { it.postedAtEpochMs }
            .firstOrNull { !looksLikeCountOnly(it.body) }
            ?: previews.maxByOrNull { it.postedAtEpochMs }

    fun pickActivePreviews(previews: List<WhatsAppPreview>, limit: Int = 5): List<WhatsAppPreview> =
        previews.sortedByDescending { it.postedAtEpochMs }
            .filterNot { looksLikeCountOnly(it.body) }
            .distinctBy { it.conversationIdentity.ifBlank { "legacy:${it.sender.lowercase()}" } }
            .take(limit.coerceIn(1, 10))

    fun isStale(preview: WhatsAppPreview, nowEpochMs: Long, maxAgeMs: Long = 6 * 60 * 60 * 1000L): Boolean =
        preview.postedAtEpochMs <= 0L ||
            preview.postedAtEpochMs - nowEpochMs > 5 * 60_000L ||
            nowEpochMs - preview.postedAtEpochMs > maxAgeMs

    private fun opaqueId(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .take(16)
        .joinToString("") { byte -> "%02x".format(byte) }

    internal fun parseMessageLines(extras: Bundle): List<WhatsAppMessageLine> {
        val fromStyle = parseParcelableMessages(extras)
        if (fromStyle.isNotEmpty()) return fromStyle
        val historic = messageBundles(extras, Notification.EXTRA_HISTORIC_MESSAGES)
            .mapNotNull { parcelableToLine(it) }
        if (historic.isNotEmpty()) return historic
        val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES) ?: return emptyList()
        return textLines.mapNotNull { cs ->
            val raw = cs?.toString()?.trim().orEmpty()
            if (raw.isEmpty()) return@mapNotNull null
            val split = raw.split(": ", limit = 2)
            if (split.size == 2) {
                WhatsAppMessageLine(sender = split[0].trim(), text = split[1].trim())
            } else {
                WhatsAppMessageLine(sender = "", text = raw)
            }
        }
    }

    private fun parseParcelableMessages(extras: Bundle): List<WhatsAppMessageLine> =
        messageParcelables(extras).mapNotNull { parcelableToLine(it) }

    private fun messageParcelables(extras: Bundle): List<Any> =
        messageBundles(extras, Notification.EXTRA_MESSAGES)

    private fun messageBundles(extras: Bundle, key: String): List<Any> {
        BundleCompat.getParcelableArray(extras, key, android.os.Parcelable::class.java)
            ?.filterNotNull()
            ?.toList()
            ?.let { return it }
        return BundleCompat.getParcelableArrayList(extras, key, android.os.Parcelable::class.java)
            ?.filterNotNull()
            .orEmpty()
    }

    private fun parcelableToLine(item: Any?): WhatsAppMessageLine? = when (item) {
        is Bundle -> lineFromBundle(item)
        is Notification.MessagingStyle.Message -> {
            val text = item.text?.toString()?.trim().orEmpty()
            if (text.isEmpty()) null
            else WhatsAppMessageLine(
                sender = item.senderPerson?.name?.toString()?.trim().orEmpty(),
                text = text,
                timestampMs = item.timestamp,
            )
        }
        else -> null
    }

    private fun lineFromBundle(bundle: Bundle): WhatsAppMessageLine? {
        val text = bundle.getCharSequence("text")?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return null
        val senderCs = bundle.getCharSequence("sender")
        val person = personFrom(bundle)
        val sender = senderCs?.toString()?.trim().orEmpty()
            .ifEmpty { person?.name?.toString()?.trim().orEmpty() }
        return WhatsAppMessageLine(
            sender = sender,
            text = text,
            timestampMs = bundle.getLong("time", 0L),
        )
    }

    private fun personFrom(bundle: Bundle): Person? =
        BundleCompat.getParcelable(bundle, "sender_person", Person::class.java)

    private fun chatSender(
        conversationTitle: CharSequence?,
        title: CharSequence?,
        lineSender: String,
        selfDisplayName: String?,
    ): String {
        val chat = conversationTitle?.toString()?.trim().orEmpty()
        if (chat.isNotEmpty() &&
            !chat.equals("WhatsApp", ignoreCase = true) &&
            !isOwnSender(chat, selfDisplayName)
        ) {
            return chat
        }
        val headline = title?.toString()?.trim().orEmpty()
        if (headline.isNotEmpty() &&
            !headline.equals("WhatsApp", ignoreCase = true) &&
            !isOwnSender(headline, selfDisplayName)
        ) {
            return headline
        }
        return lineSender.ifBlank { "WhatsApp" }
    }
}

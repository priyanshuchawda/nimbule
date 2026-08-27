package app.nimbule.data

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
        // WhatsApp often prefixes your reply in the body: "You: …"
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
        // Skip summary-only noise like "WhatsApp" with empty body
        if (sender.equals("WhatsApp", ignoreCase = true) && body.isEmpty()) return null
        if (isOwnMessage(sender, body)) return null
        return WhatsAppPreview(
            sender = sender.ifEmpty { "WhatsApp" },
            body = body.ifEmpty { "New message" },
            postedAtEpochMs = postedAtEpochMs,
        )
    }

    fun isStale(preview: WhatsAppPreview, nowEpochMs: Long, maxAgeMs: Long = 6 * 60 * 60 * 1000L): Boolean =
        nowEpochMs - preview.postedAtEpochMs > maxAgeMs
}

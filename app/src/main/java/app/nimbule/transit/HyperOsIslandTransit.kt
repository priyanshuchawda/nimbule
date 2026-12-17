package app.nimbule.transit

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.nimbule.R
import app.nimbule.data.PmpmlLiveBus
import app.nimbule.data.PmpmlLiveScheduleMatch
import app.nimbule.data.PmpmlLiveScheduleMatcher
import app.nimbule.data.PmpmlMatchConfidence

/** Capability probe and documented local Focus Notification builder for a selected live bus. */
internal object HyperOsIslandTransit {
    const val CHANNEL_ID = "transit_island"
    const val NOTIFICATION_ID = 16504
    private const val FOCUS_PERMISSION_URI = "content://miui.statusbar.notification.public"
    private const val FOCUS_PARAM = "miui.focus.param"

    data class Support(
        val protocol: Int,
        val islandSupported: Boolean,
        val focusPermission: Boolean,
        val notificationsAllowed: Boolean,
    )

    fun inspect(context: Context): Support {
        val protocol = runCatching {
            Settings.System.getInt(context.contentResolver, "notification_focus_protocol", 0)
        }.getOrDefault(0)
        val focusAllowed = runCatching {
            val reply = context.contentResolver.call(
                Uri.parse(FOCUS_PERMISSION_URI),
                "canShowFocus",
                null,
                Bundle().apply { putString("package", context.packageName) },
            )
            reply?.getBoolean("canShowFocus", false) == true
        }.getOrDefault(false)
        val notificationAllowed = (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            (context.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() == true)
        return Support(
            protocol = protocol,
            islandSupported = protocol >= 3,
            focusPermission = focusAllowed,
            notificationsAllowed = notificationAllowed,
        )
    }

    fun hasNotificationPermission(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            (context.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() == true)

    fun buildNotification(
        context: Context,
        bus: PmpmlLiveBus,
        match: PmpmlLiveScheduleMatch?,
        nowEpochSeconds: Long,
        tracking: Boolean,
        statusMessage: String? = null,
        targetStopName: String? = null,
        stopPendingIntent: PendingIntent? = null,
        openPendingIntent: PendingIntent? = null,
        supportOverride: Support? = null,
    ): android.app.Notification? {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return null
        val support = supportOverride ?: inspect(context)
        if (!support.notificationsAllowed) return null
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Live bus tracking", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Selected PMPML bus position and next-stop estimate"
                    setShowBadge(false)
                },
            )
        }
        val fixAge = (nowEpochSeconds - bus.fixEpochSeconds).coerceAtLeast(0L)
        val targetPrediction = PmpmlLiveScheduleMatcher.predictionForStop(match, targetStopName)
        val nextStop = match?.nextStop ?: bus.nextStopName ?: "Next stop unavailable"
        // The compact and expanded Island title both identify the bus's immediate next stop.
        // The selected destination is kept in the regular notification status, not substituted here.
        val displayStop = nextStop
        val matchedNextStop = match?.upcomingStops?.firstOrNull()
        val compactNextStopEta = if (bus.isEstimated) {
            val arrival = matchedNextStop?.estimatedEpochSeconds ?: bus.nextStopArrivalEpochSeconds
            arrival?.let { "${((it - nowEpochSeconds + 59L) / 60L).coerceAtLeast(0L)} min · schedule" }
                ?: "Schedule estimate"
        } else if (fixAge <= 120L && match?.confidence == PmpmlMatchConfidence.HIGH) {
            matchedNextStop?.estimatedEpochSeconds
                ?.takeIf { it > nowEpochSeconds }
                ?.let { "${((it - nowEpochSeconds + 59L) / 60L).coerceAtLeast(1L)} min" }
                ?: "GPS ${ageLabel(fixAge)}"
        } else {
            "GPS ${ageLabel(fixAge)}"
        }
        val scheduledEta = targetPrediction?.estimatedEpochSeconds
            ?: bus.nextStopArrivalEpochSeconds ?: match?.upcomingStops?.firstOrNull()?.scheduledEpochSeconds
        val eta = if (bus.isEstimated) {
            scheduledEta?.let { "${((it - nowEpochSeconds + 59) / 60).coerceAtLeast(0)} min · schedule" }
                ?: "Schedule estimate"
        } else {
            (targetPrediction?.estimatedEpochSeconds ?: match?.estimatedArrivalEpochSeconds)
                ?.takeIf { fixAge <= 120L && match?.confidence == PmpmlMatchConfidence.HIGH && it > nowEpochSeconds }
                ?.let { "${((it - nowEpochSeconds + 59) / 60).coerceAtLeast(1)} min" }
                ?: "GPS ${ageLabel(fixAge)}"
        }
        val freshLabel = if (bus.isEstimated) "Offline timetable estimate" else if (fixAge <= 120L) {
            "Live GPS · ${ageLabel(fixAge)}"
        } else "Stale GPS · ${ageLabel(fixAge)}"
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_widget_transit)
            .setContentTitle("Route ${bus.routeNumber} · ${if (targetStopName.isNullOrBlank()) nextStop else "toward $displayStop"}")
            .setContentText(statusMessage ?: if (bus.isEstimated) "$displayStop · $eta" else "$eta · $freshLabel")
            .setSubText("PMPML · Nimbule")
            .setOnlyAlertOnce(true)
            .setOngoing(tracking)
            .setAutoCancel(!tracking)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
        openPendingIntent?.let(builder::setContentIntent)
        if (tracking && stopPendingIntent != null) {
            builder.addAction(R.drawable.ic_island_stop, "Stop tracking", stopPendingIntent)
            builder.setDeleteIntent(stopPendingIntent)
        }
        val notification = builder.build()
        if (support.islandSupported && support.focusPermission) {
            notification.extras.putBundle("miui.focus.pics", Bundle().apply {
                putParcelable("miui.focus.pic_transit", Icon.createWithResource(context, R.drawable.ic_widget_transit))
            })
            if (tracking && stopPendingIntent != null) {
                val stopAction = android.app.Notification.Action.Builder(
                    Icon.createWithResource(context, R.drawable.ic_island_stop),
                    "Stop tracking",
                    stopPendingIntent,
                ).build()
                notification.extras.putBundle("miui.focus.actions", Bundle().apply {
                    putParcelable("miui.focus.action_stop", stopAction)
                })
            }
            notification.extras.putString(
                FOCUS_PARAM,
                focusPayload(
                    bus = bus,
                    nextStop = displayStop,
                    eta = compactNextStopEta,
                    freshness = freshLabel,
                    tracking = tracking,
                    compactStopName = nextStop,
                    compactEta = compactNextStopEta,
                ),
            )
        }
        return notification
    }

    internal fun focusPayload(
        bus: PmpmlLiveBus,
        nextStop: String,
        eta: String,
        freshness: String,
        tracking: Boolean = false,
        compactStopName: String = nextStop,
        compactEta: String = eta,
    ): String {
        val islandStop = compactStopName.ifBlank { nextStop }
        val islandEta = compactEta.ifBlank { eta }
        val color = when (bus.routeNumber) {
            "165" -> "#53D4AC"
            "133A" -> "#FFBD61"
            else -> "#63C7F2"
        }
        val icon = "\"type\":1,\"pic\":\"miui.focus.pic_transit\""
        val textInfo = "\"frontTitle\":${jsonString("Route ${bus.routeNumber}")}," +
            "\"title\":${jsonString(islandStop.take(32))}," +
            "\"content\":${jsonString(islandEta.take(32))},\"useHighLight\":true"
        val island = "{\"islandProperty\":1,\"islandTimeout\":3600," +
            "\"highlightColor\":${jsonString(color)}," +
            "\"bigIslandArea\":{\"imageTextInfoLeft\":{\"type\":1,\"picInfo\":{$icon},\"textInfo\":{$textInfo}}}," +
            "\"smallIslandArea\":{\"imageTextInfoRight\":{" +
            "\"type\":6,\"picInfo\":{\"type\":4,\"pic\":\"miui.focus.pic_transit\"}," +
            "\"textInfo\":{\"title\":${jsonString(bus.routeNumber)}," +
            "\"content\":${jsonString(compactProgress(compactStopName, compactEta, freshness))},\"showHighlightColor\":true}}}}"
        val baseInfo = "{\"title\":${jsonString("Route ${bus.routeNumber}")}," +
            "\"content\":${jsonString("$islandStop · $islandEta")},\"type\":2}"
        val actions = if (tracking) ",\"actions\":[{\"action\":\"miui.focus.action_stop\"}]" else ""
        val progressLine = when {
            islandEta.startsWith("GPS ", ignoreCase = true) || freshness.startsWith("Stale", ignoreCase = true) ||
                freshness.startsWith("Connection lost", ignoreCase = true) -> "Following to $islandStop"
            islandEta.contains("schedule", ignoreCase = true) -> "Estimated arrival at $islandStop · $islandEta"
            else -> "Arriving at $islandStop · $islandEta"
        }
        val focusText = "\"iconTextInfo\":{" +
            "\"title\":${jsonString("Route ${bus.routeNumber}")}," +
            "\"content\":${jsonString(progressLine)}," +
            "\"subContent\":${jsonString(freshness)}," +
            "\"colorTitle\":${jsonString(color)},\"colorTitleDark\":${jsonString(color)}," +
            "\"animIconInfo\":{\"type\":0,\"src\":\"miui.focus.pic_transit\",\"srcDark\":\"miui.focus.pic_transit\"}}"
        return "{\"param_v2\":{\"protocol\":1,\"business\":\"navigation\"," +
            "\"enableFloat\":false,\"updatable\":$tracking,\"timeout\":720," +
            "\"baseInfo\":$baseInfo,$focusText$actions,\"param_island\":$island}}"
    }

    private fun compactProgress(nextStop: String, eta: String, freshness: String): String {
        val compactEta = when {
            freshness.startsWith("Stale", ignoreCase = true) ||
                freshness.startsWith("Connection lost", ignoreCase = true) ->
                eta.removePrefix("GPS ").substringBefore(" ago").take(8)
            eta.startsWith("GPS ", ignoreCase = true) -> eta.removePrefix("GPS ").substringBefore(" ago").take(8)
            eta.contains("schedule", ignoreCase = true) -> {
                val scheduledValue = eta.substringBefore(" ·").trim().removePrefix("~")
                    .removeSuffix(" min").removeSuffix("m")
                "~${scheduledValue}m"
            }
            eta.equals("At final stop", ignoreCase = true) -> "Here"
            else -> eta.removeSuffix(" min").let { if (it == eta) eta else "${it}m" }.take(8)
        }
        if (nextStop.isBlank() || nextStop.equals("Next stop unavailable", ignoreCase = true)) return compactEta

        // Keep the stop recognizable while staying within the narrow compact Island slot.
        val shortStop = nextStop.trim().replace(Regex("\\s+"), " ").let { name ->
            if (name.length <= 10) name else "${name.take(9).trimEnd()}…"
        }
        return "$shortStop $compactEta".take(20)
    }

    private fun jsonString(value: String): String = buildString(value.length + 2) {
        append('"')
        value.forEach { character ->
            when (character) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (character.code < 0x20) append("\\u%04x".format(character.code)) else append(character)
            }
        }
        append('"')
    }

    private fun ageLabel(seconds: Long): String = when {
        seconds < 60 -> "${seconds}s ago"
        seconds < 3_600 -> "${seconds / 60}m ago"
        else -> "${seconds / 3_600}h ago"
    }
}

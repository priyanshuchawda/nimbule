package app.nimbule.transit

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import app.nimbule.data.PmpmlLiveBus
import app.nimbule.data.PmpmlLiveDataSource
import app.nimbule.data.PmpmlLiveScheduleMatch
import app.nimbule.data.PmpmlLiveScheduleMatcher
import app.nimbule.data.PmpmlMatchConfidence
import app.nimbule.data.PmpmlOfflineBusEstimator
import app.nimbule.data.TransitRefreshPolicy
import app.nimbule.ui.PmpmlBusMapActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal object TransitIslandTrackerPolicy {
    fun isTrackable(bus: PmpmlLiveBus): Boolean = if (bus.isEstimated) {
        !bus.tripId.isNullOrBlank() && bus.entityKey.startsWith("offline-")
    } else {
        !bus.vehicleId.isNullOrBlank()
    }

    fun isSelectedLiveVehicle(bus: PmpmlLiveBus, routeId: String, routeNumber: String, vehicleId: String): Boolean =
        !bus.isEstimated && bus.routeId == routeId && bus.routeNumber == routeNumber && bus.vehicleId == vehicleId

    fun isSelectedOfflineTrip(bus: PmpmlLiveBus, routeId: String, routeNumber: String, entityKey: String, tripId: String): Boolean =
        bus.isEstimated && bus.routeId == routeId && bus.routeNumber == routeNumber &&
            bus.entityKey == entityKey && bus.tripId == tripId
}

/** User-started live bus follow session; updates one ongoing notification and Xiaomi Island. */
class TransitIslandTrackingService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var refreshJob: Job? = null
    private var generation = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val config = intent?.let(TrackingConfig::fromIntent) ?: restoreConfig()
        val initialBus = intent?.let(::busFromIntent) ?: restoreBus()
        if (config == null || initialBus == null) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        save(config, initialBus)
        val requestGeneration = ++generation
        refreshJob?.cancel()
        startForeground(
            HyperOsIslandTransit.NOTIFICATION_ID,
            checkNotNull(
                buildNotification(
                    initialBus,
                    null,
                    if (config.isEstimated) "Starting offline timetable tracking…" else "Connecting to live bus positions…",
                    SUPPORT_PENDING,
                    config.targetStopName,
                ),
            ),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
        refreshJob = serviceScope.launch {
            if (config.isEstimated) trackOffline(config, initialBus, requestGeneration)
            else trackLive(config, initialBus, requestGeneration)
        }
        return START_STICKY
    }

    private suspend fun trackLive(config: TrackingConfig, startingBus: PmpmlLiveBus, requestGeneration: Long) {
        var currentBus = startingBus
        var currentMatch: PmpmlLiveScheduleMatch? = null
        var failures = 0
        val support = HyperOsIslandTransit.inspect(this)
        val routes = try {
            PmpmlLiveDataSource.loadBundledRoutes(applicationContext)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
        val routeNumbersById = mapOf(config.routeId to config.routeNumber)
        val route = routes.firstOrNull { it.routeId == config.routeId && it.routeNumber == config.routeNumber }
        val schedules = runCatching { PmpmlOfflineBusEstimator.schedulesForDetails(applicationContext) }.getOrDefault(emptyList())

        while (serviceScope.isActive && generation == requestGeneration) {
            var nextDelay = TransitRefreshPolicy.liveIntervalMs(batterySaver = false)
            var message: String
            try {
                val snapshot = PmpmlLiveDataSource.loadLiveSnapshot(routeNumbersById)
                val selected = snapshot.buses.firstOrNull { bus ->
                    TransitIslandTrackerPolicy.isSelectedLiveVehicle(bus, config.routeId, config.routeNumber, config.vehicleId.orEmpty())
                }
                if (selected != null && selected.fixEpochSeconds >= currentBus.fixEpochSeconds) {
                    currentBus = selected
                    currentMatch = route?.let {
                        PmpmlLiveScheduleMatcher.match(
                            bus = selected,
                            route = it,
                            schedules = schedules,
                            nowEpochSeconds = System.currentTimeMillis() / 1_000L,
                            upcomingLimit = 32,
                            preferredTripId = currentMatch?.tripId,
                        ).takeIf { match -> match.confidence != PmpmlMatchConfidence.NONE }
                    }
                    save(config, currentBus)
                    failures = 0
                    message = trackingStatus(currentBus, currentMatch, absentFromFeed = false, config.targetStopName)
                } else {
                    failures += 1
                    nextDelay = retryDelay(failures)
                    message = trackingStatus(currentBus, currentMatch, absentFromFeed = true, config.targetStopName)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failures += 1
                nextDelay = retryDelay(failures)
                message = trackingStatus(currentBus, currentMatch, absentFromFeed = true, config.targetStopName)
            }
            if (generation != requestGeneration) return
            updateNotification(currentBus, currentMatch, message, support, config.targetStopName)
            delay(nextDelay)
        }
    }

    private suspend fun trackOffline(config: TrackingConfig, startingBus: PmpmlLiveBus, requestGeneration: Long) {
        val support = HyperOsIslandTransit.inspect(this)
        val routes = try {
            PmpmlLiveDataSource.loadBundledRoutes(applicationContext).filter { it.routeId == config.routeId }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
        val schedules = runCatching {
            PmpmlOfflineBusEstimator.schedulesForDetails(applicationContext).filter { it.routeId == config.routeId }
        }.getOrDefault(emptyList())
        val prepared = if (routes.isNotEmpty() && schedules.isNotEmpty()) {
            runCatching { PmpmlOfflineBusEstimator.prepare(routes, schedules) }.getOrNull()
        } else null
        if (prepared == null) {
            updateNotification(startingBus, null, "Offline trip details are unavailable", support, config.targetStopName)
            stopSelf()
            return
        }

        var currentBus = startingBus
        var currentMatch: PmpmlLiveScheduleMatch? = null
        while (serviceScope.isActive && generation == requestGeneration) {
            val now = System.currentTimeMillis()
            val selected = withContext(Dispatchers.Default) {
                PmpmlOfflineBusEstimator.estimate(prepared, now).firstOrNull { bus ->
                    TransitIslandTrackerPolicy.isSelectedOfflineTrip(
                        bus, config.routeId, config.routeNumber, config.entityKey.orEmpty(), config.tripId.orEmpty(),
                    )
                }
            }
            if (selected == null) {
                getSystemService(android.app.NotificationManager::class.java)
                    ?.cancel(HyperOsIslandTransit.NOTIFICATION_ID)
                stopSelf()
                return
            }
            if (generation != requestGeneration) return
            currentBus = selected
            val route = routes.firstOrNull { it.routeId == config.routeId }
            currentMatch = route?.let {
                PmpmlLiveScheduleMatcher.match(
                    bus = selected,
                    route = it,
                    schedules = schedules,
                    nowEpochSeconds = now / 1_000L,
                    upcomingLimit = 32,
                    preferredTripId = config.tripId,
                ).takeIf { match -> match.confidence != PmpmlMatchConfidence.NONE && match.tripId == config.tripId }
            }
            save(config, currentBus)
            val targetedStop = PmpmlLiveScheduleMatcher.predictionForStop(currentMatch, config.targetStopName)
            val eta = targetedStop?.estimatedEpochSeconds?.let { arrival ->
                val minutes = ((arrival - now / 1_000L + 59L) / 60L).coerceAtLeast(0L)
                "Arriving at ${targetedStop.name} · ${minutes} min"
            } ?: currentBus.nextStopArrivalEpochSeconds?.let { arrival ->
                val minutes = ((arrival - now / 1_000L + 59L) / 60L).coerceAtLeast(0L)
                currentBus.nextStopName?.let { "Arriving at $it · ${minutes} min" } ?: "Next stop in ${minutes} min"
            } ?: "At final stop"
            updateNotification(currentBus, currentMatch, "Offline timetable estimate · $eta", support, config.targetStopName)
            delay(TransitRefreshPolicy.offlineIntervalMs(batterySaver = false))
        }
    }

    private fun retryDelay(failureCount: Int): Long =
        TransitRefreshPolicy.liveRetryDelayMs(failureCount, batterySaver = false, jitterFactor = 1.0)

    private fun trackingStatus(
        bus: PmpmlLiveBus,
        match: PmpmlLiveScheduleMatch?,
        absentFromFeed: Boolean,
        targetStopName: String?,
    ): String {
        val age = ((System.currentTimeMillis() / 1_000L) - bus.fixEpochSeconds).coerceAtLeast(0L)
        val targeted = PmpmlLiveScheduleMatcher.predictionForStop(match, targetStopName)
        val eta = (targeted?.estimatedEpochSeconds ?: match?.estimatedArrivalEpochSeconds)
            ?.takeIf { bus.isEstimated || age <= 120L && match?.confidence == PmpmlMatchConfidence.HIGH }
            ?.takeIf { it > System.currentTimeMillis() / 1_000L }
        if (bus.isEstimated) {
            val offlineStop = targeted?.name ?: targetStopName ?: bus.nextStopName
            val offlineEta = targeted?.estimatedEpochSeconds ?: bus.nextStopArrivalEpochSeconds
            val minutes = offlineEta?.let { ((it - System.currentTimeMillis() / 1_000L + 59L) / 60L).coerceAtLeast(0L) }
            return offlineStop?.let { "Offline estimate · $it${minutes?.let { value -> " · $value min" }.orEmpty()}" }
                ?: "Offline timetable estimate"
        }
        return when {
            absentFromFeed -> "${if (age > 120L) "Connection lost" else "Bus not in latest GPS update"} · last fix ${ageText(age)}"
            age > 120L -> "Stale GPS · last fix ${ageText(age)}"
            eta != null -> "Arriving at ${targeted?.name ?: match?.nextStop ?: "next stop"} · ${((eta - System.currentTimeMillis() / 1_000L + 59) / 60).coerceAtLeast(1)} min"
            !targetStopName.isNullOrBlank() -> "Following toward $targetStopName · GPS ${ageText(age)}"
            else -> "Live GPS · last fix ${ageText(age)}"
        }
    }

    private fun ageText(seconds: Long): String = when {
        seconds < 60L -> "${seconds}s ago"
        seconds < 3_600L -> "${seconds / 60L}m ago"
        else -> "${seconds / 3_600L}h ago"
    }

    private fun updateNotification(
        bus: PmpmlLiveBus,
        match: PmpmlLiveScheduleMatch?,
        status: String,
        support: HyperOsIslandTransit.Support,
        targetStopName: String?,
    ) {
        val notification = buildNotification(bus, match, status, support, targetStopName) ?: return
        getSystemService(android.app.NotificationManager::class.java)
            ?.notify(HyperOsIslandTransit.NOTIFICATION_ID, notification)
    }

    private fun buildNotification(
        bus: PmpmlLiveBus,
        match: PmpmlLiveScheduleMatch?,
        status: String,
        support: HyperOsIslandTransit.Support,
        targetStopName: String?,
    ): Notification? = HyperOsIslandTransit.buildNotification(
        context = this,
        bus = bus,
        match = match,
        nowEpochSeconds = System.currentTimeMillis() / 1_000L,
        tracking = true,
        statusMessage = status,
        targetStopName = targetStopName,
        stopPendingIntent = stopPendingIntent(),
        openPendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_OPEN_MAP,
            Intent(this, PmpmlBusMapActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        ),
        supportOverride = support,
    )

    private fun stopPendingIntent(): PendingIntent = PendingIntent.getBroadcast(
        this,
        REQUEST_STOP,
        Intent(this, TransitIslandStopReceiver::class.java).setAction(ACTION_STOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun busFromIntent(intent: Intent): PmpmlLiveBus? {
        val routeId = intent.getStringExtra(EXTRA_ROUTE_ID)?.takeIf(String::isNotBlank) ?: return null
        val routeNumber = intent.getStringExtra(EXTRA_ROUTE_NUMBER)?.takeIf(String::isNotBlank) ?: return null
        val estimated = intent.getBooleanExtra(EXTRA_IS_ESTIMATED, false)
        val vehicleId = intent.getStringExtra(EXTRA_VEHICLE_ID)?.takeIf(String::isNotBlank)
        val tripId = intent.getStringExtra(EXTRA_TRIP_ID)?.takeIf(String::isNotBlank)
        val entityKey = intent.getStringExtra(EXTRA_ENTITY_KEY)?.takeIf(String::isNotBlank)
        if (estimated && (tripId == null || entityKey == null)) return null
        if (!estimated && vehicleId == null) return null
        return PmpmlLiveBus(
            entityKey = entityKey ?: "$routeId:vehicle:$vehicleId",
            routeId = routeId,
            routeNumber = routeNumber,
            latitude = intent.getDoubleExtra(EXTRA_LATITUDE, 0.0),
            longitude = intent.getDoubleExtra(EXTRA_LONGITUDE, 0.0),
            bearingDegrees = null,
            fixEpochSeconds = intent.getLongExtra(EXTRA_FIX_TIME, System.currentTimeMillis() / 1_000L),
            nextStopId = null,
            currentStatus = "Tracking started",
            isEstimated = estimated,
            nextStopName = intent.getStringExtra(EXTRA_NEXT_STOP),
            nextStopArrivalEpochSeconds = intent.getLongExtra(EXTRA_NEXT_STOP_ETA, 0L).takeIf { it > 0L },
            vehicleId = vehicleId,
            tripId = tripId,
            reportedLicensePlate = intent.getStringExtra(EXTRA_LABEL),
        )
    }

    private fun restoreConfig(): TrackingConfig? = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).let { prefs ->
        val routeId = prefs.getString(PREF_ROUTE_ID, null) ?: return@let null
        val routeNumber = prefs.getString(PREF_ROUTE_NUMBER, null) ?: return@let null
        val isEstimated = prefs.getBoolean(PREF_IS_ESTIMATED, false)
        val vehicleId = prefs.getString(PREF_VEHICLE_ID, null)
        val tripId = prefs.getString(PREF_TRIP_ID, null)
        val entityKey = prefs.getString(PREF_ENTITY_KEY, null)
        if (isEstimated && (tripId.isNullOrBlank() || entityKey.isNullOrBlank())) return@let null
        if (!isEstimated && vehicleId.isNullOrBlank()) return@let null
        TrackingConfig(routeId, routeNumber, isEstimated, entityKey, tripId, vehicleId, prefs.getString(PREF_TARGET_STOP, null))
    }

    private fun restoreBus(): PmpmlLiveBus? {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val config = restoreConfig() ?: return null
        return PmpmlLiveBus(
            entityKey = config.entityKey ?: "${config.routeId}:vehicle:${config.vehicleId}",
            routeId = config.routeId,
            routeNumber = config.routeNumber,
            latitude = prefs.getFloat(PREF_LATITUDE, 0f).toDouble(),
            longitude = prefs.getFloat(PREF_LONGITUDE, 0f).toDouble(),
            bearingDegrees = null,
            fixEpochSeconds = prefs.getLong(PREF_FIX_TIME, 0L),
            nextStopId = null,
            currentStatus = "Restoring live tracking",
            isEstimated = prefs.getBoolean(PREF_IS_ESTIMATED, false),
            nextStopName = prefs.getString(PREF_NEXT_STOP, null),
            nextStopArrivalEpochSeconds = prefs.getLong(PREF_NEXT_STOP_ETA, 0L).takeIf { it > 0L },
            vehicleId = config.vehicleId,
            tripId = config.tripId,
            reportedLicensePlate = prefs.getString(PREF_LABEL, null),
        )
    }

    private fun save(config: TrackingConfig, bus: PmpmlLiveBus) {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
            .putString(PREF_ROUTE_ID, config.routeId)
            .putString(PREF_ROUTE_NUMBER, config.routeNumber)
            .putBoolean(PREF_IS_ESTIMATED, config.isEstimated)
            .putString(PREF_ENTITY_KEY, config.entityKey)
            .putString(PREF_TRIP_ID, config.tripId)
            .putString(PREF_VEHICLE_ID, config.vehicleId)
            .putString(PREF_TARGET_STOP, config.targetStopName)
            .putString(PREF_LABEL, bus.reportedLicensePlate ?: bus.vehicleLabel)
            .putString(PREF_NEXT_STOP, bus.nextStopName)
            .putLong(PREF_NEXT_STOP_ETA, bus.nextStopArrivalEpochSeconds ?: 0L)
            .putFloat(PREF_LATITUDE, bus.latitude.toFloat())
            .putFloat(PREF_LONGITUDE, bus.longitude.toFloat())
            .putLong(PREF_FIX_TIME, bus.fixEpochSeconds)
            .apply()
    }

    override fun onTimeout(startId: Int, foregroundServiceType: Int) {
        stopSelf(startId)
    }

    override fun onDestroy() {
        generation += 1L
        refreshJob?.cancel()
        serviceScope.cancel()
        getSystemService(android.app.NotificationManager::class.java)?.cancel(HyperOsIslandTransit.NOTIFICATION_ID)
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().clear().apply()
        super.onDestroy()
    }

    private data class TrackingConfig(
        val routeId: String,
        val routeNumber: String,
        val isEstimated: Boolean,
        val entityKey: String?,
        val tripId: String?,
        val vehicleId: String?,
        val targetStopName: String?,
    ) {
        fun toIntent(context: Context): Intent = Intent(context, TransitIslandTrackingService::class.java).apply {
            action = ACTION_START
            putExtra(EXTRA_ROUTE_ID, routeId)
            putExtra(EXTRA_ROUTE_NUMBER, routeNumber)
            putExtra(EXTRA_VEHICLE_ID, vehicleId)
            putExtra(EXTRA_IS_ESTIMATED, isEstimated)
            putExtra(EXTRA_ENTITY_KEY, entityKey)
            putExtra(EXTRA_TRIP_ID, tripId)
            putExtra(EXTRA_TARGET_STOP, targetStopName)
        }

        companion object {
            fun fromIntent(intent: Intent): TrackingConfig? {
                val routeId = intent.getStringExtra(EXTRA_ROUTE_ID)?.takeIf(String::isNotBlank) ?: return null
                val routeNumber = intent.getStringExtra(EXTRA_ROUTE_NUMBER)?.takeIf(String::isNotBlank) ?: return null
                val isEstimated = intent.getBooleanExtra(EXTRA_IS_ESTIMATED, false)
                val vehicleId = intent.getStringExtra(EXTRA_VEHICLE_ID)?.takeIf(String::isNotBlank)
                val tripId = intent.getStringExtra(EXTRA_TRIP_ID)?.takeIf(String::isNotBlank)
                val entityKey = intent.getStringExtra(EXTRA_ENTITY_KEY)?.takeIf(String::isNotBlank)
                if (isEstimated && (tripId == null || entityKey == null)) return null
                if (!isEstimated && vehicleId == null) return null
                return TrackingConfig(routeId, routeNumber, isEstimated, entityKey, tripId, vehicleId,
                    intent.getStringExtra(EXTRA_TARGET_STOP)?.takeIf(String::isNotBlank))
            }
        }
    }

    companion object {
        private val SUPPORT_PENDING = HyperOsIslandTransit.Support(
            protocol = 0,
            islandSupported = false,
            focusPermission = false,
            notificationsAllowed = true,
        )
        private const val ACTION_START = "app.nimbule.transit.action.START_ISLAND_TRACKING"
        const val ACTION_STOP = "app.nimbule.transit.action.STOP_ISLAND_TRACKING"
        private const val EXTRA_ROUTE_ID = "route_id"
        private const val EXTRA_ROUTE_NUMBER = "route_number"
        private const val EXTRA_VEHICLE_ID = "vehicle_id"
        private const val EXTRA_LATITUDE = "latitude"
        private const val EXTRA_LONGITUDE = "longitude"
        private const val EXTRA_FIX_TIME = "fix_time"
        private const val EXTRA_LABEL = "vehicle_label"
        private const val EXTRA_IS_ESTIMATED = "is_estimated"
        private const val EXTRA_ENTITY_KEY = "entity_key"
        private const val EXTRA_TRIP_ID = "trip_id"
        private const val EXTRA_TARGET_STOP = "target_stop"
        private const val EXTRA_NEXT_STOP = "next_stop"
        private const val EXTRA_NEXT_STOP_ETA = "next_stop_eta"
        private const val REQUEST_STOP = 16505
        private const val REQUEST_OPEN_MAP = 16506
        private const val PREFS_NAME = "transit_island_tracking"
        private const val PREF_ROUTE_ID = "island_route_id"
        private const val PREF_ROUTE_NUMBER = "island_route_number"
        private const val PREF_VEHICLE_ID = "island_vehicle_id"
        private const val PREF_IS_ESTIMATED = "island_is_estimated"
        private const val PREF_ENTITY_KEY = "island_entity_key"
        private const val PREF_TRIP_ID = "island_trip_id"
        private const val PREF_TARGET_STOP = "island_target_stop"
        private const val PREF_LABEL = "island_vehicle_label"
        private const val PREF_LATITUDE = "island_latitude"
        private const val PREF_LONGITUDE = "island_longitude"
        private const val PREF_FIX_TIME = "island_fix_time"
        private const val PREF_NEXT_STOP = "island_next_stop"
        private const val PREF_NEXT_STOP_ETA = "island_next_stop_eta"

        fun start(context: Context, bus: PmpmlLiveBus, targetStopName: String? = null): Boolean {
            if (!TransitIslandTrackerPolicy.isTrackable(bus)) return false
            val config = TrackingConfig(
                routeId = bus.routeId,
                routeNumber = bus.routeNumber,
                isEstimated = bus.isEstimated,
                entityKey = bus.entityKey.takeIf { bus.isEstimated },
                tripId = bus.tripId,
                vehicleId = bus.vehicleId,
                targetStopName = targetStopName,
            )
            val intent = config.toIntent(context).apply {
                putExtra(EXTRA_LATITUDE, bus.latitude)
                putExtra(EXTRA_LONGITUDE, bus.longitude)
                putExtra(EXTRA_FIX_TIME, bus.fixEpochSeconds)
                putExtra(EXTRA_LABEL, bus.reportedLicensePlate ?: bus.vehicleLabel)
                putExtra(EXTRA_NEXT_STOP, bus.nextStopName)
                putExtra(EXTRA_NEXT_STOP_ETA, bus.nextStopArrivalEpochSeconds ?: 0L)
            }
            return runCatching {
                androidx.core.content.ContextCompat.startForegroundService(context, intent)
                true
            }.getOrDefault(false)
        }
    }
}

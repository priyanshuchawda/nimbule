package app.nimbule.data

import android.content.Context
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** Resolves the bundled Route 165 and 133A stop-by-stop matrices against their road shapes. */
object PmpmlOfflineBusEstimator {
    private val scheduleAssets = listOf(
        "bus/route-165-schedule.json",
        "bus/route-133a-schedule.json",
    )

    @Volatile
    private var cachedSchedules: List<PmpmlDirectionSchedule>? = null
    private data class CachedTrack(val sourcePath: List<PmpmlMapPoint>, val track: PmpmlBusTrack)
    private val trackCache = ConcurrentHashMap<String, CachedTrack>()

    internal data class PreparedRoutes(
        val tripIndex: PmpmlBusTripIndex,
        val routeNumberById: Map<String, String>,
    )

    fun schedulesForDetails(context: Context): List<PmpmlDirectionSchedule> = loadSchedules(context.applicationContext)

    fun estimate(
        context: Context,
        routes: List<PmpmlMapRoute>,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): List<PmpmlLiveBus> {
        return estimate(prepare(routes, loadSchedules(context.applicationContext)), nowEpochMs)
    }

    internal fun prepare(routes: List<PmpmlMapRoute>, schedules: List<PmpmlDirectionSchedule>): PreparedRoutes {
        val routesById = routes.associateBy(PmpmlMapRoute::routeId)
        val trips = ArrayList<PmpmlPreparedBusTrip>()
        val routeNumbers = LinkedHashMap<String, String>()
        for (schedule in schedules) {
            val route = routesById[schedule.routeId] ?: continue
            val cached = trackCache[schedule.routeId]
            val track = if (cached?.sourcePath === route.path) cached.track else {
                val built = PmpmlBusTrack.create(route.path)
                    ?: throw IllegalStateException("Route ${route.routeId} has no usable path")
                trackCache[schedule.routeId] = CachedTrack(route.path, built)
                built
            }
            routeNumbers[schedule.routeId] = schedule.routeNumber
            for (journey in schedule.journeys) {
                val times = journey.timesSeconds
                if (schedule.stops.size < 2 || times.size != schedule.stops.size) continue
                var monotonic = true
                for (index in 1 until times.size) {
                    if (times[index] < times[index - 1]) { monotonic = false; break }
                }
                if (!monotonic) continue
                trips += PmpmlPreparedBusTrip(schedule.routeId, journey.tripId, schedule.direction, schedule.stops, journey, track)
            }
        }
        return PreparedRoutes(PmpmlBusTripIndex(trips), routeNumbers.toMap())
    }

    internal fun estimate(prepared: PreparedRoutes, nowEpochMs: Long): List<PmpmlLiveBus> {
        return PmpmlBusScheduleResolver.resolvePrepared(nowEpochMs, prepared.tripIndex).map { position ->
            PmpmlLiveBus(
                entityKey = "offline-${position.routeId}-${position.tripId}-${position.serviceDate}",
                routeId = position.routeId,
                routeNumber = prepared.routeNumberById[position.routeId] ?: "",
                latitude = position.latitude,
                longitude = position.longitude,
                bearingDegrees = position.bearingDegrees,
                fixEpochSeconds = nowEpochMs / 1_000L,
                nextStopId = null,
                nextStopArrivalEpochSeconds = position.etaSeconds?.let { nowEpochMs / 1_000L + it },
                currentStatus = "Offline · ${position.direction}",
                isEstimated = true,
                nextStopName = position.nextStopName,
                tripId = position.tripId,
            )
        }
    }

    private fun loadSchedules(context: Context): List<PmpmlDirectionSchedule> {
        cachedSchedules?.let { return it }
        return synchronized(this) {
            cachedSchedules?.let { return@synchronized it }
            val schedules = scheduleAssets.flatMap { assetName ->
                val root = try {
                    JSONObject(context.assets.open(assetName).bufferedReader().use { it.readText() })
                } catch (failure: Exception) {
                    throw IOException("Offline timetable asset could not be opened: $assetName", failure)
                }
                if (root.optInt("schemaVersion") != 1) {
                    throw IOException("Offline timetable asset version is unsupported: $assetName")
                }
                val directionArray = root.optJSONArray("directions")
                    ?: throw IOException("Offline timetable asset has no directions: $assetName")
                buildList {
                    for (directionIndex in 0 until directionArray.length()) {
                        val item = directionArray.optJSONObject(directionIndex) ?: continue
                        val stopsJson = item.optJSONArray("stops") ?: continue
                        val tripsJson = item.optJSONArray("trips") ?: continue
                        val stops = buildList {
                            for (index in 0 until stopsJson.length()) {
                                val stop = stopsJson.optJSONObject(index) ?: continue
                                val name = stop.optString("name").takeIf(String::isNotBlank) ?: continue
                                val distance = stop.optDouble("distanceMeters", Double.NaN)
                                if (!distance.isFinite() || distance < 0.0) continue
                                add(PmpmlScheduledStop(name, distance))
                            }
                        }
                        val journeys = buildList {
                            for (index in 0 until tripsJson.length()) {
                                val trip = tripsJson.optJSONObject(index) ?: continue
                                val timesJson = trip.optJSONArray("timesSeconds") ?: continue
                                val times = buildList {
                                    for (timeIndex in 0 until timesJson.length()) {
                                        val time = timesJson.optInt(timeIndex, Int.MIN_VALUE)
                                        if (time == Int.MIN_VALUE) break
                                        add(time)
                                    }
                                }
                                if (times.size == stops.size && times.zipWithNext().all { (a, b) -> b >= a }) {
                                    add(PmpmlScheduledJourney(trip.optString("tripId", "${item.optString("routeId")}-$index"), times))
                                }
                            }
                        }
                        if (stops.size < 2 || journeys.isEmpty()) continue
                        if (stops.zipWithNext().any { (a, b) -> b.distanceMeters < a.distanceMeters }) {
                            throw IOException("Stop order is invalid for route ${item.optString("routeId")}")
                        }
                        add(
                            PmpmlDirectionSchedule(
                                routeNumber = item.optString("routeNumber"),
                                routeId = item.optString("routeId"),
                                direction = item.optString("direction"),
                                stops = stops,
                                journeys = journeys,
                            ),
                        )
                    }
                }
            }
            val expectedTrips = mapOf("165" to 57, "133A" to 41)
            val routeCounts = schedules.groupingBy(PmpmlDirectionSchedule::routeNumber).eachCount()
            val routeIds = schedules.map(PmpmlDirectionSchedule::routeId).toSet()
            if (schedules.size != 4 || routeIds != setOf("247", "248", "116", "117") ||
                routeCounts != mapOf("165" to 2, "133A" to 2) ||
                schedules.any { it.journeys.size != expectedTrips[it.routeNumber] }
            ) {
                throw IOException("Offline bus timetables are incomplete or have unexpected trips")
            }
            cachedSchedules = schedules
            schedules
        }
    }
}

package app.nimbule.data

import android.content.Context
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** Resolves the owner-verified Route 165 stop-by-stop schedule against its bundled road shapes. */
object PmpmlOfflineBusEstimator {
    private const val SCHEDULE_ASSET = "bus/route-165-schedule.json"

    @Volatile
    private var cachedSchedules: List<PmpmlDirectionSchedule>? = null
    private val trackCache = ConcurrentHashMap<String, PmpmlBusTrack>()

    fun estimate(
        context: Context,
        routes: List<PmpmlMapRoute>,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): List<PmpmlLiveBus> {
        val schedules = loadSchedules(context.applicationContext)
        val routesById = routes.associateBy(PmpmlMapRoute::routeId)
        val tracks = schedules.mapNotNull { schedule ->
            val route = routesById[schedule.routeId] ?: return@mapNotNull null
            val track = trackCache.computeIfAbsent(schedule.routeId) {
                PmpmlBusTrack.create(route.path) ?: throw IllegalStateException("Route ${route.routeId} has no usable path")
            }
            schedule.routeId to track
        }.toMap()

        return PmpmlBusScheduleResolver.resolve(nowEpochMs, schedules, tracks).map { position ->
            PmpmlLiveBus(
                entityKey = "offline-${position.routeId}-${position.tripId}-${position.serviceDate}",
                routeId = position.routeId,
                routeNumber = "165",
                latitude = position.latitude,
                longitude = position.longitude,
                bearingDegrees = position.bearingDegrees,
                fixEpochSeconds = nowEpochMs / 1_000L,
                nextStopId = null,
                nextStopArrivalEpochSeconds = position.etaSeconds?.let { nowEpochMs / 1_000L + it },
                currentStatus = "Offline · ${position.direction}",
                isEstimated = true,
                nextStopName = position.nextStopName,
            )
        }
    }

    private fun loadSchedules(context: Context): List<PmpmlDirectionSchedule> {
        cachedSchedules?.let { return it }
        return synchronized(this) {
            cachedSchedules?.let { return@synchronized it }
            val root = try {
                JSONObject(context.assets.open(SCHEDULE_ASSET).bufferedReader().use { it.readText() })
            } catch (failure: Exception) {
                throw IOException("Route 165 offline timetable could not be opened", failure)
            }
            if (root.optInt("schemaVersion") != 1) throw IOException("Route 165 timetable asset version is unsupported")
            val directionArray = root.optJSONArray("directions") ?: throw IOException("Route 165 timetable has no directions")
            val schedules = buildList {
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
                        throw IOException("Route 165 stop order is invalid for ${item.optString("routeId")}")
                    }
                    add(
                        PmpmlDirectionSchedule(
                            routeNumber = item.optString("routeNumber", "165"),
                            routeId = item.optString("routeId"),
                            direction = item.optString("direction"),
                            stops = stops,
                            journeys = journeys,
                        ),
                    )
                }
            }
            if (schedules.size != 2 || schedules.any { it.routeNumber != "165" || it.journeys.size != 57 }) {
                throw IOException("Route 165 timetable is incomplete or has unexpected trips")
            }
            cachedSchedules = schedules
            schedules
        }
    }
}

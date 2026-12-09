package app.nimbule.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

data class PmpmlScheduledStop(val name: String, val distanceMeters: Double)

data class PmpmlScheduledJourney(val tripId: String, val timesSeconds: List<Int>)

data class PmpmlDirectionSchedule(
    val routeNumber: String,
    val routeId: String,
    val direction: String,
    val stops: List<PmpmlScheduledStop>,
    val journeys: List<PmpmlScheduledJourney>,
)

data class PmpmlBusTrackPosition(
    val routeId: String,
    val tripId: String,
    val direction: String,
    val latitude: Double,
    val longitude: Double,
    val bearingDegrees: Float,
    val nextStopName: String?,
    val etaSeconds: Long?,
    val serviceDate: LocalDate,
)

data class PmpmlLiveScheduleMatch(
    val direction: String,
    val tripId: String,
    val previousStop: String?,
    val nextStop: String?,
    val scheduledArrivalEpochSeconds: Long?,
    val estimatedArrivalEpochSeconds: Long?,
    val tripDepartureEpochSeconds: Long?,
    val scheduledDepartureEpochSeconds: Long?,
    val delaySeconds: Long,
    val distanceToNextStopMeters: Int?,
    val upcomingStops: List<PmpmlMatchedStop>,
    val confidence: PmpmlMatchConfidence,
)

data class PmpmlMatchedStop(
    val name: String,
    val scheduledEpochSeconds: Long,
    val estimatedEpochSeconds: Long,
)

enum class PmpmlMatchConfidence { HIGH, LOW, NONE }

/** Matches one live fix to the closest plausible locally captured journey for its exact direction. */
object PmpmlLiveScheduleMatcher {
    private data class Projection(val distanceMeters: Double, val crossTrackMeters: Double)
    private data class Candidate(
        val schedule: PmpmlDirectionSchedule,
        val journey: PmpmlScheduledJourney,
        val serviceStart: Long,
        val distanceMeters: Double,
        val crossTrackMeters: Double,
        val expectedEpoch: Long,
        val score: Long,
    )

    fun match(
        bus: PmpmlLiveBus,
        route: PmpmlMapRoute,
        schedules: List<PmpmlDirectionSchedule>,
        nowEpochSeconds: Long,
        upcomingLimit: Int = 5,
        preferredTripId: String? = null,
    ): PmpmlLiveScheduleMatch {
        if (bus.routeNumber !in setOf("165", "133A") || route.routeId != bus.routeId) return none(route.direction)
        val projection = project(route.path, bus.latitude, bus.longitude) ?: return none(route.direction)
        val routeSchedules = schedules.filter { it.routeId == bus.routeId && it.routeNumber == bus.routeNumber }
        if (routeSchedules.isEmpty()) return none(route.direction)

        val localDate = Instant.ofEpochSecond(bus.fixEpochSeconds).atZone(zone).toLocalDate()
        val candidates = buildList {
            for (serviceDate in listOf(localDate, localDate.minusDays(1))) {
                val serviceStart = serviceDate.atStartOfDay(zone).toEpochSecond()
                for (schedule in routeSchedules) {
                    if (schedule.stops.size < 2) continue
                    val stopDistances = schedule.stops.map(PmpmlScheduledStop::distanceMeters)
                    if (stopDistances.zipWithNext().any { (a, b) -> b < a }) continue
                    val distance = projection.distanceMeters.coerceIn(stopDistances.first(), stopDistances.last())
                    for (journey in schedule.journeys) {
                        if (journey.timesSeconds.size != schedule.stops.size) continue
                        val expectedSeconds = interpolateTime(stopDistances, journey.timesSeconds, distance) ?: continue
                        val expectedEpoch = serviceStart + expectedSeconds
                        val delta = bus.fixEpochSeconds - expectedEpoch
                        // Exclude unrelated trips far from the observed time; midnight service remains valid.
                        if (kotlin.math.abs(delta) > 90 * 60L) continue
                        val continuityPenalty = if (preferredTripId != null && journey.tripId != preferredTripId) 5 * 60L else 0L
                        val score = kotlin.math.abs(delta) + (projection.crossTrackMeters * 2.0).toLong() + continuityPenalty
                        add(Candidate(schedule, journey, serviceStart, distance, projection.crossTrackMeters, expectedEpoch, score))
                    }
                }
            }
        }.sortedBy(Candidate::score)
        val best = candidates.firstOrNull() ?: return none(route.direction)
        val gap = candidates.getOrNull(1)?.let { it.score - best.score } ?: Long.MAX_VALUE
        val confidence = when {
            best.crossTrackMeters <= 120.0 && kotlin.math.abs(bus.fixEpochSeconds - best.expectedEpoch) <= 20 * 60L && gap >= 120L -> PmpmlMatchConfidence.HIGH
            best.crossTrackMeters <= 350.0 && kotlin.math.abs(bus.fixEpochSeconds - best.expectedEpoch) <= 45 * 60L && gap >= 60L -> PmpmlMatchConfidence.LOW
            else -> PmpmlMatchConfidence.NONE
        }
        if (confidence == PmpmlMatchConfidence.NONE) return none(best.schedule.direction)

        val stops = best.schedule.stops
        val times = best.journey.timesSeconds
        val stopIndex = stops.indexOfFirst { it.distanceMeters > best.distanceMeters + 15.0 }
            .takeIf { it >= 0 } ?: stops.lastIndex
        val nextIndex = stopIndex.takeIf { it > 0 && stops[it].distanceMeters >= best.distanceMeters }
        val previousIndex = nextIndex?.minus(1)
        val scheduleDelay = bus.fixEpochSeconds - best.expectedEpoch
        fun epochAt(index: Int): Long = best.serviceStart + times[index]
        val upcoming = (nextIndex ?: stops.size).let { start ->
            (start until minOf(stops.size, start + upcomingLimit.coerceAtLeast(0))).map { index ->
                val scheduled = epochAt(index)
                PmpmlMatchedStop(stops[index].name, scheduled, scheduled + scheduleDelay)
            }
        }
        val nextArrival = nextIndex?.let(::epochAt)
        return PmpmlLiveScheduleMatch(
            direction = best.schedule.direction,
            tripId = best.journey.tripId,
            previousStop = previousIndex?.let { stops[it].name },
            nextStop = nextIndex?.let { stops[it].name },
            scheduledArrivalEpochSeconds = nextArrival,
            estimatedArrivalEpochSeconds = nextArrival?.plus(scheduleDelay),
            tripDepartureEpochSeconds = best.serviceStart + times.first(),
            scheduledDepartureEpochSeconds = previousIndex?.let(::epochAt),
            delaySeconds = scheduleDelay,
            distanceToNextStopMeters = nextIndex?.let { (stops[it].distanceMeters - best.distanceMeters).toInt().coerceAtLeast(0) },
            upcomingStops = upcoming,
            confidence = confidence,
        )
    }

    private fun none(direction: String) = PmpmlLiveScheduleMatch(
        direction, "", null, null, null, null, null, null, 0L, null, emptyList(), PmpmlMatchConfidence.NONE,
    )

    private fun interpolateTime(distances: List<Double>, times: List<Int>, distance: Double): Int? {
        if (distances.size != times.size || distances.size < 2) return null
        for (index in 0 until distances.lastIndex) {
            if (distance <= distances[index + 1] || index == distances.lastIndex - 1) {
                val span = distances[index + 1] - distances[index]
                val fraction = if (span <= 0.01) 0.0 else ((distance - distances[index]) / span).coerceIn(0.0, 1.0)
                return (times[index] + (times[index + 1] - times[index]) * fraction).toInt()
            }
        }
        return null
    }

    private fun project(path: List<PmpmlMapPoint>, latitude: Double, longitude: Double): Projection? {
        if (path.size < 2) return null
        val latScale = 111_320.0
        val lonScale = latScale * kotlin.math.cos(Math.toRadians(latitude))
        var cumulative = 0.0
        var bestDistance = Double.POSITIVE_INFINITY
        var bestAlong = 0.0
        for (index in 0 until path.lastIndex) {
            val a = path[index]
            val b = path[index + 1]
            val ax = (a.longitude - longitude) * lonScale
            val ay = (a.latitude - latitude) * latScale
            val bx = (b.longitude - longitude) * lonScale
            val by = (b.latitude - latitude) * latScale
            val dx = bx - ax
            val dy = by - ay
            val lengthSquared = dx * dx + dy * dy
            val fraction = if (lengthSquared < 0.01) 0.0 else (-(ax * dx + ay * dy) / lengthSquared).coerceIn(0.0, 1.0)
            val x = ax + dx * fraction
            val y = ay + dy * fraction
            val cross = kotlin.math.sqrt(x * x + y * y)
            val segmentLength = kotlin.math.sqrt(lengthSquared)
            if (cross < bestDistance) {
                bestDistance = cross
                bestAlong = cumulative + segmentLength * fraction
            }
            cumulative += segmentLength
        }
        return Projection(bestAlong, bestDistance)
    }

    private val zone = ZoneId.of("Asia/Kolkata")
}

/** Precomputed path-distance lookup plus the timetable interpolation used by the offline map. */
class PmpmlBusTrack private constructor(
    private val path: List<PmpmlMapPoint>,
    private val cumulativeMeters: DoubleArray,
) {
    val lengthMeters: Double = cumulativeMeters.lastOrNull() ?: 0.0

    fun pointAt(distanceMeters: Double): Pair<PmpmlMapPoint, Float> {
        val target = distanceMeters.coerceIn(0.0, lengthMeters)
        var segment = 0
        while (segment < cumulativeMeters.lastIndex - 1 && cumulativeMeters[segment + 1] < target) segment++
        val segmentLength = (cumulativeMeters[segment + 1] - cumulativeMeters[segment]).coerceAtLeast(0.001)
        val fraction = ((target - cumulativeMeters[segment]) / segmentLength).coerceIn(0.0, 1.0)
        val from = path[segment]
        val to = path[segment + 1]
        val point = PmpmlMapPoint(
            from.latitude + (to.latitude - from.latitude) * fraction,
            from.longitude + (to.longitude - from.longitude) * fraction,
        )
        return point to bearing(from, to)
    }

    companion object {
        fun create(path: List<PmpmlMapPoint>): PmpmlBusTrack? {
            if (path.size < 2) return null
            val cumulative = DoubleArray(path.size)
            for (index in 1 until path.size) {
                cumulative[index] = cumulative[index - 1] + distanceMeters(path[index - 1], path[index])
            }
            return PmpmlBusTrack(path, cumulative).takeIf { it.lengthMeters > 0.0 }
        }

        private fun distanceMeters(a: PmpmlMapPoint, b: PmpmlMapPoint): Double {
            val lat1 = Math.toRadians(a.latitude)
            val lat2 = Math.toRadians(b.latitude)
            val dLat = lat2 - lat1
            val dLon = Math.toRadians(b.longitude - a.longitude)
            val h = sin(dLat / 2).let { it * it } + cos(lat1) * cos(lat2) * sin(dLon / 2).let { it * it }
            return 6_371_000.0 * 2 * atan2(sqrt(h), sqrt(max(0.0, 1.0 - h)))
        }

        private fun bearing(a: PmpmlMapPoint, b: PmpmlMapPoint): Float {
            val lat1 = Math.toRadians(a.latitude)
            val lat2 = Math.toRadians(b.latitude)
            val dLon = Math.toRadians(b.longitude - a.longitude)
            val y = sin(dLon) * cos(lat2)
            val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
            return ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()
        }
    }
}

object PmpmlBusScheduleResolver {
    private val zone = ZoneId.of("Asia/Kolkata")

    /** Treats the supplied matrix as the repeating daily service pattern; no live data is read. */
    fun resolve(
        nowEpochMillis: Long,
        schedules: List<PmpmlDirectionSchedule>,
        tracksByRouteId: Map<String, PmpmlBusTrack>,
    ): List<PmpmlBusTrackPosition> {
        val now = Instant.ofEpochMilli(nowEpochMillis)
        val nowEpochSeconds = now.epochSecond
        val localDate = now.atZone(zone).toLocalDate()
        val output = ArrayList<PmpmlBusTrackPosition>()

        for (serviceDate in listOf(localDate, localDate.minusDays(1))) {
            val serviceStart = serviceDate.atStartOfDay(zone).toEpochSecond()
            val elapsed = nowEpochSeconds - serviceStart
            for (schedule in schedules) {
                val track = tracksByRouteId[schedule.routeId] ?: continue
                if (schedule.stops.size < 2 || schedule.stops.size != schedule.journeys.firstOrNull()?.timesSeconds?.size) continue
                for (journey in schedule.journeys) {
                    val times = journey.timesSeconds
                    if (times.size != schedule.stops.size || times.zipWithNext().any { (a, b) -> b < a }) continue
                    if (elapsed < times.first() || elapsed > times.last()) continue

                    val finalStop = elapsed == times.last().toLong()
                    val segment = if (finalStop) times.lastIndex - 1 else {
                        (0 until times.lastIndex).firstOrNull { index -> elapsed >= times[index] && elapsed < times[index + 1] }
                            ?: continue
                    }
                    val startTime = times[segment]
                    val endTime = times[segment + 1]
                    val duration = (endTime - startTime).coerceAtLeast(1)
                    val progress = if (finalStop) 1.0 else ((elapsed - startTime).toDouble() / duration).coerceIn(0.0, 1.0)
                    val fromMeters = schedule.stops[segment].distanceMeters
                    val toMeters = schedule.stops[segment + 1].distanceMeters
                    val (point, bearing) = track.pointAt(fromMeters + (toMeters - fromMeters) * progress)
                    val nextStopIndex = if (finalStop) null else segment + 1
                    output += PmpmlBusTrackPosition(
                        routeId = schedule.routeId,
                        tripId = journey.tripId,
                        direction = schedule.direction,
                        latitude = point.latitude,
                        longitude = point.longitude,
                        bearingDegrees = bearing,
                        nextStopName = nextStopIndex?.let { schedule.stops[it].name },
                        etaSeconds = nextStopIndex?.let { (times[it] - elapsed).coerceAtLeast(0) },
                        serviceDate = serviceDate,
                    )
                }
            }
        }
        return output.sortedWith(compareBy(PmpmlBusTrackPosition::routeId, PmpmlBusTrackPosition::direction, PmpmlBusTrackPosition::tripId))
    }
}

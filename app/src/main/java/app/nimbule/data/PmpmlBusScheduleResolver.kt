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

internal data class PmpmlPreparedBusTrip(
    val routeId: String,
    val tripId: String,
    val direction: String,
    val stops: List<PmpmlScheduledStop>,
    val journey: PmpmlScheduledJourney,
    val track: PmpmlBusTrack,
) {
    val startSeconds: Int get() = journey.timesSeconds.first()
    val endSeconds: Int get() = journey.timesSeconds.last()
}

/** Finds active daily trips without scanning every timetable row on each refresh. */
internal class PmpmlBusTripIndex(journeys: List<PmpmlPreparedBusTrip>) {
    private val byStart = journeys.sortedWith(
        compareBy<PmpmlPreparedBusTrip> { it.startSeconds }
            .thenBy { it.routeId }
            .thenBy { it.direction }
            .thenBy { it.tripId },
    )
    private val prefixMaxEnd = IntArray(byStart.size).also { maxima ->
        var maximum = Int.MIN_VALUE
        byStart.forEachIndexed { index, trip ->
            maximum = maxOf(maximum, trip.endSeconds)
            maxima[index] = maximum
        }
    }

    fun activeAt(elapsedSeconds: Int): List<PmpmlPreparedBusTrip> {
        var low = 0
        var high = byStart.size
        while (low < high) {
            val middle = (low + high) ushr 1
            if (byStart[middle].startSeconds <= elapsedSeconds) low = middle + 1 else high = middle
        }

        var index = low - 1
        var matches: ArrayList<PmpmlPreparedBusTrip>? = null
        while (index >= 0 && prefixMaxEnd[index] >= elapsedSeconds) {
            val trip = byStart[index]
            if (trip.endSeconds >= elapsedSeconds) {
                if (matches == null) matches = ArrayList()
                matches.add(trip)
            }
            index--
        }
        return matches ?: emptyList()
    }
}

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

    /** Returns the route tangent near a live fix for feeds that send a zero placeholder heading. */
    fun bearingAlongRoute(bus: PmpmlLiveBus, route: PmpmlMapRoute): Float? {
        if (bus.routeId != route.routeId) return null
        val projection = project(route.path, bus.latitude, bus.longitude) ?: return null
        if (projection.crossTrackMeters > 500.0) return null
        return PmpmlBusTrack.create(route.path)?.pointAt(projection.distanceMeters)?.second
    }

    /** Finds a downstream stop in this matched trip; never returns a stop already passed. */
    fun predictionForStop(match: PmpmlLiveScheduleMatch?, stopName: String?): PmpmlMatchedStop? {
        if (match == null || match.confidence == PmpmlMatchConfidence.NONE || stopName.isNullOrBlank()) return null
        val wanted = normalizeStopName(stopName)
        if (wanted.isEmpty()) return null
        return match.upcomingStops.filter { normalizeStopName(it.name) == wanted }.singleOrNull()
    }

    private fun normalizeStopName(value: String): String = value.lowercase().replace(Regex("[^a-z0-9]"), "")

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
        var best: Candidate? = null
        var secondBest: Candidate? = null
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
                        val candidate = Candidate(schedule, journey, serviceStart, distance, projection.crossTrackMeters, expectedEpoch, score)
                        val currentBest = best
                        if (currentBest == null || score < currentBest.score) {
                            secondBest = currentBest
                            best = candidate
                        } else {
                            val currentSecond = secondBest
                            if (currentSecond == null || score < currentSecond.score) secondBest = candidate
                        }
                    }
                }
        }
        val selected = best ?: return none(route.direction)
        val gap = secondBest?.let { it.score - selected.score } ?: Long.MAX_VALUE
        val confidence = when {
            selected.crossTrackMeters <= 120.0 && kotlin.math.abs(bus.fixEpochSeconds - selected.expectedEpoch) <= 20 * 60L && gap >= 120L -> PmpmlMatchConfidence.HIGH
            selected.crossTrackMeters <= 350.0 && kotlin.math.abs(bus.fixEpochSeconds - selected.expectedEpoch) <= 45 * 60L && gap >= 60L -> PmpmlMatchConfidence.LOW
            else -> PmpmlMatchConfidence.NONE
        }
        if (confidence == PmpmlMatchConfidence.NONE) return none(selected.schedule.direction)

        val stops = selected.schedule.stops
        val times = selected.journey.timesSeconds
        val stopIndex = stops.indexOfFirst { it.distanceMeters > selected.distanceMeters + 15.0 }
            .takeIf { it >= 0 } ?: stops.lastIndex
        val nextIndex = stopIndex.takeIf { it > 0 && stops[it].distanceMeters >= selected.distanceMeters }
        val previousIndex = nextIndex?.minus(1)
        val scheduleDelay = bus.fixEpochSeconds - selected.expectedEpoch
        fun epochAt(index: Int): Long = selected.serviceStart + times[index]
        val upcoming = (nextIndex ?: stops.size).let { start ->
            (start until minOf(stops.size, start + upcomingLimit.coerceAtLeast(0))).map { index ->
                val scheduled = epochAt(index)
                PmpmlMatchedStop(stops[index].name, scheduled, scheduled + scheduleDelay)
            }
        }
        val nextArrival = nextIndex?.let(::epochAt)
        return PmpmlLiveScheduleMatch(
            direction = selected.schedule.direction,
            tripId = selected.journey.tripId,
            previousStop = previousIndex?.let { stops[it].name },
            nextStop = nextIndex?.let { stops[it].name },
            scheduledArrivalEpochSeconds = nextArrival,
            estimatedArrivalEpochSeconds = nextArrival?.plus(scheduleDelay),
            tripDepartureEpochSeconds = best.serviceStart + times.first(),
            scheduledDepartureEpochSeconds = previousIndex?.let(::epochAt),
            delaySeconds = scheduleDelay,
            distanceToNextStopMeters = nextIndex?.let { (stops[it].distanceMeters - selected.distanceMeters).toInt().coerceAtLeast(0) },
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
        var low = 1
        var high = cumulativeMeters.lastIndex
        while (low < high) {
            val middle = (low + high) ushr 1
            if (cumulativeMeters[middle] < target) low = middle + 1 else high = middle
        }
        val segment = low - 1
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

    /** Returns the next daily-matrix trip start, including GTFS-style after-midnight times. */
    fun millisUntilNextDeparture(
        nowEpochMillis: Long,
        schedules: List<PmpmlDirectionSchedule>,
        routeIds: Set<String>,
    ): Long? {
        if (schedules.isEmpty() || routeIds.isEmpty()) return null
        val now = Instant.ofEpochMilli(nowEpochMillis)
        val today = now.atZone(zone).toLocalDate()
        val nowSeconds = now.epochSecond
        var nextSeconds = Long.MAX_VALUE
        for (dayOffset in -1L..2L) {
            val serviceDate = today.plusDays(dayOffset)
            val serviceStart = serviceDate.atStartOfDay(zone).toEpochSecond()
            for (schedule in schedules) {
                if (schedule.routeId !in routeIds) continue
                for (journey in schedule.journeys) {
                    val departure = journey.timesSeconds.firstOrNull() ?: continue
                    val candidate = serviceStart + departure
                    if (candidate > nowSeconds && candidate < nextSeconds) nextSeconds = candidate
                }
            }
        }
        return nextSeconds.takeIf { it != Long.MAX_VALUE }?.let { (it * 1_000L - nowEpochMillis).coerceAtLeast(1L) }
    }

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

    /** Fast path for a prepared timetable: active interval lookup and binary stop-time lookup. */
    internal fun resolvePrepared(nowEpochMillis: Long, index: PmpmlBusTripIndex): List<PmpmlBusTrackPosition> {
        val now = Instant.ofEpochMilli(nowEpochMillis)
        val localDate = now.atZone(zone).toLocalDate()
        val serviceDates = arrayOf(localDate, localDate.minusDays(1))
        val output = ArrayList<PmpmlBusTrackPosition>()

        for (serviceDate in serviceDates) {
            val elapsed = (now.epochSecond - serviceDate.atStartOfDay(zone).toEpochSecond()).toInt()
            for (trip in index.activeAt(elapsed)) {
                preparedPositionAt(trip, serviceDate, elapsed)?.let(output::add)
            }
        }
        if (output.size > 1) {
            output.sortWith(compareBy(PmpmlBusTrackPosition::routeId, PmpmlBusTrackPosition::direction, PmpmlBusTrackPosition::tripId))
        }
        return output
    }

    private fun preparedPositionAt(
        trip: PmpmlPreparedBusTrip,
        serviceDate: LocalDate,
        elapsed: Int,
    ): PmpmlBusTrackPosition? {
        val times = trip.journey.timesSeconds
        val lastIndex = times.lastIndex
        if (lastIndex < 1 || elapsed < times.first() || elapsed > times[lastIndex]) return null
        val finalStop = elapsed == times[lastIndex]
        val segment = if (finalStop) lastIndex - 1 else {
            var low = 1
            var high = lastIndex
            while (low < high) {
                val middle = (low + high) ushr 1
                if (times[middle] <= elapsed) low = middle + 1 else high = middle
            }
            low - 1
        }
        if (segment !in 0 until lastIndex) return null
        val startTime = times[segment]
        val endTime = times[segment + 1]
        if (elapsed < startTime || elapsed >= endTime && !finalStop) return null
        val duration = (endTime - startTime).coerceAtLeast(1)
        val progress = if (finalStop) 1.0 else ((elapsed - startTime).toDouble() / duration).coerceIn(0.0, 1.0)
        val fromMeters = trip.stops[segment].distanceMeters
        val toMeters = trip.stops[segment + 1].distanceMeters
        val (point, bearing) = trip.track.pointAt(fromMeters + (toMeters - fromMeters) * progress)
        val nextStopIndex = if (finalStop) null else segment + 1
        return PmpmlBusTrackPosition(
            routeId = trip.routeId,
            tripId = trip.tripId,
            direction = trip.direction,
            latitude = point.latitude,
            longitude = point.longitude,
            bearingDegrees = bearing,
            nextStopName = nextStopIndex?.let { trip.stops[it].name },
            etaSeconds = nextStopIndex?.let { (times[it] - elapsed).coerceAtLeast(0).toLong() },
            serviceDate = serviceDate,
        )
    }
}

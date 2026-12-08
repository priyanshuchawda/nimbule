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

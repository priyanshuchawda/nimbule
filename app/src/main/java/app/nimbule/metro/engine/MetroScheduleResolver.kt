package app.nimbule.metro.engine

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

data class MetroCalendar(
    val serviceId: String,
    val weekdays: Set<DayOfWeek>,
    val startDate: LocalDate,
    val endDate: LocalDate,
)

data class MetroException(val serviceId: String, val date: LocalDate, val exceptionType: Int)

data class MetroStopTime(
    val stopId: String,
    val stopName: String,
    val arrivalSeconds: Int,
    val departureSeconds: Int,
    val latitude: Double,
    val longitude: Double,
)

data class MetroJourney(
    val routeId: String,
    val lineName: String,
    val direction: String,
    val serviceId: String,
    val tripId: String,
    val stops: List<MetroStopTime>,
    val frequencies: List<MetroFrequency> = emptyList(),
)

data class MetroFrequency(val startSeconds: Int, val endSeconds: Int, val headwaySeconds: Int, val exactTimes: Boolean)

data class MetroJourneyPosition(
    val journey: MetroJourney,
    val serviceDate: LocalDate,
    val currentStopId: String,
    val nextStopId: String?,
    val latitude: Double,
    val longitude: Double,
    val progress: Double,
    val etaSeconds: Int?,
    val isDwelling: Boolean,
    val approximate: Boolean = false,
)

object MetroScheduleResolver {
    /** Resolves only scheduled templates; frequency-based services are represented separately as approximate. */
    fun resolve(
        now: LocalDateTime,
        calendars: List<MetroCalendar>,
        exceptions: List<MetroException>,
        journeys: List<MetroJourney>,
    ): List<MetroJourneyPosition> {
        val calendarById = calendars.associateBy(MetroCalendar::serviceId)
        val exceptionsByServiceDate = exceptions.groupBy { it.serviceId to it.date }
        val serviceDates = listOf(now.toLocalDate(), now.toLocalDate().minusDays(1))
        return buildList {
            for (serviceDate in serviceDates) {
                for (journey in journeys) {
                    val calendar = calendarById[journey.serviceId] ?: continue
                    if (!isActive(calendar, serviceDate, exceptionsByServiceDate[journey.serviceId to serviceDate].orEmpty())) continue
                    if (journey.frequencies.isEmpty()) {
                        positionAt(journey, serviceDate, now)?.let(::add)
                    } else {
                        addAll(frequencyPositions(journey, serviceDate, now))
                    }
                }
            }
        }.sortedWith(compareBy({ it.journey.routeId }, { it.journey.direction }, { it.journey.tripId }))
    }

    private fun frequencyPositions(journey: MetroJourney, serviceDate: LocalDate, now: LocalDateTime): List<MetroJourneyPosition> {
        val templateFirst = journey.stops.firstOrNull()?.departureSeconds ?: return emptyList()
        val templateLast = journey.stops.lastOrNull()?.arrivalSeconds ?: return emptyList()
        val nowSeconds = java.time.Duration.between(serviceDate.atStartOfDay(), now).seconds.toInt()
        val maxDuration = (templateLast - templateFirst).coerceAtLeast(0)
        return buildList {
            journey.frequencies.forEach { frequency ->
                if (frequency.headwaySeconds <= 0 || frequency.endSeconds <= frequency.startSeconds) return@forEach
                var start = frequency.startSeconds
                while (start < frequency.endSeconds) {
                    if (start <= nowSeconds && start + maxDuration >= nowSeconds) {
                        val shift = start - templateFirst
                        val shifted = journey.copy(
                            tripId = "${journey.tripId}@$start",
                            frequencies = emptyList(),
                            stops = journey.stops.map { it.copy(
                                arrivalSeconds = it.arrivalSeconds + shift,
                                departureSeconds = it.departureSeconds + shift,
                            ) },
                        )
                        positionAt(shifted, serviceDate, now)?.let { add(it.copy(approximate = !frequency.exactTimes)) }
                    }
                    start += frequency.headwaySeconds
                }
            }
        }
    }

    private fun isActive(calendar: MetroCalendar, date: LocalDate, exceptions: List<MetroException>): Boolean {
        val override = exceptions.lastOrNull()?.exceptionType
        if (override == 1) return true
        if (override == 2) return false
        return date in calendar.startDate..calendar.endDate && date.dayOfWeek in calendar.weekdays
    }

    private fun positionAt(journey: MetroJourney, serviceDate: LocalDate, now: LocalDateTime): MetroJourneyPosition? {
        val stops = journey.stops
        // The bundled schedule is validated once by the offline compiler. Keep this per-refresh
        // path allocation-free; check the adjacent interval as it is consumed below.
        if (stops.size < 2) return null

        fun instant(seconds: Int) = serviceDate.atStartOfDay().plusSeconds(seconds.toLong())
        val first = stops.first()
        val last = stops.last()
        if (now < instant(first.departureSeconds) || now > instant(last.departureSeconds)) return null
        if (now >= instant(last.arrivalSeconds) && now <= instant(last.departureSeconds)) {
            return MetroJourneyPosition(journey, serviceDate, last.stopId, null,
                last.latitude, last.longitude, 1.0, 0, isDwelling = false)
        }

        for (index in 0 until stops.lastIndex) {
            val current = stops[index]
            val next = stops[index + 1]
            if (current.arrivalSeconds > current.departureSeconds ||
                current.departureSeconds > next.arrivalSeconds || next.arrivalSeconds > next.departureSeconds
            ) return null
            val arrival = instant(current.arrivalSeconds)
            val departure = instant(current.departureSeconds)
            if (now >= arrival && now <= departure) {
                return MetroJourneyPosition(journey, serviceDate, current.stopId, next.stopId,
                    current.latitude, current.longitude, 0.0,
                    (instant(next.arrivalSeconds).toEpochSecond(java.time.ZoneOffset.UTC) - now.toEpochSecond(java.time.ZoneOffset.UTC)).toInt().coerceAtLeast(0),
                    isDwelling = departure > arrival)
            }
            val nextArrival = instant(next.arrivalSeconds)
            if (now >= departure && now < nextArrival) {
                val duration = (nextArrival.toEpochSecond(java.time.ZoneOffset.UTC) - departure.toEpochSecond(java.time.ZoneOffset.UTC)).coerceAtLeast(1)
                val elapsed = (now.toEpochSecond(java.time.ZoneOffset.UTC) - departure.toEpochSecond(java.time.ZoneOffset.UTC)).coerceIn(0, duration)
                val progress = elapsed.toDouble() / duration
                return MetroJourneyPosition(journey, serviceDate, current.stopId, next.stopId,
                    current.latitude + (next.latitude - current.latitude) * progress,
                    current.longitude + (next.longitude - current.longitude) * progress,
                    progress, (nextArrival.toEpochSecond(java.time.ZoneOffset.UTC) - now.toEpochSecond(java.time.ZoneOffset.UTC)).toInt().coerceAtLeast(0),
                    isDwelling = false)
            }
        }
        return null
    }
}

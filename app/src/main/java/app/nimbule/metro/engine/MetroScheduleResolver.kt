package app.nimbule.metro.engine

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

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

/** Immutable calendar and trip indexes reused for each visible-map refresh. */
private data class ScheduledMetroTrip(val journey: MetroJourney, val startSeconds: Int, val endSeconds: Int)

private class ScheduledMetroTripIndex(journeys: List<MetroJourney>) {
    private val trips = journeys.mapNotNull { journey ->
        val stops = journey.stops
        if (journey.frequencies.isNotEmpty() || stops.size < 2) return@mapNotNull null
        var valid = true
        for (i in 0 until stops.lastIndex) {
            val a = stops[i]
            val b = stops[i + 1]
            if (a.arrivalSeconds > a.departureSeconds || a.departureSeconds > b.arrivalSeconds ||
                b.arrivalSeconds > b.departureSeconds) {
                valid = false
                break
            }
        }
        if (!valid) null else ScheduledMetroTrip(journey, stops.first().departureSeconds, stops.last().departureSeconds)
    }.sortedBy(ScheduledMetroTrip::startSeconds)
    private val prefixMaxEnd = IntArray(trips.size).also { ends ->
        var maximum = Int.MIN_VALUE
        trips.forEachIndexed { index, trip ->
            maximum = maxOf(maximum, trip.endSeconds)
            ends[index] = maximum
        }
    }

    fun activeAt(elapsedSeconds: Int): List<MetroJourney> {
        var low = 0
        var high = trips.size
        while (low < high) {
            val middle = (low + high) ushr 1
            if (trips[middle].startSeconds <= elapsedSeconds) low = middle + 1 else high = middle
        }
        var index = low - 1
        var active: ArrayList<MetroJourney>? = null
        while (index >= 0 && prefixMaxEnd[index] >= elapsedSeconds) {
            val trip = trips[index]
            if (trip.endSeconds >= elapsedSeconds) {
                if (active == null) active = ArrayList()
                active.add(trip.journey)
            }
            index--
        }
        return active ?: emptyList()
    }
}

internal class MetroScheduleIndex internal constructor(
    val calendarsById: Map<String, MetroCalendar>,
    val exceptionsByServiceDate: Map<Pair<String, LocalDate>, List<MetroException>>,
    val journeysByServiceId: Map<String, List<MetroJourney>>,
) {
    private val scheduledByServiceId = journeysByServiceId.mapValues { (_, journeys) -> ScheduledMetroTripIndex(journeys) }
    private val frequenciesByServiceId = journeysByServiceId.mapValues { (_, journeys) -> journeys.filter { it.frequencies.isNotEmpty() } }

    fun activeScheduled(serviceId: String, elapsedSeconds: Int) = scheduledByServiceId[serviceId]?.activeAt(elapsedSeconds).orEmpty()
    fun frequencyJourneys(serviceId: String) = frequenciesByServiceId[serviceId].orEmpty()
}

object MetroScheduleResolver {
    private val zone = ZoneId.of("Asia/Kolkata")

    internal fun prepare(
        calendars: List<MetroCalendar>,
        exceptions: List<MetroException>,
        journeys: List<MetroJourney>,
    ): MetroScheduleIndex = MetroScheduleIndex(
        calendarsById = calendars.associateBy(MetroCalendar::serviceId),
        exceptionsByServiceDate = exceptions.groupBy { it.serviceId to it.date },
        journeysByServiceId = journeys.groupBy(MetroJourney::serviceId),
    )

    /** Finds the next scheduled or frequency-block departure while no trains are active. */
    fun millisUntilNextDeparture(
        now: LocalDateTime,
        calendars: List<MetroCalendar>,
        exceptions: List<MetroException>,
        journeys: List<MetroJourney>,
    ): Long? {
        return millisUntilNextDeparture(now, prepare(calendars, exceptions, journeys))
    }

    internal fun millisUntilNextDeparture(now: LocalDateTime, index: MetroScheduleIndex): Long? {
        val nowEpochMillis = now.atZone(zone).toInstant().toEpochMilli()
        val nowEpochSeconds = now.atZone(zone).toEpochSecond()
        var nextEpochMillis = Long.MAX_VALUE

        // Previous-day service can contain after-midnight GTFS times. A two-week lookahead
        // covers the weekly service pattern; a periodic safety wake handles longer closures.
        for (dayOffset in -1L..14L) {
            val serviceDate = now.toLocalDate().plusDays(dayOffset)
            for ((serviceId, serviceJourneys) in index.journeysByServiceId) {
                val calendar = index.calendarsById[serviceId] ?: continue
                if (!isActive(calendar, serviceDate, index.exceptionsByServiceDate[serviceId to serviceDate].orEmpty())) continue
                val serviceStart = serviceDate.atStartOfDay(zone).toEpochSecond()
                for (journey in serviceJourneys) {
                    if (journey.frequencies.isEmpty()) {
                        val departureSeconds = journey.stops.firstOrNull()?.departureSeconds ?: continue
                        val candidate = (serviceStart + departureSeconds) * 1_000L
                        if (candidate > nowEpochMillis && candidate < nextEpochMillis) nextEpochMillis = candidate
                    } else {
                        for (frequency in journey.frequencies) {
                            if (frequency.headwaySeconds <= 0 || frequency.endSeconds <= frequency.startSeconds) continue
                            val firstDeparture = serviceStart + frequency.startSeconds
                            val nextDeparture = if (firstDeparture > nowEpochSeconds) firstDeparture else {
                                val elapsed = nowEpochSeconds - firstDeparture
                                firstDeparture + (elapsed / frequency.headwaySeconds + 1L) * frequency.headwaySeconds
                            }
                            val endExclusive = serviceStart + frequency.endSeconds
                            val candidate = nextDeparture * 1_000L
                            if (nextDeparture < endExclusive && candidate > nowEpochMillis && candidate < nextEpochMillis) {
                                nextEpochMillis = candidate
                            }
                        }
                    }
                }
            }
        }
        return nextEpochMillis.takeIf { it != Long.MAX_VALUE }
            ?.let { (it - nowEpochMillis).coerceAtLeast(1L) }
    }

    /** Resolves only scheduled templates; frequency-based services are represented separately as approximate. */
    fun resolve(
        now: LocalDateTime,
        calendars: List<MetroCalendar>,
        exceptions: List<MetroException>,
        journeys: List<MetroJourney>,
    ): List<MetroJourneyPosition> {
        return resolve(now, prepare(calendars, exceptions, journeys))
    }

    internal fun resolve(now: LocalDateTime, index: MetroScheduleIndex): List<MetroJourneyPosition> {
        val serviceDates = listOf(now.toLocalDate(), now.toLocalDate().minusDays(1))
        return buildList {
            for (serviceDate in serviceDates) {
                for (serviceId in index.journeysByServiceId.keys) {
                    val calendar = index.calendarsById[serviceId] ?: continue
                    if (!isActive(calendar, serviceDate, index.exceptionsByServiceDate[serviceId to serviceDate].orEmpty())) continue
                    val elapsed = java.time.Duration.between(serviceDate.atStartOfDay(), now).seconds
                        .coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
                    for (journey in index.activeScheduled(serviceId, elapsed)) {
                        positionAt(journey, serviceDate, now)?.let(::add)
                    }
                    index.frequencyJourneys(serviceId).forEach { journey ->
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
        val output = ArrayList<MetroJourneyPosition>()
        journey.frequencies.forEach { frequency ->
            if (frequency.headwaySeconds <= 0 || frequency.endSeconds <= frequency.startSeconds) return@forEach
            val start = frequency.startSeconds.toLong()
            val end = frequency.endSeconds.toLong()
            val headway = frequency.headwaySeconds.toLong()
            val duration = maxDuration.toLong()
            val current = nowSeconds.toLong()
            val minK = if (current - duration <= start) 0L else (current - duration - start + headway - 1L) / headway
            val maxK = minOf(
                (end - 1L - start) / headway,
                if (current < start) -1L else (current - start) / headway,
            )
            var k = minK
            while (k <= maxK) {
                val departure = start + k * headway
                val shift = departure.toInt() - templateFirst
                val shiftedStops = journey.stops.map { stop ->
                    stop.copy(arrivalSeconds = stop.arrivalSeconds + shift, departureSeconds = stop.departureSeconds + shift)
                }
                val shifted = journey.copy(
                    tripId = "${journey.tripId}@$departure",
                    frequencies = emptyList(),
                    stops = shiftedStops,
                )
                positionAt(shifted, serviceDate, now)?.let { output += it.copy(approximate = !frequency.exactTimes) }
                k++
            }
        }
        return output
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

package app.nimbule.data

enum class BusPlace {
    HOME,
    RAMWADI,
    MANAPA,
    ;

    val title: String
        get() = when (this) {
            HOME -> "Home"
            RAMWADI -> "Ramwadi"
            MANAPA -> "Ma.Na.Pa"
        }

    val stopName: String
        get() = when (this) {
            HOME -> "Vadgaon Sheri"
            RAMWADI -> "Ramwadi Metro Station"
            MANAPA -> "Ma.Na.Pa Dengle Pul"
        }

    fun next(): BusPlace = entries[(ordinal + 1) % entries.size]
}

data class BusRoute(
    val line: String,
    val to: String,
    val departures: List<Int>,
    /** A useful intermediate stop to feature on a departure widget, without changing the route terminus. */
    val featuredStop: String? = null,
) {
    val isMetro: Boolean get() = line == MetroAqua.LINE
}

data class BusLineGlance(
    val line: String,
    val to: String,
    val nextMinutes: Int,
    val thenMinutes: Int?,
    val doneToday: Boolean,
    val featuredStop: String? = null,
) {
    val nextLabel: String get() = Bus165Schedule.formatHm(nextMinutes)
    val thenLabel: String? get() = thenMinutes?.let { Bus165Schedule.formatHm(it) }
    val shortTo: String
        get() = when {
            to.startsWith("Ma.Na.Pa") -> "Ma.Na.Pa"
            to.startsWith("Vadgaon") -> "Vadgaon"
            to.startsWith("Columbia") -> "Columbia"
            to.startsWith("Hadapsar") -> "Hadapsar"
            to.startsWith("Shewalewadi") -> "Hadapsar"
            to.startsWith("Bhekrainagar") -> "Hadapsar"
            to.startsWith("Vanaz") -> "Vanaz"
            to.startsWith("Sambhaji") -> "Sambhaji"
            to.startsWith("Ramwadi") -> "Ramwadi"
            else -> to
        }
    /** At Ramwadi, 133A is highlighted for Sainath Nagar while retaining Columbia as its true terminus. */
    val widgetDestination: String get() = featuredStop ?: shortTo
}

data class BusPlaceGlance(
    val place: BusPlace,
    val lines: List<BusLineGlance>,
    val nowMinutes: Int,
) {
    val nextInMinutes: Int?
        get() = lines.asSequence()
            .filterNot { it.doneToday }
            .map { (it.nextMinutes - nowMinutes).coerceAtLeast(0) }
            .minOrNull()

    val nextCountdownLabel: String
        get() = nextInMinutes?.let { minutes ->
            if (minutes == 0) "Next now" else "in ${minutes}m"
        } ?: "Done today"
}

object BusPlaces {
    val home165 = BusRoute("165", "Ma.Na.Pa Bhavan", Bus165Schedule.departures)
    val homeMetro = BusRoute(MetroAqua.LINE, "Vanaz", MetroAqua.terminus)
    val manapaMetro = BusRoute(
        MetroAqua.LINE,
        "Ramwadi",
        MetroAqua.shifted(MetroAqua.DISTRICT_COURT_FROM_VANAZ),
    )
    val ramwadi165 = BusRoute("165", "Vadgaon Sheri", times(
        "05:36 05:51 06:06 06:21 06:51",
        "07:16 07:26 07:46",
        "08:11 08:26 08:46",
        "09:06 09:21 09:36 09:46",
        "10:01 10:11 10:26 10:46",
        "11:06 11:21 11:36 11:46",
        "12:01 12:11 12:26 12:51",
        "13:06 13:41",
        "14:01 14:21 14:41",
        "15:01 15:16 15:46",
        "16:11 16:21 16:31 16:41 16:51",
        "17:01 17:16 17:46",
        "18:11 18:21 18:31 18:51",
        "19:01 19:16 19:46",
        "20:11 20:21 20:41",
        "21:01 21:16 21:51",
        "22:11",
    ))
    val ramwadi133a = BusRoute("133A", "Columbia Hospital", times(
        "05:37 06:02 06:42",
        "07:32 07:42",
        "08:02 08:22 08:42",
        "09:12 09:42 09:52",
        "10:12 10:32 10:52",
        "11:22 11:47",
        "12:02 12:22 12:42",
        "13:02 13:57",
        "14:17 14:42",
        "15:02 15:42",
        "16:17 16:37 16:52",
        "17:12 17:32 17:52",
        "18:32 18:52",
        "19:12 19:32 19:52",
        "20:12",
        "21:12 21:32 21:52",
        "22:37",
    ), featuredStop = "Sainath Nagar")
    val ramwadi149 = BusRoute("149", "Hadapsar Gadital", times(
        "00:01 00:16 00:31 00:51 01:21",
        "06:51",
        "07:06 07:21 07:36 07:51",
        "08:06 08:21 08:41 08:51",
        "09:06 09:16 09:26 09:36 09:46 09:56",
        "10:06 10:16 10:26 10:46",
        "11:01 11:16 11:31 11:36 11:46",
        "12:06 12:11 12:21 12:31 12:36 12:46 12:51",
        "13:06 13:21 13:31 13:41 13:51",
        "14:01 14:11 14:21 14:31 14:41 14:51",
        "15:01 15:11 15:21 15:36 15:51",
        "16:06 16:26 16:51",
        "17:16 17:36 17:51",
        "18:06 18:11 18:16 18:21 18:26 18:36 18:46 18:56",
        "19:06 19:16 19:21 19:26 19:36 19:46 19:56",
        "20:11 20:31 20:41 20:51",
        "21:06 21:26 21:46",
        "22:06 22:26 22:46",
        "23:06 23:26 23:41 23:51",
    ))
    val ramwadi200 = BusRoute("200", "Shewalewadi Depot", times(
        "06:42 07:32",
        "08:07 08:27 08:57",
        "09:32 10:12 10:32",
        "11:27 12:17 12:57",
        "13:22 13:47",
        "14:17 14:42",
        "15:27 15:47",
        "16:42 17:27 17:52",
        "18:07 18:42",
        "19:12 19:42",
        "20:52 21:32",
        "22:12 22:42",
        "23:07 23:27 23:47",
    ))
    val ramwadi376a = BusRoute("376A", "Shewalewadi Depot", times(
        "11:24 12:54 14:24 19:24 20:54 22:39",
    ))
    val ramwadiMs20a = BusRoute("MS20A", "Bhekrainagar Depot", times(
        "13:00 13:30 21:00 21:30",
    ))
    val ramwadiAlternates: List<BusRoute> = listOf(ramwadi149, ramwadi200, ramwadi376a, ramwadiMs20a)
    val manapa165 = BusRoute("165", "Vadgaon Sheri", times(
        "05:15 05:30 05:45 06:00 06:30 06:55",
        "07:05 07:25 07:50",
        "08:05 08:25 08:45",
        "09:00 09:15 09:25 09:40 09:50",
        "10:05 10:25 10:45",
        "11:00 11:15 11:25 11:40 11:50",
        "12:05 12:30 12:45",
        "13:20 13:40",
        "14:00 14:20 14:40 14:55",
        "15:25 15:50",
        "16:00 16:10 16:20 16:30 16:40 16:55",
        "17:25 17:50",
        "18:00 18:10 18:30 18:40 18:55",
        "19:25 19:50",
        "20:00 20:20 20:40 20:55",
        "21:30 21:50",
    ))
    val manapa133a = BusRoute("133A", "Columbia Hospital", times(
        "05:15 05:40 06:20",
        "07:10 07:20 07:40",
        "08:00 08:20 08:50",
        "09:20 09:30 09:50",
        "10:10 10:30",
        "11:00 11:25 11:40",
        "12:00 12:20 12:40",
        "13:35 13:55",
        "14:20 14:40",
        "15:20 15:55",
        "16:15 16:30 16:50",
        "17:10 17:30",
        "18:10 18:30 18:50",
        "19:10 19:30 19:50",
        "20:50",
        "21:10 21:30",
        "22:15",
    ))

    fun routes(place: BusPlace): List<BusRoute> = when (place) {
        BusPlace.HOME -> listOf(home165, homeMetro)
        BusPlace.RAMWADI -> listOf(ramwadi165, ramwadi133a) + ramwadiAlternates
        BusPlace.MANAPA -> listOf(manapa165, manapa133a, manapaMetro)
    }

    fun busRoutes(place: BusPlace): List<BusRoute> = routes(place).filterNot { it.isMetro }

    fun metroRoutes(place: BusPlace): List<BusRoute> = routes(place).filter { it.isMetro }

    fun glance(place: BusPlace, nowMinutes: Int = Bus165Schedule.minutesNow()): BusPlaceGlance {
        val lines = when (place) {
            BusPlace.RAMWADI -> listOf(
                lineGlance(ramwadi165, nowMinutes),
                lineGlance(ramwadi133a, nowMinutes),
                nextFromPool(ramwadiAlternates, nowMinutes),
            )
            else -> routes(place).map { lineGlance(it, nowMinutes) }
        }
        return BusPlaceGlance(place = place, lines = lines, nowMinutes = nowMinutes)
    }

    fun displayLine(line: String): String =
        if (line.equals(MetroAqua.LINE, ignoreCase = true)) "Metro" else line

    /** Widget order: usable bus departures first, then Metro; configured route priority breaks ties. */
    fun widgetLines(glance: BusPlaceGlance): List<BusLineGlance> = buildList(glance.lines.size) {
        addAll(glance.lines.filter { !it.doneToday && !it.line.equals(MetroAqua.LINE, ignoreCase = true) })
        addAll(glance.lines.filter { !it.doneToday && it.line.equals(MetroAqua.LINE, ignoreCase = true) })
        addAll(glance.lines.filter { it.doneToday && !it.line.equals(MetroAqua.LINE, ignoreCase = true) })
        addAll(glance.lines.filter { it.doneToday && it.line.equals(MetroAqua.LINE, ignoreCase = true) })
    }

    fun upcoming(route: BusRoute, nowMinutes: Int, count: Int = 2): List<Int> =
        route.departures.filter { it >= nowMinutes }.take(count)

    fun nextFromPool(routes: List<BusRoute>, nowMinutes: Int): BusLineGlance {
        var bestRoute = routes.first()
        var bestMinutes = Int.MAX_VALUE
        var bestDone = true
        for (route in routes) {
            val up = upcoming(route, nowMinutes, 1)
            val done = up.isEmpty()
            val minutes = if (done) route.departures.first() else up[0]
            val better = when {
                !done && bestDone -> true
                done && !bestDone -> false
                minutes < bestMinutes -> true
                else -> false
            }
            if (better) {
                bestRoute = route
                bestMinutes = minutes
                bestDone = done
            }
        }
        return BusLineGlance(
            line = bestRoute.line,
            to = bestRoute.to,
            nextMinutes = bestMinutes,
            thenMinutes = null,
            doneToday = bestDone,
            featuredStop = bestRoute.featuredStop,
        )
    }

    private fun lineGlance(route: BusRoute, nowMinutes: Int): BusLineGlance {
        val next = upcoming(route, nowMinutes, 2)
        return if (next.isEmpty()) {
            BusLineGlance(
                line = route.line,
                to = route.to,
                nextMinutes = route.departures.first(),
                thenMinutes = route.departures.getOrNull(1),
                doneToday = true,
                featuredStop = route.featuredStop,
            )
        } else {
            BusLineGlance(
                line = route.line,
                to = route.to,
                nextMinutes = next[0],
                thenMinutes = next.getOrNull(1),
                doneToday = false,
                featuredStop = route.featuredStop,
            )
        }
    }

    fun times(vararg rows: String): List<Int> =
        rows.flatMap { row ->
            row.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.map { token ->
                val parts = token.split(":")
                parts[0].toInt() * 60 + parts[1].toInt()
            }
        }
}

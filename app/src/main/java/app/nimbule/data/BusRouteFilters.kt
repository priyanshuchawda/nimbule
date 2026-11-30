package app.nimbule.data

import android.content.Context

data class BusRouteFilterOption(
    val id: String,
    val label: String,
    val description: String,
    val lines: Set<String>? = null,
)

data class BusDeparture(
    val line: String,
    val destination: String,
    val minutes: Int,
)

/** Local timetable filtering. It does not change the selected stop or publish widget updates. */
object BusRouteFilters {
    const val ALL = "all"
    const val OTHERS = "others"

    fun options(routes: List<BusRoute>): List<BusRouteFilterOption> {
        val uniqueRoutes = routes.distinctBy { it.line }
        val primary = uniqueRoutes.take(2)
        val remaining = uniqueRoutes.drop(2)
        return buildList {
            add(BusRouteFilterOption(ALL, "All", "All bus routes"))
            primary.forEach { route ->
                add(
                    BusRouteFilterOption(
                        id = routeFilterId(route.line),
                        label = route.line,
                        description = "${route.line} → ${route.to}",
                        lines = setOf(route.line),
                    ),
                )
            }
            if (remaining.isNotEmpty()) {
                add(
                    BusRouteFilterOption(
                        id = OTHERS,
                        label = "Others",
                        description = remaining.joinToString(" · ") { it.line },
                        lines = remaining.mapTo(linkedSetOf()) { it.line },
                    ),
                )
            }
        }
    }

    fun shouldShowFilters(routes: List<BusRoute>): Boolean = routes
        .distinctBy { it.line }
        .size > 1

    fun filteredRoutes(
        routes: List<BusRoute>,
        selectedOptionId: String,
    ): List<BusRoute> {
        val option = options(routes).firstOrNull { it.id == selectedOptionId }
            ?: return routes
        val lines = option.lines ?: return routes
        return routes.filter { it.line in lines }
    }

    fun departures(routes: List<BusRoute>): List<BusDeparture> = routes
        .flatMap { route ->
            route.departures.map { minutes ->
                BusDeparture(route.line, route.to, minutes)
            }
        }
        .sortedBy { it.minutes }

    fun nextDeparture(
        departures: List<BusDeparture>,
        nextByLine: Map<String, Int?>,
    ): BusDeparture? {
        val soonest = nextByLine.values.filterNotNull().minOrNull() ?: return null
        return departures.firstOrNull { it.minutes == soonest && nextByLine[it.line] == soonest }
    }

    fun scrollStartIndex(
        departures: List<BusDeparture>,
        nextByLine: Map<String, Int?>,
    ): Int {
        val next = nextDeparture(departures, nextByLine) ?: return 0
        val index = departures.indexOf(next)
        return if (index > 0) index - 1 else 0
    }

    fun routeFilterId(line: String): String = "route:$line"

    fun preferenceKey(place: BusPlace): String = "filter_${place.name.lowercase()}"
}

object BusDepartureCountdown {
    fun label(departureMinutes: Int, nowMinutes: Int): String {
        val remaining = departureMinutes - nowMinutes
        return when {
            remaining < 0 -> "Departed"
            remaining == 0 -> "Now"
            remaining < 60 -> "In $remaining min"
            else -> {
                val hours = remaining / 60
                val minutes = remaining % 60
                if (minutes == 0) "In $hours hr" else "In $hours hr $minutes min"
            }
        }
    }
}

object BusRouteFilterStore {
    private const val PREFS = "nimbule_bus_route_filters"

    fun get(context: Context, place: BusPlace): String = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getString(BusRouteFilters.preferenceKey(place), BusRouteFilters.ALL)
        ?: BusRouteFilters.ALL

    fun set(context: Context, place: BusPlace, optionId: String) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(BusRouteFilters.preferenceKey(place), optionId)
            .apply()
    }
}

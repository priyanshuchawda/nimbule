package app.nimbule.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.nimbule.data.BusDeparture
import app.nimbule.data.BusDepartureCountdown
import app.nimbule.data.Bus165Schedule
import app.nimbule.data.BusPlace
import app.nimbule.data.BusPlaceStore
import app.nimbule.data.BusPlaces
import app.nimbule.data.BusRoute
import app.nimbule.data.BusRouteFilterStore
import app.nimbule.data.BusRouteFilters
import app.nimbule.data.NimbuleTime
import app.nimbule.widgets.BusLineFastPush
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class Bus165Activity : ComponentActivity() {
    private var nowMinutes by mutableIntStateOf(Bus165Schedule.minutesNow())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    nowMinutes = Bus165Schedule.minutesNow()
                    val waitMs = (NimbuleTime.nextMinuteEpochMs() - System.currentTimeMillis())
                        .coerceAtLeast(1L)
                    delay(waitMs)
                }
            }
        }
        setContent {
            NimbuleTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    BusPlaceList(now = nowMinutes)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        nowMinutes = Bus165Schedule.minutesNow()
    }
}

private enum class TransitKind { BUS, METRO }

private object BusTimetablePalette {
    val text = Color(0xFFF4F0FA)
    val secondaryText = Color(0xFFD0C9DA)
    val pastText = Color(0xFFAAA3B5)
    val selectedFill = Color(0xFFDCC6FF)
    val selectedText = Color(0xFF241B32)
    val unselectedFill = Color(0xFF30283A)
}

@Composable
private fun BusPlaceList(now: Int) {
    val context = LocalContext.current
    var place by remember { mutableStateOf(BusPlaceStore.get(context)) }
    var kind by remember { mutableStateOf(TransitKind.BUS) }
    var selectedRouteFilter by remember(place) {
        mutableStateOf(BusRouteFilterStore.get(context, place))
    }
    val metroHere = BusPlaces.metroRoutes(place).isNotEmpty()
    val availableRoutes = if (kind == TransitKind.METRO) {
        BusPlaces.metroRoutes(place)
    } else {
        BusPlaces.busRoutes(place)
    }
    val routeFilterOptions = remember(availableRoutes) { BusRouteFilters.options(availableRoutes) }
    val activeRouteFilter = routeFilterOptions.firstOrNull { it.id == selectedRouteFilter }
        ?: routeFilterOptions.first()
    val routes = if (kind == TransitKind.BUS) {
        BusRouteFilters.filteredRoutes(availableRoutes, activeRouteFilter.id)
    } else {
        availableRoutes
    }
    val rows = remember(place, kind, activeRouteFilter.id) {
        BusRouteFilters.departures(routes)
    }
    val nextByLine = remember(place, kind, activeRouteFilter.id, now) {
        routes.associate { route ->
            route.line to BusPlaces.upcoming(route, now, 1).firstOrNull()
        }
    }
    val soonest = nextByLine.values.filterNotNull().minOrNull()
    val nextDeparture = remember(rows, nextByLine) {
        BusRouteFilters.nextDeparture(rows, nextByLine)
    }
    val listState = rememberLazyListState()

    LaunchedEffect(place) {
        if (!metroHere) kind = TransitKind.BUS
        if (BusPlaceStore.get(context) != place) {
            BusPlaceStore.set(context, place)
            BusLineFastPush.show(context.applicationContext)
        }
    }
    LaunchedEffect(place, kind, activeRouteFilter.id, soonest) {
        if (rows.isNotEmpty()) {
            listState.scrollToItem(BusRouteFilters.scrollStartIndex(rows, nextByLine))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 48.dp, bottom = 12.dp)) {
            Text(
                text = if (kind == TransitKind.METRO) "Metro" else "PMPML",
                color = BusTimetablePalette.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            Text(
                text = place.stopName,
                color = BusTimetablePalette.text,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                text = if (kind == TransitKind.BUS) activeRouteFilter.description else routeSubtitle(routes),
                color = BusTimetablePalette.secondaryText,
                fontSize = 13.sp,
                maxLines = 1,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BusPlace.entries.forEach { option ->
                    BusChoiceButton(
                        selected = place == option,
                        onClick = { place = option },
                        label = option.title,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (kind == TransitKind.BUS && BusRouteFilters.shouldShowFilters(availableRoutes)) {
                Text(
                    text = "Filter by bus route",
                    color = BusTimetablePalette.secondaryText,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    routeFilterOptions.forEach { option ->
                        BusChoiceButton(
                            selected = activeRouteFilter.id == option.id,
                            onClick = {
                                selectedRouteFilter = option.id
                                BusRouteFilterStore.set(context, place, option.id)
                            },
                            label = option.label,
                            modifier = Modifier.weight(1f),
                            compact = true,
                        )
                    }
                }
            }
            if (metroHere || kind == TransitKind.METRO) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BusChoiceButton(
                        selected = kind == TransitKind.BUS,
                        onClick = { kind = TransitKind.BUS },
                        label = "Bus",
                        modifier = Modifier.weight(1f),
                    )
                    BusChoiceButton(
                        selected = kind == TransitKind.METRO,
                        onClick = { kind = TransitKind.METRO },
                        enabled = metroHere,
                        label = "Metro",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        if (kind == TransitKind.BUS) {
            if (nextDeparture != null) {
                NextDepartureCard(
                    departure = nextDeparture,
                    now = now,
                    title = "NEXT SCHEDULED BUS",
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            } else if (rows.isNotEmpty()) {
                Text(
                    text = "No more scheduled departures today",
                    color = BusTimetablePalette.secondaryText,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
        } else if (nextDeparture != null) {
            NextDepartureCard(
                departure = nextDeparture,
                now = now,
                title = "NEXT SCHEDULED METRO",
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(rows, key = { "${kind}-${it.line}-${it.destination}-${it.minutes}" }) { row ->
                DepartureRow(
                    line = row.line,
                    to = row.destination,
                    minutes = row.minutes,
                    now = now,
                    isNext = row == nextDeparture,
                )
            }
        }
    }
}

@Composable
private fun BusChoiceButton(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    enabled: Boolean = true,
) {
    Surface(
        modifier = modifier
            .height(48.dp)
            .selectable(
                selected = selected,
                onClick = onClick,
                enabled = enabled,
                role = Role.RadioButton,
            ),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) BusTimetablePalette.selectedFill else BusTimetablePalette.unselectedFill,
        contentColor = when {
            !enabled -> BusTimetablePalette.pastText
            selected -> BusTimetablePalette.selectedText
            else -> BusTimetablePalette.text
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (compact) 3.dp else 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                fontSize = if (compact) 12.sp else 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private fun routeSubtitle(routes: List<BusRoute>): String = when {
    routes.isEmpty() -> "no times here"
    routes.size == 1 -> "towards ${routes.first().to}"
    else -> routes.joinToString("  ·  ") { "${it.line} → ${it.to}" }
}

@Composable
private fun NextDepartureCard(
    departure: BusDeparture,
    now: Int,
    title: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 6.dp),
        shape = RoundedCornerShape(12.dp),
        color = BusTimetablePalette.unselectedFill,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = BusTimetablePalette.selectedFill,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = departure.line,
                    color = BusTimetablePalette.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = departure.destination,
                    color = BusTimetablePalette.secondaryText,
                    fontSize = 12.sp,
                )
                Text(
                    text = "Scheduled timetable · not live tracking",
                    color = BusTimetablePalette.secondaryText,
                    fontSize = 9.sp,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = Bus165Schedule.formatHm(departure.minutes),
                    color = BusTimetablePalette.selectedFill,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = BusDepartureCountdown.label(departure.minutes, now),
                    color = BusTimetablePalette.secondaryText,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun DepartureRow(
    line: String,
    to: String,
    minutes: Int,
    now: Int,
    isNext: Boolean,
) {
    val past = minutes < now
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = line,
                color = if (past) BusTimetablePalette.pastText else BusTimetablePalette.text,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = to,
                color = if (past) BusTimetablePalette.pastText else BusTimetablePalette.secondaryText,
                fontSize = 13.sp,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = Bus165Schedule.formatHm(minutes),
                color = when {
                    past -> BusTimetablePalette.pastText
                    isNext -> BusTimetablePalette.selectedFill
                    else -> BusTimetablePalette.text
                },
                fontSize = 20.sp,
                fontWeight = if (isNext) FontWeight.Medium else FontWeight.Normal,
            )
            Text(
                text = BusDepartureCountdown.label(minutes, now),
                color = if (past) BusTimetablePalette.pastText else BusTimetablePalette.secondaryText,
                fontSize = 12.sp,
            )
        }
    }
}

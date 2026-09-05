package app.nimbule.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nimbule.data.Bus165Schedule
import app.nimbule.data.BusPlace
import app.nimbule.data.BusPlaceStore
import app.nimbule.data.BusPlaces
import app.nimbule.data.BusRoute
import app.nimbule.widgets.BusLineWidget
import androidx.glance.appwidget.updateAll

class Bus165Activity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NimbuleTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    BusPlaceList()
                }
            }
        }
    }
}

private enum class TransitKind { BUS, METRO }

@Composable
private fun BusPlaceList() {
    val context = LocalContext.current
    var place by remember { mutableStateOf(BusPlaceStore.get(context)) }
    var kind by remember { mutableStateOf(TransitKind.BUS) }
    val now = remember { Bus165Schedule.minutesNow() }
    val metroHere = BusPlaces.metroRoutes(place).isNotEmpty()
    val routes = if (kind == TransitKind.METRO) {
        BusPlaces.metroRoutes(place)
    } else {
        BusPlaces.busRoutes(place)
    }
    val rows = remember(place, kind) {
        routes.flatMap { route ->
            route.departures.map { minutes ->
                Triple(route.line, route.to, minutes)
            }
        }.sortedBy { it.third }
    }
    val nextByLine = remember(place, kind, now) {
        routes.associate { route ->
            route.line to BusPlaces.upcoming(route, now, 1).firstOrNull()
        }
    }
    val soonest = nextByLine.values.filterNotNull().minOrNull()
    val listState = rememberLazyListState()

    LaunchedEffect(place) {
        if (!metroHere) kind = TransitKind.BUS
        BusPlaceStore.set(context, place)
        BusLineWidget().updateAll(context.applicationContext)
    }
    LaunchedEffect(place, kind, soonest) {
        val index = soonest?.let { target ->
            rows.indexOfFirst { row ->
                row.third == target && nextByLine[row.first] == target
            }
        } ?: 0
        if (index > 0) listState.scrollToItem((index - 1).coerceAtLeast(0))
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 48.dp, bottom = 12.dp)) {
            Text(
                text = if (kind == TransitKind.METRO) "Metro" else "PMPML",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 22.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = place.stopName,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                text = routeSubtitle(routes),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BusPlace.entries.forEach { option ->
                    FilterChip(
                        selected = place == option,
                        onClick = { place = option },
                        modifier = Modifier.weight(1f),
                        label = { Text(option.title) },
                    )
                }
            }
            if (metroHere || kind == TransitKind.METRO) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = kind == TransitKind.BUS,
                        onClick = { kind = TransitKind.BUS },
                        label = { Text("Bus") },
                    )
                    FilterChip(
                        selected = kind == TransitKind.METRO,
                        onClick = { kind = TransitKind.METRO },
                        enabled = metroHere,
                        label = { Text("Metro") },
                    )
                }
            }
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(rows, key = { "${kind}-${it.first}-${it.second}-${it.third}" }) { (line, to, minutes) ->
                DepartureRow(
                    line = line,
                    to = to,
                    minutes = minutes,
                    now = now,
                    isNext = minutes == nextByLine[line],
                )
            }
        }
    }
}

private fun routeSubtitle(routes: List<BusRoute>): String = when {
    routes.isEmpty() -> "no times here"
    routes.size == 1 -> "towards ${routes.first().to}"
    else -> routes.joinToString("  ·  ") { "${it.line} → ${it.to}" }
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
                color = if (past) {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = to,
                color = if (past) {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                fontSize = 13.sp,
            )
        }
        Text(
            text = Bus165Schedule.formatHm(minutes),
            color = when {
                past -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                isNext -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurface
            },
            fontSize = 20.sp,
            fontWeight = if (isNext) FontWeight.Medium else FontWeight.Normal,
        )
    }
}

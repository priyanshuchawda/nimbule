package app.nimbule.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.nimbule.data.TransitRefreshPolicy
import app.nimbule.data.Bus165Schedule
import app.nimbule.metro.data.MetroDataset
import app.nimbule.metro.data.MetroMapLine
import app.nimbule.metro.data.MetroPoint
import app.nimbule.metro.data.MetroAssetReader
import app.nimbule.metro.engine.MetroJourneyPosition
import app.nimbule.metro.engine.MetroScheduleResolver
import app.nimbule.metro.engine.MetroDepartureSelectionMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

class MetroMapActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val departureSelection = intent.takeIf { it.getStringExtra("transit_selection_mode") == "metro" }?.let {
            MetroDepartureSelection(
                station = it.getStringExtra("transit_selection_stop").orEmpty(),
                destination = it.getStringExtra("transit_selection_destination").orEmpty(),
                departureMinutes = it.getIntExtra("transit_selection_minutes", -1),
                serviceDateEpochDay = it.getLongExtra("transit_selection_service_day", java.time.LocalDate.now().toEpochDay()),
            )
        }
        setContent {
            NimbuleTheme(AppAppearanceMode.read(this)) {
                MetroMapScreen(onBack = ::finish, departureSelection = departureSelection)
            }
        }
    }
}

private val mapBackground = Color(0xFF141C23)
private val mapSurface = Color(0xFF1D2730)
private val mapMuted = Color(0xFF9AA8B4)
private val mapText = Color(0xFFF1F5F9)

private data class MetroDepartureSelection(
    val station: String,
    val destination: String,
    val departureMinutes: Int,
    val serviceDateEpochDay: Long,
)

private fun metroLineColor(id: String): Color = when (id) {
    "purple" -> Color(0xFFB99AE9)
    "aqua" -> Color(0xFF53CFE0)
    else -> Color(0xFFE98AB5)
}

private fun metroLineShortName(line: MetroMapLine): String = when (line.id) {
    "purple" -> "Purple"
    "aqua" -> "Aqua"
    else -> "Pink"
}

private fun stationMapLabel(name: String): String = when (name.trim().lowercase()) {
    "maan – midc circle phase ii", "maan - midc circle phase ii" -> "Maan MIDC Circle 2"
    "hinjawadi phase ii circle ii" -> "Hinjawadi P2 Circle 2"
    "hinjawadi phase ii circle i" -> "Hinjawadi P2 Circle 1"
    "shivaji chowk hinjawadi" -> "Shivaji Chowk"
    "shiv chhatrapati sports complex mahalunge" -> "Sports Complex, Mahalunge"
    "r k laxman museum balewadi" -> "R. K. Laxman Museum"
    "savitribai phule pune university" -> "Pune University"
    else -> name
}

@Composable
private fun MetroMapScreen(onBack: () -> Unit, departureSelection: MetroDepartureSelection? = null) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val batterySaver = rememberTransitBatterySaver()
    var dataset by remember { mutableStateOf<MetroDataset?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var selectedLine by rememberSaveable { mutableStateOf("all") }
    var now by remember { mutableStateOf(LocalDateTime.now(ZoneId.of("Asia/Kolkata"))) }
    var positions by remember { mutableStateOf<List<MetroJourneyPosition>>(emptyList()) }
    var selectedJourneyId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedStation by rememberSaveable { mutableStateOf(departureSelection?.station) }
    var detailsExpanded by rememberSaveable { mutableStateOf(false) }
    var departureSelectionApplied by rememberSaveable(departureSelection) {
        mutableStateOf(departureSelection == null)
    }
    var zoom by rememberSaveable { mutableFloatStateOf(2.25f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var mapSize by remember { mutableStateOf(Size.Zero) }
    var initialCameraPositioned by remember { mutableStateOf(false) }

    LaunchedEffect(context) {
        try {
            dataset = withContext(Dispatchers.IO) { MetroAssetReader.read(context.applicationContext) }
            loadError = null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            loadError = failure.message ?: "Metro map data could not be opened"
        }
    }
    LaunchedEffect(positions, departureSelection) {
        val selection = departureSelection ?: return@LaunchedEffect
        if (departureSelectionApplied) return@LaunchedEffect
        val matching = MetroDepartureSelectionMatcher.findPosition(
            positions = positions,
            boardingStation = selection.station,
            destination = selection.destination,
            departureSeconds = selection.departureMinutes * 60,
            serviceDateEpochDay = selection.serviceDateEpochDay,
        )
        if (matching != null) {
            selectedJourneyId = positionKey(matching)
            departureSelectionApplied = true
        }
    }
    LaunchedEffect(lifecycleOwner, dataset, batterySaver) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val currentDataset = dataset ?: return@repeatOnLifecycle
            val scheduleIndex = withContext(Dispatchers.Default) {
                MetroScheduleResolver.prepare(
                    currentDataset.calendars, currentDataset.exceptions, currentDataset.journeys,
                )
            }
            while (true) {
                val currentTime = LocalDateTime.now(ZoneId.of("Asia/Kolkata"))
                now = currentTime
                val currentPositions = withContext(Dispatchers.Default) {
                    MetroScheduleResolver.resolve(currentTime, scheduleIndex)
                }
                positions = currentPositions
                val nextDelay = if (currentPositions.isEmpty()) {
                    TransitRefreshPolicy.idleDelayMs(
                        withContext(Dispatchers.Default) {
                            MetroScheduleResolver.millisUntilNextDeparture(currentTime, scheduleIndex)
                        },
                        batterySaver,
                    )
                } else TransitRefreshPolicy.offlineIntervalMs(batterySaver)
                delay(nextDelay)
            }
        }
    }

    val visibleLines = dataset?.lines.orEmpty().filter { selectedLine == "all" || it.id == selectedLine }
    val visiblePositions = positions.filter { selectedLine == "all" || lineIdFor(it.journey.lineName) == selectedLine }
    val selectedPosition = visiblePositions.firstOrNull { positionKey(it) == selectedJourneyId }
    val interchangeStationIds = remember(dataset) {
        dataset?.lines.orEmpty().flatMap { it.stations }.groupingBy { it.id }.eachCount()
            .filterValues { it > 1 }.keys
    }
    val touchRadius = with(LocalDensity.current) { 24.dp.toPx() }
    LaunchedEffect(dataset, mapSize) {
        if (!initialCameraPositioned && dataset != null && mapSize.width > 0f && mapSize.height > 0f) {
            val projection = MapProjection.create(dataset!!.lines)
            val focusPoint = departureSelection?.let { selection ->
                dataset!!.lines.asSequence().flatMap { it.stationPoints().asSequence() }
                    .firstOrNull { normalizeMetroStation(it.first.name) == normalizeMetroStation(selection.station) }?.second
            } ?: dataset!!.lines.asSequence().flatMap { it.stationPoints().asSequence() }
                .firstOrNull { it.first.name.equals("District Court", ignoreCase = true) }?.second
            if (focusPoint != null) {
                val focus = Offset(mapSize.width / 2f, mapSize.height / 2f)
                pan = projection.panToFocus(focusPoint, zoom, focus, mapSize)
            }
            initialCameraPositioned = true
        }
    }

    fun zoomAround(factor: Float, focus: Offset) {
        val nextZoom = (zoom * factor).coerceIn(1f, 20f)
        val appliedFactor = nextZoom / zoom
        val center = Offset(mapSize.width / 2f, mapSize.height / 2f)
        pan = focus - center - (focus - center - pan) * appliedFactor
        zoom = nextZoom
    }

    Column(Modifier.fillMaxSize().background(mapBackground).safeDrawingPadding().padding(horizontal = 12.dp, vertical = 6.dp)) {
        MetroToolbar(now = now, onBack = onBack)
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            listOf("all" to "All", "purple" to "Purple", "aqua" to "Aqua", "pink" to "Pink").forEach { (id, label) ->
                MetroLineFilter(label = label, lineId = id, selected = selectedLine == id) {
                    departureSelectionApplied = true
                    selectedLine = id
                    selectedJourneyId = null
                    selectedStation = null
                    detailsExpanded = false
                    zoom = 1f
                    pan = Offset.Zero
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        if (dataset == null) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(loadError ?: "Loading offline Metro data…", color = mapText)
            }
        } else {
            val loadedDataset = dataset ?: return@Column
            MetroNetworkCanvas(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                lines = visibleLines,
                positions = visiblePositions,
                selectedJourneyId = selectedJourneyId,
                selectedStation = selectedStation,
                interchangeStationIds = interchangeStationIds,
                zoom = zoom,
                pan = pan,
                selectedLine = selectedLine,
                onSizeChanged = { mapSize = Size(it.width.toFloat(), it.height.toFloat()) },
                onTransform = { factor, centroid, delta -> zoomAround(factor, centroid); pan += delta },
                onZoomBy = { factor -> zoomAround(factor, Offset(mapSize.width / 2f, mapSize.height / 2f)) },
                onReset = { zoom = 1f; pan = Offset.Zero },
                onTap = { point, projection ->
                    departureSelectionApplied = true
                    val train = visiblePositions.mapNotNull { pos ->
                        val line = visibleLines.firstOrNull { it.id == lineIdFor(pos.journey.lineName) } ?: return@mapNotNull null
                        val map = markerPoint(line, pos) ?: return@mapNotNull null
                        val screen = projection.screen(map, zoom, pan, mapSize)
                        pos to distance(screen, point)
                    }.minByOrNull { it.second }
                    if (train != null && train.second < touchRadius) {
                        selectedJourneyId = positionKey(train.first)
                        selectedStation = null
                        detailsExpanded = true
                    } else {
                        val station = visibleLines.flatMap { line -> line.stationPoints().map { (station, mapPoint) ->
                            Triple(station, projection.screen(mapPoint, zoom, pan, mapSize), distance(projection.screen(mapPoint, zoom, pan, mapSize), point))
                        } }.minByOrNull { it.third }
                        if (station != null && station.third < touchRadius) {
                            selectedStation = station.first.name
                            selectedJourneyId = null
                            detailsExpanded = true
                        } else {
                            selectedStation = null; selectedJourneyId = null
                        }
                    }
                },
            )
            Spacer(Modifier.height(6.dp))
            MetroDetailsSheet(
                lines = visibleLines,
                positions = visiblePositions,
                selectedPosition = selectedPosition,
                selectedStation = selectedStation,
                scheduledDepartureText = departureSelection?.let {
                    "${it.station} → ${it.destination} · ${Bus165Schedule.formatHm(it.departureMinutes)}"
                },
                expanded = detailsExpanded,
                onToggle = { detailsExpanded = !detailsExpanded },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun MetroToolbar(now: LocalDateTime, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(44.dp).semantics { contentDescription = "Back" }.clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Surface(Modifier.size(36.dp), shape = CircleShape, color = mapSurface) {
                Box(contentAlignment = Alignment.Center) { Text("‹", color = mapText, fontSize = 24.sp) }
            }
        }
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Text("Pune Metro", color = mapText, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text("Schedule estimates", color = mapMuted, fontSize = 10.sp, maxLines = 1)
        }
        Surface(shape = CircleShape, color = mapSurface) {
            Text(
                now.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")),
                Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                color = mapMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun MetroLineFilter(label: String, lineId: String, selected: Boolean, onClick: () -> Unit) {
    val tint = metroLineColor(lineId)
    Surface(
        modifier = Modifier.height(38.dp).selectable(
            selected = selected,
            onClick = onClick,
            role = Role.RadioButton,
        ).semantics { contentDescription = "$label line" },
        shape = RoundedCornerShape(13.dp),
        color = if (selected) tint.copy(alpha = .18f) else mapSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) tint else Color.White.copy(alpha = .10f)),
    ) {
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (lineId != "all") Box(Modifier.size(7.dp).background(tint, CircleShape))
            Text(label, color = if (selected) mapText else mapMuted, fontSize = 12.sp, maxLines = 1)
        }
    }
}

@Composable
private fun MetroDetailsSheet(
    lines: List<MetroMapLine>,
    positions: List<MetroJourneyPosition>,
    selectedPosition: MetroJourneyPosition?,
    selectedStation: String?,
    scheduledDepartureText: String?,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val heading = when {
        selectedPosition != null -> "${selectedPosition.journey.lineName} · ${selectedPosition.journey.direction}"
        scheduledDepartureText != null -> "Selected Metro departure"
        selectedStation != null -> selectedStation
        positions.isEmpty() -> "No scheduled journeys now"
        else -> "${positions.size} scheduled journeys"
    }
    val subtitle = when {
        selectedPosition != null -> {
            val next = selectedPosition.nextStopId?.let { id -> selectedPosition.journey.stops.firstOrNull { it.stopId == id }?.stopName }
            if (next != null) "Next: $next · ${(selectedPosition.etaSeconds ?: 0) / 60} min scheduled ETA"
            else "At ${selectedPosition.currentStopId} · timetable estimate"
        }
        scheduledDepartureText != null -> "$scheduledDepartureText · timetable estimate; no live vehicle identity"
        selectedStation != null -> "Station · tap a train marker for its estimate"
        positions.isEmpty() -> "Try another line or check during service hours"
        else -> "Network overview · schedule-based positions"
    }
    Surface(modifier, color = mapSurface, shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onToggle),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(heading, color = mapText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (expanded && (selectedPosition != null || selectedStation != null || positions.isEmpty())) {
                        Text(subtitle, color = mapMuted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                Text(if (expanded) "⌄" else "⌃", Modifier.padding(start = 12.dp), color = mapMuted, fontSize = 20.sp)
            }
            if (selectedPosition != null) {
                if (expanded) Text("Timetable estimate", color = Color(0xFF83D5B7), fontSize = 10.sp)
            }
            if (expanded) {
                if (scheduledDepartureText != null && selectedPosition == null) {
                    Text("Selected station: $scheduledDepartureText. A train marker is shown only when the timetable contains an active service instance.", color = mapMuted, fontSize = 11.sp)
                }
                if (selectedPosition == null && selectedStation == null && positions.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        lines.forEach { line ->
                            val count = positions.count { lineIdFor(it.journey.lineName) == line.id }
                            LineCountBadge(line = line, count = count, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

private fun normalizeMetroStation(value: String): String {
    val normalized = value.lowercase().replace(Regex("[^a-z0-9]"), "").removeSuffix("metrostation")
    return when {
        normalized.contains("dengle") || normalized.contains("manapa") -> "districtcourt"
        else -> normalized
    }
}

@Composable
private fun LineCountBadge(line: MetroMapLine, count: Int, modifier: Modifier = Modifier) {
    val tint = metroLineColor(line.id)
    Surface(modifier, shape = RoundedCornerShape(12.dp), color = tint.copy(alpha = .12f)) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.size(6.dp).background(tint, CircleShape))
            Text(metroLineShortName(line), color = tint, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(count.toString(), color = mapText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun MetroNetworkCanvas(
    modifier: Modifier,
    lines: List<MetroMapLine>,
    positions: List<MetroJourneyPosition>,
    selectedJourneyId: String?,
    selectedStation: String?,
    interchangeStationIds: Set<String>,
    selectedLine: String,
    zoom: Float,
    pan: Offset,
    onZoomBy: (Float) -> Unit,
    onReset: () -> Unit,
    onSizeChanged: (androidx.compose.ui.unit.IntSize) -> Unit,
    onTransform: (Float, Offset, Offset) -> Unit,
    onTap: (Offset, MapProjection) -> Unit,
) {
    val projection = remember(lines) { MapProjection.create(lines) }
    val currentOnTransform by rememberUpdatedState(onTransform)
    val currentOnZoomBy by rememberUpdatedState(onZoomBy)
    val currentOnReset by rememberUpdatedState(onReset)
    val currentOnTap by rememberUpdatedState(onTap)
    val density = LocalDensity.current
    // Keep cartographic labels readable without letting a very large system font
    // expand every station name until the map becomes mostly text.
    val labelTextSize = with(density) { 12.dp.toPx() }
    val labelXOffset = with(density) { 6.dp.toPx() }
    val labelYOffset = with(density) { 3.dp.toPx() }
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(mapBackground)) {
      Canvas(
        Modifier.fillMaxSize().onSizeChanged(onSizeChanged)
            .pointerInput(projection) {
                detectTransformGestures { centroid, delta, zoomChange, _ -> currentOnTransform(zoomChange, centroid, delta) }
            }
            .pointerInput(projection) {
                detectTapGestures(
                    onDoubleTap = { currentOnZoomBy(2f) },
                    onTap = { currentOnTap(it, projection) },
                )
            }
            .semantics { contentDescription = "Map of current Purple, Aqua, and Pink Metro routes. Positions are schedule estimates." },
      ) {
        val trackWidth = with(density) { 4.dp.toPx() }
        val stationRadius = with(density) { 3.dp.toPx() }
        val interchangeRadius = with(density) { 7.dp.toPx() }
        val trainWidth = with(density) { 24.dp.toPx() }
        val trainHeight = with(density) { 15.dp.toPx() }
        val labelBounds = mutableListOf<Rect>()
        val drawnStationLabels = mutableSetOf<String>()
        val labelPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = labelTextSize
            setShadowLayer(3f, 0f, 1f, android.graphics.Color.BLACK)
        }
        lines.forEach { line ->
            val color = metroLineColor(line.id)
            clipRect {
              line.trackSegments.forEach { segment ->
                if (segment.size >= 2) {
                    val path = Path()
                    segment.forEachIndexed { index, point ->
                        val screen = projection.screen(point, zoom, pan, size)
                        if (index == 0) path.moveTo(screen.x, screen.y) else path.lineTo(screen.x, screen.y)
                    }
                    drawPath(path, color.copy(alpha = if (lines.size > 1 && line.id != selectedLine) .56f else 1f), style = Stroke(width = trackWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
              }
            line.stationPoints().forEachIndexed { index, (station, point) ->
                val p = projection.screen(point, zoom, pan, size)
                val interchange = station.id in interchangeStationIds
                val isSelectedStation = selectedStation != null &&
                    normalizeMetroStation(station.name) == normalizeMetroStation(selectedStation)
                if (isSelectedStation) {
                    drawCircle(color.copy(alpha = .20f), radius = interchangeRadius * 1.65f, center = p)
                    drawCircle(color, radius = interchangeRadius * 1.15f, center = p, style = Stroke(width = stationRadius * .55f))
                }
                if (interchange) {
                    drawCircle(mapText, radius = interchangeRadius, center = p)
                    drawCircle(mapBackground, radius = interchangeRadius - stationRadius * .6f, center = p)
                    drawCircle(color, radius = stationRadius, center = p)
                } else {
                    drawCircle(mapBackground, radius = stationRadius + 2f, center = p)
                    drawCircle(color, radius = stationRadius, center = p)
                }
                val terminalsOrHubs = index == 0 || index == line.stations.lastIndex || station.name in setOf(
                    "District Court", "Shivajinagar", "Swargate", "Ramwadi", "Vanaz", "Maan",
                )
                val drawLabel = terminalsOrHubs || interchange ||
                    isSelectedStation ||
                    (lines.size == 1 && zoom >= 1.35f) ||
                    (lines.size > 1 && zoom >= 2.5f)
                val stationLabelKey = station.name.trim().lowercase()
                if (drawLabel && stationLabelKey !in drawnStationLabels) {
                    val mapLabel = stationMapLabel(station.name)
                    val labelWidth = labelPaint.measureText(mapLabel)
                    val gap = labelXOffset + interchangeRadius
                    val candidates = listOf(
                        Rect(p.x + gap, p.y - labelPaint.textSize, p.x + gap + labelWidth, p.y + labelPaint.descent()),
                        Rect(p.x - gap - labelWidth, p.y - labelPaint.textSize, p.x - gap, p.y + labelPaint.descent()),
                        Rect(p.x - labelWidth / 2f, p.y - gap - labelPaint.textSize, p.x + labelWidth / 2f, p.y - gap),
                        Rect(p.x - labelWidth / 2f, p.y + gap, p.x + labelWidth / 2f, p.y + gap + labelPaint.textSize + labelPaint.descent()),
                    )
                    val bounds = candidates.firstOrNull { candidate ->
                        candidate.left >= 4f && candidate.right <= size.width - 4f &&
                            candidate.top >= 4f && candidate.bottom <= size.height - 4f &&
                            labelBounds.none { it.overlaps(candidate) }
                    }
                    if (bounds != null) {
                        drawnStationLabels += stationLabelKey
                        labelBounds += bounds
                        drawContext.canvas.nativeCanvas.drawText(mapLabel, bounds.left, bounds.bottom - labelPaint.descent(), labelPaint)
                    }
                }
            }
            }
        }
        positions.forEach { position ->
            val line = lines.firstOrNull { it.id == lineIdFor(position.journey.lineName) } ?: return@forEach
            val placement = markerTrackPlacement(line, position) ?: return@forEach
            val p = projection.screen(placement.point, zoom, pan, size)
            val before = projection.screen(placement.before, zoom, pan, size)
            val after = projection.screen(placement.after, zoom, pan, size)
            val angle = Math.toDegrees(atan2((after.y - before.y).toDouble(), (after.x - before.x).toDouble())).toFloat()
            val color = metroLineColor(line.id)
            val selected = positionKey(position) == selectedJourneyId
            if (selected) drawCircle(color.copy(alpha = .35f), trainWidth, p, style = Stroke(width = with(density) { 2.dp.toPx() }))
            rotate(angle, p) {
                val top = Offset(p.x - trainWidth / 2, p.y - trainHeight / 2)
                drawRoundRect(Color.White, top, Size(trainWidth, trainHeight), androidx.compose.ui.geometry.CornerRadius(trainHeight / 2))
                drawRoundRect(color, Offset(top.x + 1.5f, top.y + 1.5f), Size(trainWidth - 3f, trainHeight - 3f), androidx.compose.ui.geometry.CornerRadius(trainHeight / 2))
                val arrow = Path().apply {
                    moveTo(p.x - trainWidth * .17f, p.y - trainHeight * .20f)
                    lineTo(p.x + trainWidth * .16f, p.y)
                    lineTo(p.x - trainWidth * .17f, p.y + trainHeight * .20f)
                }
                drawPath(arrow, mapBackground, style = Stroke(width = with(density) { 1.6.dp.toPx() }, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
      }
      Row(
          Modifier.align(Alignment.BottomEnd).padding(10.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
          MapZoomButton("−", "Zoom out", onClick = { currentOnZoomBy(1f / 1.5f) })
          MapZoomButton("+", "Zoom in", onClick = { currentOnZoomBy(1.5f) })
          MapZoomButton("Fit", "Fit all visible Metro stations", onClick = currentOnReset, compact = true)
      }
    }
}

@Composable
private fun MapZoomButton(label: String, description: String, onClick: () -> Unit, compact: Boolean = false) {
    Surface(
        modifier = (if (compact) Modifier.size(width = 52.dp, height = 44.dp) else Modifier.size(44.dp))
            .semantics { contentDescription = description }
            .clickable(onClick = onClick),
        color = mapSurface.copy(alpha = .94f),
        shape = RoundedCornerShape(12.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, color = Color.White, fontSize = if (compact) 12.sp else 22.sp, fontWeight = FontWeight.Medium)
        }
    }
}

private data class MapProjection(val minX: Double, val minY: Double, val width: Double, val height: Double, val centerLatitude: Double) {
    fun screen(point: MetroPoint, zoom: Float, pan: Offset, size: Size): Offset {
        val x = point.longitude * cos(Math.toRadians(centerLatitude))
        val y = -point.latitude
        val baseScale = min(size.width / width.toFloat(), size.height / height.toFloat()) * .88f
        val scale = baseScale * zoom
        val left = (size.width - width.toFloat() * scale) / 2f + pan.x
        val top = (size.height - height.toFloat() * scale) / 2f + pan.y
        return Offset(left + ((x - minX) * scale).toFloat(), top + ((y - minY) * scale).toFloat())
    }

    fun panToFocus(point: MetroPoint, zoom: Float, focus: Offset, size: Size): Offset =
        focus - screen(point, zoom, Offset.Zero, size)

    companion object {
        fun create(lines: List<MetroMapLine>): MapProjection {
            val all = lines.flatMap { line -> line.trackSegments.flatten() }
            val lat = all.map { it.latitude }
            val centerLat = lat.average()
            val xs = all.map { it.longitude * cos(Math.toRadians(centerLat)) }
            val ys = all.map { -it.latitude }
            val minX = xs.minOrNull() ?: 0.0; val maxX = xs.maxOrNull() ?: 1.0
            val minY = ys.minOrNull() ?: 0.0; val maxY = ys.maxOrNull() ?: 1.0
            return MapProjection(minX, minY, max(maxX - minX, .0001), max(maxY - minY, .0001), centerLat)
        }
    }
}

private fun MetroMapLine.stationPoints(): List<Pair<app.nimbule.metro.data.MetroMapStation, MetroPoint>> {
    if (trackSegments.isEmpty()) return emptyList()
    return stations.mapIndexed { index, station ->
        val segment = trackSegments.getOrNull(index)
        val point = if (index == stations.lastIndex) trackSegments.lastOrNull()?.lastOrNull()
        else segment?.firstOrNull()
        station to (point ?: MetroPoint(0.0, 0.0))
    }
}

private data class MarkerTrackPlacement(val point: MetroPoint, val before: MetroPoint, val after: MetroPoint)

private fun markerPoint(line: MetroMapLine, position: MetroJourneyPosition): MetroPoint? = markerTrackPlacement(line, position)?.point

private fun markerTrackPlacement(line: MetroMapLine, position: MetroJourneyPosition): MarkerTrackPlacement? {
    val start = line.stations.indexOfFirst { it.id == position.currentStopId }
    val nextStopId = position.nextStopId
    if (nextStopId == null) {
        val point = line.stationPoints().getOrNull(start)?.second ?: return null
        return MarkerTrackPlacement(point, point, point)
    }
    val end = line.stations.indexOfFirst { it.id == nextStopId }
    if (start < 0 || end < 0 || kotlin.math.abs(start - end) != 1) return null
    val index = min(start, end)
    val points = line.trackSegments.getOrNull(index)?.let { if (start > end) it.asReversed() else it } ?: return null
    if (points.size < 2) return null
    val lengths = points.zipWithNext().map { (a, b) -> geoDistance(a, b) }
    val total = lengths.sum().coerceAtLeast(0.000001)
    val target = total * position.progress.coerceIn(0.0, 1.0)
    var traversed = 0.0
    for (i in lengths.indices) {
        if (traversed + lengths[i] >= target || i == lengths.lastIndex) {
            val fraction = if (lengths[i] == 0.0) 0.0 else ((target - traversed) / lengths[i]).coerceIn(0.0, 1.0)
            val a = points[i]; val b = points[i + 1]
            val point = MetroPoint(a.latitude + (b.latitude - a.latitude) * fraction,
                a.longitude + (b.longitude - a.longitude) * fraction)
            return MarkerTrackPlacement(point, a, b)
        }
        traversed += lengths[i]
    }
    return MarkerTrackPlacement(points.last(), points[points.lastIndex - 1], points.last())
}

private fun geoDistance(a: MetroPoint, b: MetroPoint): Double {
    val dx = (b.longitude - a.longitude) * cos(Math.toRadians((a.latitude + b.latitude) / 2))
    val dy = b.latitude - a.latitude
    return sqrt(dx.pow(2) + dy.pow(2))
}

private fun lineIdFor(name: String): String = when {
    name.contains("Purple", ignoreCase = true) -> "purple"
    name.contains("Aqua", ignoreCase = true) -> "aqua"
    else -> "pink"
}

private fun positionKey(position: MetroJourneyPosition): String = "${position.journey.tripId}:${position.serviceDate}"
private fun distance(a: Offset, b: Offset): Float = (a - b).getDistance()

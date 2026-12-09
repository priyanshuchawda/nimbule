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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

class PuneMetroNetworkActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NimbuleTheme(AppAppearanceMode.read(this)) {
                PuneMetroNetworkScreen(onBack = ::finish)
            }
        }
    }
}

private data class NetworkStation(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val approximate: Boolean,
    val aliases: List<String>,
    val connections: List<String>,
    val opens: String?,
    val lineOpens: Map<String, String>,
)
private data class NetworkSection(val from: String, val to: String, val status: String, val opens: String?, val note: String)
private data class NetworkTimetable(val asOf: String, val source: String, val bands: List<String>)
private data class NetworkLine(
    val id: String,
    val name: String,
    val short: String,
    val color: Color,
    val status: String,
    val stations: List<String>,
    val sections: List<NetworkSection>,
    val firstTrain: String?,
    val lastTrain: String?,
    val peakHeadway: Int?,
    val offPeakHeadway: Int?,
    val timetable: NetworkTimetable?,
)
private data class NetworkGeo(val kind: String, val name: String, val points: List<Pair<Double, Double>>)
private data class NetworkTransfer(val stationId: String, val fromLine: String, val toLine: String, val minutes: Int?, val note: String)
private data class PuneNetwork(
    val stations: List<NetworkStation>,
    val lines: List<NetworkLine>,
    val geography: List<NetworkGeo>,
    val transfers: List<NetworkTransfer>,
    val source: String,
    val sourceAsOf: String,
    val capturedAt: String,
)

private val networkBg = Color(0xFF0E1216)
private val networkSurface = Color(0xFF1D2730)
private val networkText = Color(0xFFE9EDF0)
private val networkMuted = Color(0xFF9AA8B4)

private fun JSONObject.optionalText(key: String): String? {
    if (!has(key) || isNull(key)) return null
    return optString(key).takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
}

private fun readPuneNetwork(context: android.content.Context): PuneNetwork {
    val root = context.assets.open("metro/pune-network.json").bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
    require(root.getInt("version") == 2) { "Unsupported Pune network data" }
    val metadata = root.getJSONObject("metadata")
    val stationJson = root.getJSONArray("stations")
    val stations = List(stationJson.length()) { i ->
        val row = stationJson.getJSONObject(i)
        val aliasesJson = row.optJSONArray("aliases")
        val connectsJson = row.optJSONArray("connects")
        val opensJson = row.optJSONObject("lineOpens")
        val lineOpens = if (opensJson == null) emptyMap() else opensJson.keys().asSequence().associateWith(opensJson::getString)
        NetworkStation(
            row.getString("id"), row.getString("name"), row.getDouble("lat"), row.getDouble("lon"), row.optBoolean("approx"),
            aliasesJson?.let { json -> List(json.length()) { json.getString(it) } }.orEmpty(),
            connectsJson?.let { json -> List(json.length()) { json.getString(it) } }.orEmpty(),
            row.optionalText("opens"), lineOpens,
        )
    }
    val lineJson = root.getJSONArray("lines")
    val lines = List(lineJson.length()) { i ->
        val row = lineJson.getJSONObject(i)
        val ids = row.getJSONArray("stations")
        val sectionRows = row.getJSONArray("sections")
        val service = row.optJSONObject("service")
        val headway = row.optJSONObject("headway")
        val timetableRow = row.optJSONObject("timetable")
        val weekday = timetableRow?.optJSONObject("weekday")
        val bandsJson = weekday?.optJSONArray("bands")
        val timetable = if (timetableRow == null) null else NetworkTimetable(
            timetableRow.optString("asOf"), timetableRow.optString("source"),
            bandsJson?.let { bands -> List(bands.length()) { j ->
                bands.getJSONObject(j).let { "${it.getString("from")}–${it.getString("to")}: every ${it.getInt("every")} min" }
            } }.orEmpty(),
        )
        NetworkLine(
            row.getString("id"), row.getString("name"), row.optString("short"),
            Color(android.graphics.Color.parseColor(row.getString("color"))), row.getString("status"),
            List(ids.length()) { ids.getString(it) },
            List(sectionRows.length()) { j -> sectionRows.getJSONObject(j).let {
                NetworkSection(it.getString("from"), it.getString("to"), it.optString("status", "planned"), it.optionalText("opens"), it.optString("note"))
            } },
            service?.optString("first")?.takeIf(String::isNotBlank), service?.optString("last")?.takeIf(String::isNotBlank),
            headway?.optInt("peak")?.takeIf { it > 0 }, headway?.optInt("offPeak")?.takeIf { it > 0 }, timetable,
        )
    }
    val geographyJson = root.getJSONArray("geography")
    val geography = List(geographyJson.length()) { i ->
        val row = geographyJson.getJSONObject(i)
        val points = row.getJSONArray("points")
        NetworkGeo(row.getString("kind"), row.optString("name"), List(points.length()) { j ->
            val pair = points.getJSONArray(j); pair.getDouble(0) to pair.getDouble(1)
        })
    }
    val transferJson = root.optJSONArray("transfers")
    val transfers = transferJson?.let { rows -> List(rows.length()) { i -> rows.getJSONObject(i).let {
        NetworkTransfer(it.getString("station"), it.getString("from"), it.getString("to"), it.optInt("minutes").takeIf { value -> value > 0 }, it.optString("note"))
    } } }.orEmpty()
    return PuneNetwork(stations, lines, geography, transfers, metadata.optString("source"), metadata.optString("sourceAsOf"), metadata.optString("capturedAt"))
}

@Composable
private fun PuneMetroNetworkScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val compactText = configuration.fontScale > 1.15f
    var network by remember { mutableStateOf<PuneNetwork?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf("all") }
    var selectedStation by remember { mutableStateOf<NetworkStation?>(null) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var mapSize by remember { mutableStateOf(Size.Zero) }

    LaunchedEffect(context) {
        runCatching { withContext(Dispatchers.IO) { readPuneNetwork(context.applicationContext) } }
            .onSuccess { network = it }
            .onFailure { error = it.message ?: "Pune Metro map data could not be loaded" }
    }

    Column(Modifier.fillMaxSize().background(networkBg).safeDrawingPadding().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Surface(Modifier.size(36.dp), shape = CircleShape, color = networkSurface) {
                    Box(contentAlignment = Alignment.Center) { Text("‹", color = networkText, fontSize = 24.sp) }
                }
            }
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text("Pune Metro Network", color = networkText, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            Text("${network?.lines?.size ?: "…"} routes", color = networkMuted, fontSize = 11.sp)
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            listOf("all" to "All", "operating" to "Operating", "planned" to "Planned").forEach { (id, label) ->
                val selected = filter == id
                Box(
                    Modifier.weight(1f).height(36.dp).border(1.dp, if (selected) Color(0xFF53CFE0) else Color.White.copy(alpha = .10f), RoundedCornerShape(12.dp))
                        .background(if (selected) Color(0xFF53CFE0).copy(alpha = .13f) else networkSurface, RoundedCornerShape(12.dp))
                        .clickable { filter = id; selectedStation = null },
                    contentAlignment = Alignment.Center,
                ) { Text(label, color = if (selected) networkText else networkMuted, fontSize = 12.sp, maxLines = 1) }
            }
        }
        Spacer(Modifier.height(7.dp))
        val loaded = network
        if (loaded == null) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(error ?: "Loading Pune Metro network…", color = networkText)
            }
        } else {
            val stationTapRadius = with(LocalDensity.current) { 24.dp.toPx() }
            val visibleLines = remember(loaded.lines, filter) {
                loaded.lines.filter { line -> when (filter) {
                    "operating" -> line.status == "operating"
                    "planned" -> line.status != "operating"
                    else -> true
                } }
            }
            val canvasModifier = Modifier.weight(1f).fillMaxWidth()
            Box(canvasModifier.background(networkBg, RoundedCornerShape(18.dp))) {
                PuneNetworkCanvas(
                    modifier = Modifier.fillMaxSize(), network = loaded, lines = visibleLines,
                    zoom = zoom, pan = pan, selectedStationId = selectedStation?.id,
                    onTransform = { factor, centroid, delta ->
                        val next = (zoom * factor).coerceIn(.65f, 18f)
                        val applied = next / zoom
                        val center = Offset(mapSize.width / 2f, mapSize.height / 2f)
                        pan = centroid - center - (centroid - center - pan) * applied + delta
                        zoom = next
                    },
                    onSize = { mapSize = Size(it.width.toFloat(), it.height.toFloat()) },
                    onTap = { point, projection ->
                        val nearest = loaded.stations.map { station ->
                            station to projection.screen(station.latitude, station.longitude, zoom, pan, mapSize)
                        }.minByOrNull { (_, p) -> (p - point).getDistance() }
                        selectedStation = nearest?.takeIf { (_, p) -> (p - point).getDistance() < stationTapRadius }?.first
                    },
                )
                Row(Modifier.align(Alignment.BottomEnd).padding(9.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NetworkMapButton("−") { zoom = (zoom / 1.5f).coerceAtLeast(.65f); if (zoom == 1f) pan = Offset.Zero }
                    NetworkMapButton("+") { zoom = (zoom * 1.5f).coerceAtMost(18f) }
                    NetworkMapButton("Fit") { zoom = 1f; pan = Offset.Zero }
                }
                selectedStation?.let { station ->
                    val stationLines = loaded.lines.filter { station.id in it.stations }
                    Surface(
                        Modifier.align(Alignment.BottomStart).fillMaxWidth(.94f).padding(9.dp)
                            .heightIn(max = if (compactText) 350.dp else 300.dp).widthIn(max = 520.dp),
                        color = networkSurface.copy(alpha = .97f), shape = RoundedCornerShape(16.dp),
                    ) {
                        Column(
                            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(station.name, color = networkText, fontSize = if (compactText) 17.sp else 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    if (station.aliases.isNotEmpty()) Text("Also known as ${station.aliases.joinToString(" · ")}", color = networkMuted, fontSize = if (compactText) 10.sp else 9.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                Text("×", Modifier.clickable { selectedStation = null }.padding(horizontal = 10.dp, vertical = 4.dp), color = networkMuted, fontSize = 22.sp)
                            }
                            stationLines.forEach { line ->
                                NetworkStationLineDetails(station, line, compactText)
                            }
                            val transfers = loaded.transfers.filter { it.stationId == station.id }
                            transfers.forEach { transfer ->
                                val from = loaded.lines.firstOrNull { it.id == transfer.fromLine }
                                val to = loaded.lines.firstOrNull { it.id == transfer.toLine }
                                Text(
                                    "Interchange · ${from?.let(::networkLegendName) ?: transfer.fromLine} ↔ ${to?.let(::networkLegendName) ?: transfer.toLine}" +
                                        (transfer.minutes?.let { " · ${it} min transfer" } ?: ""),
                                    color = Color(0xFFB9D8E7), fontSize = 10.sp,
                                )
                            }
                            if (station.connections.isNotEmpty()) Text(
                                "Connections · ${station.connections.joinToString(" · ") { it.replaceFirstChar(Char::uppercase) }}",
                                color = networkMuted, fontSize = 10.sp,
                            )
                            if (station.approximate) Text("Approximate map coordinates · ${"%.5f".format(java.util.Locale.US, station.latitude)}, ${"%.5f".format(java.util.Locale.US, station.longitude)}", color = Color(0xFFF2B35E), fontSize = 9.sp)
                            Text("Network data · ${loaded.sourceAsOf.ifBlank { loaded.capturedAt.take(10) }}", color = networkMuted.copy(alpha = .75f), fontSize = 9.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(7.dp))
            NetworkLegend(lines = visibleLines)
        }
    }
}

private data class StationLineState(val label: String, val opens: String?, val note: String?)

private fun stationLineState(station: NetworkStation, line: NetworkLine): StationLineState {
    val index = line.stations.indexOf(station.id)
    val section = line.sections.firstOrNull {
        val from = line.stations.indexOf(it.from)
        val to = line.stations.indexOf(it.to)
        from >= 0 && to >= 0 && index in min(from, to)..max(from, to)
    }
    val operating = when {
        line.id == "pink" -> true // User-confirmed in-service Pink Line ends at Civil Court / District Court.
        line.id == "purple" -> index in 4..17 // PCMC through Swargate; the extensions are future sections.
        line.id == "aqua" -> index in 2..17 // Vanaz through Ramwadi; extensions are shown separately.
        else -> false
    }
    val stationNotStopping = operating && line.id != "pink" && station.opens != null
    val state = when {
        stationNotStopping -> "Trains pass without stopping"
        operating -> "Operating"
        section != null -> section.status.replaceFirstChar(Char::uppercase)
        line.status == "construction" -> "Under construction"
        line.status == "planned" -> "Planned"
        else -> "Status not specified"
    }
    val openDate = when {
        line.id == "pink" -> null // Source capture predates the user's confirmation that Pink Line is operating.
        station.lineOpens[line.id] != null -> station.lineOpens[line.id]
        stationNotStopping -> station.opens
        !operating -> section?.opens ?: station.opens
        else -> null
    }
    val note = if (!operating) section?.note?.takeIf(String::isNotBlank) else null
    return StationLineState(state, openDate, note)
}

private fun formatNetworkOpening(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val pieces = raw.split('-')
    if (pieces.size == 2) {
        val month = pieces[1].toIntOrNull()?.minus(1)
        val monthName = month?.let { java.time.Month.entries.getOrNull(it)?.name?.lowercase()?.replaceFirstChar(Char::uppercase) }
        return if (monthName != null) "$monthName ${pieces[0]}" else raw
    }
    return raw
}

@Composable
private fun NetworkStationLineDetails(station: NetworkStation, line: NetworkLine, compactText: Boolean) {
    val state = stationLineState(station, line)
    Surface(color = networkBg.copy(alpha = .65f), shape = RoundedCornerShape(11.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(shape = CircleShape, color = line.color.copy(alpha = .20f)) {
                    Text(line.short.ifBlank { "M" }, Modifier.padding(horizontal = 6.dp, vertical = 2.dp), color = line.color, fontSize = if (compactText) 10.sp else 9.sp, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f)) {
                    Text(line.name, color = networkText, fontSize = if (compactText) 12.sp else 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(state.label, color = if (state.label == "Operating") Color(0xFF83D5B7) else Color(0xFFF2B35E), fontSize = if (compactText) 11.sp else 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                formatNetworkOpening(state.opens)?.let { opening ->
                    Column(Modifier.widthIn(max = 104.dp), horizontalAlignment = Alignment.End) {
                        Text("Opens", color = networkMuted, fontSize = 9.sp, maxLines = 1)
                        Text(opening, color = Color(0xFFF2B35E), fontSize = if (compactText) 11.sp else 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            state.note?.let { Text(it, color = networkMuted, fontSize = if (compactText) 10.sp else 9.sp, maxLines = 3, overflow = TextOverflow.Ellipsis) }
            val operationalSchedule = state.label == "Operating" || state.label == "Trains pass without stopping"
            val service = line.firstTrain?.let { first -> line.lastTrain?.let { last -> "$first–$last" } }
            if (service != null && (operationalSchedule || line.status == "planned")) {
                val serviceLabel = if (operationalSchedule) "Service" else "Proposed service"
                val headway = when {
                    line.peakHeadway != null && line.offPeakHeadway != null -> " · ${line.peakHeadway} min peak / ${line.offPeakHeadway} min off-peak"
                    else -> ""
                }
                Text("$serviceLabel · $service$headway", color = networkMuted, fontSize = if (compactText) 10.sp else 9.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (line.timetable != null && operationalSchedule) {
                Text("Weekday intervals · ${line.timetable.bands.joinToString(" · ")}", color = networkMuted, fontSize = if (compactText) 10.sp else 9.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("Timetable source: ${line.timetable.source} (${line.timetable.asOf})", color = networkMuted.copy(alpha = .78f), fontSize = if (compactText) 9.sp else 8.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun NetworkMapButton(label: String, onClick: () -> Unit) {
    Surface(Modifier.size(if (label == "Fit") 50.dp else 42.dp, 42.dp).clickable(onClick = onClick), color = networkSurface.copy(alpha = .96f), shape = RoundedCornerShape(12.dp)) {
        Box(contentAlignment = Alignment.Center) { Text(label, color = networkText, fontSize = if (label == "Fit") 11.sp else 22.sp) }
    }
}

@Composable
private fun NetworkLegend(lines: List<NetworkLine>) {
    Column(Modifier.fillMaxWidth().background(networkSurface, RoundedCornerShape(16.dp)).padding(horizontal = 11.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            lines.forEach { line -> NetworkLegendLine(line) }
        }
        Text("Solid lines operate · dashed lines are planned or under construction", color = networkMuted, fontSize = 9.sp, maxLines = 2)
    }
}

@Composable
private fun NetworkLegendLine(line: NetworkLine) {
    Surface(shape = RoundedCornerShape(10.dp), color = line.color.copy(alpha = .12f)) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.size(7.dp).background(line.color, CircleShape))
            Text(networkLegendName(line), color = line.color, fontSize = 9.sp, maxLines = 1)
        }
    }
}

private fun networkLegendName(line: NetworkLine): String = when (line.id) {
    "purple" -> "1 Purple"
    "aqua" -> "2 Aqua"
    "pink" -> "3 Pink"
    "l4" -> "4 Khadakwasla"
    "l4a" -> "4A Nal Stop–Manik Baug"
    "l4b" -> "4B Hadapsar–Loni"
    "l4c" -> "4C Hadapsar–Saswad"
    "p_bhakti_chakan" -> "Nigdi–Chakan"
    "p_katraj_khed" -> "Katraj–Khed"
    "p_khadakwasla_donje" -> "Khadakwasla–Donje"
    "p_khadakwasla_hinjewadi" -> "Khadakwasla–Hinjawadi"
    "p_ramwadi_pune" -> "Ramwadi–Airport"
    "p_chandani_pirangut" -> "Chandani–Pirangut"
    else -> line.name
}

@Composable
private fun PuneNetworkCanvas(
    modifier: Modifier,
    network: PuneNetwork,
    lines: List<NetworkLine>,
    zoom: Float,
    pan: Offset,
    selectedStationId: String?,
    onTransform: (Float, Offset, Offset) -> Unit,
    onSize: (androidx.compose.ui.unit.IntSize) -> Unit,
    onTap: (Offset, PuneProjection) -> Unit,
) {
    val projection = remember(network) { PuneProjection.create(network) }
    val density = LocalDensity.current
    val stationById = remember(network) { network.stations.associateBy { it.id } }
    val labelPx = with(density) { 9.dp.toPx() }
    val latestTransform by androidx.compose.runtime.rememberUpdatedState(onTransform)
    val latestTap by androidx.compose.runtime.rememberUpdatedState(onTap)
    Box(modifier.pointerInput(projection) {
        detectTransformGestures { centroid, panDelta, zoomChange, _ -> latestTransform(zoomChange, centroid, panDelta) }
    }.pointerInput(projection) {
        detectTapGestures { latestTap(it, projection) }
    }) {
        Canvas(Modifier.fillMaxSize().onSizeChanged(onSize)) {
            val native = drawContext.canvas.nativeCanvas
            val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.rgb(210, 218, 225); textSize = labelPx; typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
                setShadowLayer(2f, 0f, 1f, android.graphics.Color.BLACK)
            }
            val labelBounds = mutableListOf<android.graphics.RectF>()
            val stationsToDraw = lines.flatMap { line -> line.stations.mapNotNull(stationById::get) }.distinctBy { it.id }
            val important = stationsToDraw.filter { station ->
                lines.count { station.id in it.stations } > 1 ||
                    lines.any { line -> (line.stations.firstOrNull() == station.id || line.stations.lastOrNull() == station.id) && (filterBaseLine(line.id)) }
            }.mapTo(HashSet()) { it.id }
            network.geography.forEach { feature ->
                if (feature.points.size < 2) return@forEach
                val path = Path()
                feature.points.forEachIndexed { i, (lat, lon) ->
                    val p = projection.screen(lat, lon, zoom, pan, size)
                    if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                if (feature.kind == "river") {
                    drawPath(path, Color(0xFF163749), style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                } else {
                    path.close()
                    val fill = if (feature.kind == "green") Color(0xFF183327).copy(alpha = .60f) else Color(0xFF173344).copy(alpha = .50f)
                    drawPath(path, fill)
                }
            }
            lines.forEach { line ->
                val coords = line.stations.mapNotNull(stationById::get)
                if (coords.size < 2) return@forEach
                for (i in 0 until coords.lastIndex) {
                    val aStation = coords[i]; val bStation = coords[i + 1]
                    val a = projection.screen(aStation.latitude, aStation.longitude, zoom, pan, size)
                    val b = projection.screen(bStation.latitude, bStation.longitude, zoom, pan, size)
                    val sectionStatus = line.sections.firstOrNull { section ->
                        val from = line.stations.indexOf(section.from); val to = line.stations.indexOf(section.to)
                        from >= 0 && to >= 0 && i >= min(from, to) && i < max(from, to)
                    }?.status
                    val operating = line.status == "operating" && (sectionStatus == null || sectionStatus == "operating")
                    val width = if (line.id in setOf("purple", "aqua", "pink")) 3.4.dp.toPx() else 2.8.dp.toPx()
                    drawLine(line.color.copy(alpha = if (operating) .96f else .78f), a, b, width, cap = StrokeCap.Round,
                        pathEffect = if (operating) null else PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
                }
            }
            val stationRadius = if (zoom > 2.4f) 3.dp.toPx() else 2.1.dp.toPx()
            stationsToDraw.forEach { station ->
                val p = projection.screen(station.latitude, station.longitude, zoom, pan, size)
                if (p.x < -10f || p.x > size.width + 10f || p.y < -10f || p.y > size.height + 10f) return@forEach
                val memberColor = lines.firstOrNull { station.id in it.stations }?.color ?: networkMuted
                val interchange = lines.count { station.id in it.stations } > 1
                if (station.id == selectedStationId) drawCircle(memberColor.copy(alpha = .36f), stationRadius + 7.dp.toPx(), p)
                drawCircle(networkBg, if (interchange) stationRadius + 1.5.dp.toPx() else stationRadius + .7.dp.toPx(), p)
                drawCircle(if (interchange) Color.White else memberColor, stationRadius, p)
                drawCircle(networkBg, stationRadius * .48f, p)
            }
            val labelStations = stationsToDraw.sortedByDescending { if (it.id in important) 100 else if (it.approximate) 0 else 1 }
            labelStations.forEach { station ->
                if (zoom < 1.10f && station.id !in important) return@forEach
                val p = projection.screen(station.latitude, station.longitude, zoom, pan, size)
                if (p.x < 3f || p.x > size.width - 3f || p.y < 3f || p.y > size.height - 3f) return@forEach
                val sizeFactor = if (zoom < 1.1f) .82f else min(1.25f, .9f + zoom * .06f)
                textPaint.textSize = labelPx * sizeFactor
                val label = station.name
                val width = textPaint.measureText(label)
                val height = textPaint.textSize
                val candidateOffsets = listOf(
                    7f to (-3f), (-width - 7f) to -3f,
                    (-width / 2f) to (-height - 5f), (-width / 2f) to 10f,
                )
                val placed = candidateOffsets.firstNotNullOfOrNull { (dx, dy) ->
                    val left = p.x + dx; val top = p.y + dy - height
                    val rect = android.graphics.RectF(left, top, left + width, top + height + 2f)
                    if (rect.left < 2f || rect.right > size.width - 2f || rect.top < 2f || rect.bottom > size.height - 2f || labelBounds.any { android.graphics.RectF.intersects(it, rect) }) null
                    else rect
                }
                if (placed != null) {
                    labelBounds += placed
                    native.drawText(label, placed.left, placed.bottom - textPaint.descent(), textPaint)
                }
            }
        }
    }
}

private fun filterBaseLine(id: String): Boolean = id in setOf("purple", "aqua", "pink")

private data class PuneProjection(
    val minX: Double,
    val minY: Double,
    val spanX: Double,
    val spanY: Double,
    val centerLat: Double,
) {
    fun screen(latitude: Double, longitude: Double, zoom: Float, pan: Offset, size: Size): Offset {
        val x = longitude * cos(Math.toRadians(centerLat))
        val y = -latitude
        val scale = min(size.width / spanX.toFloat(), size.height / spanY.toFloat()) * .92f * zoom
        val left = (size.width - spanX.toFloat() * scale) / 2f + pan.x
        val top = (size.height - spanY.toFloat() * scale) / 2f + pan.y
        return Offset(left + ((x - minX) * scale).toFloat(), top + ((y - minY) * scale).toFloat())
    }

    companion object {
        fun create(network: PuneNetwork): PuneProjection {
            val latitudes = mutableListOf<Double>(); val longitudes = mutableListOf<Double>()
            network.stations.forEach { latitudes += it.latitude; longitudes += it.longitude }
            network.geography.forEach { feature -> feature.points.forEach { (lat, lon) -> latitudes += lat; longitudes += lon } }
            val center = latitudes.average()
            val xs = longitudes.map { it * cos(Math.toRadians(center)) }
            val ys = latitudes.map { -it }
            val minX = xs.minOrNull() ?: 73.5; val maxX = xs.maxOrNull() ?: 74.2
            val minY = ys.minOrNull() ?: -18.7; val maxY = ys.maxOrNull() ?: -18.3
            return PuneProjection(minX, minY, max(maxX - minX, .0001), max(maxY - minY, .0001), center)
        }
    }
}

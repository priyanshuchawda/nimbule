package app.nimbule.data

import android.content.Context
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.GZIPInputStream
import java.net.HttpURLConnection
import java.net.URL

data class PmpmlMapPoint(val latitude: Double, val longitude: Double)

data class PmpmlMapStop(
    val id: String,
    val name: String,
    val point: PmpmlMapPoint,
)

data class PmpmlMapRoute(
    val routeId: String,
    val routeNumber: String,
    val direction: String,
    val title: String,
    val path: List<PmpmlMapPoint>,
    val stops: List<PmpmlMapStop>,
)

data class PmpmlLiveBus(
    val entityKey: String,
    val routeId: String,
    val routeNumber: String,
    val latitude: Double,
    val longitude: Double,
    val bearingDegrees: Float?,
    val fixEpochSeconds: Long,
    val nextStopId: String?,
    val nextStopArrivalEpochSeconds: Long?,
    val currentStatus: String?,
    val isEstimated: Boolean = false,
    val nextStopName: String? = null,
)

data class PmpmlLiveSnapshot(
    val buses: List<PmpmlLiveBus>,
    val tripUpdatesAvailable: Boolean,
)

object PmpmlLiveDataSource {
    private const val CHARTR_BASE = "https://prod-pmpml-routesapi.chartr.in"
    private const val RECLAIM_BASE = "https://maps.reclaim.city/pmpml/rt"
    private const val CHARTR_API_KEY = "test"
    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 8_000
    private const val MAX_RESPONSE_BYTES = 4 * 1024 * 1024

    private val routeSpecs = listOf(
        RouteSpec("165", "247", "165DOWN"),
        RouteSpec("165", "248", "165UP"),
        RouteSpec("133A", "116", "133ADOWN"),
        RouteSpec("133A", "117", "133AUP"),
    )

    /** Route geometry and stop coordinates bundled for a network-free map. */
    fun loadBundledRoutes(context: Context): List<PmpmlMapRoute> {
        val routes = org.json.JSONArray(context.assets.open("bus/pmpml-routes.json").bufferedReader().use { it.readText() })
        return (0 until routes.length()).mapNotNull { index ->
            val item = routes.optJSONObject(index) ?: return@mapNotNull null
            val path = decodePolyline(item.optString("polyline"))
            if (path.size < 2) return@mapNotNull null
            val stopsJson = item.optJSONArray("stops")
            val stops = if (stopsJson == null) emptyList() else (0 until stopsJson.length()).mapNotNull { stopIndex ->
                val stop = stopsJson.optJSONObject(stopIndex) ?: return@mapNotNull null
                val latitude = stop.optDouble("lat", Double.NaN)
                val longitude = stop.optDouble("lon", Double.NaN)
                if (!latitude.isFinite() || !longitude.isFinite()) return@mapNotNull null
                PmpmlMapStop(stop.optString("id"), stop.optString("name"), PmpmlMapPoint(latitude, longitude))
            }
            PmpmlMapRoute(
                routeId = item.optString("routeId"),
                routeNumber = item.optString("routeNumber"),
                direction = item.optString("direction"),
                title = item.optString("title"),
                path = path,
                stops = stops,
            )
        }.also { if (it.size != 4) throw IOException("Bundled bus route map is incomplete") }
    }

    /** Loads just the four user-selected route variants; full-network route data is not downloaded. */
    fun loadRoutes(): List<PmpmlMapRoute> = routeSpecs.map { spec ->
        val response = getJson("$CHARTR_BASE/transit_route_details?route=${spec.chartrName}", chartr = true)
        val routes = response.optJSONArray("transit_route")
            ?: throw IOException("Chartr returned no route details for ${spec.chartrName}")
        val route = (0 until routes.length()).asSequence()
            .map { routes.optJSONObject(it) }
            .filterNotNull()
            .firstOrNull { it.optString("id") == spec.routeId }
            ?: throw IOException("Chartr did not return the expected ${spec.chartrName} route")

        val path = decodePolyline(route.optString("polyline"))
        if (path.size < 2) throw IOException("Chartr route geometry is incomplete for ${spec.chartrName}")
        val stopArray = route.optJSONArray("stops")
        val stops = if (stopArray == null) emptyList() else (0 until stopArray.length()).mapNotNull { index ->
            val stop = stopArray.optJSONObject(index) ?: return@mapNotNull null
            val lat = stop.optDouble("lat", Double.NaN)
            val lon = stop.optDouble("lon", Double.NaN)
            if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return@mapNotNull null
            PmpmlMapStop(stop.optString("stop_id"), stop.optString("name"), PmpmlMapPoint(lat, lon))
        }
        PmpmlMapRoute(
            routeId = spec.routeId,
            routeNumber = spec.number,
            direction = if (spec.chartrName.endsWith("DOWN")) "Down" else "Up",
            title = route.optString("long_name", spec.chartrName),
            path = path,
            stops = stops,
        )
    }

    /** Returns GPS fixes from GTFS-Realtime, including timestamps so the UI can mark stale buses. */
    fun loadLiveSnapshot(): PmpmlLiveSnapshot {
        val response = getJson("$RECLAIM_BASE/vehicle_positions.json", chartr = false)
        val entities = response.optJSONArray("entity") ?: return PmpmlLiveSnapshot(emptyList(), false)
        val tripUpdates = runCatching { getJson("$RECLAIM_BASE/trip_updates.json", chartr = false) }.getOrNull()
        val arrivalByTripAndStop = HashMap<String, HashMap<String, Long>>()
        tripUpdates?.optJSONArray("entity")?.let { tripEntities ->
            for (index in 0 until tripEntities.length()) {
                val tripUpdate = tripEntities.optJSONObject(index)?.optJSONObject("tripUpdate") ?: continue
                val tripId = tripUpdate.optJSONObject("trip")?.optString("tripId").orEmpty()
                if (tripId.isBlank()) continue
                val stopUpdates = tripUpdate.optJSONArray("stopTimeUpdate") ?: continue
                for (stopIndex in 0 until stopUpdates.length()) {
                    val stopUpdate = stopUpdates.optJSONObject(stopIndex) ?: continue
                    val stopId = stopUpdate.optString("stopId")
                    val arrival = stopUpdate.optJSONObject("arrival")?.optString("time")?.toLongOrNull()
                        ?: stopUpdate.optJSONObject("departure")?.optString("time")?.toLongOrNull()
                    if (stopId.isNotBlank() && arrival != null) {
                        arrivalByTripAndStop.getOrPut(tripId, ::HashMap)[stopId] = arrival
                    }
                }
            }
        }
        val byRouteId = routeSpecs.associateBy(RouteSpec::routeId)
        val buses = buildList {
            for (index in 0 until entities.length()) {
                val entity = entities.optJSONObject(index) ?: continue
                val vehicle = entity.optJSONObject("vehicle") ?: continue
                val trip = vehicle.optJSONObject("trip") ?: continue
                val routeId = trip.optString("routeId")
                val spec = byRouteId[routeId] ?: continue
                val position = vehicle.optJSONObject("position") ?: continue
                val latitude = position.optDouble("latitude", Double.NaN)
                val longitude = position.optDouble("longitude", Double.NaN)
                if (!latitude.isFinite() || !longitude.isFinite() || latitude !in -90.0..90.0 || longitude !in -180.0..180.0) continue
                val timestamp = vehicle.optString("timestamp").toLongOrNull() ?: continue
                val bearing = position.optDouble("bearing", Double.NaN).takeIf(Double::isFinite)?.toFloat()
                val tripId = trip.optString("tripId")
                val stopId = vehicle.optString("stopId").takeIf(String::isNotBlank)
                add(
                    PmpmlLiveBus(
                        entityKey = entity.optString("id", "$routeId-$timestamp-$index"),
                        routeId = routeId,
                        routeNumber = spec.number,
                        latitude = latitude,
                        longitude = longitude,
                        bearingDegrees = bearing,
                        fixEpochSeconds = timestamp,
                        nextStopId = stopId,
                        nextStopArrivalEpochSeconds = if (tripId.isNotBlank() && stopId != null) arrivalByTripAndStop[tripId]?.get(stopId) else null,
                        currentStatus = vehicle.optString("currentStatus").takeIf(String::isNotBlank),
                    ),
                )
            }
        }
        return PmpmlLiveSnapshot(buses, tripUpdates != null)
    }

    private fun getJson(url: String, chartr: Boolean): JSONObject {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            useCaches = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Accept-Encoding", "gzip")
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("User-Agent", "Nimbule Android transit map")
            if (chartr) setRequestProperty("x-api-key", CHARTR_API_KEY)
        }
        try {
            val code = connection.responseCode
            val rawStream = if (code in 200..299) connection.inputStream else connection.errorStream
                ?: throw IOException("Transit service returned HTTP $code")
            val stream = if (connection.contentEncoding.equals("gzip", ignoreCase = true)) {
                GZIPInputStream(rawStream)
            } else rawStream
            val bytes = stream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > MAX_RESPONSE_BYTES) throw IOException("Transit response exceeded the size limit")
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            if (code !in 200..299) throw IOException("Transit service returned HTTP $code")
            return JSONObject(bytes.toString(Charsets.UTF_8))
        } finally {
            connection.disconnect()
        }
    }

    internal fun decodePolyline(encoded: String): List<PmpmlMapPoint> {
        if (encoded.isEmpty()) return emptyList()
        val result = ArrayList<PmpmlMapPoint>(encoded.length / 4)
        var index = 0
        var latitude = 0
        var longitude = 0
        while (index < encoded.length) {
            var shift = 0
            var value = 0
            var chunk: Int
            do {
                if (index >= encoded.length || shift > 30) return emptyList()
                chunk = encoded[index++].code - 63
                if (chunk !in 0..63) return emptyList()
                value = value or ((chunk and 0x1f) shl shift)
                shift += 5
            } while (chunk >= 0x20)
            latitude += if (value and 1 != 0) (value shr 1).inv() else value shr 1

            shift = 0
            value = 0
            do {
                if (index >= encoded.length || shift > 30) return emptyList()
                chunk = encoded[index++].code - 63
                if (chunk !in 0..63) return emptyList()
                value = value or ((chunk and 0x1f) shl shift)
                shift += 5
            } while (chunk >= 0x20)
            longitude += if (value and 1 != 0) (value shr 1).inv() else value shr 1
            result += PmpmlMapPoint(latitude / 100_000.0, longitude / 100_000.0)
        }
        return result
    }

    private data class RouteSpec(val number: String, val routeId: String, val chartrName: String)
}

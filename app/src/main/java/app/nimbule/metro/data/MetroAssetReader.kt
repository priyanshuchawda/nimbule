package app.nimbule.metro.data

import android.content.Context
import app.nimbule.metro.engine.MetroCalendar
import app.nimbule.metro.engine.MetroException
import app.nimbule.metro.engine.MetroFrequency
import app.nimbule.metro.engine.MetroJourney
import app.nimbule.metro.engine.MetroStopTime
import java.time.DayOfWeek
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

data class MetroPoint(val latitude: Double, val longitude: Double)
data class MetroMapStation(val id: String, val name: String, val mapId: String)
data class MetroMapLine(
    val id: String,
    val name: String,
    val shortName: String,
    val color: Int,
    val stations: List<MetroMapStation>,
    val trackSegments: List<List<MetroPoint>>,
)
data class MetroDataset(
    val lines: List<MetroMapLine>,
    val calendars: List<MetroCalendar>,
    val exceptions: List<MetroException>,
    val journeys: List<MetroJourney>,
    val feedVersion: String,
    val pinkTimetableChecked: String,
)

object MetroAssetReader {
    fun read(context: Context): MetroDataset {
        val root = context.assets.open("metro/metro-runtime.json").bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
        require(root.getInt("version") == 1) { "Unsupported Metro asset version" }
        val stops = root.getJSONArray("stops")
        val stopRows = List(stops.length()) { index -> stops.getJSONArray(index) }
        val routes = root.getJSONArray("routes")
        val routeRows = (0 until routes.length()).associate { index ->
            val row = routes.getJSONObject(index)
            row.getString("id") to (row.getString("line") to row.optString("name"))
        }
        val linesJson = root.getJSONArray("lines")
        val lines = List(linesJson.length()) { index ->
            val row = linesJson.getJSONObject(index)
            val stationJson = row.getJSONArray("stations")
            val stations = List(stationJson.length()) { stationIndex ->
                val station = stationJson.getJSONObject(stationIndex)
                MetroMapStation(station.getString("id"), station.getString("name"), station.getString("map_id"))
            }
            val segmentsJson = row.getJSONArray("segments")
            val segments = List(segmentsJson.length()) { segmentIndex ->
                val segment = segmentsJson.getJSONArray(segmentIndex)
                List(segment.length()) { pointIndex ->
                    val pair = segment.getJSONArray(pointIndex)
                    MetroPoint(pair.getDouble(0), pair.getDouble(1))
                }
            }
            MetroMapLine(row.getString("id"), row.getString("name"), row.getString("short"),
                android.graphics.Color.parseColor(row.getString("color")), stations, segments)
        }

        val calendarJson = root.getJSONArray("calendar")
        val calendars = List(calendarJson.length()) { index ->
            val row = calendarJson.getJSONObject(index)
            val weekdayNames = row.getJSONArray("weekdays").strings()
            MetroCalendar(row.getString("id"), weekdayNames.mapNotNull { name ->
                when (name) {
                    "monday" -> DayOfWeek.MONDAY
                    "tuesday" -> DayOfWeek.TUESDAY
                    "wednesday" -> DayOfWeek.WEDNESDAY
                    "thursday" -> DayOfWeek.THURSDAY
                    "friday" -> DayOfWeek.FRIDAY
                    "saturday" -> DayOfWeek.SATURDAY
                    "sunday" -> DayOfWeek.SUNDAY
                    else -> null
                }
            }.toSet(), LocalDate.parse(row.getString("start")), LocalDate.parse(row.getString("end")))
        }
        val exceptionJson = root.getJSONArray("exceptions")
        val exceptions = List(exceptionJson.length()) { index ->
            val row = exceptionJson.getJSONObject(index)
            MetroException(row.getString("service"), LocalDate.parse(row.getString("date")), row.getInt("type"))
        }
        val journeyJson = root.getJSONArray("journeys")
        val journeys = List(journeyJson.length()) { index ->
            val row = journeyJson.getJSONArray(index)
            val tripId = row.getString(0)
            val routeId = row.getString(1)
            val serviceId = row.getString(2)
            val line = routeRows[routeId]?.first ?: error("Unknown route $routeId in Metro asset")
            val stopRowsJson = row.getJSONArray(5)
            val journeyStops = List(stopRowsJson.length()) { stopIndex ->
                val stopTime = stopRowsJson.getJSONArray(stopIndex)
                val stopIndexInCatalog = stopTime.getInt(0)
                val stop = stopRows[stopIndexInCatalog]
                MetroStopTime(stop.getString(0), stop.getString(1), stopTime.getInt(1), stopTime.getInt(2),
                    stop.getDouble(2), stop.getDouble(3))
            }
            val frequenciesJson = row.getJSONArray(6)
            val frequencies = List(frequenciesJson.length()) { frequencyIndex ->
                val frequency = frequenciesJson.getJSONArray(frequencyIndex)
                MetroFrequency(frequency.getInt(0), frequency.getInt(1), frequency.getInt(2), frequency.getInt(3) == 1)
            }
            val lineName = lines.first { it.id == line }.name
            MetroJourney(routeId, lineName, row.optString(4).ifBlank { row.optString(3) }, serviceId, tripId,
                journeyStops, frequencies)
        }
        return MetroDataset(lines, calendars, exceptions, journeys, root.optString("feed_version"),
            root.optString("pink_timetable_checked"))
    }

    private fun JSONArray.strings(): List<String> = List(length()) { getString(it) }
}

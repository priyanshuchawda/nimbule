package app.nimbule.data

/**
 * Parsed Open-Meteo current weather. Pure data — no Android types.
 */
data class WeatherSnapshot(
    val temperatureC: Double,
    val weatherCode: Int,
    val fetchedAtEpochMs: Long,
)

data class WeatherForecastHour(
    val timeLabel: String,
    val temperatureC: Double,
    val weatherCode: Int,
    val precipitationProbability: Int?,
    val timeEpochMs: Long = 0L,
)

object WeatherFormatter {
    fun tempLabel(temperatureC: Double): String {
        val rounded = kotlin.math.round(temperatureC).toInt()
        return "$rounded°"
    }

    fun tempCLabel(temperatureC: Double): String {
        val rounded = kotlin.math.round(temperatureC).toInt()
        return "${rounded}°C"
    }

    /** WMO weather interpretation codes (Open-Meteo). */
    fun conditionLabel(weatherCode: Int): String = when (weatherCode) {
        0 -> "Clear"
        1, 2 -> "Mostly clear"
        3 -> "Cloudy"
        45, 48 -> "Fog"
        51, 53, 55 -> "Drizzle"
        61, 63, 65 -> "Rain"
        66, 67 -> "Freezing rain"
        71, 73, 75, 77 -> "Snow"
        80, 81, 82 -> "Showers"
        85, 86 -> "Snow showers"
        95 -> "Thunderstorm"
        96, 99 -> "Storm + hail"
        else -> "Weather"
    }

    fun subtitle(snapshot: WeatherSnapshot): String =
        "${conditionLabel(snapshot.weatherCode)} · ${tempLabel(snapshot.temperatureC)}"
}

data class WeatherContext(
    val current: WeatherSnapshot,
    val hours: List<WeatherForecastHour>,
)

object WeatherIntelligence {
    /** Select one useful near-term card; ordinary hourly changes stay out of the widget. */
    fun important(hours: List<WeatherForecastHour>, nowEpochMs: Long): WeatherForecastHour? = hours
        .asSequence()
        .filter { it.timeEpochMs == 0L || it.timeEpochMs in nowEpochMs..(nowEpochMs + 6L * 60 * 60_000L) }
        .take(12)
        .filter { hour ->
            hour.weatherCode in 95..99 ||
                (hour.precipitationProbability ?: 0) >= 60 ||
                hour.temperatureC >= 35.0 || hour.weatherCode in 45..48
        }
        .sortedWith(compareByDescending<WeatherForecastHour> { urgency(it) }.thenBy { it.timeEpochMs })
        .firstOrNull()

    private fun urgency(hour: WeatherForecastHour): Int = when {
        hour.weatherCode in 95..99 -> 5
        (hour.precipitationProbability ?: 0) >= 80 -> 4
        (hour.precipitationProbability ?: 0) >= 60 -> 3
        hour.temperatureC >= 38.0 -> 2
        else -> 1
    }

    fun title(hour: WeatherForecastHour): String = when {
        hour.weatherCode in 95..99 -> "Thunderstorms possible"
        (hour.precipitationProbability ?: 0) >= 60 -> "Rain expected at ${hour.timeLabel}"
        hour.weatherCode in 45..48 -> "Foggy conditions expected"
        hour.temperatureC >= 35.0 -> "Hot afternoon ahead"
        else -> WeatherFormatter.conditionLabel(hour.weatherCode)
    }

    fun subtitle(hour: WeatherForecastHour): String = when {
        hour.weatherCode in 95..99 -> "Forecast around ${hour.timeLabel}"
        (hour.precipitationProbability ?: 0) >= 60 -> "${hour.precipitationProbability ?: 0}% chance · ${WeatherFormatter.tempLabel(hour.temperatureC)}"
        hour.weatherCode in 45..48 -> "Reduced visibility possible · ${hour.timeLabel}"
        else -> "Expected ${WeatherFormatter.tempLabel(hour.temperatureC)} around ${hour.timeLabel}"
    }
}

/**
 * Minimal Open-Meteo JSON parser (no Android / org.json dependency).
 * Expects: {"current":{"temperature_2m":28.4,"weather_code":3},...}
 */
object OpenMeteoParser {
    fun parseCurrent(json: String, fetchedAtEpochMs: Long): WeatherSnapshot? {
        val current = objectField(json, "current") ?: return null
        val temp = numberField(current, "temperature_2m") ?: return null
        val code = numberField(current, "weather_code")?.toInt() ?: return null
        return WeatherSnapshot(
            temperatureC = temp,
            weatherCode = code,
            fetchedAtEpochMs = fetchedAtEpochMs,
        )
    }

    fun parseHourlyForecast(json: String, nowEpochMs: Long, limit: Int = 6): List<WeatherForecastHour> {
        return runCatching {
            val root = org.json.JSONObject(json)
            val hourly = root.getJSONObject("hourly")
            val times = hourly.getJSONArray("time")
            val temps = hourly.getJSONArray("temperature_2m")
            val codes = hourly.getJSONArray("weather_code")
            val rain = hourly.optJSONArray("precipitation_probability")
            val zone = runCatching { java.time.ZoneId.of(root.optString("timezone", "UTC")) }
                .getOrDefault(java.time.ZoneId.of("UTC"))
            val currentHour = java.time.Instant.ofEpochMilli(nowEpochMs)
                .atZone(zone).toLocalDateTime().withMinute(0).withSecond(0).withNano(0)
            val formatter = java.time.format.DateTimeFormatter.ofPattern("HH:mm", java.util.Locale.getDefault())
            buildList {
                for (index in 0 until times.length()) {
                    val time = runCatching {
                        java.time.LocalDateTime.parse(times.getString(index))
                    }.getOrNull() ?: continue
                    if (time.isBefore(currentHour)) continue
                    val temperature = temps.optDouble(index, Double.NaN)
                    val code = codes.optInt(index, -1)
                    if (!temperature.isFinite() || code < 0) continue
                    val probability = rain?.takeIf { index < it.length() && !it.isNull(index) }
                        ?.optInt(index)?.coerceIn(0, 100)
                    val epoch = time.atZone(zone).toInstant().toEpochMilli()
                    add(WeatherForecastHour(time.format(formatter), temperature, code, probability, epoch))
                    if (size >= limit.coerceAtLeast(1)) break
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun objectField(json: String, key: String): String? {
        val keyIdx = json.indexOf("\"$key\"")
        if (keyIdx < 0) return null
        val brace = json.indexOf('{', keyIdx)
        if (brace < 0) return null
        var depth = 0
        for (i in brace until json.length) {
            when (json[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return json.substring(brace, i + 1)
                }
            }
        }
        return null
    }

    private fun numberField(json: String, key: String): Double? {
        val regex = Regex("\"$key\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)")
        val match = regex.find(json) ?: return null
        return match.groupValues[1].toDoubleOrNull()
    }
}

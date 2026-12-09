package app.nimbule.data

import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * Fetches current weather from Open-Meteo (no API key).
 */
class OpenMeteoClient(
    private val connectTimeoutMs: Int = 12_000,
    private val readTimeoutMs: Int = 12_000,
) {
    private val maxResponseBytes = 64 * 1024
    fun fetchCurrent(latitude: Double, longitude: Double, nowEpochMs: Long): WeatherSnapshot {
        val url = URL(
            "https://api.open-meteo.com/v1/forecast" +
                "?latitude=$latitude" +
                "&longitude=$longitude" +
                "&current=temperature_2m,weather_code" +
                "&timezone=auto",
        )
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = connection.responseCode
            val stream = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?: error("Open-Meteo returned HTTP $code without a response body")
            val body = stream.use { input ->
                val bytes = input.readNBytes(maxResponseBytes + 1)
                require(bytes.size <= maxResponseBytes) { "Open-Meteo response exceeds size limit" }
                String(bytes, StandardCharsets.UTF_8)
            }
            if (code !in 200..299) {
                error("Open-Meteo HTTP $code: ${body.take(200)}")
            }
            return OpenMeteoParser.parseCurrent(body, nowEpochMs)
                ?: error("Failed to parse Open-Meteo response")
        } finally {
            connection.disconnect()
        }
    }

    /** One existing weather refresh fetches current conditions and the short forecast together. */
    fun fetchContext(latitude: Double, longitude: Double, nowEpochMs: Long): WeatherContext {
        val url = URL(
            "https://api.open-meteo.com/v1/forecast" +
                "?latitude=$latitude&longitude=$longitude" +
                "&current=temperature_2m,weather_code" +
                "&hourly=temperature_2m,weather_code,precipitation_probability" +
                "&forecast_days=2&timezone=auto",
        )
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = connection.responseCode
            val stream = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?: error("Open-Meteo returned HTTP $code without a response body")
            val body = stream.use { input ->
                val bytes = input.readNBytes(maxResponseBytes + 1)
                require(bytes.size <= maxResponseBytes) { "Open-Meteo response exceeds size limit" }
                String(bytes, StandardCharsets.UTF_8)
            }
            if (code !in 200..299) error("Open-Meteo HTTP $code: ${body.take(200)}")
            val current = OpenMeteoParser.parseCurrent(body, nowEpochMs)
                ?: error("Failed to parse Open-Meteo current conditions")
            return WeatherContext(current, OpenMeteoParser.parseHourlyForecast(body, nowEpochMs, limit = 48))
        } finally {
            connection.disconnect()
        }
    }

    /** On-demand short forecast for the weather details screen; never polled in the background. */
    fun fetchHourlyForecast(latitude: Double, longitude: Double, nowEpochMs: Long): List<WeatherForecastHour> {
        val url = URL(
            "https://api.open-meteo.com/v1/forecast" +
                "?latitude=$latitude" +
                "&longitude=$longitude" +
                "&hourly=temperature_2m,weather_code,precipitation_probability" +
                "&forecast_days=2" +
                "&timezone=auto",
        )
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = connection.responseCode
            val stream = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?: error("Open-Meteo returned HTTP $code without a response body")
            val body = stream.use { input ->
                val bytes = input.readNBytes(maxResponseBytes + 1)
                require(bytes.size <= maxResponseBytes) { "Open-Meteo response exceeds size limit" }
                String(bytes, StandardCharsets.UTF_8)
            }
            if (code !in 200..299) error("Open-Meteo HTTP $code: ${body.take(200)}")
            return OpenMeteoParser.parseHourlyForecast(body, nowEpochMs)
        } finally {
            connection.disconnect()
        }
    }
}

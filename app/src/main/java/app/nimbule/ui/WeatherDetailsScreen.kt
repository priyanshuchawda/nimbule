package app.nimbule.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.nimbule.data.LocationResolver
import app.nimbule.data.OpenMeteoClient
import app.nimbule.data.WeatherForecastHour
import app.nimbule.data.WeatherFormatter
import app.nimbule.data.WeatherRepository
import app.nimbule.data.WeatherSnapshot
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun WeatherDetailsContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf<WeatherSnapshot?>(null) }
    var forecast by remember { mutableStateOf<List<WeatherForecastHour>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun refresh(forceNetwork: Boolean = true) {
        scope.launch {
            loading = true
            error = null
            val outcome = runCatching {
                withContext(Dispatchers.IO) {
                    val repo = WeatherRepository(context)
                    val saved = repo.latest()
                    val cached = repo.latestForecast()
                    val fresh = saved != null && System.currentTimeMillis() - saved.fetchedAtEpochMs < 6L * 60 * 60_000L
                    if (!forceNetwork && fresh && cached.isNotEmpty()) Triple(saved, cached, false)
                    else {
                        val (lat, lon) = repo.coordsOrNull() ?: (LocationResolver.FALLBACK_LAT to LocationResolver.FALLBACK_LON)
                        val hours = OpenMeteoClient().fetchHourlyForecast(lat, lon, System.currentTimeMillis())
                        repo.saveForecast(hours)
                        Triple(saved, hours, true)
                    }
                }
            }
            outcome.onSuccess { (snapshot, hours, _) ->
                current = snapshot
                forecast = hours
                if (hours.isEmpty()) error = "Forecast is not available right now. Try again when connected."
            }.onFailure { error = "Forecast unavailable. Check your connection and try again." }
            loading = false
        }
    }
    LaunchedEffect(Unit) { refresh(forceNetwork = false) }

    Scaffold { insets ->
        Column(
            modifier = Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Weather", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text("Current conditions and the next hours", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(current?.let { WeatherFormatter.conditionLabel(it.weatherCode) } ?: "Current weather", style = MaterialTheme.typography.titleMedium)
                    Text(current?.let { WeatherFormatter.tempCLabel(it.temperatureC) } ?: "—°C", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
                    current?.let {
                        Text("Updated ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it.fetchedAtEpochMs))}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Text("Hourly forecast", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            forecast.forEach { hour -> ForecastRow(hour) }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = ::refresh, enabled = !loading) { Text(if (loading) "Loading…" else "Refresh forecast") }
                OutlinedButton(onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://open-meteo.com")))
                }) { Text("Weather source") }
            }
            Text("Forecast is cached from Nimbule’s shared weather refresh; refresh manually when you need newer data.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ForecastRow(hour: WeatherForecastHour) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(hour.timeLabel, fontWeight = FontWeight.Medium)
                Text(WeatherFormatter.conditionLabel(hour.weatherCode), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                Text(WeatherFormatter.tempLabel(hour.temperatureC), fontWeight = FontWeight.SemiBold)
                hour.precipitationProbability?.let { Text("Rain $it%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}

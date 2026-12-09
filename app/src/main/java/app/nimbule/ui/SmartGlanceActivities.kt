package app.nimbule.ui

import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.updateAll
import app.nimbule.data.BusPlace
import app.nimbule.data.BusPlaceStore
import app.nimbule.data.GlancePage
import app.nimbule.data.SmartGlanceState
import app.nimbule.data.SmartGlancePalette
import app.nimbule.widgets.NowWidget
import app.nimbule.widgets.loadAtAGlance
import app.nimbule.widgets.loadAtAGlancePages
import java.util.Calendar
import kotlinx.coroutines.launch

class GlanceControlsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NimbuleTheme(AppAppearanceMode.read(this)) {
                GlanceControlsScreen(
                    onCustomize = { startActivity(Intent(this, SmartGlanceSettingsActivity::class.java)) },
                )
            }
        }
    }
}

@Composable
private fun GlanceControlsScreen(onCustomize: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cards by remember { mutableStateOf(emptyList<app.nimbule.widgets.AtAGlanceModel>()) }
    var current by remember { mutableStateOf<app.nimbule.widgets.AtAGlanceModel?>(null) }
    var paused by remember { mutableStateOf(SmartGlanceState.notificationsPaused(context)) }
    var status by remember { mutableStateOf<String?>(null) }

    suspend fun reload() {
        val loaded = loadAtAGlancePages(context)
        cards = loaded
        val selectedId = SmartGlanceState.currentPage(
            context,
            loaded.map { it.asPage() },
            System.currentTimeMillis(),
        ).id
        current = loaded.firstOrNull { it.pageId == selectedId } ?: loaded.firstOrNull()
        paused = SmartGlanceState.notificationsPaused(context)
    }
    LaunchedEffect(Unit) { reload() }

    fun updateWidget(after: suspend () -> Unit) {
        scope.launch {
            after()
            NowWidget().updateAll(context)
            reload()
        }
    }

    Scaffold { insets ->
        Column(
            modifier = Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Smart Glance", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text("Choose what the capsule shows. It stays put until you change it or its event expires.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            current?.let { card ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("CURRENT CARD", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(card.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(card.timeLine, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(if (SmartGlanceState.isPinned(context, card.asPage())) "Pinned" else "Automatic priority", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    updateWidget {
                        val models = loadAtAGlancePages(context)
                        val pages = models.map { it.asPage() }
                        SmartGlanceState.next(context, pages, System.currentTimeMillis())
                    }
                }) { Text("Next card") }
                OutlinedButton(onClick = {
                    current?.let { model -> updateWidget { SmartGlanceState.togglePinned(context, model.asPage()) } }
                }) { Text(if (current?.let { SmartGlanceState.isPinned(context, it.asPage()) } == true) "Unpin" else "Pin") }
            }
            OutlinedButton(
                enabled = current != null && current?.kind != app.nimbule.data.GlancePageKind.GREETING,
                onClick = { current?.let { model -> updateWidget { SmartGlanceState.dismiss(context, model.asPage()) } } },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Dismiss this card") }
            PreferenceRow("Pause WhatsApp cards", paused, onChecked = { checked ->
                updateWidget { SmartGlanceState.setNotificationsPaused(context, checked) }
            }, supporting = "This only hides WhatsApp in Smart Glance; Android notifications stay on.")
            Button(
                onClick = {
                    updateWidget {
                        val now = System.currentTimeMillis()
                        val enabled = SmartGlanceState.toggleManualCommute(context, now)
                        if (enabled) {
                            loadAtAGlancePages(context)
                                .firstOrNull { it.kind == app.nimbule.data.GlancePageKind.COMMUTE }
                                ?.let { SmartGlanceState.select(context, it.pageId) }
                        }
                    }
                    status = "Commute mode updated."
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    if (SmartGlanceState.manualCommuteActive(context, System.currentTimeMillis())) {
                        "End manual commute"
                    } else {
                        "Start commute now"
                    },
                )
            }
            OutlinedButton(onClick = {
                app.nimbule.workers.CalendarRefreshWorker.enqueue(context)
                app.nimbule.workers.WeatherRefreshWorker.enqueue(context)
                updateWidget { }
                status = "Refresh requested. It will run when Android allows it."
            }, modifier = Modifier.fillMaxWidth()) { Text("Refresh information") }
            Text("Available cards", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            cards.forEach { card ->
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(card.title, fontWeight = FontWeight.Medium)
                            Text(card.timeLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = {
                            updateWidget { SmartGlanceState.select(context, card.pageId) }
                        }) { Text("Show") }
                    }
                }
            }
            OutlinedButton(onClick = onCustomize, modifier = Modifier.fillMaxWidth()) { Text("Customize Smart Glance") }
            status?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        }
    }
}

class SmartGlanceSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NimbuleTheme(AppAppearanceMode.read(this)) { SmartGlanceSettingsScreen() }
        }
    }
}

@Composable
private fun SmartGlanceSettingsScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current = remember { Calendar.getInstance() }
    var calendarEnabled by rememberSaveable { mutableStateOf(SmartGlanceState.calendarCardsEnabled(context)) }
    var whatsappEnabled by rememberSaveable { mutableStateOf(SmartGlanceState.whatsappCardsEnabled(context)) }
    var missedCallsEnabled by rememberSaveable { mutableStateOf(SmartGlanceState.missedCallCardsEnabled(context)) }
    var commuteEnabled by rememberSaveable { mutableStateOf(SmartGlanceState.commuteEnabled(context)) }
    var busEnabled by rememberSaveable { mutableStateOf(SmartGlanceState.busCommuteEnabled(context)) }
    var metroEnabled by rememberSaveable { mutableStateOf(SmartGlanceState.metroCommuteEnabled(context)) }
    var start by rememberSaveable { mutableStateOf(SmartGlanceState.commuteStart(context)) }
    var end by rememberSaveable { mutableStateOf(SmartGlanceState.commuteEnd(context)) }
    var daysMask by rememberSaveable { mutableIntStateOf(SmartGlanceState.commuteDays(context)) }
    var place by rememberSaveable { mutableStateOf(BusPlaceStore.get(context)) }
    var palette by rememberSaveable { mutableStateOf(SmartGlanceState.palette(context)) }
    var saved by rememberSaveable { mutableStateOf(false) }
    val weekdayEntries = listOf(
        Calendar.MONDAY to "Mon", Calendar.TUESDAY to "Tue", Calendar.WEDNESDAY to "Wed",
        Calendar.THURSDAY to "Thu", Calendar.FRIDAY to "Fri", Calendar.SATURDAY to "Sat", Calendar.SUNDAY to "Sun",
    )

    fun save() {
        SmartGlanceState.setCalendarCardsEnabled(context, calendarEnabled)
        SmartGlanceState.setWhatsappCardsEnabled(context, whatsappEnabled)
        SmartGlanceState.setMissedCallCardsEnabled(context, missedCallsEnabled)
        SmartGlanceState.setCommuteEnabled(context, commuteEnabled)
        SmartGlanceState.setBusCommuteEnabled(context, busEnabled)
        SmartGlanceState.setMetroCommuteEnabled(context, metroEnabled)
        if (start != null && end != null) SmartGlanceState.setCommuteWindow(context, start!!, end!!, daysMask)
        BusPlaceStore.set(context, place)
        saved = true
        scope.launch { NowWidget().updateAll(context) }
    }

    Scaffold { insets ->
        Column(
            modifier = Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Customize Smart Glance", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text("The widget uses synced calendar data, notification events, cached weather, and local transit schedules.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Greeting color", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("Context cards use gentle matching colors. At night, the capsule switches to dark graphite.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            SmartGlancePalette.entries.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { option ->
                        FilterChip(
                            modifier = Modifier.weight(1f),
                            selected = palette == option,
                            onClick = {
                                palette = option
                                SmartGlanceState.setPalette(context, option)
                                scope.launch { NowWidget().updateAll(context) }
                            },
                            label = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("●", color = Color(option.background))
                                    Text(option.label, maxLines = 1)
                                }
                            },
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            PreferenceRow("Calendar cards", calendarEnabled, { calendarEnabled = it })
            PreferenceRow("WhatsApp cards", whatsappEnabled, { whatsappEnabled = it }, "Only the preview already available from notification access is used.")
            PreferenceRow("Missed call cards", missedCallsEnabled, { missedCallsEnabled = it }, "Uses visible missed-call notifications. No call-log access is needed.")
            Text("Commute profile", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            PreferenceRow("Show commute in its time window", commuteEnabled, { commuteEnabled = it })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = start != null, onClick = {
                    val initial = start ?: (current.get(Calendar.HOUR_OF_DAY) * 60 + current.get(Calendar.MINUTE))
                    TimePickerDialog(context, { _, h, m -> start = h * 60 + m; saved = false }, initial / 60, initial % 60, true).show()
                }, label = { Text("Start ${start?.let(::formatMinute) ?: "not set"}") })
                FilterChip(selected = end != null, onClick = {
                    val initial = end ?: (current.get(Calendar.HOUR_OF_DAY) * 60 + current.get(Calendar.MINUTE))
                    TimePickerDialog(context, { _, h, m -> end = h * 60 + m; saved = false }, initial / 60, initial % 60, true).show()
                }, label = { Text("End ${end?.let(::formatMinute) ?: "not set"}") })
            }
            Text("Days", style = MaterialTheme.typography.labelLarge)
            weekdayEntries.chunked(4).forEach { group ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    group.forEach { (day, label) ->
                        val selected = daysMask and (1 shl day) != 0
                        FilterChip(selected = selected, onClick = {
                            daysMask = if (selected) daysMask and (1 shl day).inv() else daysMask or (1 shl day)
                            saved = false
                        }, label = { Text(label) })
                    }
                }
            }
            PreferenceRow("Bus departures", busEnabled, { busEnabled = it })
            PreferenceRow("Metro departures", metroEnabled, { metroEnabled = it })
            OutlinedButton(onClick = {
                place = place.next()
                BusPlaceStore.set(context, place)
                saved = false
            }, modifier = Modifier.fillMaxWidth()) { Text("Departure stop: ${place.stopName} · Change") }
            Text("Scheduled departures are calculated offline. Live tracking remains on the separate Bus and Metro screens; Smart Glance will not start background GPS or polling.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Button(onClick = ::save, modifier = Modifier.fillMaxWidth()) { Text("Save") }
            if (saved) Text("Saved", color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun PreferenceRow(title: String, checked: Boolean, onChecked: (Boolean) -> Unit, supporting: String? = null) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), fontWeight = FontWeight.Medium)
                Switch(checked = checked, onCheckedChange = onChecked)
            }
            if (supporting != null) Text(supporting, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun app.nimbule.widgets.AtAGlanceModel.asPage() = GlancePage(
    kind = kind,
    title = title,
    subtitle = timeLine,
    priority = priority,
    id = pageId,
)

private fun formatMinute(value: Int): String = "%02d:%02d".format(value / 60, value % 60)

class WeatherDetailsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NimbuleTheme(AppAppearanceMode.read(this)) { WeatherDetailsContent() } }
    }
}

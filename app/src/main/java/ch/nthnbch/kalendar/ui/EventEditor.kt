package ch.nthnbch.kalendar.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import ch.nthnbch.kalendar.R
import ch.nthnbch.kalendar.data.Snapshot
import ch.nthnbch.kalendar.ical.EventDraft
import ch.nthnbch.kalendar.ical.EventResource
import ch.nthnbch.kalendar.ical.QuickAdd
import ch.nthnbch.kalendar.ical.QuickEvent
import ch.nthnbch.kalendar.ical.Scope
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

private val REPEATS = listOf(null to R.string.repeat_never, "FREQ=DAILY" to R.string.repeat_daily, "FREQ=WEEKLY" to R.string.repeat_weekly, "FREQ=MONTHLY" to R.string.repeat_monthly, "FREQ=YEARLY" to R.string.repeat_yearly)

/** Hour at which a day begins: where a new event starts unless it is created for the rest of today. */
private const val DAY_START_HOUR = 6
private val DEFAULT_DURATION: Duration = Duration.ofHours(1)
/** Minutes before the start. */
private const val DEFAULT_REMINDER = 60
private val REMINDERS = listOf(0, 5, 10, 15, 30, 60, 120, 1440, 2880, 10080)

/**
 * Full-screen form. [onSave] returns an error message, or null once the event is stored (the caller then closes the editor).
 * A recurring event is always edited as a whole series, from its first occurrence.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventEditor(
    snapshot: Snapshot,
    request: EditorRequest,
    myEmail: String?,
    onClose: () -> Unit,
    onSave: suspend (calendarUrl: String, draft: EventDraft, resource: EventResource?) -> String?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("editor", android.content.Context.MODE_PRIVATE) }
    val resource = remember { request.occurrence?.let { snapshot.resource(it.href) } }
    val scopeNow = request.scope
    val master = remember { resource?.events?.firstOrNull { it.recurrenceKey == null } ?: request.occurrence?.event }
    val source = remember {
        val o = request.occurrence
        when {
            o == null || scopeNow == Scope.ALL || master == null -> master
            // An override carries its own fields; a plain occurrence borrows the series' and moves to its own date.
            o.event.recurrenceKey != null -> o.event
            else -> master.copy(start = o.originalStart, end = o.originalStart.plus(Duration.between(master.start, master.end)))
        }
    }
    val isOrganizer = remember { source?.organizerEmail == null || source.organizerEmail.equals(myEmail, ignoreCase = true) }
    val writable = remember(snapshot) { snapshot.calendars.filter { !it.readOnly } }
    val zone = remember { source?.zone ?: ZoneId.systemDefault() }

    val defaultStart = remember {
        // A day starts at 06:00. Today, a new event starts at the next full hour (but not before that).
        val hour = if (request.date == LocalDate.now()) (LocalTime.now().hour + 1).coerceIn(DAY_START_HOUR, 23) else DAY_START_HOUR
        request.date.atStartOfDay().plusHours(hour.toLong())
    }
    var title by remember { mutableStateOf(source?.summary.orEmpty()) }
    var location by remember { mutableStateOf(source?.location.orEmpty()) }
    var notes by remember { mutableStateOf(source?.description.orEmpty()) }
    var allDay by remember { mutableStateOf(source?.allDay ?: false) }
    var start by remember { mutableStateOf(source?.start ?: defaultStart) }
    // For all-day events the form shows the last day itself; the stored end is the day after.
    var end by remember { mutableStateOf(source?.let { if (it.allDay) it.end.minusDays(1) else it.end } ?: defaultStart.plus(DEFAULT_DURATION)) }
    var rrule by remember { mutableStateOf(if (scopeNow == Scope.THIS) null else source?.rrule ?: master?.rrule?.takeIf { scopeNow != Scope.ALL }) }
    var guests by remember { mutableStateOf(source?.attendees?.joinToString(", ") { it.email }.orEmpty()) }
    val knownGuests = remember { prefs.getString("guests", null)?.split('\n')?.filter { "@" in it }.orEmpty() }
    var alarms by remember { mutableStateOf(source?.alarms ?: listOf(DEFAULT_REMINDER)) }
    var calendarUrl by remember {
        mutableStateOf(
            resource?.calendarUrl
                ?: prefs.getString("calendar", null)?.takeIf { url -> writable.any { it.url == url } }
                ?: writable.firstOrNull()?.url.orEmpty(),
        )
    }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var quick by remember { mutableStateOf("") }
    val quickFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (request.quick && resource == null) quickFocus.requestFocus() }
    var picking by remember { mutableStateOf<String?>(null) }

    fun setStart(value: LocalDateTime) {
        // Moving the start keeps the length, so the end never ends up before the start.
        val length = Duration.between(start, end)
        start = value
        end = value.plus(if (length.isNegative) Duration.ZERO else length)
    }

    /** Fills the form from the sentence typed in the quick-add field. */
    fun applyQuick() {
        val q = QuickAdd.parse(quick, LocalDate.now())
        if (!q.understood && q.title.isBlank()) return
        if (q.title.isNotBlank()) title = q.title
        q.location?.let { location = it }
        var day = q.date ?: start.toLocalDate()
        if (q.allDay) {
            allDay = true
            start = day.atStartOfDay()
            end = start
        } else {
            allDay = false
            val time = q.start ?: start.toLocalTime()
            var from = day.atTime(time)
            // "at 9am" said at noon, with no date, means tomorrow.
            if (q.date == null && q.start != null && from.isBefore(LocalDateTime.now())) from = from.plusDays(1)
            start = from
            end = q.endFor(from, DEFAULT_DURATION)
        }
        quick = ""
    }

    fun submit() {
        if (busy || calendarUrl.isEmpty()) return
        busy = true
        error = null
        val draft = EventDraft(
            title = title.trim(), location = location, description = notes, allDay = allDay,
            start = if (allDay) start.toLocalDate().atStartOfDay() else start,
            end = when {
                allDay -> maxOf(end.toLocalDate(), start.toLocalDate()).plusDays(1).atStartOfDay()
                end.isBefore(start) -> start
                else -> end
            },
            zone = zone, rrule = rrule, alarms = alarms,
            guests = if (isOrganizer) guests.split(',', ';', '\n', ' ').map { it.trim() }.filter { "@" in it } else null,
        )
        scope.launch {
            // Remember invited addresses (most recent first) so they can be suggested next time.
            val remembered = (draft.guests.orEmpty() + knownGuests).distinctBy { it.lowercase() }.take(200)
            prefs.edit().putString("calendar", calendarUrl).putString("guests", remembered.joinToString("\n")).apply()
            error = onSave(calendarUrl, draft, resource)
            busy = false
        }
    }

    BackHandler(onBack = onClose)

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Filled.Close, stringResource(R.string.cancel)) } },
                title = { Text(stringResource(if (resource == null) R.string.new_event else R.string.edit_event)) },
                actions = {
                    if (busy) CircularProgressIndicator(Modifier.padding(end = 16.dp).size(22.dp), strokeWidth = 2.dp)
                    else TextButton(onClick = ::submit, enabled = calendarUrl.isNotEmpty()) { Text(stringResource(R.string.save), fontWeight = FontWeight.SemiBold) }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (resource == null) {
                val preview = remember(quick) { if (quick.isBlank()) null else QuickAdd.parse(quick, LocalDate.now()) }
                OutlinedTextField(
                    value = quick, onValueChange = { quick = it }, label = { Text(stringResource(R.string.quick_label)) },
                    placeholder = { Text(stringResource(R.string.quick_hint)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth().focusRequester(quickFocus), shape = RoundedCornerShape(16.dp),
                    supportingText = preview?.let { p ->
                        {
                            Text(
                                if (!p.understood) stringResource(R.string.quick_nothing) else quickSummary(context, p),
                                color = if (p.understood) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    trailingIcon = {
                        if (quick.isNotBlank()) TextButton(onClick = ::applyQuick) { Text(stringResource(R.string.quick_apply)) }
                    },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { applyQuick() }),
                )
            }
            OutlinedTextField(
                value = title, onValueChange = { title = it }, label = { Text(stringResource(R.string.field_title)) },
                singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                textStyle = MaterialTheme.typography.titleLarge,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            if (source?.isRecurring == true || scopeNow != Scope.ALL) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.secondaryContainer).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Filled.Refresh, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    Text(stringResource(when (scopeNow) {
                        Scope.THIS -> R.string.editing_this
                        Scope.FOLLOWING -> R.string.editing_following
                        Scope.ALL -> R.string.editing_series
                    }), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }

            FormCard {
                Line(stringResource(R.string.all_day), Icons.Filled.DateRange, onClick = { allDay = !allDay }) { Switch(checked = allDay, onCheckedChange = { allDay = it }) }
                DateTimeLine(stringResource(R.string.starts), start, allDay, onDate = { picking = "start-date" }, onTime = { picking = "start-time" })
                DateTimeLine(stringResource(R.string.ends), end, allDay, onDate = { picking = "end-date" }, onTime = { picking = "end-time" })
                if (zone != ZoneId.systemDefault() && !allDay) {
                    Text(
                        stringResource(R.string.in_zone, zone.id), Modifier.padding(start = 36.dp, bottom = 8.dp),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            FormCard {
                val calendar = snapshot.calendar(calendarUrl)
                Choice(
                    label = stringResource(R.string.field_calendar), icon = Icons.Filled.Menu,
                    value = calendar?.name ?: stringResource(R.string.no_calendars),
                    dot = calendar?.let { Color(it.color) },
                    options = if (scopeNow == Scope.ALL) writable.map { it.url to it.name } else emptyList(),
                    onPick = { calendarUrl = it },
                )
                if (scopeNow != Scope.THIS) {
                    val known = REPEATS.firstOrNull { it.first == rrule }
                    Choice(
                        label = stringResource(R.string.field_repeat), icon = Icons.Filled.Refresh,
                        value = stringResource(known?.second ?: R.string.repeat_custom),
                        options = REPEATS.map { (it.first ?: "") to stringResource(it.second) },
                        onPick = { rrule = it.ifEmpty { null } },
                    )
                }
                Choice(
                    label = stringResource(R.string.field_reminder), icon = Icons.Filled.Notifications,
                    value = if (alarms.isEmpty()) stringResource(R.string.reminder_none) else alarms.joinToString(", ") { reminderLabel(context, it) },
                    options = listOf("" to stringResource(R.string.reminder_none)) + REMINDERS.map { it.toString() to reminderLabel(context, it) },
                    onPick = { alarms = it.toIntOrNull()?.let(::listOf).orEmpty() },
                )
            }

            FormCard(Modifier.padding(top = 0.dp)) {
                Spacer(Modifier.size(8.dp))
                FormField(
                    value = location, onValueChange = { location = it }, label = stringResource(R.string.field_where), icon = Icons.Filled.Place,
                    singleLine = true,
                )
                if (isOrganizer && scopeNow != Scope.THIS) {
                    FormField(
                        value = guests, onValueChange = { guests = it }, label = stringResource(R.string.field_guests), icon = Icons.Filled.Person,
                        supporting = stringResource(R.string.guests_hint),
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Email,
                    )
                    val typed = guests.split(',', ';', '\n', ' ').map { it.trim().lowercase() }
                    val prefix = typed.lastOrNull().orEmpty()
                    val suggestions = knownGuests.filter { k -> k.lowercase() !in typed && (prefix.isEmpty() || k.lowercase().contains(prefix)) }.take(8)
                    if (suggestions.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (email in suggestions) {
                                androidx.compose.material3.SuggestionChip(
                                    onClick = {
                                        val kept = guests.trimEnd().let { g -> if (prefix.isNotEmpty() && !g.endsWith(",")) g.dropLast(prefix.length).trimEnd(',', ' ') else g.trimEnd(',', ' ') }
                                        guests = if (kept.isEmpty()) "$email, " else "$kept, $email, "
                                    },
                                    label = { Text(email) },
                                )
                            }
                        }
                    }
                }
                FormField(
                    value = notes, onValueChange = { notes = it }, label = stringResource(R.string.field_notes), icon = Icons.Filled.Create,
                    minLines = 3,
                )
                Spacer(Modifier.size(4.dp))
            }
            Spacer(Modifier.size(24.dp))
        }
    }

    when (picking) {
        "start-date" -> PickDate(start.toLocalDate(), onDismiss = { picking = null }) { setStart(it.atTime(start.toLocalTime())) }
        "end-date" -> PickDate(end.toLocalDate(), onDismiss = { picking = null }) {
            end = it.atTime(end.toLocalTime())
            if (end.isBefore(start)) start = if (allDay) end else end.minusHours(1)
        }
        "start-time" -> PickTime(start.toLocalTime(), onDismiss = { picking = null }) { setStart(start.toLocalDate().atTime(it)) }
        "end-time" -> PickTime(end.toLocalTime(), onDismiss = { picking = null }) {
            end = end.toLocalDate().atTime(it)
            // An end time earlier than the start on the same day means "the next day".
            if (end.isBefore(start)) end = end.plusDays(1)
        }
    }
}

/** A rounded, slightly tinted group of related rows. */
@Composable
private fun FormCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { content() }
    }
}

@Composable
private fun RowIcon(icon: ImageVector) {
    Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.width(16.dp))
}

@Composable
private fun Line(label: String, icon: ImageVector, onClick: () -> Unit, trailing: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        RowIcon(icon)
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        trailing()
    }
}

@Composable
private fun FormField(
    value: String, onValueChange: (String) -> Unit, label: String, icon: ImageVector,
    singleLine: Boolean = false, minLines: Int = 1, supporting: String? = null,
    keyboardType: androidx.compose.ui.text.input.KeyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 18.dp)) { RowIcon(icon) }
        OutlinedTextField(
            value = value, onValueChange = onValueChange, label = { Text(label) },
            supportingText = supporting?.let { { Text(it) } },
            singleLine = singleLine, minLines = minLines, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(
                capitalization = if (keyboardType == androidx.compose.ui.text.input.KeyboardType.Email) KeyboardCapitalization.None else KeyboardCapitalization.Sentences,
                keyboardType = keyboardType,
            ),
        )
    }
}

@Composable
private fun DateTimeLine(label: String, value: LocalDateTime, allDay: Boolean, onDate: () -> Unit, onTime: () -> Unit) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(36.dp))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        FilledTonalButton(onClick = onDate, contentPadding = PaddingValues(horizontal = 14.dp)) { Text(Format.shortDate(value.toLocalDate())) }
        if (!allDay) {
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(onClick = onTime, contentPadding = PaddingValues(horizontal = 14.dp)) { Text(Format.time(context, value.toLocalTime())) }
        }
    }
}

@Composable
private fun Choice(label: String, icon: ImageVector, value: String, options: List<Pair<String, String>>, onPick: (String) -> Unit, dot: Color? = null) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.fillMaxWidth().clickable { open = true }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            RowIcon(icon)
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            if (dot != null) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(dot))
                Spacer(Modifier.width(8.dp))
            }
            Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for ((key, text) in options) {
                DropdownMenuItem(text = { Text(text) }, onClick = {
                    open = false
                    onPick(key)
                })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickDate(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    // The picker works in UTC milliseconds whatever the device zone.
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) { DatePicker(state) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickTime(initial: LocalTime, onDismiss: () -> Unit, onPick: (LocalTime) -> Unit) {
    val context = LocalContext.current
    val state = rememberTimePickerState(initial.hour, initial.minute, android.text.format.DateFormat.is24HourFormat(context))
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                onPick(LocalTime.of(state.hour, state.minute))
                onDismiss()
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        text = { TimePicker(state) },
    )
}

/** "Thursday 3 December · 14:00–15:00 · Studio": what the quick-add field understood, for the user to check. */
private fun quickSummary(context: android.content.Context, q: QuickEvent): String {
    val parts = ArrayList<String>()
    if (q.title.isNotBlank()) parts += q.title
    q.date?.let { parts += Format.shortDate(it) }
    when {
        q.allDay -> parts += context.getString(R.string.all_day)
        q.start != null -> parts += Format.time(context, q.start) + (q.end?.let { " – " + Format.time(context, it) } ?: "")
    }
    q.durationMinutes?.let { parts += "${it / 60}h${if (it % 60 != 0) (it % 60).toString().padStart(2, '0') else ""}" }
    q.location?.let { parts += it }
    return parts.joinToString(" · ")
}

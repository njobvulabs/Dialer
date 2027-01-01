package com.example.ui.screens.calendar

import android.app.TimePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.CalendarEventEntity
import com.example.ui.MainViewModel
import com.example.ui.components.AppIcons
import com.example.ui.components.FloatingTopBar
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class CalendarView { DAY, AGENDA }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CalendarScreen(viewModel: MainViewModel) {
    val allEvents by viewModel.allCalendarEvents.collectAsState()
    val useGlassmorphism by viewModel.useGlassmorphism.collectAsState()
    val context = LocalContext.current
    var editorEvent by remember { mutableStateOf<CalendarEventEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<CalendarEventEntity?>(null) }
    var search by remember { mutableStateOf("") }
    var view by remember { mutableStateOf(CalendarView.DAY) }

    val dateState = rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis())
    val selectedMillis = dateState.selectedDateMillis ?: System.currentTimeMillis()
    val dayFormat = remember { SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()) }
    val timeFormat = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val dateTimeFormat = remember { SimpleDateFormat("EEE, d MMM · h:mm a", Locale.getDefault()) }

    val dayEvents = remember(allEvents, selectedMillis) {
        val start = dayStart(selectedMillis)
        val end = start + DAY_MS
        allEvents.filter { it.startAt in start until end }.sortedBy { it.startAt }
    }
    val agendaEvents = remember(allEvents, search) {
        val q = search.trim()
        val now = System.currentTimeMillis()
        val base = allEvents.filter { it.endAt >= now }.sortedBy { it.startAt }
        if (q.isBlank()) base else base.filter {
            it.title.contains(q, ignoreCase = true) || it.details.contains(q, ignoreCase = true)
        }
    }

    fun openEditor(event: CalendarEventEntity?) { editorEvent = event; showEditor = true }

    Scaffold(
        floatingActionButton = {
            if (!showEditor) {
                FloatingActionButton(onClick = { openEditor(null) }) {
                    Icon(AppIcons.Add, "Add event")
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding())) {
            FloatingTopBar(useGlass = useGlassmorphism) {
                Icon(AppIcons.CalendarToday, null)
                Spacer(Modifier.width(10.dp))
                Text("Calendar", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (!showEditor) {
                    IconButton(onClick = {
                        val today = dayStart(System.currentTimeMillis())
                        dateState.selectedDateMillis = today
                        view = CalendarView.DAY
                    }) { Icon(AppIcons.CalendarToday, "Today") }
                }
            }

            if (showEditor) {
                EventEditor(
                    initial = editorEvent,
                    selectedDateMillis = selectedMillis,
                    onCancel = { showEditor = false; editorEvent = null },
                    onSave = { event ->
                        if (editorEvent != null) viewModel.updateCalendarEvent(event) else viewModel.insertCalendarEvent(event)
                        showEditor = false; editorEvent = null
                    }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = view == CalendarView.DAY,
                                onClick = { view = CalendarView.DAY },
                                label = { Text("Day") }
                            )
                            FilterChip(
                                selected = view == CalendarView.AGENDA,
                                onClick = { view = CalendarView.AGENDA },
                                label = { Text("Agenda") }
                            )
                        }
                    }
                    if (view == CalendarView.DAY) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                shape = MaterialTheme.shapes.extraLarge
                            ) {
                                DatePicker(
                                    state = dateState,
                                    showModeToggle = false,
                                    title = null,
                                    headline = null
                                )
                            }
                        }
                        item {
                            Text(
                                text = dayFormat.format(Date(selectedMillis)),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                        if (dayEvents.isEmpty()) {
                            item { EmptyHint("No events for this day") }
                        } else {
                            items(dayEvents, key = { "d-${it.id}" }) { event ->
                                EventCard(
                                    event = event,
                                    subtitle = eventTimeRange(event, timeFormat),
                                    onClick = { openEditor(event) },
                                    onLongClick = { deleting = event },
                                    onEdit = { openEditor(event) }
                                )
                            }
                        }
                    } else {
                        item {
                            OutlinedTextField(
                                value = search,
                                onValueChange = { search = it },
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                singleLine = true,
                                label = { Text("Search events") },
                                leadingIcon = { Icon(AppIcons.Search, null) },
                                trailingIcon = {
                                    if (search.isNotBlank()) {
                                        IconButton(onClick = { search = "" }) { Icon(AppIcons.Close, "Clear") }
                                    }
                                }
                            )
                        }
                        if (agendaEvents.isEmpty()) {
                            item {
                                EmptyHint(if (search.isBlank()) "No upcoming events" else "No matching events")
                            }
                        } else {
                            items(agendaEvents, key = { "a-${it.id}" }) { event ->
                                EventCard(
                                    event = event,
                                    subtitle = eventTimeRange(event, dateTimeFormat),
                                    onClick = { openEditor(event) },
                                    onLongClick = { deleting = event },
                                    onEdit = { openEditor(event) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    deleting?.let { event ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete event?") },
            text = { Text(event.title.ifBlank { "Untitled event" }) },
            confirmButton = {
                TextButton(onClick = {
                    com.example.util.CalendarReminders.cancel(context, event.id)
                    viewModel.deleteCalendarEvent(event)
                    deleting = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EventCard(
    event: CalendarEventEntity,
    subtitle: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onEdit: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(Modifier.weight(1f)) {
                Text(event.title.ifBlank { "(Untitled)" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                if (event.reminderMinutes > 0) {
                    Text(
                        "Reminder: ${reminderLabel(event.reminderMinutes)} before",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (event.details.isNotBlank()) {
                    Text(event.details, Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            IconButton(onClick = onEdit) { Icon(AppIcons.Edit, "Edit") }
        }
    }
}

@Composable
private fun EmptyHint(text: String) {
    Text(
        text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventEditor(
    initial: CalendarEventEntity?,
    selectedDateMillis: Long,
    onCancel: () -> Unit,
    onSave: (CalendarEventEntity) -> Unit
) {
    val context = LocalContext.current
    var title by remember(initial?.id) { mutableStateOf(initial?.title.orEmpty()) }
    var details by remember(initial?.id) { mutableStateOf(initial?.details.orEmpty()) }
    var reminderMinutes by remember(initial?.id) { mutableIntStateOf(initial?.reminderMinutes ?: 0) }
    val initStart = remember(initial?.id) {
        initial?.startAt ?: defaultStartForDay(selectedDateMillis)
    }
    var startAt by remember(initial?.id) { mutableLongStateOf(initStart) }
    var endAt by remember(initial?.id) {
        mutableLongStateOf((initial?.endAt ?: (initStart + 60 * 60_000L)).let { if (it >= initStart) it else initStart + 60 * 60_000L })
    }
    var dirty by remember(initial?.id) { mutableStateOf(initial == null) }
    var showDiscard by remember { mutableStateOf(false) }

    val dateState = rememberDatePickerState(initialSelectedDateMillis = startAt)
    val pickedDay = dateState.selectedDateMillis
    LaunchedEffect(pickedDay) {
        val d = pickedDay ?: return@LaunchedEffect
        val newStart = mergeDateWithTime(d, startAt)
        if (newStart != startAt) {
            val duration = (endAt - startAt).coerceAtLeast(0L)
            startAt = newStart
            endAt = newStart + duration
            dirty = true
        }
    }

    fun tryCancel() { if (dirty) showDiscard = true else onCancel() }
    BackHandler { tryCancel() }

    val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val dateFmt = remember { SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault()) }
    val endError = endAt < startAt

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            if (initial == null) "New event" else "Edit event",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        OutlinedTextField(
            value = title,
            onValueChange = { title = it; dirty = true },
            label = { Text("Title") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = details,
            onValueChange = { details = it; dirty = true },
            label = { Text("Details (optional)") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2
        )
        Card(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
            DatePicker(state = dateState, showModeToggle = false, title = null, headline = null)
        }

        Text("Time", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            TimePickButton(
                label = "Start",
                value = timeFmt.format(Date(startAt)),
                modifier = Modifier.weight(1f),
                onClick = {
                    showTimePicker(context, startAt) { h, m ->
                        val newStart = setTimeOfDay(startAt, h, m)
                        val duration = (endAt - startAt).coerceAtLeast(0L)
                        startAt = newStart
                        endAt = newStart + duration
                        dirty = true
                    }
                }
            )
            TimePickButton(
                label = "End",
                value = timeFmt.format(Date(endAt)),
                modifier = Modifier.weight(1f),
                isError = endError,
                onClick = {
                    showTimePicker(context, endAt) { h, m ->
                        val dayDelta = dayStart(endAt) - dayStart(startAt)
                        endAt = mergeDateWithTime(dayStart(startAt) + dayDelta, setTimeOfDay(endAt, h, m))
                        dirty = true
                    }
                }
            )
        }
        if (endError) {
            Text("End time must be after start time", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(onClick = {
                endAt = startAt + 30 * 60_000L; dirty = true
            }, label = { Text("+30 min") })
            AssistChip(onClick = {
                endAt = startAt + 60 * 60_000L; dirty = true
            }, label = { Text("+1 hr") })
            AssistChip(onClick = {
                endAt = startAt + 90 * 60_000L; dirty = true
            }, label = { Text("+90 min") })
        }
        Text(
            "${dateFmt.format(Date(startAt))} · ${timeFmt.format(Date(startAt))} – ${timeFmt.format(Date(endAt))}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text("Reminder", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        val reminders = listOf(0, 5, 10, 15, 30, 60, 120, 1440)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            // show common options in wrapped rows via simple flow-like layout
        }
        FlowRowWrap {
            reminders.forEach { mins ->
                FilterChip(
                    selected = reminderMinutes == mins,
                    onClick = { reminderMinutes = mins; dirty = true },
                    label = { Text(reminderLabel(mins)) }
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = ::tryCancel, modifier = Modifier.weight(1f)) { Text("Cancel") }
            Button(
                onClick = {
                    val base = initial ?: CalendarEventEntity(
                        title = "", details = "", startAt = startAt, endAt = endAt, reminderMinutes = reminderMinutes
                    )
                    onSave(
                        base.copy(
                            title = title.trim(),
                            details = details.trim(),
                            startAt = startAt,
                            endAt = endAt,
                            reminderMinutes = reminderMinutes
                        )
                    )
                },
                enabled = title.isNotBlank() && !endError,
                modifier = Modifier.weight(1f)
            ) { Text("Save") }
        }
    }

    if (showDiscard) {
        AlertDialog(
            onDismissRequest = { showDiscard = false },
            title = { Text("Discard changes?") },
            text = { Text("You have unsaved changes.") },
            confirmButton = { TextButton(onClick = { showDiscard = false; onCancel() }) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { showDiscard = false }) { Text("Keep editing") } }
        )
    }
}

@Composable
private fun FlowRowWrap(content: @Composable () -> Unit) {
    // Simple wrapping row using FlowRow from foundation layout
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) { content() }
}

@Composable
private fun TimePickButton(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    onClick: () -> Unit
) {
    OutlinedButton(onClick = onClick, modifier = modifier, shape = MaterialTheme.shapes.medium) {
        Column(horizontalAlignment = Alignment.Start, modifier = Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        }
    }
}

private fun showTimePicker(context: android.content.Context, currentMillis: Long, onPicked: (Int, Int) -> Unit) {
    val cal = Calendar.getInstance().apply { timeInMillis = currentMillis }
    TimePickerDialog(
        context,
        { _, hour, minute -> onPicked(hour, minute) },
        cal.get(Calendar.HOUR_OF_DAY),
        cal.get(Calendar.MINUTE),
        false
    ).show()
}

private fun defaultStartForDay(dayMillis: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = dayStart(dayMillis)
        set(Calendar.HOUR_OF_DAY, 9)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    // if selected day is today and 9:00 already passed, default to next hour
    val now = System.currentTimeMillis()
    if (dayStart(dayMillis) == dayStart(now) && cal.timeInMillis <= now) {
        val next = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.HOUR_OF_DAY, 1)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return next.timeInMillis
    }
    return cal.timeInMillis
}

private fun mergeDateWithTime(dayMillis: Long, timeMillis: Long): Long {
    val day = Calendar.getInstance().apply { timeInMillis = dayStart(dayMillis) }
    val time = Calendar.getInstance().apply { timeInMillis = timeMillis }
    day.set(Calendar.HOUR_OF_DAY, time.get(Calendar.HOUR_OF_DAY))
    day.set(Calendar.MINUTE, time.get(Calendar.MINUTE))
    day.set(Calendar.SECOND, 0)
    day.set(Calendar.MILLISECOND, 0)
    return day.timeInMillis
}

private fun setTimeOfDay(baseMillis: Long, hour: Int, minute: Int): Long {
    return Calendar.getInstance().apply {
        timeInMillis = baseMillis
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private fun eventTimeRange(event: CalendarEventEntity, fmt: SimpleDateFormat): String {
    val start = fmt.format(Date(event.startAt))
    val end = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(event.endAt))
    return if (dayStart(event.startAt) == dayStart(event.endAt)) "$start – $end" else {
        val endFull = SimpleDateFormat("EEE, d MMM · h:mm a", Locale.getDefault()).format(Date(event.endAt))
        "$start – $endFull"
    }
}

private fun reminderLabel(minutes: Int): String = when (minutes) {
    0 -> "None"
    5 -> "5 min"
    10 -> "10 min"
    15 -> "15 min"
    30 -> "30 min"
    60 -> "1 hour"
    120 -> "2 hours"
    1440 -> "1 day"
    else -> "$minutes min"
}

private fun dayStart(millis: Long): Long = Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

private const val DAY_MS = 86_400_000L

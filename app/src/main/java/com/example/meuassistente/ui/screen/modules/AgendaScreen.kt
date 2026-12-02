package com.example.meuassistente.ui.screen.modules

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.meuassistente.domain.model.CalendarEvent
import com.example.meuassistente.domain.usecase.agenda.*
import kotlinx.coroutines.launch
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.example.meuassistente.ui.components.VoiceMicIconButton

private enum class QuickStartPreset(val label: String) {
    IN_30M("Em 30 min"),
    IN_1H("Em 1 hora"),
    TOMORROW_9AM("Amanhã 09:00"),
    CUSTOM("Data e hora...")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgendaScreen(
    observeAgendaRangeUseCase: ObserveAgendaRangeUseCase,
    saveCalendarEventUseCase: SaveCalendarEventUseCase,
    rescheduleCalendarEventUseCase: RescheduleCalendarEventUseCase,
    cancelCalendarEventUseCase: CancelCalendarEventUseCase,
    deleteCalendarEventUseCase: DeleteCalendarEventUseCase,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val rangeFlow = remember { observeAgendaRangeUseCase(0L, Long.MAX_VALUE) }
    val events by rangeFlow.collectAsState(initial = emptyList())
    val zoneId = remember { ZoneId.systemDefault() }
    val ptBr = remember { Locale.forLanguageTag("pt-BR") }
    val today = remember { LocalDate.now(zoneId) }
    var displayedMonth by remember { mutableStateOf(YearMonth.from(today)) }
    var selectedDate by remember { mutableStateOf(today) }
    var filterBySelectedDate by remember { mutableStateOf(true) }
    var titleInput by remember { mutableStateOf("") }
    var descriptionInput by remember { mutableStateOf("") }
    var selectedPreset by remember { mutableStateOf(QuickStartPreset.IN_1H) }
    var durationMinutes by remember { mutableIntStateOf(60) }
    var customDate by remember { mutableStateOf(today) }
    var customTime by remember { mutableStateOf(LocalTime.now(zoneId).plusHours(1).withMinute(0)) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showCancelled by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val dateTimeFormatter = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy • HH:mm", ptBr).withZone(zoneId) }
    val timeOnlyFormatter = remember { DateTimeFormatter.ofPattern("HH:mm", ptBr).withZone(zoneId) }
    val shortDateFormatter = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy", ptBr) }
    val monthHeaderFormatter = remember { DateTimeFormatter.ofPattern("MMMM 'de' yyyy", ptBr) }
    val activeEvents = remember(events) { events.filter { it.status != "CANCELLED" } }
    val activeEventsCountByDate = remember(activeEvents, zoneId) {
        activeEvents.groupingBy { Instant.ofEpochMilli(it.startAtUtc).atZone(zoneId).toLocalDate() }.eachCount()
    }
    val displayedEvents = remember(events, showCancelled, filterBySelectedDate, selectedDate, zoneId) {
        val base = if (showCancelled) events else activeEvents
        val filtered = if (filterBySelectedDate) {
            base.filter { Instant.ofEpochMilli(it.startAtUtc).atZone(zoneId).toLocalDate() == selectedDate }
        } else base
        filtered.sortedBy { it.startAtUtc }
    }
    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = customDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        customDate = picked; selectedDate = picked; displayedMonth = YearMonth.from(picked)
                    }
                    showDatePicker = false; showTimePicker = true
                }) { Text("Próximo: Hora") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancelar") } }
        ) { DatePicker(state = datePickerState) }
    }
    if (showTimePicker) {
        val pickerState = rememberTimePickerState(initialHour = customTime.hour, initialMinute = customTime.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Horário em ${customDate.format(shortDateFormatter)}") },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                TextButton(onClick = {
                    customTime = LocalTime.of(pickerState.hour, pickerState.minute)
                    selectedPreset = QuickStartPreset.CUSTOM
                    showTimePicker = false
                }) { Text("Aplicar") }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancelar") } }
        )
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Agenda", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                    Spacer(Modifier.height(2.dp))
                    Text(if (activeEvents.isEmpty()) "Nenhum compromisso ativo" else "${activeEvents.size} compromisso(s) ativo(s)", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FilterChip(selected = showCancelled, onClick = { showCancelled = !showCancelled }, label = { Text(if (showCancelled) "Mostrando todos" else "Ocultar cancelados") })
            }
        }
        item {
            MonthCalendarCard(
                displayedMonth = displayedMonth,
                selectedDate = selectedDate,
                today = today,
                eventsCountByDate = activeEventsCountByDate,
                monthTitle = displayedMonth.format(monthHeaderFormatter).replaceFirstChar { it.uppercase() },
                onPreviousMonth = { displayedMonth = displayedMonth.minusMonths(1) },
                onNextMonth = { displayedMonth = displayedMonth.plusMonths(1) },
                onJumpToToday = {
                    val now = LocalDate.now(zoneId)
                    displayedMonth = YearMonth.from(now); selectedDate = now; customDate = now; filterBySelectedDate = true
                },
                onSelectDate = { date ->
                    selectedDate = date; customDate = date; filterBySelectedDate = true
                    if (date != today) selectedPreset = QuickStartPreset.CUSTOM
                }
            )
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Novo compromisso", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text(selectedDate.format(shortDateFormatter), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                        }
                    }
                    OutlinedTextField(value = titleInput, onValueChange = { titleInput = it; errorMessage = null }, label = { Text("Título do compromisso") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
                        trailingIcon = { VoiceMicIconButton(currentText = titleInput, onAppendOrSetText = { titleInput = it; errorMessage = null } ) }
                    )
                    OutlinedTextField(value = descriptionInput, onValueChange = { descriptionInput = it }, label = { Text("Observações ou local (opcional)") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
                        trailingIcon = { VoiceMicIconButton(currentText = descriptionInput, onAppendOrSetText = { descriptionInput = it } ) }
                    )
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuickStartPreset.entries.forEach { preset ->
                            val chipLabel = if (preset == QuickStartPreset.CUSTOM && selectedPreset == QuickStartPreset.CUSTOM) "${customDate.format(shortDateFormatter)} • %02d:%02d".format(customTime.hour, customTime.minute) else preset.label
                            FilterChip(selected = selectedPreset == preset, onClick = { if (preset == QuickStartPreset.CUSTOM) showDatePicker = true else selectedPreset = preset }, label = { Text(chipLabel) })
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(30 to "30m", 60 to "1h", 120 to "2h").forEach { (mins, label) ->
                            FilterChip(selected = durationMinutes == mins, onClick = { durationMinutes = mins }, label = { Text(label) })
                        }
                    }
                    errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    Button(
                        onClick = {
                            val title = titleInput.trim()
                            if (title.isEmpty()) { errorMessage = "Informe um título."; return@Button }
                            val startMs = when (selectedPreset) {
                                QuickStartPreset.IN_30M -> System.currentTimeMillis() + 30 * 60_000L
                                QuickStartPreset.IN_1H -> System.currentTimeMillis() + 60 * 60_000L
                                QuickStartPreset.TOMORROW_9AM -> today.plusDays(1).atTime(9, 0).atZone(zoneId).toInstant().toEpochMilli()
                                QuickStartPreset.CUSTOM -> customDate.atTime(customTime).atZone(zoneId).toInstant().toEpochMilli()
                            }
                            val savedDate = Instant.ofEpochMilli(startMs).atZone(zoneId).toLocalDate()
                            scope.launch {
                                saveCalendarEventUseCase(CalendarEvent(title = title, description = descriptionInput.trim(), startAtUtc = startMs, endAtUtc = startMs + durationMinutes * 60_000L, timezoneId = zoneId.id, createdAtUtc = System.currentTimeMillis()))
                                titleInput = ""; descriptionInput = ""; selectedDate = savedDate; displayedMonth = YearMonth.from(savedDate); filterBySelectedDate = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) { Icon(Icons.Rounded.EventAvailable, null); Spacer(Modifier.width(8.dp)); Text("Agendar compromisso") }
                }
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (filterBySelectedDate) "Compromissos em ${selectedDate.format(shortDateFormatter)}" else "Todos os compromissos",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(onClick = { filterBySelectedDate = !filterBySelectedDate }) {
                    Text(if (filterBySelectedDate) "Ver todos" else "Filtrar dia")
                }
            }
        }
        if (displayedEvents.isEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (filterBySelectedDate) "Nenhum compromisso para ${selectedDate.format(shortDateFormatter)}." else "Nenhum compromisso encontrado.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(24.dp)
                    )
                }
            }
        }
        items(displayedEvents, key = { it.id }) { event ->
            val isCancelled = event.status == "CANCELLED"
            val isCompleted = event.status == "COMPLETED"
            val isFinished = isCancelled || isCompleted
            val statusLabel = when (event.status) {
                "COMPLETED" -> "Concluído"
                "CANCELLED" -> "Cancelado"
                else -> null
            }
            val statusColor = when (event.status) {
                "COMPLETED" -> MaterialTheme.colorScheme.primary
                "CANCELLED" -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isFinished) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(event.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        if (statusLabel != null) {
                            Text(statusLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = statusColor)
                        }
                    }
                    Text(
                        "${dateTimeFormatter.format(Instant.ofEpochMilli(event.startAtUtc))} – ${timeOnlyFormatter.format(Instant.ofEpochMilli(event.endAtUtc))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (event.description.isNotBlank()) {
                        Text(event.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!isFinished) {
                            OutlinedButton(
                                onClick = { scope.launch { rescheduleCalendarEventUseCase(event, event.startAtUtc + 3_600_000L, event.endAtUtc + 3_600_000L) } },
                                shape = RoundedCornerShape(12.dp)
                            ) { Text("+1h") }
                            TextButton(onClick = { scope.launch { cancelCalendarEventUseCase(event) } }) {
                                Text("Cancelar", color = MaterialTheme.colorScheme.error)
                            }
                        }
                        TextButton(onClick = { scope.launch { deleteCalendarEventUseCase(event) } }) {
                            Text("Excluir", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

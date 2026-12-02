package com.example.meuassistente.ui.screen.modules

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun MonthCalendarCard(
    displayedMonth: YearMonth,
    selectedDate: LocalDate,
    today: LocalDate,
    eventsCountByDate: Map<LocalDate, Int>,
    monthTitle: String,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToToday: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val weekDays = remember { listOf("Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb") }
    val firstDayOfMonth = remember(displayedMonth) { displayedMonth.atDay(1) }
    val leadingEmptySlots = remember(firstDayOfMonth) { firstDayOfMonth.dayOfWeek.value % 7 }
    val daysInMonth = remember(displayedMonth) { displayedMonth.lengthOfMonth() }
    val totalCells = remember(leadingEmptySlots, daysInMonth) {
        val raw = leadingEmptySlots + daysInMonth
        if (raw % 7 == 0) raw else raw + (7 - (raw % 7))
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(20.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPreviousMonth) { Icon(Icons.Rounded.ChevronLeft, contentDescription = "Mês anterior") }
                    Text(text = monthTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    IconButton(onClick = onNextMonth) { Icon(Icons.Rounded.ChevronRight, contentDescription = "Próximo mês") }
                }
                if (selectedDate != today || displayedMonth != YearMonth.from(today)) {
                    TextButton(onClick = onJumpToToday) { Text("Hoje", fontWeight = FontWeight.SemiBold) }
                }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                weekDays.forEach { label ->
                    Text(text = label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                }
            }
            for (rowIndex in 0 until (totalCells / 7)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (colIndex in 0 until 7) {
                        val dayNumber = (rowIndex * 7 + colIndex) - leadingEmptySlots + 1
                        if (dayNumber !in 1..daysInMonth) {
                            Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                        } else {
                            val date = displayedMonth.atDay(dayNumber)
                            val isSelected = date == selectedDate
                            val isToday = date == today
                            val hasEvents = (eventsCountByDate[date] ?: 0) > 0
                            val bg = if (isSelected) MaterialTheme.colorScheme.primary else if (isToday) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else Color.Transparent
                            val fg = if (isSelected) MaterialTheme.colorScheme.onPrimary else if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            val bdr = if (isToday && !isSelected) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).aspectRatio(1f).clip(CircleShape).background(bg).then(bdr).clickable { onSelectDate(date) }) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(dayNumber.toString(), style = MaterialTheme.typography.bodySmall, fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal, color = fg)
                                    if (hasEvents) { Spacer(Modifier.height(2.dp)); Box(Modifier.size(5.dp).clip(CircleShape).background(if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

package ru.pomoshchnik.app.presentation.tasks

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.pomoshchnik.app.domain.model.Reminder
import ru.pomoshchnik.app.domain.model.RepeatRule
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class ReminderFilter(val label: String) {
    TODAY("Сегодня"),
    WEEK("Неделя"),
    ALL("Все")
}

@Composable
fun TasksScreen(
    reminders: List<Reminder>,
    onCreateReminder: (title: String, note: String, triggerAtMillis: Long, repeatRule: RepeatRule) -> Unit,
    onToggleComplete: (Reminder) -> Unit,
    onSnooze: (Reminder, Long) -> Unit,
    onDelete: (Reminder) -> Unit,
    onRequestCalendarEvent: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedFilter by remember { mutableStateOf(ReminderFilter.ALL) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val weekEnd = today.plusDays(7)
    val formatter = remember {
        DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale("ru", "RU"))
    }

    val filtered = remember(reminders, selectedFilter) {
        reminders.filter { rem ->
            val date = Instant.ofEpochMilli(rem.triggerAtMillis).atZone(zone).toLocalDate()
            when (selectedFilter) {
                ReminderFilter.TODAY -> date == today
                ReminderFilter.WEEK -> !date.isBefore(today) && !date.isAfter(weekEnd)
                ReminderFilter.ALL -> true
            }
        }
    }

    Scaffold(
        modifier = modifier,
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreateDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Создать напоминание")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
        ) {
            Text("Напоминания и задачи", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReminderFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.label) }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            if (filtered.isEmpty()) {
                Text(
                    text = "Напоминаний в этом разделе пока нет. Нажмите «+» или скажите в чате: «Напомни завтра в 9:00 позвонить маме».",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filtered, key = { it.id }) { rem ->
                        val dateText = Instant.ofEpochMilli(rem.triggerAtMillis)
                            .atZone(zone)
                            .format(formatter)

                        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = rem.isCompleted,
                                        onCheckedChange = { onToggleComplete(rem) }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(rem.title, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "$dateText • ${rem.repeatRule.titleRu}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        if (rem.note.isNotBlank()) {
                                            Text(rem.note, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    IconButton(onClick = { onSnooze(rem, 15) }) {
                                        Icon(Icons.Default.Snooze, contentDescription = "Отложить на 15 минут")
                                    }
                                    IconButton(onClick = { onRequestCalendarEvent(rem.title) }) {
                                        Icon(Icons.Default.Event, contentDescription = "Добавить в календарь")
                                    }
                                    IconButton(onClick = { onDelete(rem) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Удалить")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateReminderDialog(
            onDismiss = { showCreateDialog = false },
            onSave = { title, note, triggerMillis, repeat ->
                onCreateReminder(title, note, triggerMillis, repeat)
                showCreateDialog = false
            }
        )
    }
}

@Composable
private fun CreateReminderDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, Long, RepeatRule) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var hoursAhead by remember { mutableStateOf("1") }
    var repeatRule by remember { mutableStateOf(RepeatRule.NONE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новое напоминание") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Заметка (необязательно)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = hoursAhead,
                    onValueChange = { hoursAhead = it.filter(Char::isDigit) },
                    label = { Text("Через сколько часов напомнить") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Повтор", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RepeatRule.entries.forEach { rule ->
                        FilterChip(
                            selected = repeatRule == rule,
                            onClick = { repeatRule = rule },
                            label = {
                                Text(
                                    when (rule) {
                                        RepeatRule.NONE -> "Нет"
                                        RepeatRule.DAILY -> "День"
                                        RepeatRule.WEEKLY -> "Неделя"
                                        RepeatRule.MONTHLY -> "Месяц"
                                    }
                                )
                            }
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (title.isNotBlank()) {
                        val h = (hoursAhead.toLongOrNull() ?: 1L).coerceIn(1L, 720L)
                        val trigger = LocalDateTime.now()
                            .plusHours(h)
                            .atZone(ZoneId.systemDefault())
                            .toInstant()
                            .toEpochMilli()
                        onSave(title, note, trigger, repeatRule)
                    }
                }
            ) {
                Text("Сохранить")
            }
        }
    )
}

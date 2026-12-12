package ru.pomoshchnik.app.presentation.settings

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import ru.pomoshchnik.app.domain.model.MemoryCategory
import ru.pomoshchnik.app.domain.model.MemoryEntry

@Composable
fun MemoryScreen(
    entries: List<MemoryEntry>,
    onBack: () -> Unit,
    onUpdateEntry: (MemoryEntry, String, MemoryCategory) -> Unit,
    onDeleteEntry: (MemoryEntry) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableStateOf<MemoryCategory?>(null) }
    var editingEntry by remember { mutableStateOf<MemoryEntry?>(null) }

    val filtered = remember(entries, selectedCategory) {
        if (selectedCategory == null) entries else entries.filter { it.category == selectedCategory }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                }
                Text("Локальная память", style = MaterialTheme.typography.titleLarge)
            }
            if (entries.isNotEmpty()) {
                TextButton(onClick = onClearAll) {
                    Text("Очистить")
                }
            }
        }

        Text(
            "Память хранится локально и шифруется через Android Keystore (AES-256-GCM).",
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = selectedCategory == null,
                onClick = { selectedCategory = null },
                label = { Text("Все") }
            )
            MemoryCategory.entries.take(2).forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat.titleRu) }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MemoryCategory.entries.drop(2).forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat.titleRu) }
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        if (filtered.isEmpty()) {
            Text(
                "Записей в памяти пока нет. Агент запоминает только факты, которые вы явно подтвердили.",
                style = MaterialTheme.typography.bodyMedium
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.id }) { entry ->
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.category.titleRu, style = MaterialTheme.typography.labelSmall)
                                Text(entry.fact, style = MaterialTheme.typography.bodyMedium)
                            }
                            IconButton(onClick = { editingEntry = entry }) {
                                Icon(Icons.Default.Edit, contentDescription = "Изменить")
                            }
                            IconButton(onClick = { onDeleteEntry(entry) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Удалить")
                            }
                        }
                    }
                }
            }
        }
    }

    editingEntry?.let { entry ->
        var factText by remember(entry.id) { mutableStateOf(entry.fact) }
        var category by remember(entry.id) { mutableStateOf(entry.category) }

        AlertDialog(
            onDismissRequest = { editingEntry = null },
            title = { Text("Редактировать запись") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = factText,
                        onValueChange = { factText = it },
                        label = { Text("Факт") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    MemoryCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.titleRu) }
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { editingEntry = null }) { Text("Отмена") }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateEntry(entry, factText, category)
                        editingEntry = null
                    }
                ) {
                    Text("Сохранить")
                }
            }
        )
    }
}

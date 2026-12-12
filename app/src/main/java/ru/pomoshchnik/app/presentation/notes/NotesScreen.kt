package ru.pomoshchnik.app.presentation.notes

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import ru.pomoshchnik.app.domain.model.ChecklistItem
import ru.pomoshchnik.app.domain.model.Note
import ru.pomoshchnik.app.domain.model.NoteType
import java.util.UUID

@Composable
fun NotesScreen(
    notes: List<Note>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSaveNote: (id: Long, title: String, content: String, type: NoteType, items: List<ChecklistItem>, isPinned: Boolean) -> Unit,
    onTogglePin: (Note) -> Unit,
    onToggleChecklistItem: (Note, String) -> Unit,
    onAddChecklistItem: (Note, String) -> Unit,
    onDeleteNote: (Note) -> Unit,
    onTakePhotoForOcr: () -> Unit,
    onPickImageForOcr: () -> Unit,
    isOcrBusy: Boolean,
    ocrDraftText: String?,
    ocrInfoMessage: String?,
    onOcrDraftChange: (String) -> Unit,
    onSaveOcrAsNote: (String, String) -> Unit,
    onAddOcrToShoppingList: (String) -> Unit,
    onAskQuestionAboutOcr: (String) -> Unit,
    onDismissOcr: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    Scaffold(
        modifier = modifier,
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreateDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Создать заметку")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Заметки и списки", style = MaterialTheme.typography.titleLarge)
                Row {
                    IconButton(onClick = onTakePhotoForOcr) {
                        Icon(Icons.Default.CameraAlt, contentDescription = "Фото для распознавания текста")
                    }
                    IconButton(onClick = onPickImageForOcr) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = "Выбрать фото из галереи")
                    }
                }
            }

            if (isOcrBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                label = { Text("Поиск по заметкам") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))

            if (notes.isEmpty()) {
                Text(
                    text = "Заметок пока нет. Создайте заметку, список покупок или распознайте текст с фото.",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(notes, key = { it.id }) { note ->
                        NoteCard(
                            note = note,
                            onTogglePin = { onTogglePin(note) },
                            onToggleItem = { itemId -> onToggleChecklistItem(note, itemId) },
                            onAddItem = { itemText -> onAddChecklistItem(note, itemText) },
                            onDelete = { onDeleteNote(note) }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateNoteDialog(
            onDismiss = { showCreateDialog = false },
            onSave = { title, content, type, items ->
                onSaveNote(0, title, content, type, items, false)
                showCreateDialog = false
            }
        )
    }

    if (ocrDraftText != null) {
        var noteTitle by remember { mutableStateOf("Текст с фото") }
        AlertDialog(
            onDismissRequest = onDismissOcr,
            title = { Text("Распознанный текст с фото") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!ocrInfoMessage.isNullOrBlank()) {
                        Text(ocrInfoMessage, style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(
                        value = noteTitle,
                        onValueChange = { noteTitle = it },
                        label = { Text("Заголовок заметки") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = ocrDraftText,
                        onValueChange = onOcrDraftChange,
                        label = { Text("Текст") },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { onSaveOcrAsNote(noteTitle, ocrDraftText) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Сохранить как заметку")
                    }
                    OutlinedButton(
                        onClick = { onAddOcrToShoppingList(ocrDraftText) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Добавить товары в список покупок")
                    }
                    OutlinedButton(
                        onClick = { clipboard.setText(AnnotatedString(ocrDraftText)) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Скопировать текст")
                    }
                    OutlinedButton(
                        onClick = {
                            onAskQuestionAboutOcr(ocrDraftText)
                            onDismissOcr()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Задать вопрос по тексту в чате")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissOcr) { Text("Закрыть") }
            }
        )
    }
}

@Composable
private fun NoteCard(
    note: Note,
    onTogglePin: () -> Unit,
    onToggleItem: (String) -> Unit,
    onAddItem: (String) -> Unit,
    onDelete: () -> Unit
) {
    var newItemText by remember { mutableStateOf("") }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(note.title, style = MaterialTheme.typography.titleMedium)
                    Text(note.type.titleRu, style = MaterialTheme.typography.labelSmall)
                }
                Row {
                    IconButton(onClick = onTogglePin) {
                        Icon(
                            imageVector = if (note.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                            contentDescription = "Закрепить"
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Удалить заметку")
                    }
                }
            }

            if (note.content.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(note.content, style = MaterialTheme.typography.bodyMedium)
            }

            if (note.items.isNotEmpty() || note.type != NoteType.QUICK_NOTE) {
                Spacer(Modifier.height(6.dp))
                note.items.forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = item.isChecked,
                            onCheckedChange = { onToggleItem(item.id) }
                        )
                        Text(item.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newItemText,
                        onValueChange = { newItemText = it },
                        placeholder = { Text("Добавить пункт") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            if (newItemText.isNotBlank()) {
                                onAddItem(newItemText)
                                newItemText = ""
                            }
                        }
                    ) {
                        Text("Добавить")
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateNoteDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, NoteType, List<ChecklistItem>) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(NoteType.QUICK_NOTE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новая запись") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NoteType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = {
                                Text(
                                    when (type) {
                                        NoteType.QUICK_NOTE -> "Заметка"
                                        NoteType.SHOPPING_LIST -> "Покупки"
                                        NoteType.TASK_LIST -> "Задачи"
                                    }
                                )
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Заголовок") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = {
                        Text(
                            if (selectedType == NoteType.QUICK_NOTE) "Текст заметки"
                            else "Пункты списка (каждый с новой строки)"
                        )
                    },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val items = if (selectedType == NoteType.QUICK_NOTE) {
                        emptyList()
                    } else {
                        content.lines()
                            .map { it.trim() }
                            .filter { it.isNotBlank() }
                            .map { ChecklistItem(id = UUID.randomUUID().toString(), text = it) }
                    }
                    val noteBody = if (selectedType == NoteType.QUICK_NOTE) content else ""
                    onSave(title, noteBody, selectedType, items)
                }
            ) {
                Text("Сохранить")
            }
        }
    )
}

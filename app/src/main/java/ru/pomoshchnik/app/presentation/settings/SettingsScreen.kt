package ru.pomoshchnik.app.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import ru.pomoshchnik.app.BuildConfig
import ru.pomoshchnik.app.domain.model.AppSettings
import ru.pomoshchnik.app.domain.model.AppThemeMode
import java.util.Locale

@Composable
fun SettingsScreen(
    settings: AppSettings,
    availableVoices: List<String>,
    onThemeChange: (AppThemeMode) -> Unit,
    onVoiceChange: (String) -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onAutoSpeakChange: (Boolean) -> Unit,
    onInternetToggle: (Boolean) -> Unit,
    onOpenMemory: () -> Unit,
    onClearAllMemory: () -> Unit,
    onOpenAuditLog: () -> Unit,
    onOpenCapabilities: () -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
    onDeleteAllData: () -> Unit,
    llmInstalled: Boolean,
    llmImporting: Boolean,
    onImportLlm: () -> Unit,
    onDeleteLlm: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showDeleteAllDialog by remember { mutableStateOf(false) }
    var showClearMemoryDialog by remember { mutableStateOf(false) }
    var showVoicePicker by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Настройки", style = MaterialTheme.typography.titleLarge)

        // Тема оформления
        Text("Тема оформления", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppThemeMode.entries.forEach { mode ->
                FilterChip(
                    selected = settings.themeMode == mode,
                    onClick = { onThemeChange(mode) },
                    label = { Text(mode.titleRu) }
                )
            }
        }

        HorizontalDivider()

        // Голос и речь
        Text("Голос и озвучивание", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(
            onClick = { showVoicePicker = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Голос ответов: ${settings.voiceName}")
        }

        Text(
            text = "Скорость речи: ${String.format(Locale.US, "%.1f", settings.speechRate)}x",
            style = MaterialTheme.typography.bodyMedium
        )
        Slider(
            value = settings.speechRate,
            onValueChange = onSpeechRateChange,
            valueRange = 0.5f..2.0f
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Автоозвучивание ответов", style = MaterialTheme.typography.bodyLarge)
            Switch(checked = settings.autoSpeak, onCheckedChange = onAutoSpeakChange)
        }

        HorizontalDivider()

        // Интернет-режим
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Доступ к интернету", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Без интернета работают локальный чат, напоминания, заметки, расчёты и базовый перевод.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Switch(checked = settings.isInternetEnabled, onCheckedChange = onInternetToggle)
        }

        HorizontalDivider()

        // Локальная модель
        Text("Локальная языковая модель", style = MaterialTheme.typography.titleMedium)
        Text(
            if (llmInstalled) "Модель установлена. Ответы генерируются на устройстве без интернета."
            else "Модель не установлена. Используется встроенный упрощённый офлайн-движок. Импортируйте файл модели (.task, например Gemma).",
            style = MaterialTheme.typography.bodySmall
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onImportLlm, enabled = !llmImporting, modifier = Modifier.weight(1f)) {
                Text(if (llmImporting) "Импорт..." else "Импорт модели")
            }
            if (llmInstalled) {
                OutlinedButton(onClick = onDeleteLlm, modifier = Modifier.weight(1f)) {
                    Text("Удалить модель")
                }
            }
        }

        HorizontalDivider()

        // Память и безопасность
        Text("Память и приватность", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = onOpenMemory, modifier = Modifier.fillMaxWidth()) {
            Text("Управление памятью")
        }
        OutlinedButton(
            onClick = { showClearMemoryDialog = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Удалить всю память")
        }
        OutlinedButton(onClick = onOpenAuditLog, modifier = Modifier.fillMaxWidth()) {
            Text("Журнал действий")
        }
        OutlinedButton(onClick = onOpenCapabilities, modifier = Modifier.fillMaxWidth()) {
            Text("Что агент может и чего не делает")
        }

        HorizontalDivider()

        // Экспорт / Импорт JSON
        Text("Резервное копирование", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onExportJson, modifier = Modifier.weight(1f)) {
                Text("Экспорт JSON")
            }
            OutlinedButton(onClick = onImportJson, modifier = Modifier.weight(1f)) {
                Text("Импорт JSON")
            }
        }

        Spacer(Modifier.height(4.dp))
        Button(
            onClick = { showDeleteAllDialog = true },
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Удалить все данные")
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = "Помощник • версия ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodySmall
        )
    }

    if (showVoicePicker) {
        AlertDialog(
            onDismissRequest = { showVoicePicker = false },
            title = { Text("Выбор голоса") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    availableVoices.forEach { voice ->
                        TextButton(
                            onClick = {
                                onVoiceChange(voice)
                                showVoicePicker = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(voice)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showVoicePicker = false }) { Text("Закрыть") }
            }
        )
    }

    if (showClearMemoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearMemoryDialog = false },
            title = { Text("Удалить всю память?") },
            text = { Text("Все сохранённые факты в локальной памяти будут безвозвратно удалены.") },
            dismissButton = {
                TextButton(onClick = { showClearMemoryDialog = false }) { Text("Отмена") }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearAllMemory()
                        showClearMemoryDialog = false
                    }
                ) {
                    Text("Удалить")
                }
            }
        )
    }

    if (showDeleteAllDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAllDialog = false },
            title = { Text("Удалить все данные?") },
            text = { Text("Будут удалены чаты, напоминания, заметки, память, журнал действий и настройки.") },
            dismissButton = {
                TextButton(onClick = { showDeleteAllDialog = false }) { Text("Отмена") }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteAllData()
                        showDeleteAllDialog = false
                    }
                ) {
                    Text("Удалить всё")
                }
            }
        )
    }
}

package ru.pomoshchnik.app.presentation.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import ru.pomoshchnik.app.core.voice.VoiceState
import ru.pomoshchnik.app.domain.model.ChatMessage
import ru.pomoshchnik.app.domain.model.ChatSessionSummary
import ru.pomoshchnik.app.domain.model.MessageRole
import ru.pomoshchnik.app.domain.model.PendingConfirmation
import ru.pomoshchnik.app.domain.model.SourceLink
import ru.pomoshchnik.app.presentation.components.ConfirmationCard

@Composable
fun ChatScreen(
    draftText: String,
    onDraftChange: (String) -> Unit,
    messages: List<ChatMessage>,
    sessions: List<ChatSessionSummary>,
    chatSearchQuery: String,
    onChatSearchQueryChange: (String) -> Unit,
    onSelectSession: (Long) -> Unit,
    onNewChat: () -> Unit,
    onDeleteSession: (Long) -> Unit,
    onClearAllChats: () -> Unit,
    voiceState: VoiceState,
    isGenerating: Boolean,
    pendingConfirmation: PendingConfirmation?,
    recentItemsSummary: List<String>,
    onSend: () -> Unit,
    onStopGeneration: () -> Unit,
    onMicClick: () -> Unit,
    onSpeakText: (String) -> Unit,
    onQuickCreateReminder: () -> Unit,
    onQuickCreateNote: () -> Unit,
    onQuickCreateCalendarEvent: () -> Unit,
    onExpandMessage: (Long) -> Unit,
    onConfirmAction: (PendingConfirmation) -> Unit,
    onEditAction: (PendingConfirmation) -> Unit,
    onDismissAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showHistoryDialog by remember { mutableStateOf(false) }
    var showQuickAddDialog by remember { mutableStateOf(false) }
    var activeSources by remember { mutableStateOf<List<SourceLink>?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Верхняя панель чата
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Помощник", style = MaterialTheme.typography.titleLarge)
            Row {
                IconButton(onClick = { showHistoryDialog = true }) {
                    Icon(Icons.Default.History, contentDescription = "История чатов")
                }
                IconButton(onClick = onNewChat) {
                    Icon(Icons.Default.Add, contentDescription = "Новый диалог")
                }
            }
        }

        VoiceStatusBanner(voiceState)

        if (messages.isEmpty() && recentItemsSummary.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Недавнее", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            recentItemsSummary.forEach { item ->
                ElevatedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Text(
                        text = item,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                MessageCard(
                    msg = msg,
                    onExpand = { onExpandMessage(msg.id) },
                    onSpeak = {
                        val toRead = if (msg.isExpanded && !msg.detailedText.isNullOrBlank()) {
                            msg.detailedText
                        } else {
                            msg.shortText
                        }
                        onSpeakText(toRead)
                    },
                    onShowSources = { activeSources = msg.sources }
                )
            }
        }

        pendingConfirmation?.let { pending ->
            Spacer(Modifier.height(8.dp))
            ConfirmationCard(
                confirmation = pending,
                onConfirm = { onConfirmAction(pending) },
                onEdit = { onEditAction(pending) },
                onCancel = onDismissAction
            )
            Spacer(Modifier.height(8.dp))
        }

        // Поле ввода «Чем помочь?» + кнопки «+» и микрофона
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        ) {
            IconButton(onClick = { showQuickAddDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Быстрое создание")
            }
            OutlinedTextField(
                value = draftText,
                onValueChange = onDraftChange,
                placeholder = { Text("Чем помочь?") },
                modifier = Modifier.weight(1f),
                maxLines = 4
            )
            Spacer(Modifier.width(4.dp))
            if (isGenerating) {
                IconButton(onClick = onStopGeneration) {
                    Icon(Icons.Default.Stop, contentDescription = "Остановить генерацию")
                }
            } else if (draftText.isNotBlank()) {
                FilledIconButton(onClick = onSend) {
                    Icon(Icons.Default.Send, contentDescription = "Отправить")
                }
            } else {
                FilledIconButton(onClick = onMicClick) {
                    Icon(Icons.Default.Mic, contentDescription = "Голосовой ввод")
                }
            }
        }
    }

    if (showQuickAddDialog) {
        AlertDialog(
            onDismissRequest = { showQuickAddDialog = false },
            title = { Text("Быстрое создание") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            showQuickAddDialog = false
                            onQuickCreateReminder()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Напоминание или задача")
                    }
                    TextButton(
                        onClick = {
                            showQuickAddDialog = false
                            onQuickCreateNote()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Заметка или список покупок")
                    }
                    TextButton(
                        onClick = {
                            showQuickAddDialog = false
                            onQuickCreateCalendarEvent()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Событие в календаре (с подтверждением)")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQuickAddDialog = false }) {
                    Text("Закрыть")
                }
            }
        )
    }

    if (showHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            title = { Text("История чатов") },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = chatSearchQuery,
                        onValueChange = onChatSearchQueryChange,
                        label = { Text("Поиск по чатам") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    if (sessions.isEmpty()) {
                        Text("Диалогов пока нет.", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(240.dp)
                        ) {
                            items(sessions, key = { it.sessionId }) { session ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onSelectSession(session.sessionId)
                                            showHistoryDialog = false
                                        }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = session.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { onDeleteSession(session.sessionId) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Удалить диалог")
                                    }
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                }
            },
            dismissButton = {
                if (sessions.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            onClearAllChats()
                            showHistoryDialog = false
                        }
                    ) {
                        Text("Удалить всю историю")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHistoryDialog = false }) {
                    Text("Закрыть")
                }
            }
        )
    }

    activeSources?.let { sources ->
        val uriHandler = LocalUriHandler.current
        AlertDialog(
            onDismissRequest = { activeSources = null },
            title = { Text("Источники") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    sources.forEach { link ->
                        TextButton(
                            onClick = {
                                runCatching { uriHandler.openUri(link.url) }
                            }
                        ) {
                            Text("${link.title}\n${link.url}")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { activeSources = null }) {
                    Text("Закрыть")
                }
            }
        )
    }
}

@Composable
private fun VoiceStatusBanner(state: VoiceState) {
    val text = when (state) {
        VoiceState.Idle -> return
        VoiceState.Listening -> "Слушает..."
        VoiceState.Thinking -> "Думает..."
        VoiceState.Speaking -> "Говорит..."
        is VoiceState.Error -> state.message
    }
    Surface(
        color = if (state is VoiceState.Error) MaterialTheme.colorScheme.errorContainer
        else MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun MessageCard(
    msg: ChatMessage,
    onExpand: () -> Unit,
    onSpeak: () -> Unit,
    onShowSources: () -> Unit
) {
    val containerColor = if (msg.role == MessageRole.USER) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }

    Surface(
        color = containerColor,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            val displayed = if (msg.isExpanded && !msg.detailedText.isNullOrBlank()) {
                "${msg.shortText}\n\n${msg.detailedText}"
            } else {
                msg.shortText
            }
            Text(
                text = displayed,
                style = MaterialTheme.typography.bodyLarge
            )
            if (msg.role == MessageRole.ASSISTANT) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!msg.detailedText.isNullOrBlank() && !msg.isExpanded) {
                        TextButton(onClick = onExpand) {
                            Text("Подробнее")
                        }
                    }
                    if (msg.sources.isNotEmpty()) {
                        TextButton(onClick = onShowSources) {
                            Text("Источники (${msg.sources.size})")
                        }
                    }
                    IconButton(onClick = onSpeak) {
                        Icon(Icons.Default.VolumeUp, contentDescription = "Озвучить ответ")
                    }
                }
            }
        }
    }
}

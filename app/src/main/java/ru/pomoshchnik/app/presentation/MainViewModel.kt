package ru.pomoshchnik.app.presentation

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.pomoshchnik.app.PomoshchnikApp
import ru.pomoshchnik.app.core.error.AppError
import ru.pomoshchnik.app.core.ocr.TextRecognitionManager
import ru.pomoshchnik.app.core.security.SensitiveDataFilter
import ru.pomoshchnik.app.core.voice.VoiceState
import ru.pomoshchnik.app.data.backup.AppBackupPayload
import ru.pomoshchnik.app.domain.assistant.AssistantRouter
import ru.pomoshchnik.app.domain.model.AppSettings
import ru.pomoshchnik.app.domain.model.AppThemeMode
import ru.pomoshchnik.app.domain.model.AuditLogEntry
import ru.pomoshchnik.app.domain.model.ChatMessage
import ru.pomoshchnik.app.domain.model.ChatSessionSummary
import ru.pomoshchnik.app.domain.model.ChecklistItem
import ru.pomoshchnik.app.domain.model.DangerousActionType
import ru.pomoshchnik.app.domain.model.MemoryCategory
import ru.pomoshchnik.app.domain.model.MemoryEntry
import ru.pomoshchnik.app.domain.model.MessageRole
import ru.pomoshchnik.app.domain.model.Note
import ru.pomoshchnik.app.domain.model.NoteType
import ru.pomoshchnik.app.domain.model.PendingConfirmation
import ru.pomoshchnik.app.domain.model.Reminder
import ru.pomoshchnik.app.domain.model.RepeatRule
import ru.pomoshchnik.app.domain.model.SourceLink
import ru.pomoshchnik.app.domain.parser.RussianDateTimeParser
import java.util.UUID

sealed interface UiEffect {
    data class ShowMessage(val message: String) : UiEffect
    data class OpenCalendarEvent(val title: String) : UiEffect
    data class OpenSmsComposer(val body: String) : UiEffect
    data class OpenDialer(val query: String) : UiEffect
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PomoshchnikApp
    private val dateTimeParser = RussianDateTimeParser()

    private val router = AssistantRouter(
        dateTimeParser = dateTimeParser,
        localLlmAnswer = { query, history -> app.localLlmEngine.generate(query, history) },
        webSearchAnswer = { query ->
            val r = app.webSearchClient.search(query)
            Triple(r.shortText, r.detailedText, r.sources)
        },
        searchNotesOffline = { query -> app.noteRepository.searchOnce(query) }
    )

    private val _currentSessionId = MutableStateFlow(System.currentTimeMillis())
    val currentSessionId: StateFlow<Long> = _currentSessionId.asStateFlow()

    private val _chatSearchQuery = MutableStateFlow("")
    val chatSearchQuery: StateFlow<String> = _chatSearchQuery.asStateFlow()

    private val _noteSearchQuery = MutableStateFlow("")
    val noteSearchQuery: StateFlow<String> = _noteSearchQuery.asStateFlow()

    private val _draftText = MutableStateFlow(app.settingsStorage.loadDraft())
    val draftText: StateFlow<String> = _draftText.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _fatalError = MutableStateFlow<String?>(null)
    val fatalError: StateFlow<String?> = _fatalError.asStateFlow()

    private val _ocrDraftText = MutableStateFlow<String?>(null)
    val ocrDraftText: StateFlow<String?> = _ocrDraftText.asStateFlow()

    private val _ocrInfoMessage = MutableStateFlow<String?>(null)
    val ocrInfoMessage: StateFlow<String?> = _ocrInfoMessage.asStateFlow()

    private val _isOcrBusy = MutableStateFlow(false)
    val isOcrBusy: StateFlow<Boolean> = _isOcrBusy.asStateFlow()

    private val _effects = MutableSharedFlow<UiEffect>()
    val effects: SharedFlow<UiEffect> = _effects.asSharedFlow()

    val settings: StateFlow<AppSettings> = app.settingsStorage.settings
    val voiceState: StateFlow<VoiceState> = app.voiceManager.state
    val availableVoices: StateFlow<List<String>> = app.voiceManager.availableVoices

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val messages: StateFlow<List<ChatMessage>> = _currentSessionId
        .flatMapLatest { sessionId -> app.chatRepository.observeMessages(sessionId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val chatSessions: StateFlow<List<ChatSessionSummary>> = _chatSearchQuery
        .flatMapLatest { q -> app.chatRepository.observeSessions(q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val reminders: StateFlow<List<Reminder>> = app.reminderRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val notes: StateFlow<List<Note>> = _noteSearchQuery
        .flatMapLatest { q -> app.noteRepository.observeSearch(q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val memoryEntries: StateFlow<List<MemoryEntry>> = app.memoryRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val auditLogs: StateFlow<List<AuditLogEntry>> = app.auditRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentItemsSummary: StateFlow<List<String>> = combine(reminders, notes) { remList, noteList ->
        val activeReminders = remList.filter { !it.isCompleted }.take(2).map { "Напоминание: ${it.title}" }
        val latestNotes = noteList.take(2).map { "${it.type.titleRu}: ${it.title}" }
        activeReminders + latestNotes
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var generationJob: Job? = null

    init {
        val current = settings.value
        app.voiceManager.setSpeechRate(current.speechRate)
        app.voiceManager.setVoice(current.voiceName)
    }

    fun onDraftChange(text: String) {
        _draftText.value = text
        app.settingsStorage.saveDraft(text)
    }

    fun sendCurrentDraft() {
        val text = _draftText.value.trim()
        if (text.isBlank()) return
        sendMessage(text, cloudConsentGranted = false)
    }

    fun sendMessage(query: String, cloudConsentGranted: Boolean = false) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return

        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            _isGenerating.value = true
            app.voiceManager.setThinking()
            val savedDraft = _draftText.value
            try {
                val sessionId = _currentSessionId.value
                val historySnapshot = messages.value
                val isSensitive = SensitiveDataFilter.containsSensitiveData(trimmed)

                app.chatRepository.saveMessage(
                    ChatMessage(
                        sessionId = sessionId,
                        role = MessageRole.USER,
                        shortText = if (isSensitive) "[Скрыто: чувствительные данные]" else trimmed
                    )
                )
                onDraftChange("")

                if (isSensitive) {
                    app.auditRepository.log("Фильтр безопасности", "Заблокировано сохранение чувствительных данных в чате")
                }

                // Небольшая пауза позволяет пользователю отменить генерацию
                delay(150)

                val reply = router.handleQuery(
                    query = trimmed,
                    history = historySnapshot,
                    isInternetEnabled = settings.value.isInternetEnabled,
                    hasNetworkConnection = app.networkMonitor.hasInternetConnection(),
                    cloudConsentGranted = cloudConsentGranted
                )

                reply.createdReminder?.let { reminder ->
                    saveReminderInternal(reminder)
                }

                _pendingConfirmation.value = reply.confirmation

                app.chatRepository.saveMessage(
                    ChatMessage(
                        sessionId = sessionId,
                        role = MessageRole.ASSISTANT,
                        shortText = reply.shortText,
                        detailedText = reply.detailedText,
                        sources = reply.sources
                    )
                )

                if (settings.value.autoSpeak) {
                    app.voiceManager.speak(reply.shortText)
                } else {
                    app.voiceManager.setIdle()
                }
            } catch (_: CancellationException) {
                app.voiceManager.setIdle()
                _effects.emit(UiEffect.ShowMessage("Генерация остановлена"))
            } catch (e: Exception) {
                // Сохраняем черновик при сбое
                onDraftChange(savedDraft.ifBlank { trimmed })
                app.voiceManager.setIdle()
                _fatalError.value = AppError.Unexpected(e.localizedMessage).userMessage
            } finally {
                _isGenerating.value = false
            }
        }
    }

    fun stopGeneration() {
        generationJob?.cancel()
        generationJob = null
        _isGenerating.value = false
        app.voiceManager.stopSpeaking()
        app.voiceManager.setIdle()
    }

    fun clearFatalError() {
        _fatalError.value = null
    }

    fun startVoiceInput() {
        app.voiceManager.startListening { recognizedText ->
            onDraftChange(recognizedText)
            sendMessage(recognizedText)
        }
    }

    fun onMicrophonePermissionDenied() {
        app.voiceManager.setError(AppError.NoMicrophonePermission.userMessage)
        viewModelScope.launch {
            _effects.emit(UiEffect.ShowMessage(AppError.NoMicrophonePermission.userMessage))
        }
    }

    fun onCameraPermissionDenied() {
        viewModelScope.launch {
            _effects.emit(UiEffect.ShowMessage(AppError.NoCameraPermission.userMessage))
        }
    }

    fun speakText(text: String) {
        app.voiceManager.speak(text)
    }

    fun stopSpeaking() {
        app.voiceManager.stopSpeaking()
    }

    fun expandMessage(messageId: Long) {
        viewModelScope.launch {
            app.chatRepository.updateExpanded(messageId, true)
        }
    }

    fun startNewChat() {
        _currentSessionId.value = System.currentTimeMillis()
        _pendingConfirmation.value = null
    }

    fun selectChatSession(sessionId: Long) {
        _currentSessionId.value = sessionId
        _pendingConfirmation.value = null
    }

    fun onChatSearchQueryChange(query: String) {
        _chatSearchQuery.value = query
    }

    fun deleteChatSession(sessionId: Long) {
        viewModelScope.launch {
            app.chatRepository.deleteSession(sessionId)
            app.auditRepository.log("Удаление диалога", "Удалён диалог #$sessionId")
            if (_currentSessionId.value == sessionId) {
                _currentSessionId.value = System.currentTimeMillis()
            }
        }
    }

    fun clearAllChats() {
        viewModelScope.launch {
            app.chatRepository.clearAll()
            app.auditRepository.log("Очистка истории чатов", "Вся история диалогов удалена")
            _currentSessionId.value = System.currentTimeMillis()
        }
    }

    fun confirmPendingAction(confirmation: PendingConfirmation) {
        _pendingConfirmation.value = null
        viewModelScope.launch {
            when (confirmation) {
                is PendingConfirmation.MemoryProposal -> {
                    if (SensitiveDataFilter.containsSensitiveData(confirmation.fact)) {
                        app.auditRepository.log("Сохранение в память", "Заблокировано: чувствительные данные")
                        _effects.emit(UiEffect.ShowMessage("Чувствительные данные не сохраняются в память"))
                        return@launch
                    }
                    app.memoryRepository.upsert(
                        MemoryEntry(category = confirmation.category, fact = confirmation.fact)
                    )
                    app.auditRepository.log(
                        "Сохранение в память (${confirmation.category.titleRu})",
                        "Сохранено по подтверждению пользователя"
                    )
                    _effects.emit(UiEffect.ShowMessage("Факт сохранён в локальную память"))
                }

                is PendingConfirmation.CloudContextWarning -> {
                    app.auditRepository.log("Запрос в интернет", "Подтверждён пользователем: ${confirmation.query.take(40)}")
                    sendMessage(confirmation.query, cloudConsentGranted = true)
                }

                is PendingConfirmation.DangerousAction -> {
                    app.auditRepository.log(
                        confirmation.actionType.titleRu,
                        "Подтверждено пользователем: ${confirmation.promptText}"
                    )
                    when (confirmation.actionType) {
                        DangerousActionType.CREATE_CALENDAR_EVENT -> {
                            val title = confirmation.payload["title"] ?: confirmation.promptText
                            _effects.emit(UiEffect.OpenCalendarEvent(title))
                        }
                        DangerousActionType.SEND_MESSAGE -> {
                            val body = confirmation.payload["raw"] ?: confirmation.promptText
                            _effects.emit(UiEffect.OpenSmsComposer(body))
                        }
                        DangerousActionType.CALL_CONTACT -> {
                            val raw = confirmation.payload["raw"] ?: ""
                            _effects.emit(UiEffect.OpenDialer(raw))
                        }
                        DangerousActionType.PURCHASE_OR_PUBLISH -> {
                            _effects.emit(UiEffect.ShowMessage("Действие подтверждено. Выполните его в соответствующем приложении."))
                        }
                    }
                }
            }
        }
    }

    fun editPendingAction(confirmation: PendingConfirmation) {
        _pendingConfirmation.value = null
        if (confirmation is PendingConfirmation.DangerousAction) {
            val raw = confirmation.payload["raw"] ?: confirmation.payload["title"] ?: ""
            if (raw.isNotBlank()) {
                onDraftChange(raw)
            }
        }
    }

    fun dismissPendingAction() {
        val current = _pendingConfirmation.value
        _pendingConfirmation.value = null
        if (current != null) {
            viewModelScope.launch {
                app.auditRepository.log("Отмена действия", "Пользователь отклонил запрос подтверждения")
            }
        }
    }

    // --- Напоминания и календарь ---

    fun requestCalendarEventConfirmation(title: String) {
        _pendingConfirmation.value = PendingConfirmation.DangerousAction(
            id = "cal_${System.currentTimeMillis()}",
            promptText = "Создать событие в календаре: «$title»?",
            actionType = DangerousActionType.CREATE_CALENDAR_EVENT,
            payload = mapOf("title" to title)
        )
    }

    fun createReminderManual(
        title: String,
        note: String,
        triggerAtMillis: Long,
        repeatRule: RepeatRule
    ) {
        viewModelScope.launch {
            try {
                saveReminderInternal(
                    Reminder(
                        title = title.trim(),
                        note = note.trim(),
                        triggerAtMillis = triggerAtMillis,
                        repeatRule = repeatRule
                    )
                )
                _effects.emit(UiEffect.ShowMessage("Напоминание сохранено"))
            } catch (_: Exception) {
                _effects.emit(UiEffect.ShowMessage(AppError.ReminderSaveFailed.userMessage))
            }
        }
    }

    private suspend fun saveReminderInternal(reminder: Reminder) {
        val id = app.reminderRepository.upsert(reminder)
        val saved = reminder.copy(id = id)
        app.reminderScheduler.schedule(saved)
        app.auditRepository.log("Создание напоминания", "«${saved.title}» (${saved.repeatRule.titleRu})")
    }

    fun toggleReminderCompleted(reminder: Reminder) {
        viewModelScope.launch {
            val nextCompleted = !reminder.isCompleted
            if (nextCompleted && reminder.repeatRule != RepeatRule.NONE) {
                val nextMillis = dateTimeParser.nextOccurrenceMillis(reminder.triggerAtMillis, reminder.repeatRule)
                if (nextMillis != null) {
                    val rescheduled = reminder.copy(triggerAtMillis = nextMillis, isCompleted = false)
                    app.reminderRepository.upsert(rescheduled)
                    app.reminderScheduler.schedule(rescheduled)
                    app.auditRepository.log("Повтор напоминания", "Перенесено на следующий цикл: «${reminder.title}»")
                    _effects.emit(UiEffect.ShowMessage("Повторяющееся напоминание перенесено на следующий срок"))
                    return@launch
                }
            }
            val updated = reminder.copy(isCompleted = nextCompleted)
            app.reminderRepository.upsert(updated)
            if (nextCompleted) {
                app.reminderScheduler.cancel(reminder.id)
            } else {
                app.reminderScheduler.schedule(updated)
            }
        }
    }

    fun snoozeReminder(reminder: Reminder, delayMinutes: Long) {
        viewModelScope.launch {
            val newTime = maxOf(System.currentTimeMillis(), reminder.triggerAtMillis) + delayMinutes * 60_000L
            val updated = reminder.copy(triggerAtMillis = newTime, isCompleted = false)
            app.reminderRepository.upsert(updated)
            app.reminderScheduler.schedule(updated)
            app.auditRepository.log("Отложено напоминание", "«${reminder.title}» (+$delayMinutes мин)")
            _effects.emit(UiEffect.ShowMessage("Напоминание отложено"))
        }
    }

    fun deleteReminder(reminder: Reminder) {
        viewModelScope.launch {
            app.reminderRepository.delete(reminder.id)
            app.reminderScheduler.cancel(reminder.id)
            app.auditRepository.log("Удаление напоминания", "«${reminder.title}»")
        }
    }

    // --- Заметки, списки и OCR ---

    fun onNoteSearchQueryChange(query: String) {
        _noteSearchQuery.value = query
    }

    fun saveNote(
        id: Long = 0,
        title: String,
        content: String,
        type: NoteType,
        items: List<ChecklistItem> = emptyList(),
        isPinned: Boolean = false
    ) {
        viewModelScope.launch {
            if (SensitiveDataFilter.containsSensitiveData("$title $content")) {
                _effects.emit(UiEffect.ShowMessage("Чувствительные данные (пароли, карты, коды) не сохраняются"))
                return@launch
            }
            try {
                app.noteRepository.upsert(
                    Note(
                        id = id,
                        title = title.trim().ifBlank { type.titleRu },
                        content = content.trim(),
                        type = type,
                        items = items,
                        isPinned = isPinned,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                app.auditRepository.log("Сохранение заметки", "«${title.ifBlank { type.titleRu }}»")
            } catch (_: Exception) {
                _effects.emit(UiEffect.ShowMessage(AppError.NoteSaveFailed.userMessage))
            }
        }
    }

    fun toggleNotePinned(note: Note) {
        viewModelScope.launch {
            app.noteRepository.upsert(note.copy(isPinned = !note.isPinned, updatedAt = System.currentTimeMillis()))
        }
    }

    fun toggleChecklistItem(note: Note, itemId: String) {
        viewModelScope.launch {
            val updatedItems = note.items.map { item ->
                if (item.id == itemId) item.copy(isChecked = !item.isChecked) else item
            }
            app.noteRepository.upsert(note.copy(items = updatedItems, updatedAt = System.currentTimeMillis()))
        }
    }

    fun addChecklistItem(note: Note, itemText: String) {
        val trimmed = itemText.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            val newItem = ChecklistItem(id = UUID.randomUUID().toString(), text = trimmed)
            app.noteRepository.upsert(
                note.copy(items = note.items + newItem, updatedAt = System.currentTimeMillis())
            )
        }
    }

    fun deleteNote(note: Note) {
        viewModelScope.launch {
            app.noteRepository.delete(note.id)
            app.auditRepository.log("Удаление заметки", "«${note.title}»")
        }
    }

    fun recognizePhoto(bitmap: Bitmap) {
        viewModelScope.launch {
            _isOcrBusy.value = true
            val result = app.ocrManager.recognizeText(bitmap)
            _isOcrBusy.value = false
            _ocrDraftText.value = result.text
            _ocrInfoMessage.value = result.errorMessage
            app.auditRepository.log(
                "Распознавание текста с фото",
                if (result.text.isNotBlank()) "Распознано ${result.text.length} символов" else result.errorMessage ?: "Пусто"
            )
        }
    }

    fun updateOcrDraftText(text: String) {
        _ocrDraftText.value = text
    }

    fun dismissOcrDialog() {
        _ocrDraftText.value = null
        _ocrInfoMessage.value = null
    }

    fun saveOcrAsNote(title: String, text: String) {
        saveNote(title = title.ifBlank { "Заметка с фото" }, content = text, type = NoteType.QUICK_NOTE)
        dismissOcrDialog()
        viewModelScope.launch { _effects.emit(UiEffect.ShowMessage("Текст сохранён как заметка")) }
    }

    fun addOcrItemsToShoppingList(text: String) {
        val extracted = TextRecognitionManager.extractShoppingItems(text)
        if (extracted.isEmpty()) {
            viewModelScope.launch { _effects.emit(UiEffect.ShowMessage("Не удалось выделить список продуктов")) }
            return
        }
        val items = extracted.map { ChecklistItem(id = UUID.randomUUID().toString(), text = it) }
        saveNote(
            title = "Покупки по фото",
            content = "",
            type = NoteType.SHOPPING_LIST,
            items = items
        )
        dismissOcrDialog()
        viewModelScope.launch { _effects.emit(UiEffect.ShowMessage("Добавлено позиций в список покупок: ${items.size}")) }
    }

    // --- Память и журнал ---

    fun updateMemoryEntry(entry: MemoryEntry, newFact: String, newCategory: MemoryCategory) {
        val trimmed = newFact.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            if (SensitiveDataFilter.containsSensitiveData(trimmed)) {
                _effects.emit(UiEffect.ShowMessage("Чувствительные данные не могут быть сохранены"))
                return@launch
            }
            app.memoryRepository.upsert(entry.copy(fact = trimmed, category = newCategory))
            app.auditRepository.log("Изменение памяти", "Обновлена запись в разделе «${newCategory.titleRu}»")
        }
    }

    fun deleteMemoryEntry(entry: MemoryEntry) {
        viewModelScope.launch {
            app.memoryRepository.delete(entry.id)
            app.auditRepository.log("Удаление записи памяти", "Раздел «${entry.category.titleRu}»")
        }
    }

    fun clearAllMemory() {
        viewModelScope.launch {
            app.memoryRepository.clearAll()
            app.auditRepository.log("Очистка памяти", "Вся локальная память удалена")
            _effects.emit(UiEffect.ShowMessage("Вся память удалена"))
        }
    }

    fun clearAuditLog() {
        viewModelScope.launch {
            app.auditRepository.clearAll()
            _effects.emit(UiEffect.ShowMessage("Журнал действий очищен"))
        }
    }

    // --- Настройки и JSON-бэкап ---

    private val _llmInstalled = MutableStateFlow(app.mediaPipeEngine.isModelInstalled())
    val llmInstalled: StateFlow<Boolean> = _llmInstalled.asStateFlow()

    private val _llmImporting = MutableStateFlow(false)
    val llmImporting: StateFlow<Boolean> = _llmImporting.asStateFlow()

    fun importLlmModel(input: java.io.InputStream) {
        viewModelScope.launch {
            _llmImporting.value = true
            val result = app.mediaPipeEngine.importModel(input)
            _llmImporting.value = false
            _llmInstalled.value = app.mediaPipeEngine.isModelInstalled()
            app.auditRepository.log(
                "Импорт локальной модели",
                if (result.isSuccess) "Модель установлена" else "Ошибка импорта"
            )
            _effects.emit(
                UiEffect.ShowMessage(
                    if (result.isSuccess) "Локальная модель установлена" else "Не удалось импортировать модель"
                )
            )
        }
    }

    fun deleteLlmModel() {
        app.mediaPipeEngine.deleteModel()
        _llmInstalled.value = false
        viewModelScope.launch { _effects.emit(UiEffect.ShowMessage("Локальная модель удалена")) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        app.settingsStorage.update { it.copy(themeMode = mode) }
    }

    fun setVoiceName(name: String) {
        app.settingsStorage.update { it.copy(voiceName = name) }
        app.voiceManager.setVoice(name)
    }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.5f, 2.0f)
        app.settingsStorage.update { it.copy(speechRate = clamped) }
        app.voiceManager.setSpeechRate(clamped)
    }

    fun setAutoSpeak(enabled: Boolean) {
        app.settingsStorage.update { it.copy(autoSpeak = enabled) }
    }

    fun setInternetEnabled(enabled: Boolean) {
        app.settingsStorage.update { it.copy(isInternetEnabled = enabled) }
        viewModelScope.launch {
            app.auditRepository.log(
                "Доступ к интернету",
                if (enabled) "Включён пользователем" else "Отключён пользователем"
            )
        }
    }

    fun buildBackupJson(): String {
        val payload = AppBackupPayload(
            reminders = reminders.value,
            notes = notes.value,
            memory = memoryEntries.value
        )
        return app.jsonBackupManager.exportToJson(payload)
    }

    fun importBackupJson(rawJson: String) {
        viewModelScope.launch {
            val parsed = app.jsonBackupManager.importFromJson(rawJson)
            parsed.onSuccess { payload ->
                payload.reminders.forEach { r ->
                    saveReminderInternal(r.copy(id = 0))
                }
                payload.notes.forEach { n ->
                    app.noteRepository.upsert(n.copy(id = 0))
                }
                payload.memory.forEach { m ->
                    if (!SensitiveDataFilter.containsSensitiveData(m.fact)) {
                        app.memoryRepository.upsert(m.copy(id = 0))
                    }
                }
                app.auditRepository.log(
                    "Импорт JSON",
                    "Импортировано: напоминаний ${payload.reminders.size}, заметок ${payload.notes.size}, памяти ${payload.memory.size}"
                )
                _effects.emit(UiEffect.ShowMessage("Данные успешно импортированы"))
            }.onFailure {
                _effects.emit(UiEffect.ShowMessage(AppError.BackupImportFailed.userMessage))
            }
        }
    }

    fun deleteAllData() {
        viewModelScope.launch {
            reminders.value.forEach { app.reminderScheduler.cancel(it.id) }
            app.chatRepository.clearAll()
            app.reminderRepository.clearAll()
            app.noteRepository.clearAll()
            app.memoryRepository.clearAll()
            app.auditRepository.clearAll()
            app.settingsStorage.clearAll()
            _draftText.value = ""
            _pendingConfirmation.value = null
            _currentSessionId.value = System.currentTimeMillis()
            _effects.emit(UiEffect.ShowMessage("Все данные приложения удалены"))
        }
    }

    override fun onCleared() {
        super.onCleared()
        app.voiceManager.stopSpeaking()
    }
}

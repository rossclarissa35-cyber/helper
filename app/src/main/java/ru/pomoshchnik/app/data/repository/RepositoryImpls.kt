package ru.pomoshchnik.app.data.repository

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import ru.pomoshchnik.app.core.security.TextEncryptor
import ru.pomoshchnik.app.data.local.AuditDao
import ru.pomoshchnik.app.data.local.AuditLogEntity
import ru.pomoshchnik.app.data.local.ChatDao
import ru.pomoshchnik.app.data.local.ChatMessageEntity
import ru.pomoshchnik.app.data.local.EncryptedMemoryEntity
import ru.pomoshchnik.app.data.local.MemoryDao
import ru.pomoshchnik.app.data.local.NoteDao
import ru.pomoshchnik.app.data.local.NoteEntity
import ru.pomoshchnik.app.data.local.ReminderDao
import ru.pomoshchnik.app.data.local.ReminderEntity
import ru.pomoshchnik.app.domain.model.AppSettings
import ru.pomoshchnik.app.domain.model.AppThemeMode
import ru.pomoshchnik.app.domain.model.AuditLogEntry
import ru.pomoshchnik.app.domain.model.ChatMessage
import ru.pomoshchnik.app.domain.model.ChatSessionSummary
import ru.pomoshchnik.app.domain.model.ChecklistItem
import ru.pomoshchnik.app.domain.model.MemoryCategory
import ru.pomoshchnik.app.domain.model.MemoryEntry
import ru.pomoshchnik.app.domain.model.MessageRole
import ru.pomoshchnik.app.domain.model.Note
import ru.pomoshchnik.app.domain.model.NoteType
import ru.pomoshchnik.app.domain.model.Reminder
import ru.pomoshchnik.app.domain.model.RepeatRule
import ru.pomoshchnik.app.domain.model.SourceLink
import ru.pomoshchnik.app.domain.repository.AuditRepository
import ru.pomoshchnik.app.domain.repository.ChatRepository
import ru.pomoshchnik.app.domain.repository.MemoryRepository
import ru.pomoshchnik.app.domain.repository.NoteRepository
import ru.pomoshchnik.app.domain.repository.ReminderRepository

private val repoJson = Json { ignoreUnknownKeys = true }

class RoomChatRepository(private val dao: ChatDao) : ChatRepository {
    override fun observeMessages(sessionId: Long): Flow<List<ChatMessage>> =
        dao.observeBySession(sessionId).map { list -> list.map { it.toDomain() } }

    override fun observeSessions(query: String): Flow<List<ChatSessionSummary>> =
        dao.observeAllMessages().map { all ->
            val q = query.trim().lowercase()
            all.groupBy { it.sessionId }
                .mapNotNull { (sessionId, messages) ->
                    val matches = q.isBlank() || messages.any {
                        it.shortText.lowercase().contains(q) ||
                            (it.detailedText?.lowercase()?.contains(q) == true)
                    }
                    if (!matches) return@mapNotNull null
                    val sorted = messages.sortedBy { it.timestamp }
                    val firstUser = sorted.firstOrNull { it.role == MessageRole.USER.name }?.shortText
                        ?: sorted.first().shortText
                    ChatSessionSummary(
                        sessionId = sessionId,
                        title = firstUser.take(50),
                        lastTimestamp = sorted.maxOf { it.timestamp }
                    )
                }
                .sortedByDescending { it.lastTimestamp }
        }

    override suspend fun saveMessage(message: ChatMessage): Long = dao.insert(message.toEntity())

    override suspend fun updateExpanded(messageId: Long, expanded: Boolean) =
        dao.updateExpanded(messageId, expanded)

    override suspend fun deleteSession(sessionId: Long) = dao.deleteSession(sessionId)

    override suspend fun clearAll() = dao.clearAll()

    private fun ChatMessageEntity.toDomain(): ChatMessage {
        val sources = runCatching {
            repoJson.decodeFromString<List<SourceLink>>(sourcesJson)
        }.getOrDefault(emptyList())
        return ChatMessage(
            id = id,
            sessionId = sessionId,
            role = runCatching { MessageRole.valueOf(role) }.getOrDefault(MessageRole.ASSISTANT),
            shortText = shortText,
            detailedText = detailedText,
            isExpanded = isExpanded,
            sources = sources,
            timestamp = timestamp
        )
    }

    private fun ChatMessage.toEntity(): ChatMessageEntity = ChatMessageEntity(
        id = id,
        sessionId = sessionId,
        role = role.name,
        shortText = shortText,
        detailedText = detailedText,
        isExpanded = isExpanded,
        sourcesJson = repoJson.encodeToString(sources),
        timestamp = timestamp
    )
}

class RoomReminderRepository(private val dao: ReminderDao) : ReminderRepository {
    override fun observeAll(): Flow<List<Reminder>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun upsert(reminder: Reminder): Long = dao.upsert(reminder.toEntity())

    override suspend fun delete(id: Long) = dao.deleteById(id)

    override suspend fun clearAll() = dao.clearAll()

    private fun ReminderEntity.toDomain(): Reminder = Reminder(
        id = id,
        title = title,
        note = note,
        triggerAtMillis = triggerAtMillis,
        repeatRule = runCatching { RepeatRule.valueOf(repeatRule) }.getOrDefault(RepeatRule.NONE),
        isCompleted = isCompleted
    )

    private fun Reminder.toEntity(): ReminderEntity = ReminderEntity(
        id = id,
        title = title,
        note = note,
        triggerAtMillis = triggerAtMillis,
        repeatRule = repeatRule.name,
        isCompleted = isCompleted
    )
}

class RoomNoteRepository(private val dao: NoteDao) : NoteRepository {
    override fun observeSearch(query: String): Flow<List<Note>> =
        dao.search(query).map { list -> list.map { it.toDomain() } }

    override suspend fun searchOnce(query: String): List<Note> =
        dao.searchOnce(query).map { it.toDomain() }

    override suspend fun upsert(note: Note): Long = dao.upsert(note.toEntity())

    override suspend fun delete(id: Long) = dao.deleteById(id)

    override suspend fun clearAll() = dao.clearAll()

    private fun NoteEntity.toDomain(): Note {
        val items = runCatching {
            repoJson.decodeFromString<List<ChecklistItem>>(itemsJson)
        }.getOrDefault(emptyList())
        return Note(
            id = id,
            title = title,
            content = content,
            type = runCatching { NoteType.valueOf(type) }.getOrDefault(NoteType.QUICK_NOTE),
            items = items,
            isPinned = isPinned,
            updatedAt = updatedAt
        )
    }

    private fun Note.toEntity(): NoteEntity = NoteEntity(
        id = id,
        title = title,
        content = content,
        type = type.name,
        itemsJson = repoJson.encodeToString(items),
        isPinned = isPinned,
        updatedAt = updatedAt
    )
}

class RoomMemoryRepository(
    private val dao: MemoryDao,
    private val encryptor: TextEncryptor
) : MemoryRepository {
    override fun observeAll(): Flow<List<MemoryEntry>> =
        dao.observeAll().map { list ->
            list.mapNotNull { entity ->
                val decrypted = runCatching { encryptor.decrypt(entity.encryptedFact) }.getOrNull()
                    ?: return@mapNotNull null
                MemoryEntry(
                    id = entity.id,
                    category = runCatching { MemoryCategory.valueOf(entity.category) }
                        .getOrDefault(MemoryCategory.PREFERENCES),
                    fact = decrypted,
                    createdAt = entity.createdAt
                )
            }
        }

    override suspend fun upsert(entry: MemoryEntry): Long {
        val encrypted = encryptor.encrypt(entry.fact)
        return dao.upsert(
            EncryptedMemoryEntity(
                id = entry.id,
                category = entry.category.name,
                encryptedFact = encrypted,
                createdAt = entry.createdAt
            )
        )
    }

    override suspend fun delete(id: Long) = dao.deleteById(id)

    override suspend fun clearAll() = dao.clearAll()
}

class RoomAuditRepository(private val dao: AuditDao) : AuditRepository {
    override fun observeAll(): Flow<List<AuditLogEntry>> =
        dao.observeAll().map { list ->
            list.map {
                AuditLogEntry(
                    id = it.id,
                    action = it.action,
                    result = it.result,
                    timestamp = it.timestamp
                )
            }
        }

    override suspend fun log(action: String, result: String) {
        dao.insert(
            AuditLogEntity(
                action = action,
                result = result,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    override suspend fun clearAll() = dao.clearAll()
}

class SettingsStorage(context: Context) {
    private val prefs = context.getSharedPreferences("pomoshchnik_settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun load(): AppSettings = AppSettings(
        themeMode = runCatching {
            AppThemeMode.valueOf(prefs.getString(KEY_THEME, AppThemeMode.SYSTEM.name) ?: AppThemeMode.SYSTEM.name)
        }.getOrDefault(AppThemeMode.SYSTEM),
        voiceName = prefs.getString(KEY_VOICE, "По умолчанию (RU)") ?: "По умолчанию (RU)",
        speechRate = prefs.getFloat(KEY_RATE, 1.0f),
        autoSpeak = prefs.getBoolean(KEY_AUTO_SPEAK, false),
        isInternetEnabled = prefs.getBoolean(KEY_INTERNET, false)
    )

    fun update(transform: (AppSettings) -> AppSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        prefs.edit()
            .putString(KEY_THEME, updated.themeMode.name)
            .putString(KEY_VOICE, updated.voiceName)
            .putFloat(KEY_RATE, updated.speechRate)
            .putBoolean(KEY_AUTO_SPEAK, updated.autoSpeak)
            .putBoolean(KEY_INTERNET, updated.isInternetEnabled)
            .apply()
    }

    fun saveDraft(text: String) {
        prefs.edit().putString(KEY_DRAFT, text).apply()
    }

    fun loadDraft(): String = prefs.getString(KEY_DRAFT, "").orEmpty()

    fun clearAll() {
        prefs.edit().clear().apply()
        _settings.value = AppSettings()
    }

    companion object {
        private const val KEY_THEME = "theme_mode"
        private const val KEY_VOICE = "voice_name"
        private const val KEY_RATE = "speech_rate"
        private const val KEY_AUTO_SPEAK = "auto_speak"
        private const val KEY_INTERNET = "internet_enabled"
        private const val KEY_DRAFT = "chat_draft"
    }
}

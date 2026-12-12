package ru.pomoshchnik.app.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.pomoshchnik.app.domain.model.AuditLogEntry
import ru.pomoshchnik.app.domain.model.ChatMessage
import ru.pomoshchnik.app.domain.model.ChatSessionSummary
import ru.pomoshchnik.app.domain.model.MemoryEntry
import ru.pomoshchnik.app.domain.model.Note
import ru.pomoshchnik.app.domain.model.Reminder

interface ChatRepository {
    fun observeMessages(sessionId: Long): Flow<List<ChatMessage>>
    fun observeSessions(query: String = ""): Flow<List<ChatSessionSummary>>
    suspend fun saveMessage(message: ChatMessage): Long
    suspend fun updateExpanded(messageId: Long, expanded: Boolean)
    suspend fun deleteSession(sessionId: Long)
    suspend fun clearAll()
}

interface ReminderRepository {
    fun observeAll(): Flow<List<Reminder>>
    suspend fun upsert(reminder: Reminder): Long
    suspend fun delete(id: Long)
    suspend fun clearAll()
}

interface NoteRepository {
    fun observeSearch(query: String): Flow<List<Note>>
    suspend fun searchOnce(query: String): List<Note>
    suspend fun upsert(note: Note): Long
    suspend fun delete(id: Long)
    suspend fun clearAll()
}

interface MemoryRepository {
    fun observeAll(): Flow<List<MemoryEntry>>
    suspend fun upsert(entry: MemoryEntry): Long
    suspend fun delete(id: Long)
    suspend fun clearAll()
}

interface AuditRepository {
    fun observeAll(): Flow<List<AuditLogEntry>>
    suspend fun log(action: String, result: String)
    suspend fun clearAll()
}

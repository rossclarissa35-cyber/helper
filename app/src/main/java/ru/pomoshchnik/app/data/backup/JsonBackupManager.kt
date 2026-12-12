package ru.pomoshchnik.app.data.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import ru.pomoshchnik.app.domain.model.MemoryEntry
import ru.pomoshchnik.app.domain.model.Note
import ru.pomoshchnik.app.domain.model.Reminder

@Serializable
data class AppBackupPayload(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val reminders: List<Reminder>,
    val notes: List<Note>,
    val memory: List<MemoryEntry>
)

class JsonBackupManager {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    fun exportToJson(payload: AppBackupPayload): String = json.encodeToString(payload)

    fun importFromJson(rawJson: String): Result<AppBackupPayload> = runCatching {
        json.decodeFromString<AppBackupPayload>(rawJson)
    }
}

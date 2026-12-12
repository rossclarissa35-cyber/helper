package ru.pomoshchnik.app.domain.model

import kotlinx.serialization.Serializable

enum class MessageRole { USER, ASSISTANT }

@Serializable
data class SourceLink(
    val title: String,
    val url: String
)

data class ChatSessionSummary(
    val sessionId: Long,
    val title: String,
    val lastTimestamp: Long
)

data class ChatMessage(
    val id: Long = 0,
    val sessionId: Long,
    val role: MessageRole,
    val shortText: String,
    val detailedText: String? = null,
    val isExpanded: Boolean = false,
    val sources: List<SourceLink> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
)

enum class RepeatRule(val titleRu: String) {
    NONE("Без повтора"),
    DAILY("Каждый день"),
    WEEKLY("Каждую неделю"),
    MONTHLY("Каждый месяц")
}

@Serializable
data class Reminder(
    val id: Long = 0,
    val title: String,
    val note: String = "",
    val triggerAtMillis: Long,
    val repeatRule: RepeatRule = RepeatRule.NONE,
    val isCompleted: Boolean = false
)

enum class NoteType(val titleRu: String) {
    QUICK_NOTE("Заметка"),
    SHOPPING_LIST("Список покупок"),
    TASK_LIST("Список задач")
}

@Serializable
data class ChecklistItem(
    val id: String,
    val text: String,
    val isChecked: Boolean = false
)

@Serializable
data class Note(
    val id: Long = 0,
    val title: String,
    val content: String,
    val type: NoteType = NoteType.QUICK_NOTE,
    val items: List<ChecklistItem> = emptyList(),
    val isPinned: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

enum class MemoryCategory(val titleRu: String) {
    PREFERENCES("Предпочтения"),
    IMPORTANT_PEOPLE("Важные люди"),
    HABITS("Привычки"),
    WORK_PROJECTS("Рабочие проекты")
}

@Serializable
data class MemoryEntry(
    val id: Long = 0,
    val category: MemoryCategory,
    val fact: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class AuditLogEntry(
    val id: Long = 0,
    val action: String,
    val result: String,
    val timestamp: Long = System.currentTimeMillis()
)

enum class DangerousActionType(val titleRu: String) {
    SEND_MESSAGE("Отправка сообщения"),
    CALL_CONTACT("Звонок контакту"),
    CREATE_CALENDAR_EVENT("Создание события в календаре"),
    PURCHASE_OR_PUBLISH("Покупка или публикация")
}

sealed interface PendingConfirmation {
    data class MemoryProposal(
        val category: MemoryCategory,
        val fact: String
    ) : PendingConfirmation

    data class DangerousAction(
        val id: String,
        val promptText: String,
        val actionType: DangerousActionType,
        val payload: Map<String, String> = emptyMap()
    ) : PendingConfirmation

    data class CloudContextWarning(
        val query: String,
        val contextSummary: String
    ) : PendingConfirmation
}

enum class AppThemeMode(val titleRu: String) {
    SYSTEM("Системная"),
    LIGHT("Светлая"),
    DARK("Тёмная")
}

data class AppSettings(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val voiceName: String = "По умолчанию (RU)",
    val speechRate: Float = 1.0f,
    val autoSpeak: Boolean = false,
    val isInternetEnabled: Boolean = false
)

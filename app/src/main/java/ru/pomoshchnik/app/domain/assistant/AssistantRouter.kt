package ru.pomoshchnik.app.domain.assistant

import ru.pomoshchnik.app.core.security.SensitiveDataFilter
import ru.pomoshchnik.app.domain.model.ChatMessage
import ru.pomoshchnik.app.domain.model.DangerousActionType
import ru.pomoshchnik.app.domain.model.MemoryCategory
import ru.pomoshchnik.app.domain.model.Note
import ru.pomoshchnik.app.domain.model.PendingConfirmation
import ru.pomoshchnik.app.domain.model.Reminder
import ru.pomoshchnik.app.domain.model.SourceLink
import ru.pomoshchnik.app.domain.parser.RussianDateTimeParser

data class AssistantReply(
    val shortText: String,
    val detailedText: String? = null,
    val sources: List<SourceLink> = emptyList(),
    val confirmation: PendingConfirmation? = null,
    val createdReminder: Reminder? = null
)

class AssistantRouter(
    private val dateTimeParser: RussianDateTimeParser,
    private val localLlmAnswer: suspend (String, List<ChatMessage>) -> Pair<String, String?>,
    private val webSearchAnswer: suspend (String) -> Triple<String, String?, List<SourceLink>>,
    private val searchNotesOffline: suspend (String) -> List<Note> = { emptyList() }
) {
    private val basicDictionary = mapOf(
        "привет" to "Hello",
        "здравствуйте" to "Hello",
        "спасибо" to "Thank you",
        "пожалуйста" to "Please / You're welcome",
        "до свидания" to "Goodbye",
        "пока" to "Bye",
        "да" to "Yes",
        "нет" to "No",
        "доброе утро" to "Good morning",
        "добрый вечер" to "Good evening",
        "спокойной ночи" to "Good night",
        "извините" to "Excuse me / Sorry",
        "сколько стоит" to "How much does it cost?",
        "где находится" to "Where is ...?",
        "помогите" to "Help me",
        "вода" to "Water",
        "еда" to "Food",
        "дом" to "Home",
        "работа" to "Work",
        "hello" to "Привет",
        "thank you" to "Спасибо",
        "goodbye" to "До свидания",
        "yes" to "Да",
        "no" to "Нет"
    )

    suspend fun handleQuery(
        query: String,
        history: List<ChatMessage>,
        isInternetEnabled: Boolean,
        hasNetworkConnection: Boolean,
        cloudConsentGranted: Boolean = false
    ): AssistantReply {
        val trimmed = query.trim()
        val lower = trimmed.lowercase()

        // 1. Защита от отправки/сохранения чувствительных данных
        if (SensitiveDataFilter.containsSensitiveData(trimmed)) {
            return AssistantReply(
                shortText = "Обнаружены чувствительные данные (пароль, номер карты или код). Приложение не хранит и не отправляет их."
            )
        }

        // 2. Опасные действия — только через карточку подтверждения
        if (lower.startsWith("отправь сообщение") || lower.startsWith("напиши ")) {
            return AssistantReply(
                shortText = "Требуется подтверждение перед отправкой сообщения.",
                confirmation = PendingConfirmation.DangerousAction(
                    id = "msg_${System.currentTimeMillis()}",
                    promptText = "Отправить сообщение: «$trimmed»?",
                    actionType = DangerousActionType.SEND_MESSAGE,
                    payload = mapOf("raw" to trimmed)
                )
            )
        }

        if (lower.startsWith("позвони ") || lower.startsWith("набери ")) {
            return AssistantReply(
                shortText = "Требуется подтверждение перед звонком.",
                confirmation = PendingConfirmation.DangerousAction(
                    id = "call_${System.currentTimeMillis()}",
                    promptText = "Совершить звонок: «$trimmed»?",
                    actionType = DangerousActionType.CALL_CONTACT,
                    payload = mapOf("raw" to trimmed)
                )
            )
        }

        if (lower.startsWith("добавь в календарь") || lower.startsWith("создай событие")) {
            val eventTitle = trimmed
                .replace(Regex("""(?iu)^(добавь в календарь|создай событие)\s*"""), "")
                .ifBlank { trimmed }
            return AssistantReply(
                shortText = "Подтвердите создание события в календаре.",
                confirmation = PendingConfirmation.DangerousAction(
                    id = "cal_${System.currentTimeMillis()}",
                    promptText = "Создать событие в календаре: «$eventTitle»?",
                    actionType = DangerousActionType.CREATE_CALENDAR_EVENT,
                    payload = mapOf("title" to eventTitle)
                )
            )
        }

        if (lower.startsWith("купи ") || lower.startsWith("оплати ") || lower.startsWith("опубликуй ")) {
            return AssistantReply(
                shortText = "Покупки и публикации требуют отдельного подтверждения.",
                confirmation = PendingConfirmation.DangerousAction(
                    id = "act_${System.currentTimeMillis()}",
                    promptText = "Подтвердить действие: «$trimmed»?",
                    actionType = DangerousActionType.PURCHASE_OR_PUBLISH,
                    payload = mapOf("raw" to trimmed)
                )
            )
        }

        // 3. Создание напоминания офлайн
        if (
            lower.startsWith("напомни") ||
            lower.startsWith("создай напоминание") ||
            lower.startsWith("каждый день") ||
            lower.startsWith("ежедневно") ||
            lower.startsWith("каждую неделю") ||
            lower.startsWith("каждый месяц")
        ) {
            val parsed = dateTimeParser.parse(trimmed)
            return if (parsed != null) {
                val reminder = Reminder(
                    title = parsed.title,
                    triggerAtMillis = parsed.triggerAtMillis,
                    repeatRule = parsed.repeatRule
                )
                AssistantReply(
                    shortText = "Напоминание «${reminder.title}» сохранено.",
                    createdReminder = reminder
                )
            } else {
                AssistantReply(
                    shortText = "Не удалось распознать время напоминания. Укажите дату и время, например: «Завтра в 9:00 позвонить маме»."
                )
            }
        }

        // 4. Офлайн-поиск по заметкам
        if (lower.startsWith("найди в заметках") || lower.startsWith("поиск по заметкам")) {
            val searchTerm = trimmed
                .replace(Regex("""(?iu)^(найди в заметках|поиск по заметкам)\s*"""), "")
                .trim()
            if (searchTerm.isNotBlank()) {
                val found = searchNotesOffline(searchTerm)
                return if (found.isEmpty()) {
                    AssistantReply(shortText = "По запросу «$searchTerm» в заметках ничего не найдено.")
                } else {
                    val summary = found.take(3).joinToString(", ") { it.title }
                    val detail = found.joinToString("\n\n") { "• ${it.title}: ${it.content.take(120)}" }
                    AssistantReply(
                        shortText = "Найдено заметок (${found.size}): $summary.",
                        detailedText = detail
                    )
                }
            }
        }

        // 5. Офлайн-калькулятор (простые арифметические выражения)
        evaluateSimpleMath(lower)?.let { result ->
            return AssistantReply(shortText = "Результат: $result")
        }

        // 6. Офлайн-перевод базовых фраз
        if (lower.startsWith("переведи ")) {
            val phrase = lower.removePrefix("переведи ").trim().trim('«', '»', '"', '\'')
            basicDictionary[phrase]?.let { translated ->
                return AssistantReply(shortText = "Перевод: $translated")
            }
            return AssistantReply(
                shortText = "Фраза «$phrase» не найдена в базовом офлайн-словаре.",
                detailedText = "Доступны базовые фразы: привет, спасибо, пожалуйста, до свидания, доброе утро, извините, сколько стоит, помогите и др."
            )
        }

        // 7. Запросы, требующие интернета
        val needsWeb = lower.contains("погода") ||
            lower.contains("курс") ||
            lower.contains("новости") ||
            lower.contains("пробки") ||
            lower.contains("в интернете") ||
            lower.contains("найди в сети")

        if (needsWeb) {
            if (!isInternetEnabled || !hasNetworkConnection) {
                return AssistantReply(shortText = "Для этого нужен интернет")
            }
            if (!cloudConsentGranted) {
                return AssistantReply(
                    shortText = "Для поиска в интернете запрос будет отправлен во внешний сервис.",
                    confirmation = PendingConfirmation.CloudContextWarning(
                        query = trimmed,
                        contextSummary = "Личные заметки и память не будут переданы без вашего согласия."
                    )
                )
            }
            val (shortRes, detailedRes, sources) = webSearchAnswer(trimmed)
            return AssistantReply(shortRes, detailedRes, sources)
        }

        // 8. Предложение сохранить факт в локальную память
        val memoryProposal = detectMemoryProposal(trimmed, lower)
        if (memoryProposal != null) {
            return AssistantReply(
                shortText = "Учту это после вашего подтверждения.",
                confirmation = memoryProposal
            )
        }

        // 9. Офлайн-ответ локальной модели
        val (shortAnswer, detailedAnswer) = localLlmAnswer(trimmed, history.takeLast(6))
        return AssistantReply(shortText = shortAnswer, detailedText = detailedAnswer)
    }

    private fun detectMemoryProposal(original: String, lower: String): PendingConfirmation.MemoryProposal? {
        return when {
            lower.startsWith("я люблю ") || lower.startsWith("я предпочитаю ") -> {
                PendingConfirmation.MemoryProposal(MemoryCategory.PREFERENCES, original)
            }
            lower.startsWith("запомни") -> {
                val fact = original.replace(Regex("""(?iu)^запомни[,:\s]*(что\s+)?"""), "").trim()
                if (fact.isNotBlank()) {
                    val cat = when {
                        lower.contains("проект") || lower.contains("работ") -> MemoryCategory.WORK_PROJECTS
                        lower.contains("привычк") || lower.contains("каждый день") -> MemoryCategory.HABITS
                        lower.contains("мама") || lower.contains("папа") || lower.contains("жена") || lower.contains("муж") || lower.contains("коллег") -> MemoryCategory.IMPORTANT_PEOPLE
                        else -> MemoryCategory.PREFERENCES
                    }
                    PendingConfirmation.MemoryProposal(cat, fact)
                } else null
            }
            else -> null
        }
    }

    private fun evaluateSimpleMath(expr: String): String? {
        val match = Regex("""(\d+(?:[.,]\d+)?)\s*([+\-*/])\s*(\d+(?:[.,]\d+)?)""").find(expr) ?: return null
        val a = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        val op = match.groupValues[2]
        val b = match.groupValues[3].replace(',', '.').toDoubleOrNull() ?: return null
        val res = when (op) {
            "+" -> a + b
            "-" -> a - b
            "*" -> a * b
            "/" -> if (b != 0.0) a / b else return "Деление на ноль невозможно"
            else -> return null
        }
        return if (res % 1.0 == 0.0) res.toLong().toString() else String.format(java.util.Locale.US, "%.2f", res)
    }
}

package ru.pomoshchnik.app.domain.assistant

import ru.pomoshchnik.app.domain.model.ChatMessage
import ru.pomoshchnik.app.domain.model.MessageRole
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Интерфейс локальной офлайн-модели (расширяем для llama.cpp JNI или MediaPipe LLM Inference).
 */
interface LocalLlmEngine {
    suspend fun generate(
        query: String,
        history: List<ChatMessage>
    ): Pair<String, String?>
}

/**
 * Встроенный быстрый офлайн-движок, работающий без интернета и без загрузки внешних весов.
 * Поддерживает контекст диалога, базовые вопросы, дату/время, советы и работу с текстом.
 */
class RuleBasedLocalLlmEngine : LocalLlmEngine {

    override suspend fun generate(
        query: String,
        history: List<ChatMessage>
    ): Pair<String, String?> {
        val lower = query.trim().lowercase()

        return when {
            lower.matches(Regex("""^(привет|здравствуй|здравствуйте|добрый день|доброе утро|добрый вечер).*""")) -> {
                "Здравствуйте. Чем помочь?" to
                    "Я работаю локально на вашем устройстве. Могу создать напоминание, сохранить заметку или список покупок, посчитать выражение, перевести базовые фразы и распознать текст с фото."
            }

            lower.contains("который час") || lower.contains("сколько времени") -> {
                val time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
                "Сейчас $time." to null
            }

            lower.contains("какое сегодня число") || lower.contains("какая сегодня дата") || lower.contains("какой сегодня день") -> {
                val date = LocalDate.now().format(DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", Locale("ru", "RU")))
                "Сегодня $date." to null
            }

            lower.contains("что ты умеешь") || lower.contains("помощь") || lower.contains("возможности") -> {
                "Напоминания, заметки, списки, расчёты, перевод фраз, голос и фото-текст." to
                    "Примеры команд:\n" +
                    "• Напомни завтра в 9:00 позвонить маме\n" +
                    "• Каждый день в 20:00 напоминай о тренировке\n" +
                    "• Сколько будет 125 * 4\n" +
                    "• Переведи спасибо\n" +
                    "• Я предпочитаю кофе без сахара (предложение сохранить в память)\n" +
                    "• Отправь сообщение маме: Буду через 20 минут (только с подтверждением)"
            }

            lower.contains("спасибо") || lower.contains("благодарю") -> {
                "Пожалуйста. Если понадобится помощь, просто напишите или нажмите на микрофон." to null
            }

            else -> {
                val lastTopic = history
                    .lastOrNull { it.role == MessageRole.USER }
                    ?.shortText
                    ?.take(60)
                val shortReply = "Запрос принят в офлайн-режиме: «${query.trim().take(80)}»."
                val detail = buildString {
                    append("Ответ сформирован локально без передачи данных в облако.")
                    if (!lastTopic.isNullOrBlank()) {
                        append("\nКонтекст предыдущего сообщения: «$lastTopic».")
                    }
                    append("\nДля создания напоминания укажите время (например: «Напомни завтра в 9:00 ...»), ")
                    append("для расчёта введите выражение, а для поиска в сети включите интернет в настройках.")
                }
                shortReply to detail
            }
        }
    }
}

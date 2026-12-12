package ru.pomoshchnik.app

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.pomoshchnik.app.core.ocr.TextRecognitionManager
import ru.pomoshchnik.app.core.security.SensitiveDataFilter
import ru.pomoshchnik.app.data.backup.AppBackupPayload
import ru.pomoshchnik.app.data.backup.JsonBackupManager
import ru.pomoshchnik.app.domain.assistant.AssistantRouter
import ru.pomoshchnik.app.domain.model.ChecklistItem
import ru.pomoshchnik.app.domain.model.MemoryCategory
import ru.pomoshchnik.app.domain.model.MemoryEntry
import ru.pomoshchnik.app.domain.model.Note
import ru.pomoshchnik.app.domain.model.NoteType
import ru.pomoshchnik.app.domain.model.PendingConfirmation
import ru.pomoshchnik.app.domain.model.Reminder
import ru.pomoshchnik.app.domain.model.RepeatRule
import ru.pomoshchnik.app.domain.parser.RussianDateTimeParser
import java.time.LocalDateTime
import java.time.ZoneId

class PomoshchnikCoreTest {

    private val fixedNow = LocalDateTime.of(2026, 12, 6, 10, 0)
    private val utc = ZoneId.of("UTC")
    private val parser = RussianDateTimeParser(clockProvider = { fixedNow }, zoneId = utc)

    @Test
    fun `parses tomorrow reminder with time`() {
        val parsed = parser.parse("Напомни завтра в 9:00 позвонить маме")
        assertNotNull(parsed)
        assertEquals("Позвонить маме", parsed!!.title)
        assertEquals(RepeatRule.NONE, parsed.repeatRule)

        val expectedMillis = LocalDateTime.of(2026, 12, 7, 9, 0)
            .atZone(utc).toInstant().toEpochMilli()
        assertEquals(expectedMillis, parsed.triggerAtMillis)
    }

    @Test
    fun `parses daily recurring reminder`() {
        val parsed = parser.parse("Каждый день в 20:00 напоминай о тренировке")
        assertNotNull(parsed)
        assertEquals("Тренировке", parsed!!.title)
        assertEquals(RepeatRule.DAILY, parsed.repeatRule)
    }

    @Test
    fun `parses relative reminder in minutes and calculates next repeat`() {
        val parsed = parser.parse("Напомни через 15 минут выключить плиту")
        assertNotNull(parsed)
        assertEquals("Выключить плиту", parsed!!.title)
        val expectedMillis = fixedNow.plusMinutes(15).atZone(utc).toInstant().toEpochMilli()
        assertEquals(expectedMillis, parsed.triggerAtMillis)

        val nextDay = parser.nextOccurrenceMillis(expectedMillis, RepeatRule.DAILY)
        val expectedNextDay = fixedNow.plusMinutes(15).plusDays(1).atZone(utc).toInstant().toEpochMilli()
        assertEquals(expectedNextDay, nextDay)
    }

    @Test
    fun `blocks passwords and sms codes from memory and chat`() {
        assertTrue(SensitiveDataFilter.containsSensitiveData("Мой пароль: secret123"))
        assertTrue(SensitiveDataFilter.containsSensitiveData("Код подтверждения 482910"))
        assertTrue(SensitiveDataFilter.containsSensitiveData("Карта 4276 3800 1234 5678"))
        assertFalse(SensitiveDataFilter.containsSensitiveData("Я предпочитаю кофе без сахара"))
    }

    @Test
    fun `offline mode answers math, translation and rejects web queries`() = runTest {
        val router = AssistantRouter(
            dateTimeParser = parser,
            localLlmAnswer = { q, _ -> "Локальный ответ на: $q" to null },
            webSearchAnswer = { Triple("Веб", null, emptyList()) }
        )

        val mathReply = router.handleQuery(
            query = "Сколько будет 125 * 4",
            history = emptyList(),
            isInternetEnabled = false,
            hasNetworkConnection = false
        )
        assertEquals("Результат: 500", mathReply.shortText)

        val transReply = router.handleQuery(
            query = "Переведи спасибо",
            history = emptyList(),
            isInternetEnabled = false,
            hasNetworkConnection = false
        )
        assertEquals("Перевод: Thank you", transReply.shortText)

        val webReply = router.handleQuery(
            query = "Какая погода в Москве",
            history = emptyList(),
            isInternetEnabled = false,
            hasNetworkConnection = false
        )
        assertEquals("Для этого нужен интернет", webReply.shortText)
    }

    @Test
    fun `dangerous action and cloud query require confirmation cards`() = runTest {
        val router = AssistantRouter(
            dateTimeParser = parser,
            localLlmAnswer = { _, _ -> "" to null },
            webSearchAnswer = { Triple("Веб", null, emptyList()) }
        )

        val msgReply = router.handleQuery(
            query = "Отправь сообщение маме: Буду через 20 минут",
            history = emptyList(),
            isInternetEnabled = true,
            hasNetworkConnection = true
        )
        assertTrue(msgReply.confirmation is PendingConfirmation.DangerousAction)

        val cloudReply = router.handleQuery(
            query = "Какая погода в Москве",
            history = emptyList(),
            isInternetEnabled = true,
            hasNetworkConnection = true,
            cloudConsentGranted = false
        )
        assertTrue(cloudReply.confirmation is PendingConfirmation.CloudContextWarning)

        val memoryReply = router.handleQuery(
            query = "Я предпочитаю зелёный чай",
            history = emptyList(),
            isInternetEnabled = false,
            hasNetworkConnection = false
        )
        assertTrue(memoryReply.confirmation is PendingConfirmation.MemoryProposal)
    }

    @Test
    fun `notes crud in-memory verification`() {
        val notes = mutableListOf<Note>()
        val created = Note(
            id = 1,
            title = "Покупки",
            content = "",
            type = NoteType.SHOPPING_LIST,
            items = listOf(ChecklistItem("1", "Молоко", false))
        )
        notes.add(created)
        assertEquals(1, notes.size)

        val updated = created.copy(
            isPinned = true,
            items = listOf(ChecklistItem("1", "Молоко", true))
        )
        notes[0] = updated
        assertTrue(notes[0].isPinned)
        assertTrue(notes[0].items.first().isChecked)

        notes.removeIf { it.id == 1L }
        assertTrue(notes.isEmpty())
    }

    @Test
    fun `json backup roundtrip preserves reminders, notes and memory`() {
        val backupManager = JsonBackupManager()
        val payload = AppBackupPayload(
            reminders = listOf(
                Reminder(id = 1, title = "Позвонить врачу", triggerAtMillis = 1796634000000L, repeatRule = RepeatRule.WEEKLY)
            ),
            notes = listOf(
                Note(id = 2, title = "Список", content = "", type = NoteType.SHOPPING_LIST, items = listOf(ChecklistItem("a", "Хлеб", false)))
            ),
            memory = listOf(
                MemoryEntry(id = 3, category = MemoryCategory.PREFERENCES, fact = "Кофе без сахара")
            )
        )

        val encoded = backupManager.exportToJson(payload)
        val decoded = backupManager.importFromJson(encoded).getOrThrow()

        assertEquals(1, decoded.reminders.size)
        assertEquals("Позвонить врачу", decoded.reminders.first().title)
        assertEquals(1, decoded.notes.size)
        assertEquals("Хлеб", decoded.notes.first().items.first().text)
        assertEquals(1, decoded.memory.size)
        assertEquals("Кофе без сахара", decoded.memory.first().fact)
    }

    @Test
    fun `extracts shopping items from recipe text`() {
        val recipe = """
            Рецепт блинов
            Ингредиенты:
            - Молоко 500 мл
            - Мука 200 г
            1. Яйца 2 шт
            2. Сахар 1 ст. л.
        """.trimIndent()

        val items = TextRecognitionManager.extractShoppingItems(recipe)
        assertEquals(listOf("Молоко 500 мл", "Мука 200 г", "Яйца 2 шт", "Сахар 1 ст. л."), items)
    }
}

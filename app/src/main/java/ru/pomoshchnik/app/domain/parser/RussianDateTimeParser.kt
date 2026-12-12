package ru.pomoshchnik.app.domain.parser

import ru.pomoshchnik.app.domain.model.RepeatRule
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class ParsedReminder(
    val title: String,
    val triggerAtMillis: Long,
    val repeatRule: RepeatRule
)

class RussianDateTimeParser(
    private val clockProvider: () -> LocalDateTime = { LocalDateTime.now() },
    private val zoneId: ZoneId = ZoneId.systemDefault()
) {
    private val timeRegex = Regex("""(?iu)(?:^|\s)(?:в\s+)?(\d{1,2})[:.](\d{2})(?=\s|$|[.,!?])""")
    private val inMinutesRegex = Regex("""(?iu)через\s+(\d+)\s+мин\p{L}*""")
    private val inHoursRegex = Regex("""(?iu)через\s+(\d+)\s+час\p{L}*""")

    fun parse(input: String): ParsedReminder? {
        val normalized = input.trim().lowercase()
        val now = clockProvider()
        var target = now
        var repeat = RepeatRule.NONE

        when {
            normalized.contains("каждый день") || normalized.contains("ежедневно") -> {
                repeat = RepeatRule.DAILY
            }
            normalized.contains("каждую неделю") || normalized.contains("еженедельно") -> {
                repeat = RepeatRule.WEEKLY
            }
            normalized.contains("каждый месяц") || normalized.contains("ежемесячно") -> {
                repeat = RepeatRule.MONTHLY
            }
        }

        val inMin = inMinutesRegex.find(normalized)
        val inHours = inHoursRegex.find(normalized)

        if (inMin != null) {
            target = now.plusMinutes(inMin.groupValues[1].toLong())
        } else if (inHours != null) {
            target = now.plusHours(inHours.groupValues[1].toLong())
        } else {
            val timeMatch = timeRegex.find(normalized) ?: return null
            val hour = timeMatch.groupValues[1].toIntOrNull() ?: return null
            val minute = timeMatch.groupValues[2].toIntOrNull() ?: return null
            if (hour !in 0..23 || minute !in 0..59) return null

            target = when {
                normalized.contains("послезавтра") -> now.plusDays(2)
                normalized.contains("завтра") -> now.plusDays(1)
                else -> now
            }.withHour(hour).withMinute(minute).truncatedTo(ChronoUnit.MINUTES)

            if (!target.isAfter(now)) {
                target = target.plusDays(1)
            }
        }

        val cleanedTitle = extractTitle(input)
        if (cleanedTitle.isBlank()) return null

        return ParsedReminder(
            title = cleanedTitle.replaceFirstChar { it.uppercase() },
            triggerAtMillis = target.atZone(zoneId).toInstant().toEpochMilli(),
            repeatRule = repeat
        )
    }

    fun nextOccurrenceMillis(currentMillis: Long, repeatRule: RepeatRule): Long? {
        val dt = java.time.Instant.ofEpochMilli(currentMillis).atZone(zoneId).toLocalDateTime()
        val next = when (repeatRule) {
            RepeatRule.NONE -> return null
            RepeatRule.DAILY -> dt.plusDays(1)
            RepeatRule.WEEKLY -> dt.plusWeeks(1)
            RepeatRule.MONTHLY -> dt.plusMonths(1)
        }
        return next.atZone(zoneId).toInstant().toEpochMilli()
    }

    private fun extractTitle(raw: String): String {
        return raw
            .replace(Regex("""(?iu)(?<!\p{L})(каждый день|ежедневно|каждую неделю|еженедельно|каждый месяц|ежемесячно|послезавтра|завтра|сегодня)(?!\p{L})"""), " ")
            .replace(Regex("""(?iu)(?<!\p{L})в\s+\d{1,2}[:.]\d{2}(?!\d)"""), " ")
            .replace(Regex("""(?iu)(?<!\p{L})\d{1,2}[:.]\d{2}(?!\d)"""), " ")
            .replace(Regex("""(?iu)(?<!\p{L})через\s+\d+\s+(мин\p{L}*|час\p{L}*)(?!\p{L})"""), " ")
            .replace(Regex("""(?iu)(?<!\p{L})(создай напоминание|напоминай|напомни)(?!\p{L})"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .replace(Regex("""(?iu)^(обо|об|о)\s+"""), "")
            .trim()
    }
}

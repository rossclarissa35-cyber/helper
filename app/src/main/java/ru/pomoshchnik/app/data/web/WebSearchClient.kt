package ru.pomoshchnik.app.data.web

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import ru.pomoshchnik.app.domain.model.SourceLink
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class WebAnswer(
    val shortText: String,
    val detailedText: String?,
    val sources: List<SourceLink>
)

/**
 * Веб-поиск без API-ключей: Open-Meteo (погода) и Википедия (справочные запросы).
 * Отправляется только текст запроса, личные данные и память не передаются.
 */
class WebSearchClient {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun search(query: String): WebAnswer = withContext(Dispatchers.IO) {
        val lower = query.lowercase()
        try {
            if (lower.contains("погод")) {
                weather(query)?.let { return@withContext it }
            }
            wikipedia(query)
                ?: WebAnswer(
                    "По запросу «$query» ничего не найдено.",
                    null,
                    listOf(SourceLink("Поиск DuckDuckGo", "https://duckduckgo.com/?q=${enc(query)}"))
                )
        } catch (e: Exception) {
            WebAnswer(
                "Не удалось получить данные из интернета. Попробуйте позже.",
                null,
                emptyList()
            )
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.setRequestProperty("User-Agent", "PomoshchnikApp/1.0 (Android)")
        return try {
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun weather(query: String): WebAnswer? {
        val city = Regex("""(?iu)погод\p{L}*\s+(?:в|во|на)?\s*([\p{L}\- ]{2,40})""")
            .find(query)?.groupValues?.get(1)?.trim()?.trimEnd('?', '.', '!')
            ?.let { normalizeCity(it) }
            ?: return null
        val geo = json.parseToJsonElement(
            get("https://geocoding-api.open-meteo.com/v1/search?name=${enc(city)}&count=1&language=ru")
        ).jsonObject
        val place = (geo["results"] as? JsonArray)?.firstOrNull()?.jsonObject ?: return null
        val lat = place["latitude"]?.jsonPrimitive?.doubleOrNull ?: return null
        val lon = place["longitude"]?.jsonPrimitive?.doubleOrNull ?: return null
        val name = place["name"]?.jsonPrimitive?.contentOrNull ?: city

        val data = json.parseToJsonElement(
            get(
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                    "&current=temperature_2m,apparent_temperature,wind_speed_10m,weather_code&timezone=auto"
            )
        ).jsonObject
        val cur = data["current"]?.jsonObject ?: return null
        val temp = cur["temperature_2m"]?.jsonPrimitive?.doubleOrNull ?: return null
        val feels = cur["apparent_temperature"]?.jsonPrimitive?.doubleOrNull
        val wind = cur["wind_speed_10m"]?.jsonPrimitive?.doubleOrNull
        val code = cur["weather_code"]?.jsonPrimitive?.doubleOrNull?.toInt() ?: -1

        val short = "$name: ${temp.toInt()}°C, ${describeWeather(code)}."
        val detail = buildString {
            append("Температура ${temp}°C")
            feels?.let { append(", ощущается как $it°C") }
            wind?.let { append(". Ветер $it км/ч") }
            append(".")
        }
        return WebAnswer(
            short,
            detail,
            listOf(SourceLink("Open-Meteo", "https://open-meteo.com/en/docs"))
        )
    }

    private fun normalizeCity(raw: String): String {
        val c = raw.trim()
        val map = mapOf(
            "москве" to "Москва", "питере" to "Санкт-Петербург", "петербурге" to "Санкт-Петербург",
            "санкт-петербурге" to "Санкт-Петербург", "новосибирске" to "Новосибирск",
            "екатеринбурге" to "Екатеринбург", "казани" to "Казань", "томске" to "Томск",
            "красноярске" to "Красноярск", "омске" to "Омск", "самаре" to "Самара"
        )
        return map[c.lowercase()] ?: c
    }

    private fun describeWeather(code: Int): String = when (code) {
        0 -> "ясно"
        1, 2 -> "малооблачно"
        3 -> "пасмурно"
        45, 48 -> "туман"
        in 51..57 -> "морось"
        in 61..67 -> "дождь"
        in 71..77 -> "снег"
        in 80..82 -> "ливень"
        in 85..86 -> "снегопад"
        in 95..99 -> "гроза"
        else -> "погодные условия уточняются"
    }

    private fun wikipedia(query: String): WebAnswer? {
        val cleaned = query
            .replace(Regex("""(?iu)\b(найди в сети|в интернете|новости|курс|что такое|кто такой|кто такая)\b"""), " ")
            .replace(Regex("""[?!.]"""), " ")
            .replace(Regex("""\s+"""), " ").trim()
            .ifBlank { query }

        val search = json.parseToJsonElement(
            get(
                "https://ru.wikipedia.org/w/api.php?action=query&list=search&srlimit=3" +
                    "&format=json&srsearch=${enc(cleaned)}"
            )
        ).jsonObject
        val hits = search["query"]?.jsonObject?.get("search")?.jsonArray ?: return null
        if (hits.isEmpty()) return null

        val sources = mutableListOf<SourceLink>()
        var shortText: String? = null
        var detail: String? = null

        hits.forEachIndexed { idx, el ->
            val title = el.jsonObject["title"]?.jsonPrimitive?.contentOrNull ?: return@forEachIndexed
            val pageUrl = "https://ru.wikipedia.org/wiki/${enc(title.replace(' ', '_')).replace("+", "%20")}"
            sources += SourceLink("Википедия: $title", pageUrl)
            if (idx == 0) {
                val summary = runCatching {
                    json.parseToJsonElement(
                        get("https://ru.wikipedia.org/api/rest_v1/page/summary/${enc(title.replace(' ', '_')).replace("+", "%20")}")
                    ).jsonObject
                }.getOrNull()
                val extract = summary?.get("extract")?.jsonPrimitive?.contentOrNull
                if (!extract.isNullOrBlank()) {
                    val sentences = extract.split(Regex("""(?<=[.!?])\s+"""))
                    shortText = sentences.take(2).joinToString(" ")
                    detail = extract
                }
            }
        }
        val short = shortText ?: return null
        return WebAnswer(short, detail, sources)
    }
}

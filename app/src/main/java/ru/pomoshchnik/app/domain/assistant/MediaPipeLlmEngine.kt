package ru.pomoshchnik.app.domain.assistant

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.pomoshchnik.app.domain.model.ChatMessage
import ru.pomoshchnik.app.domain.model.MessageRole
import java.io.File
import java.io.InputStream

/**
 * Локальная LLM на MediaPipe LLM Inference. Файл модели (.task / .litertlm, например Gemma)
 * импортируется пользователем в настройках и хранится только на устройстве.
 * Если модель не установлена или произошёл сбой, используется встроенный офлайн-движок.
 */
class MediaPipeLlmEngine(
    private val context: Context,
    private val fallback: LocalLlmEngine
) : LocalLlmEngine {

    private val modelFile: File
        get() = File(File(context.filesDir, "llm"), "model.task")

    @Volatile
    private var llm: LlmInference? = null

    fun isModelInstalled(): Boolean = modelFile.exists() && modelFile.length() > 0

    suspend fun importModel(input: InputStream): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            modelFile.parentFile?.mkdirs()
            val tmp = File(modelFile.parentFile, "model.task.tmp")
            input.use { src -> tmp.outputStream().use { dst -> src.copyTo(dst) } }
            release()
            if (modelFile.exists()) modelFile.delete()
            check(tmp.renameTo(modelFile)) { "Не удалось сохранить файл модели" }
        }
    }

    fun deleteModel() {
        release()
        modelFile.delete()
    }

    fun release() {
        runCatching { llm?.close() }
        llm = null
    }

    private fun ensureLoaded(): LlmInference? {
        llm?.let { return it }
        if (!isModelInstalled()) return null
        return synchronized(this) {
            llm ?: runCatching {
                val options = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(modelFile.absolutePath)
                    .setMaxTokens(1024)
                    .build()
                LlmInference.createFromOptions(context, options)
            }.getOrNull().also { llm = it }
        }
    }

    override suspend fun generate(
        query: String,
        history: List<ChatMessage>
    ): Pair<String, String?> = withContext(Dispatchers.Default) {
        val engine = ensureLoaded() ?: return@withContext fallback.generate(query, history)
        try {
            val prompt = buildPrompt(query, history)
            val answer = engine.generateResponse(prompt).trim()
            if (answer.isBlank()) return@withContext fallback.generate(query, history)
            val sentences = answer.split(Regex("""(?<=[.!?])\s+"""))
            val short = sentences.take(2).joinToString(" ").take(300)
            val detail = if (answer.length > short.length + 10) answer else null
            short to detail
        } catch (e: Exception) {
            fallback.generate(query, history)
        }
    }

    private fun buildPrompt(query: String, history: List<ChatMessage>): String = buildString {
        append("<start_of_turn>user\n")
        append("Ты — дружелюбный голосовой помощник. Отвечай по-русски, кратко и по делу. ")
        append("Не проси пароли, номера карт и коды из SMS.\n")
        history.takeLast(4).forEach { m ->
            val who = if (m.role == MessageRole.USER) "Пользователь" else "Помощник"
            append("$who: ${m.shortText}\n")
        }
        append("Пользователь: $query<end_of_turn>\n<start_of_turn>model\n")
    }
}

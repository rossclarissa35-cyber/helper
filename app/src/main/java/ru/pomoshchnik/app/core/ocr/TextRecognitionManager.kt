package ru.pomoshchnik.app.core.ocr

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class OcrResult(
    val text: String,
    val isOfflineModelInstalled: Boolean,
    val errorMessage: String? = null
)

class TextRecognitionManager(private val context: Context) {

    suspend fun recognizeText(bitmap: Bitmap): OcrResult = withContext(Dispatchers.IO) {
        val dataDir = File(context.filesDir, "tesseract")
        val tessDir = File(dataDir, "tessdata")
        val trainedData = File(tessDir, "rus.traineddata")

        if (!trainedData.exists()) {
            copyBundledModelIfPresent(tessDir, trainedData)
        }

        if (!trainedData.exists()) {
            return@withContext OcrResult(
                text = "",
                isOfflineModelInstalled = false,
                errorMessage = "Языковой файл rus.traineddata не установлен в assets/tessdata/. Вы можете ввести или отредактировать текст вручную."
            )
        }

        var api: TessBaseAPI? = null
        try {
            api = TessBaseAPI()
            val initialized = api.init(dataDir.absolutePath, "rus")
            if (!initialized) {
                return@withContext OcrResult(
                    text = "",
                    isOfflineModelInstalled = false,
                    errorMessage = "Не удалось инициализировать офлайн-распознавание текста."
                )
            }
            api.setImage(bitmap)
            val recognized = api.utF8Text?.trim().orEmpty()
            if (recognized.isBlank()) {
                OcrResult(
                    text = "",
                    isOfflineModelInstalled = true,
                    errorMessage = "На изображении не удалось найти читаемый текст."
                )
            } else {
                OcrResult(text = recognized, isOfflineModelInstalled = true)
            }
        } catch (e: Exception) {
            OcrResult(
                text = "",
                isOfflineModelInstalled = true,
                errorMessage = "Не удалось распознать текст с фото."
            )
        } finally {
            api?.recycle()
        }
    }

    private fun copyBundledModelIfPresent(tessDir: File, targetFile: File) {
        try {
            val assetList = context.assets.list("tessdata") ?: return
            if ("rus.traineddata" !in assetList) return
            tessDir.mkdirs()
            context.assets.open("tessdata/rus.traineddata").use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output)
                }
            }
        } catch (_: Exception) {
            // Модель ещё не добавлена в assets/tessdata
        }
    }

    companion object {
        /**
         * Извлекает строки продуктов/ингредиентов из распознанного текста рецепта или списка.
         */
        fun extractShoppingItems(rawText: String): List<String> {
            return rawText
                .lines()
                .map { line ->
                    line.trim()
                        .removePrefix("-")
                        .removePrefix("•")
                        .removePrefix("*")
                        .replace(Regex("""^\d+[.)]\s*"""), "")
                        .trim()
                }
                .filter { line ->
                    line.length in 2..120 &&
                        !line.lowercase().startsWith("рецепт") &&
                        !line.lowercase().startsWith("ингредиенты") &&
                        !line.lowercase().startsWith("приготовление")
                }
                .distinct()
        }
    }
}

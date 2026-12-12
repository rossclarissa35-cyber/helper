package ru.pomoshchnik.app.core.error

sealed class AppError(val userMessage: String) {
    data object NoMicrophonePermission : AppError("Нет доступа к микрофону")
    data object NoCameraPermission : AppError("Нет доступа к камере")
    data object NoInternet : AppError("Нет интернета")
    data object SpeechRecognitionFailed : AppError("Не удалось распознать речь")
    data object ReminderSaveFailed : AppError("Не удалось сохранить напоминание")
    data object NoteSaveFailed : AppError("Не удалось сохранить заметку")
    data object OcrFailed : AppError("Не удалось распознать текст с фото")
    data object BackupImportFailed : AppError("Не удалось импортировать файл JSON")
    data object BackupExportFailed : AppError("Не удалось экспортировать данные в JSON")
    data class Unexpected(val details: String? = null) : AppError(
        if (details.isNullOrBlank()) "Произошла ошибка. Попробуйте повторить действие."
        else "Произошла ошибка: $details"
    )
}

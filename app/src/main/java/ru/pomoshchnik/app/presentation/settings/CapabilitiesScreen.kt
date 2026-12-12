package ru.pomoshchnik.app.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun CapabilitiesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
            }
            Text("О возможностях агента", style = MaterialTheme.typography.titleLarge)
        }

        Text("Что агент может", style = MaterialTheme.typography.titleMedium)
        Text(
            "• Отвечать на вопросы голосом и текстом на русском языке.\n" +
                "• Создавать напоминания с повторами и локальными уведомлениями.\n" +
                "• Вести заметки, списки покупок и задач, распознавать текст с фото.\n" +
                "• Работать без интернета для базовых задач, расчётов, перевода фраз и поиска по заметкам.\n" +
                "• Запоминать факты только после вашего явного разрешения."
        )

        HorizontalDivider()

        Text("Чего агент не делает", style = MaterialTheme.typography.titleMedium)
        Text(
            "• Не читает SMS, контакты, фотографии, файлы и переписку без вашего разрешения.\n" +
                "• Не хранит пароли, банковские реквизиты и коды из SMS.\n" +
                "• Не отправляет сообщения, не совершает звонки, покупки и публикации без карточки подтверждения.\n" +
                "• Не передаёт личную память и заметки в облако без вашего согласия."
        )
    }
}

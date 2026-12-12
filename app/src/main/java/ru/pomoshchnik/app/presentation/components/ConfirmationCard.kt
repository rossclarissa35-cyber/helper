package ru.pomoshchnik.app.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.pomoshchnik.app.domain.model.DangerousActionType
import ru.pomoshchnik.app.domain.model.PendingConfirmation

@Composable
fun ConfirmationCard(
    confirmation: PendingConfirmation,
    onConfirm: () -> Unit,
    onEdit: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            val title = when (confirmation) {
                is PendingConfirmation.MemoryProposal ->
                    "Запомнить (${confirmation.category.titleRu}): «${confirmation.fact}»?"
                is PendingConfirmation.DangerousAction ->
                    confirmation.promptText
                is PendingConfirmation.CloudContextWarning ->
                    "Отправить запрос в интернет? ${confirmation.contextSummary}"
            }

            val confirmLabel = when (confirmation) {
                is PendingConfirmation.DangerousAction -> when (confirmation.actionType) {
                    DangerousActionType.SEND_MESSAGE -> "Отправить"
                    DangerousActionType.CALL_CONTACT -> "Позвонить"
                    DangerousActionType.CREATE_CALENDAR_EVENT -> "Создать"
                    DangerousActionType.PURCHASE_OR_PUBLISH -> "Подтвердить"
                }
                is PendingConfirmation.MemoryProposal -> "Запомнить"
                is PendingConfirmation.CloudContextWarning -> "Отправить"
            }

            Text(title, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onConfirm) {
                    Text(confirmLabel)
                }
                if (confirmation is PendingConfirmation.DangerousAction) {
                    OutlinedButton(onClick = onEdit) {
                        Text("Изменить")
                    }
                }
                TextButton(onClick = onCancel) {
                    Text("Отмена")
                }
            }
        }
    }
}

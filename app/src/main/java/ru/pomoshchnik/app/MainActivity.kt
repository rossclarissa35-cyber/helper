package ru.pomoshchnik.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CalendarContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import ru.pomoshchnik.app.core.error.AppError
import ru.pomoshchnik.app.presentation.MainViewModel
import ru.pomoshchnik.app.presentation.UiEffect
import ru.pomoshchnik.app.presentation.chat.ChatScreen
import ru.pomoshchnik.app.presentation.components.ErrorFallbackScreen
import ru.pomoshchnik.app.presentation.navigation.BottomTab
import ru.pomoshchnik.app.presentation.navigation.MainScaffold
import ru.pomoshchnik.app.presentation.notes.NotesScreen
import ru.pomoshchnik.app.presentation.settings.AuditLogScreen
import ru.pomoshchnik.app.presentation.settings.CapabilitiesScreen
import ru.pomoshchnik.app.presentation.settings.MemoryScreen
import ru.pomoshchnik.app.presentation.settings.SettingsScreen
import ru.pomoshchnik.app.presentation.tasks.TasksScreen
import ru.pomoshchnik.app.presentation.theme.PomoshchnikTheme

private enum class SettingsSubScreen {
    MAIN, MEMORY, AUDIT_LOG, CAPABILITIES
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val settings by viewModel.settings.collectAsState()
            val messages by viewModel.messages.collectAsState()
            val sessions by viewModel.chatSessions.collectAsState()
            val chatSearchQuery by viewModel.chatSearchQuery.collectAsState()
            val draftText by viewModel.draftText.collectAsState()
            val voiceState by viewModel.voiceState.collectAsState()
            val availableVoices by viewModel.availableVoices.collectAsState()
            val isGenerating by viewModel.isGenerating.collectAsState()
            val pendingConfirmation by viewModel.pendingConfirmation.collectAsState()
            val recentItemsSummary by viewModel.recentItemsSummary.collectAsState()
            val reminders by viewModel.reminders.collectAsState()
            val notes by viewModel.notes.collectAsState()
            val noteSearchQuery by viewModel.noteSearchQuery.collectAsState()
            val memoryEntries by viewModel.memoryEntries.collectAsState()
            val auditLogs by viewModel.auditLogs.collectAsState()
            val fatalError by viewModel.fatalError.collectAsState()
            val isOcrBusy by viewModel.isOcrBusy.collectAsState()
            val ocrDraftText by viewModel.ocrDraftText.collectAsState()
            val ocrInfoMessage by viewModel.ocrInfoMessage.collectAsState()
            val llmInstalled by viewModel.llmInstalled.collectAsState()
            val llmImporting by viewModel.llmImporting.collectAsState()

            var currentTab by remember { mutableStateOf(BottomTab.CHAT) }
            var settingsSubScreen by remember { mutableStateOf(SettingsSubScreen.MAIN) }
            val snackbarHostState = remember { SnackbarHostState() }

            // Запрос разрешения микрофона строго по нажатию
            val micPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) viewModel.startVoiceInput() else viewModel.onMicrophonePermissionDenied()
            }

            // Камера для OCR
            val takePictureLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.TakePicturePreview()
            ) { bitmap ->
                if (bitmap != null) {
                    viewModel.recognizePhoto(bitmap)
                }
            }

            val cameraPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    takePictureLauncher.launch(null)
                } else {
                    viewModel.onCameraPermissionDenied()
                }
            }

            // Выбор изображения из галереи для OCR
            val pickImageLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.GetContent()
            ) { uri: Uri? ->
                if (uri != null) {
                    runCatching {
                        contentResolver.openInputStream(uri)?.use { stream ->
                            BitmapFactory.decodeStream(stream)
                        }
                    }.getOrNull()?.let { bitmap ->
                        viewModel.recognizePhoto(bitmap)
                    }
                }
            }

            // Уведомления Android 13+ запрашиваются только при создании напоминания
            val notifPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { }

            // Экспорт JSON
            val exportJsonLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/json")
            ) { uri: Uri? ->
                if (uri != null) {
                    runCatching {
                        val json = viewModel.buildBackupJson()
                        contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    }
                }
            }

            // Импорт файла локальной модели
            val importLlmLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                if (uri != null) {
                    contentResolver.openInputStream(uri)?.let { viewModel.importLlmModel(it) }
                }
            }

            // Импорт JSON
            val importJsonLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                if (uri != null) {
                    val raw = runCatching {
                        contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    }.getOrNull()
                    if (raw != null) {
                        viewModel.importBackupJson(raw)
                    }
                }
            }

            LaunchedEffect(Unit) {
                viewModel.effects.collect { effect ->
                    when (effect) {
                        is UiEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
                        is UiEffect.OpenCalendarEvent -> {
                            val calIntent = Intent(Intent.ACTION_INSERT).apply {
                                data = CalendarContract.Events.CONTENT_URI
                                putExtra(CalendarContract.Events.TITLE, effect.title)
                            }
                            runCatching { startActivity(calIntent) }
                        }
                        is UiEffect.OpenSmsComposer -> {
                            val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).apply {
                                putExtra("sms_body", effect.body)
                            }
                            runCatching { startActivity(smsIntent) }
                        }
                        is UiEffect.OpenDialer -> {
                            val dialIntent = Intent(Intent.ACTION_DIAL)
                            runCatching { startActivity(dialIntent) }
                        }
                    }
                }
            }

            PomoshchnikTheme(themeMode = settings.themeMode) {
                if (fatalError != null) {
                    ErrorFallbackScreen(
                        errorMessage = fatalError ?: AppError.Unexpected().userMessage,
                        onRetry = { viewModel.clearFatalError() }
                    )
                } else {
                    MainScaffold(
                        currentTab = currentTab,
                        onTabSelected = { tab ->
                            currentTab = tab
                            if (tab != BottomTab.SETTINGS) {
                                settingsSubScreen = SettingsSubScreen.MAIN
                            }
                        },
                        snackbarHostState = snackbarHostState
                    ) { modifier ->
                        when (currentTab) {
                            BottomTab.CHAT -> ChatScreen(
                                draftText = draftText,
                                onDraftChange = viewModel::onDraftChange,
                                messages = messages,
                                sessions = sessions,
                                chatSearchQuery = chatSearchQuery,
                                onChatSearchQueryChange = viewModel::onChatSearchQueryChange,
                                onSelectSession = viewModel::selectChatSession,
                                onNewChat = viewModel::startNewChat,
                                onDeleteSession = viewModel::deleteChatSession,
                                onClearAllChats = viewModel::clearAllChats,
                                voiceState = voiceState,
                                isGenerating = isGenerating,
                                pendingConfirmation = pendingConfirmation,
                                recentItemsSummary = recentItemsSummary,
                                onSend = {
                                    if (
                                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        draftText.lowercase().contains("напомн") &&
                                        ContextCompat.checkSelfPermission(
                                            this@MainActivity,
                                            Manifest.permission.POST_NOTIFICATIONS
                                        ) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                    viewModel.sendCurrentDraft()
                                },
                                onStopGeneration = viewModel::stopGeneration,
                                onMicClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        this@MainActivity,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        viewModel.startVoiceInput()
                                    } else {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                onSpeakText = viewModel::speakText,
                                onQuickCreateReminder = { currentTab = BottomTab.TASKS },
                                onQuickCreateNote = { currentTab = BottomTab.NOTES },
                                onQuickCreateCalendarEvent = {
                                    viewModel.requestCalendarEventConfirmation("Новое событие")
                                },
                                onExpandMessage = viewModel::expandMessage,
                                onConfirmAction = viewModel::confirmPendingAction,
                                onEditAction = viewModel::editPendingAction,
                                onDismissAction = viewModel::dismissPendingAction,
                                modifier = modifier
                            )

                            BottomTab.TASKS -> TasksScreen(
                                reminders = reminders,
                                onCreateReminder = { title, note, triggerMillis, repeat ->
                                    if (
                                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        ContextCompat.checkSelfPermission(
                                            this@MainActivity,
                                            Manifest.permission.POST_NOTIFICATIONS
                                        ) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                    viewModel.createReminderManual(title, note, triggerMillis, repeat)
                                },
                                onToggleComplete = viewModel::toggleReminderCompleted,
                                onSnooze = viewModel::snoozeReminder,
                                onDelete = viewModel::deleteReminder,
                                onRequestCalendarEvent = { title ->
                                    viewModel.requestCalendarEventConfirmation(title)
                                    currentTab = BottomTab.CHAT
                                },
                                modifier = modifier
                            )

                            BottomTab.NOTES -> NotesScreen(
                                notes = notes,
                                searchQuery = noteSearchQuery,
                                onSearchQueryChange = viewModel::onNoteSearchQueryChange,
                                onSaveNote = viewModel::saveNote,
                                onTogglePin = viewModel::toggleNotePinned,
                                onToggleChecklistItem = viewModel::toggleChecklistItem,
                                onAddChecklistItem = viewModel::addChecklistItem,
                                onDeleteNote = viewModel::deleteNote,
                                onTakePhotoForOcr = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        this@MainActivity,
                                        Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        takePictureLauncher.launch(null)
                                    } else {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                onPickImageForOcr = { pickImageLauncher.launch("image/*") },
                                isOcrBusy = isOcrBusy,
                                ocrDraftText = ocrDraftText,
                                ocrInfoMessage = ocrInfoMessage,
                                onOcrDraftChange = viewModel::updateOcrDraftText,
                                onSaveOcrAsNote = viewModel::saveOcrAsNote,
                                onAddOcrToShoppingList = viewModel::addOcrItemsToShoppingList,
                                onAskQuestionAboutOcr = { text ->
                                    viewModel.onDraftChange("Разбери текст с фото: $text")
                                    currentTab = BottomTab.CHAT
                                },
                                onDismissOcr = viewModel::dismissOcrDialog,
                                modifier = modifier
                            )

                            BottomTab.SETTINGS -> when (settingsSubScreen) {
                                SettingsSubScreen.MAIN -> SettingsScreen(
                                    settings = settings,
                                    availableVoices = availableVoices,
                                    onThemeChange = viewModel::setThemeMode,
                                    onVoiceChange = viewModel::setVoiceName,
                                    onSpeechRateChange = viewModel::setSpeechRate,
                                    onAutoSpeakChange = viewModel::setAutoSpeak,
                                    onInternetToggle = viewModel::setInternetEnabled,
                                    onOpenMemory = { settingsSubScreen = SettingsSubScreen.MEMORY },
                                    onClearAllMemory = viewModel::clearAllMemory,
                                    onOpenAuditLog = { settingsSubScreen = SettingsSubScreen.AUDIT_LOG },
                                    onOpenCapabilities = { settingsSubScreen = SettingsSubScreen.CAPABILITIES },
                                    onExportJson = { exportJsonLauncher.launch("pomoshchnik-backup.json") },
                                    onImportJson = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                                    onDeleteAllData = viewModel::deleteAllData,
                                    llmInstalled = llmInstalled,
                                    llmImporting = llmImporting,
                                    onImportLlm = { importLlmLauncher.launch(arrayOf("*/*")) },
                                    onDeleteLlm = viewModel::deleteLlmModel,
                                    modifier = modifier
                                )

                                SettingsSubScreen.MEMORY -> MemoryScreen(
                                    entries = memoryEntries,
                                    onBack = { settingsSubScreen = SettingsSubScreen.MAIN },
                                    onUpdateEntry = viewModel::updateMemoryEntry,
                                    onDeleteEntry = viewModel::deleteMemoryEntry,
                                    onClearAll = viewModel::clearAllMemory,
                                    modifier = modifier
                                )

                                SettingsSubScreen.AUDIT_LOG -> AuditLogScreen(
                                    entries = auditLogs,
                                    onBack = { settingsSubScreen = SettingsSubScreen.MAIN },
                                    onClear = viewModel::clearAuditLog,
                                    modifier = modifier
                                )

                                SettingsSubScreen.CAPABILITIES -> CapabilitiesScreen(
                                    onBack = { settingsSubScreen = SettingsSubScreen.MAIN },
                                    modifier = modifier
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

package ru.pomoshchnik.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.room.Room
import ru.pomoshchnik.app.core.network.NetworkMonitor
import ru.pomoshchnik.app.core.notifications.ReminderScheduler
import ru.pomoshchnik.app.core.ocr.TextRecognitionManager
import ru.pomoshchnik.app.core.security.CryptoManager
import ru.pomoshchnik.app.core.voice.VoiceManager
import ru.pomoshchnik.app.data.backup.JsonBackupManager
import ru.pomoshchnik.app.data.local.AppDatabase
import ru.pomoshchnik.app.data.repository.RoomAuditRepository
import ru.pomoshchnik.app.data.repository.RoomChatRepository
import ru.pomoshchnik.app.data.repository.RoomMemoryRepository
import ru.pomoshchnik.app.data.repository.RoomNoteRepository
import ru.pomoshchnik.app.data.repository.RoomReminderRepository
import ru.pomoshchnik.app.data.repository.SettingsStorage
import ru.pomoshchnik.app.data.web.WebSearchClient
import ru.pomoshchnik.app.domain.assistant.LocalLlmEngine
import ru.pomoshchnik.app.domain.assistant.MediaPipeLlmEngine
import ru.pomoshchnik.app.domain.assistant.RuleBasedLocalLlmEngine

class PomoshchnikApp : Application() {

    lateinit var database: AppDatabase
        private set
    lateinit var cryptoManager: CryptoManager
        private set
    lateinit var voiceManager: VoiceManager
        private set
    lateinit var ocrManager: TextRecognitionManager
        private set
    lateinit var reminderScheduler: ReminderScheduler
        private set
    lateinit var networkMonitor: NetworkMonitor
        private set
    lateinit var settingsStorage: SettingsStorage
        private set
    lateinit var jsonBackupManager: JsonBackupManager
        private set
    lateinit var localLlmEngine: LocalLlmEngine
        private set
    lateinit var mediaPipeEngine: MediaPipeLlmEngine
        private set
    lateinit var webSearchClient: WebSearchClient
        private set

    lateinit var chatRepository: RoomChatRepository
        private set
    lateinit var reminderRepository: RoomReminderRepository
        private set
    lateinit var noteRepository: RoomNoteRepository
        private set
    lateinit var memoryRepository: RoomMemoryRepository
        private set
    lateinit var auditRepository: RoomAuditRepository
        private set

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        database = Room.databaseBuilder(
            applicationContext,
            AppDatabase::class.java,
            "pomoshchnik.db"
        ).fallbackToDestructiveMigration().build()

        cryptoManager = CryptoManager()
        voiceManager = VoiceManager(applicationContext)
        ocrManager = TextRecognitionManager(applicationContext)
        reminderScheduler = ReminderScheduler(applicationContext)
        networkMonitor = NetworkMonitor(applicationContext)
        settingsStorage = SettingsStorage(applicationContext)
        jsonBackupManager = JsonBackupManager()
        mediaPipeEngine = MediaPipeLlmEngine(applicationContext, RuleBasedLocalLlmEngine())
        localLlmEngine = mediaPipeEngine
        webSearchClient = WebSearchClient()

        chatRepository = RoomChatRepository(database.chatDao())
        reminderRepository = RoomReminderRepository(database.reminderDao())
        noteRepository = RoomNoteRepository(database.noteDao())
        memoryRepository = RoomMemoryRepository(database.memoryDao(), cryptoManager)
        auditRepository = RoomAuditRepository(database.auditDao())
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                ReminderScheduler.CHANNEL_ID,
                getString(R.string.notification_channel_reminders_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.notification_channel_reminders_desc)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }
}

package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.data.settings.SettingsRepository
import com.example.data.translate.GoogleTranslateFallbackClient
import com.example.data.translate.MlKitModelManager
import com.example.data.translate.OcrAndTranslationPipeline
import com.example.service.ServiceStateHolder

class ScreenTransApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        container = AppContainer(this)
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val captureChannel = NotificationChannel(
                CHANNEL_CAPTURE_SERVICE,
                getString(R.string.notification_channel_capture_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_capture_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(captureChannel)
        }
    }

    companion object {
        const val CHANNEL_CAPTURE_SERVICE = "screentrans_capture_channel"
    }
}

class AppContainer(application: Application) {
    val settingsRepository = SettingsRepository(application)
    val googleFallbackClient = GoogleTranslateFallbackClient()
    val mlKitModelManager = MlKitModelManager()
    val ocrAndTranslationPipeline = OcrAndTranslationPipeline(googleFallbackClient)
    val serviceStateHolder = ServiceStateHolder()
}

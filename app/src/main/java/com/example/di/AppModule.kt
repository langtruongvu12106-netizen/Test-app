package com.example.di

import android.content.Context
import androidx.room.Room
import com.example.data.local.AppDatabase
import com.example.data.local.TranslationHistoryDao
import com.example.data.log.ErrorLogRepository
import com.example.data.settings.SettingsRepository
import com.example.data.translate.GoogleTranslateFallbackClient
import com.example.data.translate.MlKitModelManager
import com.example.data.translate.OcrAndTranslationPipeline
import com.example.service.ServiceStateHolder
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideSettingsRepository(
        @ApplicationContext context: Context
    ): SettingsRepository = SettingsRepository(context)

    @Provides
    @Singleton
    fun provideAppDatabase(
        @ApplicationContext context: Context
    ): AppDatabase = Room.databaseBuilder(
        context,
        AppDatabase::class.java,
        "screentrans_db"
    ).fallbackToDestructiveMigration(dropAllTables = false).build()

    @Provides
    fun provideTranslationHistoryDao(db: AppDatabase): TranslationHistoryDao =
        db.translationHistoryDao()

    @Provides
    @Singleton
    fun provideGoogleTranslateFallbackClient(): GoogleTranslateFallbackClient =
        GoogleTranslateFallbackClient()

    @Provides
    @Singleton
    fun provideMlKitModelManager(): MlKitModelManager = MlKitModelManager()

    @Provides
    @Singleton
    fun provideOcrAndTranslationPipeline(
        googleFallbackClient: GoogleTranslateFallbackClient,
        errorLogRepository: ErrorLogRepository
    ): OcrAndTranslationPipeline =
        OcrAndTranslationPipeline(googleFallbackClient, errorLogRepository)

    @Provides
    @Singleton
    fun provideServiceStateHolder(): ServiceStateHolder = ServiceStateHolder()
}

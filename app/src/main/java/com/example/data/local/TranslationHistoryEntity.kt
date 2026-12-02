package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "translation_history")
data class TranslationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val originalText: String,
    val translatedText: String,
    val sourceLang: String,
    val targetLang: String,
    val engineUsed: String,
    val timestampMs: Long = System.currentTimeMillis()
)

package com.example.data.local

import com.example.data.model.TranslatedBlock
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HistoryRepository @Inject constructor(
    private val dao: TranslationHistoryDao
) {
    fun observeHistory(query: String): Flow<List<TranslationHistoryEntity>> {
        val trimmed = query.trim()
        return if (trimmed.isEmpty()) dao.observeAll() else dao.search(trimmed)
    }

    suspend fun saveBlocks(
        blocks: List<TranslatedBlock>,
        targetLang: String
    ) {
        val meaningful = blocks.filter {
            it.translatedText.isNotBlank() &&
                !it.translatedText.equals(it.originalText, ignoreCase = true)
        }
        if (meaningful.isEmpty()) return

        val now = System.currentTimeMillis()
        val entities = meaningful.take(15).mapIndexed { index, block ->
            TranslationHistoryEntity(
                originalText = block.originalText,
                translatedText = block.translatedText,
                sourceLang = block.detectedLanguageCode,
                targetLang = targetLang,
                engineUsed = block.engineUsed,
                timestampMs = now + index
            )
        }
        dao.insertAll(entities)
    }

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    suspend fun clearAll() = dao.clearAll()
}

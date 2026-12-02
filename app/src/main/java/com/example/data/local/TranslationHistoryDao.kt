package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TranslationHistoryDao {
    @Query("SELECT * FROM translation_history ORDER BY timestampMs DESC LIMIT 300")
    fun observeAll(): Flow<List<TranslationHistoryEntity>>

    @Query(
        """
        SELECT * FROM translation_history
        WHERE originalText LIKE '%' || :query || '%'
           OR translatedText LIKE '%' || :query || '%'
        ORDER BY timestampMs DESC
        LIMIT 300
        """
    )
    fun search(query: String): Flow<List<TranslationHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<TranslationHistoryEntity>)

    @Query("DELETE FROM translation_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM translation_history")
    suspend fun clearAll()
}

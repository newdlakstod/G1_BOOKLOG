package com.g1.booklog.data.database.dao

import androidx.room.*
import com.g1.booklog.data.model.Sentence
import kotlinx.coroutines.flow.Flow

@Dao
interface SentenceDao {
    @Query("SELECT * FROM sentences ORDER BY createdAt DESC, id DESC")
    fun getAll(): Flow<List<Sentence>>

    /** 같은 id가 있으면 고친다 */
    @Upsert
    suspend fun save(sentences: List<Sentence>)

    @Delete
    suspend fun delete(sentence: Sentence)

    @Query("DELETE FROM sentences")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(sentences: List<Sentence>) {
        deleteAll()
        save(sentences)
    }
}

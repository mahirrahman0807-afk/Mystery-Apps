package com.example.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PdfDocumentDao {
    @Query("SELECT * FROM pdf_history ORDER BY dateCreatedMillis DESC")
    fun getAllPdfHistories(): Flow<List<PdfDocumentHistory>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(pdf: PdfDocumentHistory)

    @Update
    suspend fun update(pdf: PdfDocumentHistory)

    @Query("DELETE FROM pdf_history WHERE id = :id")
    suspend fun deleteById(id: Int)
}

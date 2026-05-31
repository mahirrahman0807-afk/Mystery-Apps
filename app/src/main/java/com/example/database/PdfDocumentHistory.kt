package com.example.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pdf_history")
data class PdfDocumentHistory(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val fileName: String,
    val filePath: String,
    val dateCreatedMillis: Long = System.currentTimeMillis(),
    val pageSize: String,
    val pageCount: Int,
    val fileSizeBytes: Long
)

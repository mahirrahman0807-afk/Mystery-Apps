package com.example.database

import kotlinx.coroutines.flow.Flow

class PdfRepository(private val pdfDocumentDao: PdfDocumentDao) {
    val allPdfHistories: Flow<List<PdfDocumentHistory>> = pdfDocumentDao.getAllPdfHistories()

    suspend fun insert(pdf: PdfDocumentHistory) {
        pdfDocumentDao.insert(pdf)
    }

    suspend fun update(pdf: PdfDocumentHistory) {
        pdfDocumentDao.update(pdf)
    }

    suspend fun deleteById(id: Int) {
        pdfDocumentDao.deleteById(id)
    }
}

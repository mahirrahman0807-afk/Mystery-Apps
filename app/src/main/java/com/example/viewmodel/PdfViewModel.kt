package com.example.viewmodel

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.database.PdfDocumentHistory
import com.example.database.PdfRepository
import com.example.utils.PdfCompressQuality
import com.example.utils.PdfConversionOptions
import com.example.utils.PdfConverter
import com.example.utils.PdfImageScale
import com.example.utils.PdfMargin
import com.example.utils.PdfPageSize
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface ConversionState {
    object Idle : ConversionState
    data class Converting(val progressText: String, val progressFraction: Float) : ConversionState
    data class Success(val file: File, val pageCount: Int, val fileSizeBytes: Long) : ConversionState
    data class Error(val message: String) : ConversionState
}

class PdfViewModel(private val repository: PdfRepository) : ViewModel() {

    private val _selectedImageUris = MutableStateFlow<List<Uri>>(emptyList())
    val selectedImageUris: StateFlow<List<Uri>> = _selectedImageUris.asStateFlow()

    private val _options = MutableStateFlow(PdfConversionOptions())
    val options: StateFlow<PdfConversionOptions> = _options.asStateFlow()

    private val _documentName = MutableStateFlow("")
    val documentName: StateFlow<String> = _documentName.asStateFlow()

    private val _conversionState = MutableStateFlow<ConversionState>(ConversionState.Idle)
    val conversionState: StateFlow<ConversionState> = _conversionState.asStateFlow()

    private val _activeTab = MutableStateFlow(0) // 0 = Converter, 1 = History
    val activeTab: StateFlow<Int> = _activeTab.asStateFlow()

    val pdfHistories: StateFlow<List<PdfDocumentHistory>> = repository.allPdfHistories
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    init {
        generateDefaultDocumentName()
    }

    fun generateDefaultDocumentName() {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        _documentName.value = "PDF_$timestamp"
    }

    fun selectTab(tab: Int) {
        _activeTab.value = tab
    }

    fun addImages(uris: List<Uri>) {
        val currentList = _selectedImageUris.value.toMutableList()
        currentList.addAll(uris)
        _selectedImageUris.value = currentList
    }

    fun removeImage(index: Int) {
        val currentList = _selectedImageUris.value.toMutableList()
        if (index in currentList.indices) {
            currentList.removeAt(index)
            _selectedImageUris.value = currentList
        }
    }

    fun moveImage(index: Int, up: Boolean) {
        val currentList = _selectedImageUris.value.toMutableList()
        val targetIndex = if (up) index - 1 else index + 1
        if (index in currentList.indices && targetIndex in currentList.indices) {
            val item = currentList.removeAt(index)
            currentList.add(targetIndex, item)
            _selectedImageUris.value = currentList
        }
    }

    fun clearSelected() {
        _selectedImageUris.value = emptyList()
        generateDefaultDocumentName()
    }

    fun setPageSize(pageSize: PdfPageSize) {
        _options.value = _options.value.copy(pageSize = pageSize)
    }

    fun setImageScale(imageScale: PdfImageScale) {
        _options.value = _options.value.copy(imageScale = imageScale)
    }

    fun setMargin(margin: PdfMargin) {
        _options.value = _options.value.copy(margin = margin)
    }

    fun setCompressQuality(compressQuality: PdfCompressQuality) {
        _options.value = _options.value.copy(compressQuality = compressQuality)
    }

    fun setDocumentName(name: String) {
        _documentName.value = name
    }

    fun resetConversionState() {
        _conversionState.value = ConversionState.Idle
    }

    fun convertImagesToPdf(context: Context) {
        val uris = _selectedImageUris.value
        if (uris.isEmpty()) {
            _conversionState.value = ConversionState.Error("Please select at least one image.")
            return
        }

        var docName = _documentName.value.trim()
        if (docName.isEmpty()) {
            docName = "Converted_Document"
        }

        val finalDocName = if (docName.endsWith(".pdf", ignoreCase = true)) docName else "$docName.pdf"
        val conversionOptions = _options.value

        viewModelScope.launch {
            _conversionState.value = ConversionState.Converting("Initializing conversion...", 0f)

            try {
                val pdfFile = PdfConverter.convertImagesToPdf(
                    context = context,
                    imageUris = uris,
                    outputFileName = finalDocName,
                    options = conversionOptions,
                    onProgress = { index, total, statusText ->
                        val percent = if (total > 0) index.toFloat() / total else 0f
                        _conversionState.value = ConversionState.Converting(statusText, percent)
                    }
                )

                if (pdfFile != null && pdfFile.exists()) {
                    val length = pdfFile.length()
                    
                    // Save history record in Room db
                    val historyRecord = PdfDocumentHistory(
                        fileName = pdfFile.name,
                        filePath = pdfFile.absolutePath,
                        pageSize = when (conversionOptions.pageSize) {
                            PdfPageSize.A4_PORTRAIT -> "A4 (Portrait)"
                            PdfPageSize.A4_LANDSCAPE -> "A4 (Landscape)"
                            PdfPageSize.FIT_IMAGE -> "Original Crop"
                        },
                        pageCount = uris.size,
                        fileSizeBytes = length
                    )
                    
                    repository.insert(historyRecord)

                    _conversionState.value = ConversionState.Success(
                        file = pdfFile,
                        pageCount = uris.size,
                        fileSizeBytes = length
                    )
                } else {
                    _conversionState.value = ConversionState.Error("Failed to build PDF. Please try again.")
                }
            } catch (e: Exception) {
                _conversionState.value = ConversionState.Error(e.localizedMessage ?: "Unknown compilation error.")
            }
        }
    }

    fun deleteHistoryItem(context: Context, item: PdfDocumentHistory) {
        viewModelScope.launch {
            // Delete record
            repository.deleteById(item.id)
            // Delete actual file
            try {
                val file = File(item.filePath)
                if (file.exists()) {
                    file.delete()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun updateHistoryItem(item: PdfDocumentHistory) {
        viewModelScope.launch {
            repository.update(item)
        }
    }

    fun openPdfFile(context: Context, filePath: String) {
        try {
            val file = File(filePath)
            if (!file.exists()) return
            
            val authority = "com.aistudio.phototopdf.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)
            
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(Intent.createChooser(intent, "Open PDF"))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun sharePdfFile(context: Context, filePath: String) {
        try {
            val file = File(filePath)
            if (!file.exists()) return
            
            val authority = "com.aistudio.phototopdf.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)
            
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            context.startActivity(Intent.createChooser(intent, "Share PDF"))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun formatFileSize(bytes: Long): String {
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return if (mb > 1) {
            String.format(Locale.getDefault(), "%.2f MB", mb)
        } else {
            String.format(Locale.getDefault(), "%.1f KB", kb)
        }
    }

    fun formatTimestamp(millis: Long): String {
        return SimpleDateFormat("MMM dd, yyyy 'at' hh:mm a", Locale.getDefault()).format(Date(millis))
    }
}

class PdfViewModelFactory(private val repository: PdfRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(PdfViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return PdfViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}

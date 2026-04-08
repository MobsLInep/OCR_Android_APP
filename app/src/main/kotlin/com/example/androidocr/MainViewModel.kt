package com.example.androidocr

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.StateFlowImpl
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ViewModel that orchestrates PDF loading, page rendering, and OCR processing.
 * Exposes OcrResult as StateFlow for UI consumption.
 */
class MainViewModel(private val context: Context) : ViewModel() {

    private val pdfRenderer by lazy { PdfPageRenderer(context) }
    private val ocrInterpreter by lazy { OcrInterpreter.create(context) }

    // UI States
    val uiState = MutableStateFlow(UiState.Idle)

    // Result of OCR processing
    private val _ocrResult = MutableStateFlow<OcrResult?>(null)
    val ocrResult: StateFlow<OcrResult?> = _ocrResult.asStateFlow()

    // Current page being processed/displayed
    private val _currentPage = MutableStateFlow(0)
    val currentPage: StateFlow<Int> = _currentPage.asStateFlow()

    // Total pages in PDF
    private val _totalPages = MutableStateFlow(0)
    val totalPages: StateFlow<Int> = _totalPages.asStateFlow()

    // Progress indicator for OCR (per-page)
    private val _ocrProgress = MutableStateFlow<Float>(0f)
    val ocrProgress: StateFlow<Float> = _ocrProgress.asStateFlow()

    private var job: Job? = null

    init {
        // Observe current page changes to trigger OCR
        viewModelScope.launch {
            _currentPage.collect { page ->
                if (page >= 0 && page < _totalPages.value) {
                    processPageOcr(page)
                }
            }
        }
    }

    /**
     * Load PDF from file path (e.g., from storage picker).
     */
    fun loadPdf(filePath: String) {
        viewModelScope.launch {
            uiState.update { it.copy(isLoading = true) }
            try {
                // In real app: replace PdfRenderer initialization with actual file path
                // For now, just reset state
                _totalPages.value = pdfRenderer.pdfReader?.numPages ?: 0
                _currentPage.value = 0
                uiState.update { it.copy(isLoading = false, error = null) }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Failed to load PDF", e)
                uiState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    /**
     * Trigger OCR on current page.
     */
    fun processPageOcr(pageIndex: Int) {
        viewModelScope.launch {
            uiState.update { it.copy(isProcessing = true) }
            _ocrProgress.value = 0f
            try {
                val bitmap = pdfRenderer.renderPage(pageIndex)
                    ?: throw Exception("Failed to render page $pageIndex")
                _ocrProgress.value = 0.5f

                // Offload OCR to background thread
                val result = withContext(Dispatchers.Default) {
                    ocrInterpreter.runOcr(bitmap)
                }
                _ocrProgress.value = 1f
                _ocrResult.value = OcrResult.Success(result)

                // Release bitmap memory
                bitmap.recycle()
            } catch (e: Exception) {
                Log.e("MainViewModel", "OCR failed", e)
                _ocrResult.value = OcrResult.Error(e.message ?: "Unknown error")
            } finally {
                uiState.update { it.copy(isProcessing = false) }
            }
        }
    }

    /**
     * Share extracted text via system share intent.
     */
    fun shareText(text: String) {
        // Implementation delegated to Activity via callback or exposed event
        // For simplicity, ViewModel exposes event; Activity handles share
    }

    /**
     * Copy text to clipboard.
     */
    fun copyText(text: String) {
        // Delegated to Activity
    }

    /**
     * Cleanup resources.
     */
    override fun onCleared() {
        super.onCleared()
        job?.cancel()
        pdfRenderer.close()
        ocrInterpreter.close()
    }
}

/**
 * UI State for MainScreen.
 */
data class UiState(
    val isLoading: Boolean = false,
    val isProcessing: Boolean = false,
    val error: String? = null
) {
    companion object {
        val Idle = UiState()
    }
}

/**
 * Result of OCR processing.
 */
sealed class OcrResult {
    data class Success(val text: String) : OcrResult()
    data class Error(val message: String) : OcrResult()
    object Empty : OcrResult()
}

package com.example.scanner

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.db.RecentFileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class HandwritingPageThumb(
    val uri: Uri,
    val thumbnail: Bitmap?
)

data class HandwritingUiState(
    val pages: List<HandwritingPageThumb> = emptyList(),
    val isCameraOpen: Boolean = false,
    val flashEnabled: Boolean = false,
    val isCapturing: Boolean = false,
    val style: HandwritingStyle = HandwritingStyle.SMART_DOCUMENT,
    val language: HandwritingLanguage = HandwritingLanguage.AUTO,
    val fixSpelling: Boolean = true,
    val isTranscribing: Boolean = false,
    val progressMessage: String = "",
    val transcribedText: String = "",
    val documentTitle: String = "",
    val fontStyle: TypedFontStyle = TypedFontStyle.MODERN_SANS,
    val textSize: TypedTextSize = TypedTextSize.STANDARD,
    val activeTab: Int = 0, // 0 = Typed Preview, 1 = Edit Text
    val isExporting: Boolean = false,
    val savedFile: File? = null,
    val savedFormatLabel: String = "",
    val errorMessage: String? = null,
    val isMissingApiKey: Boolean = false,
    val wordCount: Int = 0
)

class HandwritingViewModel(application: Application) : AndroidViewModel(application) {

    private val recentFileRepository = RecentFileRepository(application)

    private val _uiState = MutableStateFlow(
        HandwritingUiState(
            documentTitle = defaultTitle()
        )
    )
    val uiState: StateFlow<HandwritingUiState> = _uiState.asStateFlow()

    fun addImageUris(uris: List<Uri>, autoConvertIfEmpty: Boolean = false) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    val existing = _uiState.value.pages.any { it.uri == uri }
                    if (existing) null
                    else {
                        val thumb = ScanImageProcessor.decodeCorrectedBitmap(getApplication(), uri, 420)
                        HandwritingPageThumb(uri, thumb)
                    }
                }
            }
            if (loaded.isNotEmpty()) {
                _uiState.update { state ->
                    state.copy(
                        pages = state.pages + loaded,
                        isCameraOpen = false,
                        isCapturing = false,
                        errorMessage = null
                    )
                }
                if (autoConvertIfEmpty && _uiState.value.transcribedText.isBlank()) {
                    convertHandwriting()
                }
            } else {
                _uiState.update { it.copy(isCameraOpen = false, isCapturing = false) }
            }
        }
    }

    fun removePage(index: Int) {
        _uiState.update { state ->
            if (index !in state.pages.indices) return@update state
            val updated = state.pages.toMutableList().apply { removeAt(index) }
            state.copy(pages = updated)
        }
    }

    fun openCamera() {
        _uiState.update { it.copy(isCameraOpen = true, errorMessage = null) }
    }

    fun closeCamera() {
        _uiState.update { it.copy(isCameraOpen = false, isCapturing = false) }
    }

    fun toggleFlash() {
        _uiState.update { it.copy(flashEnabled = !it.flashEnabled) }
    }

    fun setCapturing(capturing: Boolean) {
        _uiState.update { it.copy(isCapturing = capturing) }
    }

    fun setStyle(style: HandwritingStyle) {
        _uiState.update { it.copy(style = style) }
    }

    fun setLanguage(language: HandwritingLanguage) {
        _uiState.update { it.copy(language = language) }
    }

    fun setFixSpelling(fix: Boolean) {
        _uiState.update { it.copy(fixSpelling = fix) }
    }

    fun setFontStyle(fontStyle: TypedFontStyle) {
        _uiState.update { it.copy(fontStyle = fontStyle) }
    }

    fun setTextSize(textSize: TypedTextSize) {
        _uiState.update { it.copy(textSize = textSize) }
    }

    fun setActiveTab(tab: Int) {
        _uiState.update { it.copy(activeTab = tab.coerceIn(0, 1)) }
    }

    fun updateTranscribedText(text: String) {
        val words = if (text.trim().isEmpty()) 0 else text.trim().split(Regex("\\s+")).size
        _uiState.update { it.copy(transcribedText = text, wordCount = words, savedFile = null) }
    }

    fun updateDocumentTitle(title: String) {
        _uiState.update { it.copy(documentTitle = title, savedFile = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null, isMissingApiKey = false) }
    }

    fun showError(message: String) {
        _uiState.update { it.copy(errorMessage = message, isCapturing = false, isExporting = false) }
    }

    fun convertHandwriting() {
        val state = _uiState.value
        if (state.pages.isEmpty() || state.isTranscribing) return

        _uiState.update {
            it.copy(
                isTranscribing = true,
                progressMessage = "Preparing handwritten page(s)...",
                errorMessage = null,
                isMissingApiKey = false,
                savedFile = null
            )
        }

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                HandwritingDigitizer.digitizeHandwrittenImages(
                    context = getApplication(),
                    imageUris = state.pages.map { it.uri },
                    style = state.style,
                    language = state.language,
                    fixSpelling = state.fixSpelling,
                    onProgress = { _, _, status ->
                        _uiState.update { it.copy(progressMessage = status) }
                    }
                )
            }

            when (result) {
                is HandwritingResult.Success -> {
                    val extractedTitle = result.formattedText
                        .lineSequence()
                        .firstOrNull { it.trim().startsWith("# ") }
                        ?.removePrefix("# ")
                        ?.trim()
                        ?.take(48)

                    _uiState.update { current ->
                        current.copy(
                            isTranscribing = false,
                            progressMessage = "",
                            transcribedText = result.formattedText,
                            wordCount = result.wordCount,
                            documentTitle = if (!extractedTitle.isNullOrBlank()) extractedTitle else current.documentTitle,
                            activeTab = 0
                        )
                    }
                }
                is HandwritingResult.Error -> {
                    _uiState.update { current ->
                        current.copy(
                            isTranscribing = false,
                            progressMessage = "",
                            errorMessage = result.message,
                            isMissingApiKey = result.isMissingApiKey
                        )
                    }
                }
            }
        }
    }

    fun exportAsTypedPdf() {
        val state = _uiState.value
        if (state.transcribedText.isBlank() || state.isExporting) return

        _uiState.update { it.copy(isExporting = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    TypedDocumentRenderer.renderToTypedPdf(
                        context = getApplication(),
                        formattedText = state.transcribedText,
                        docTitle = state.documentTitle,
                        fontStyle = state.fontStyle,
                        textSize = state.textSize,
                        outputFileName = state.documentTitle.ifBlank { defaultTitle() }
                    )
                }
                recentFileRepository.addRecentFile(file, "Handwriting to Typed", null)
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        savedFile = file,
                        savedFormatLabel = "Typed PDF"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        errorMessage = e.localizedMessage ?: "Failed to export typed PDF."
                    )
                }
            }
        }
    }

    fun exportAsWordDoc() {
        val state = _uiState.value
        if (state.transcribedText.isBlank() || state.isExporting) return

        _uiState.update { it.copy(isExporting = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    TypedDocumentRenderer.renderToWordDoc(
                        context = getApplication(),
                        formattedText = state.transcribedText,
                        docTitle = state.documentTitle,
                        fontStyle = state.fontStyle,
                        outputFileName = state.documentTitle.ifBlank { defaultTitle() }
                    )
                }
                recentFileRepository.addRecentFile(file, "Handwriting to Word", null)
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        savedFile = file,
                        savedFormatLabel = "Word Document (.doc)"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        errorMessage = e.localizedMessage ?: "Failed to export Word document."
                    )
                }
            }
        }
    }

    fun exportAsTextFile() {
        val state = _uiState.value
        if (state.transcribedText.isBlank() || state.isExporting) return

        _uiState.update { it.copy(isExporting = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    TypedDocumentRenderer.renderToTextFile(
                        context = getApplication(),
                        formattedText = state.transcribedText,
                        outputFileName = state.documentTitle.ifBlank { defaultTitle() }
                    )
                }
                recentFileRepository.addRecentFile(file, "Handwriting to Text", null)
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        savedFile = file,
                        savedFormatLabel = "Plain Text (.txt)"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        errorMessage = e.localizedMessage ?: "Failed to export text file."
                    )
                }
            }
        }
    }

    private fun defaultTitle(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "Typed_Doc_$stamp"
    }
}

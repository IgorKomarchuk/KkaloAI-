package com.kkaloai.app.ui.scanner

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kkaloai.app.data.model.GeminiFoodResponse
import com.kkaloai.app.data.remote.GeminiRepository
import com.kkaloai.app.util.AchievementEngine
import com.kkaloai.app.util.AnalyticsManager
import com.kkaloai.app.util.FileLogger
import com.kkaloai.app.util.ScannerError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import javax.inject.Inject

enum class ScannerMode { FOOD, RECIPE, MENU, FRIDGE }

sealed class ScannerUiState {
    object Idle : ScannerUiState()
    object Loading : ScannerUiState()
    data class Success(val foodResponse: GeminiFoodResponse) : ScannerUiState()
    data class RecipeSuccess(val response: com.kkaloai.app.data.model.RecipeScanResponse) : ScannerUiState()
    data class MenuSuccess(val response: com.kkaloai.app.data.model.MenuScanResponse) : ScannerUiState()
    data class FridgeSuccess(val response: com.kkaloai.app.data.model.FridgeScanResponse) : ScannerUiState()
    data class Error(val error: ScannerError) : ScannerUiState()
}

@HiltViewModel
class ScannerViewModel @Inject constructor(
    private val geminiRepository: GeminiRepository,
    private val analyticsManager: AnalyticsManager,
    private val achievementEngine: AchievementEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow<ScannerUiState>(ScannerUiState.Idle)
    val uiState: StateFlow<ScannerUiState> = _uiState

    private val _userHint = MutableStateFlow<String?>(null)
    val userHint: StateFlow<String?> = _userHint

    private val _mode = MutableStateFlow(ScannerMode.FOOD)
    val mode: StateFlow<ScannerMode> = _mode

    private var lastImage: Bitmap? = null
    private var lastVoiceText: String? = null
    private var analysisJob: Job? = null

    fun setMode(m: ScannerMode) { if (_uiState.value !is ScannerUiState.Loading) _mode.value = m }

    fun updateUserHint(hint: String?) {
        _userHint.value = hint
    }

    fun onImageCaptured(bitmap: Bitmap) {
        if (_uiState.value is ScannerUiState.Loading) return
        lastImage = bitmap
        lastVoiceText = null
        val requestedMode = _mode.value
        val hint = _userHint.value
        val scanStartMs = System.currentTimeMillis()
        _uiState.value = ScannerUiState.Loading
        analysisJob = viewModelScope.launch {
            val outcome = when (requestedMode) {
                ScannerMode.FOOD -> geminiRepository.recognizeFood(bitmap, hint).map { it as Any }
                ScannerMode.RECIPE -> geminiRepository.recognizeRecipe(bitmap).map { it as Any }
                ScannerMode.MENU -> geminiRepository.recognizeMenu(bitmap).map { it as Any }
                ScannerMode.FRIDGE -> geminiRepository.suggestFromFridge(bitmap).map { it as Any }
            }
            val durationMs = System.currentTimeMillis() - scanStartMs
            ensureActive()
            val scannerType = requestedMode.name.lowercase()
            outcome.onSuccess { response ->
                analyticsManager.logScannerUsed(scannerType, durationMs)
                _uiState.value = when (response) {
                    is GeminiFoodResponse -> {
                        ScannerUiState.Success(response)
                    }
                    is com.kkaloai.app.data.model.RecipeScanResponse -> ScannerUiState.RecipeSuccess(response)
                    is com.kkaloai.app.data.model.MenuScanResponse -> ScannerUiState.MenuSuccess(response)
                    is com.kkaloai.app.data.model.FridgeScanResponse -> ScannerUiState.FridgeSuccess(response)
                    else -> ScannerUiState.Error(ScannerError.Unknown)
                }
            }.onFailure { error ->
                val httpCode = (error as? retrofit2.HttpException)?.code()
                FileLogger.e("ScannerViewModel", "Scan failed; httpCode=$httpCode")
                val mapped = ScannerError.fromException(error)
                _uiState.value = ScannerUiState.Error(mapped)
                analyticsManager.logScannerError(
                    errorType = mapped::class.simpleName ?: "Unknown",
                    message = mapped::class.simpleName ?: "Unknown",
                    errorSource = "scan_$scannerType"
                )
            }
        }
    }

    fun onVoiceInput(spokenText: String) {
        if (spokenText.isBlank() || spokenText.length > 4_000 || _uiState.value is ScannerUiState.Loading) return
        val description = spokenText.trim()
        lastVoiceText = description
        lastImage = null
        achievementEngine.onVoiceScan()
        _uiState.value = ScannerUiState.Loading
        analysisJob = viewModelScope.launch {
            val result = geminiRepository.recognizeFoodFromText(description)
            ensureActive()
            result.onSuccess { response ->
                _uiState.value = ScannerUiState.Success(response)
            }.onFailure { error ->
                val mapped = ScannerError.fromException(error)
                FileLogger.e("ScannerViewModel", "Voice analysis failed; category=${mapped::class.simpleName}")
                _uiState.value = ScannerUiState.Error(mapped)
                analyticsManager.logScannerError("voice_parse_failure", mapped::class.simpleName ?: "Unknown")
            }
        }
    }

    fun retryLast() {
        lastImage?.let { onImageCaptured(it); return }
        lastVoiceText?.let { onVoiceInput(it); return }
        resetState()
    }

    fun resetState() {
        analysisJob?.cancel()
        _uiState.value = ScannerUiState.Idle
    }

    fun clearInput() {
        resetState()
        lastVoiceText = null
        lastImage = null
        _userHint.value = null
    }
}

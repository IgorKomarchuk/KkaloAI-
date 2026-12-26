package com.kkaloai.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kkaloai.app.data.health.HealthConnectManager
import com.kkaloai.app.data.local.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val userPreferences: UserPreferences,
    private val healthConnectManager: HealthConnectManager
) : ViewModel() {
    val calorieGoal = userPreferences.calorieGoal.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences.DEFAULT_CALORIE_GOAL)
    val isGlp1Mode = userPreferences.isGlp1Mode.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val isHormonalMode = userPreferences.isHormonalMode.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val useImperial = userPreferences.useImperial.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val darkAppearance: StateFlow<Boolean?> = userPreferences.darkAppearance.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _saveErrors = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val saveErrors: SharedFlow<Unit> = _saveErrors
    private val _healthPermissionsGranted = MutableStateFlow(false)
    val healthPermissionsGranted: StateFlow<Boolean> = _healthPermissionsGranted
    private val _healthAvailability = MutableStateFlow(healthConnectManager.availability)
    val healthAvailability: StateFlow<HealthConnectManager.Availability> = _healthAvailability
    private val _healthCheckFailed = MutableStateFlow(false)
    val healthCheckFailed: StateFlow<Boolean> = _healthCheckFailed
    val healthPermissions = healthConnectManager.permissions

    init { checkHealthPermissions() }

    fun checkHealthPermissions() {
        viewModelScope.launch {
            try {
                _healthAvailability.value = healthConnectManager.availability
                _healthPermissionsGranted.value = healthConnectManager.hasAllPermissions()
                _healthCheckFailed.value = false
            } catch (error: CancellationException) { throw error
            } catch (_: Exception) {
                _healthCheckFailed.value = true
            }
        }
    }

    fun setCalorieGoal(value: Int) {
        if (value !in MIN_CALORIE_GOAL..MAX_CALORIE_GOAL) return
        save { userPreferences.setCalorieGoal(value) }
    }
    fun setGlp1Mode(enabled: Boolean) = save { userPreferences.setGlp1Mode(enabled) }
    fun setHormonalMode(enabled: Boolean) = save { userPreferences.setHormonalMode(enabled) }
    fun setUseImperial(enabled: Boolean) = save { userPreferences.setUseImperial(enabled) }
    fun setDarkAppearance(value: Boolean?) = save { userPreferences.setDarkAppearance(value) }

    private fun save(action: suspend () -> Unit) {
        viewModelScope.launch {
            try { action()
            } catch (error: CancellationException) { throw error
            } catch (_: Exception) { _saveErrors.tryEmit(Unit) }
        }
    }

    companion object {
        const val MIN_CALORIE_GOAL = 1200
        const val MAX_CALORIE_GOAL = 4000
        fun validCalorieGoal(value: String): Boolean = value.toIntOrNull()?.let { it in MIN_CALORIE_GOAL..MAX_CALORIE_GOAL } == true
    }
}

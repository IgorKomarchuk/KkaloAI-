package com.kkaloai.app.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kkaloai.app.data.local.UserPreferences
import com.kkaloai.app.util.AnalyticsManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OnboardingUiState(
    val profile: OnboardingProfileDraft = OnboardingProfileDraft(),
    val existingCalorieTarget: Int = UserPreferences.DEFAULT_CALORIE_GOAL,
    val loading: Boolean = true,
    val saving: Boolean = false,
    val loadFailed: Boolean = false,
    val saveFailed: Boolean = false
) {
    val calorieTarget: Int get() = profile.targetCalories(existingCalorieTarget)
}

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val userPreferences: UserPreferences,
    private val analyticsManager: AnalyticsManager
) : ViewModel() {
    private val _state = MutableStateFlow(OnboardingUiState())
    val state: StateFlow<OnboardingUiState> = _state

    init { loadProfile() }

    fun onSampleAdjusted() {
        analyticsManager.checkoutEvent("demo_portion_adjusted")
    }

    private var lastVisibleStep: Int? = null

    fun onStepVisible(step: Int) {
        if (step == lastVisibleStep) return
        val label = listOf("demo", "profile", "summary").getOrNull(step) ?: return
        lastVisibleStep = step
        runCatching { analyticsManager.logOnboardingStep(step + 1, label) }
    }

    fun loadProfile() {
        if (_state.value.saving) return
        _state.update { it.copy(loading = true, loadFailed = false) }
        viewModelScope.launch {
            try {
                val age = userPreferences.age.first()
                val height = userPreferences.heightCm.first()
                val weight = userPreferences.weightKg.first()
                val loaded = OnboardingProfileDraft(
                    goal = userPreferences.healthGoal.first(),
                    personalize = age != null && height != null && weight != null,
                    age = age?.toString().orEmpty(),
                    heightCm = height?.toString().orEmpty(),
                    weightKg = weight?.let { if (it % 1f == 0f) it.toInt().toString() else it.toString() }.orEmpty(),
                    sex = userPreferences.sex.first() ?: com.kkaloai.app.data.local.Sex.FEMALE,
                    activity = userPreferences.activityLevel.first(),
                    weeklyRateKg = userPreferences.weeklyRateKg.first()
                )
                _state.value = OnboardingUiState(
                    profile = loaded,
                    existingCalorieTarget = userPreferences.calorieGoal.first(),
                    loading = false
                )
            } catch (error: CancellationException) { throw error
            } catch (_: Exception) {
                _state.update { it.copy(loading = false, loadFailed = true) }
            }
        }
    }

    fun updateProfile(transform: (OnboardingProfileDraft) -> OnboardingProfileDraft) {
        if (_state.value.loading || _state.value.loadFailed || _state.value.saving) return
        _state.update { it.copy(profile = transform(it.profile), saveFailed = false) }
    }

    fun persistChoices(onSaved: () -> Unit = {}) {
        val current = _state.value
        if (current.loading || current.loadFailed || current.saving || current.profile.errors().isNotEmpty()) return
        _state.update { it.copy(saving = true, saveFailed = false) }
        viewModelScope.launch {
            try {
                userPreferences.setHealthGoal(current.profile.goal)
                current.profile.valuesForSaving()?.let { profile ->
                    userPreferences.setProfile(
                        age = profile.age, sex = profile.sex, heightCm = profile.heightCm,
                        weightKg = profile.weightKg, activity = profile.activity, weeklyRate = profile.weeklyRateKg
                    )
                    userPreferences.setCalorieGoal(current.calorieTarget)
                }
                // Optional health modes belong to Settings. Preserve their existing values.
                userPreferences.setOnboardingComplete(true)
                _state.update { it.copy(saving = false) }
                runCatching { analyticsManager.logOnboardingComplete(current.profile.goal.name.lowercase(), "standard") }
                onSaved()
            } catch (error: CancellationException) { throw error
            } catch (_: Exception) {
                _state.update { it.copy(saving = false, saveFailed = true) }
            }
        }
    }
}

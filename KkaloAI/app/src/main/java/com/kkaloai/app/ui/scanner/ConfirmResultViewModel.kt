package com.kkaloai.app.ui.scanner

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.kkaloai.app.data.health.HealthConnectManager
import com.kkaloai.app.data.local.*
import com.kkaloai.app.data.model.GeminiFoodResponse
import com.kkaloai.app.util.*
import com.kkaloai.app.worker.MealSyncWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ConfirmResultViewModel @Inject constructor(
    private val mealDao: MealDao,
    private val database: KkaloAiDatabase,
    private val healthConnectManager: HealthConnectManager,
    private val analyticsManager: AnalyticsManager,
    private val userPreferences: UserPreferences,
    private val achievementEngine: AchievementEngine,
    @ApplicationContext private val context: Context
) : ViewModel() {
    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving
    private val _saveFailed = MutableStateFlow(false)
    val saveFailed: StateFlow<Boolean> = _saveFailed
    private var saved = false

    fun saveMeal(response: GeminiFoodResponse, targetEpochDay: Long? = null, onDone: (List<Int>) -> Unit) {
        if (_isSaving.value || saved) return
        _isSaving.value = true
        _saveFailed.value = false
        viewModelScope.launch {
            val ids = try {
                FoodResponseValidator.validate(response)
                require(response.items.all { item ->
                    item.amountGrams == null || (item.amountGrams.isFinite() && item.amountGrams > 0f && item.amountGrams <= 100_000f)
                }) { "Invalid food amount" }
                val now = MealDay.timestampFor(targetEpochDay)
                database.withTransaction {
                    response.items.map { item ->
                        val id = mealDao.insertMeal(MealEntry(name = item.name.trim(), calories = item.calories,
                            proteins = item.proteins, carbs = item.carbs, fats = item.fats, timestamp = now,
                            amountGrams = item.amountGrams))
                        require(id in 1L..Int.MAX_VALUE.toLong()) { "Invalid saved meal ID" }
                        id.toInt()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                FileLogger.e("ConfirmResultViewModel", "Local save failed", e)
                _saveFailed.value = true
                _isSaving.value = false
                return@launch
            }
            saved = true
            runCatching { MealSyncWorker.enqueue(context) }
            if (targetEpochDay == null || targetEpochDay == java.time.LocalDate.now().toEpochDay()) {
                runCatching { userPreferences.updateStreak() }
                runCatching { achievementEngine.onStreak(userPreferences.currentStreak.first()) }
            }
            runCatching {
                val total = mealDao.countAll()
                achievementEngine.onMealLogged(total)
                analyticsManager.logMealSaved(totalCalories = response.items.sumOf { it.calories }, itemCount = response.items.size, isFirst = total == response.items.size)
            }
            _isSaving.value = false
            onDone(ids)
        }
    }
    fun onShared() = achievementEngine.onShared()
}

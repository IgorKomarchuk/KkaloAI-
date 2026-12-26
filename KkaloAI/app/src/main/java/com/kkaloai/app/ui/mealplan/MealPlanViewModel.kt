package com.kkaloai.app.ui.mealplan

import android.content.Context
import androidx.room.withTransaction
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kkaloai.app.data.local.MealDao
import com.kkaloai.app.data.local.MealEntry
import com.kkaloai.app.data.model.WeeklyMealPlanResponse
import com.kkaloai.app.data.remote.GeminiRepository
import com.kkaloai.app.notif.PlannedMealNotifier
import com.kkaloai.app.util.PdfExporter
import com.kkaloai.app.util.ScannerError
import com.kkaloai.app.util.SharingUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

sealed class MealPlanUiState {
    object Idle : MealPlanUiState()
    object Loading : MealPlanUiState()
    data class Loaded(val plan: WeeklyMealPlanResponse) : MealPlanUiState()
    data class Error(val error: ScannerError) : MealPlanUiState()
}

@HiltViewModel
class MealPlanViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val geminiRepository: GeminiRepository,
    private val database: com.kkaloai.app.data.local.KkaloAiDatabase,
    private val mealDao: MealDao
) : ViewModel() {

    private val _state = MutableStateFlow<MealPlanUiState>(MealPlanUiState.Idle)
    val state: StateFlow<MealPlanUiState> = _state

    private var saving = false
    private var savedPlan: WeeklyMealPlanResponse? = null

    fun generate() {
        if (_state.value is MealPlanUiState.Loading || saving) return
        _state.value = MealPlanUiState.Loading
        viewModelScope.launch {
            geminiRepository.generateWeeklyMealPlan()
                .onSuccess { _state.value = MealPlanUiState.Loaded(it) }
                .onFailure { _state.value = MealPlanUiState.Error(ScannerError.fromException(it)) }
        }
    }

    fun saveToDashboardAndSchedule() {
        val current = (_state.value as? MealPlanUiState.Loaded)?.plan ?: return
        if (saving || savedPlan === current) return
        saving = true
        viewModelScope.launch {
          try {
            val pending = mutableListOf<MealEntry>()
            database.withTransaction {
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 8); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            current.days.forEachIndexed { dayIdx, day ->
                day.meals.forEachIndexed { mealIdx, meal ->
                    val ts = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, dayIdx); add(Calendar.HOUR_OF_DAY, mealHourOffset(meal.timeOfDay)) }.timeInMillis
                    val entry = MealEntry(
                        name = meal.name,
                        calories = meal.calories,
                        proteins = meal.proteins,
                        carbs = meal.carbs,
                        fats = meal.fats,
                        timestamp = ts,
                        isPlanned = true
                    )
                    val mealId = mealDao.insertMeal(entry).toInt()
                    pending += entry.copy(id = mealId)
                }
            }
            }
            savedPlan = current
            pending.forEach { meal -> runCatching { PlannedMealNotifier.schedule(context, meal.id, meal.name, meal.timestamp) } }
          } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { _state.value = MealPlanUiState.Error(ScannerError.fromException(e)) }
            finally { saving = false }
        }
    }

    private fun mealHourOffset(timeOfDay: String): Int = when (timeOfDay.lowercase()) {
        "breakfast" -> 0
        "lunch" -> 5
        "snack" -> 8
        "dinner" -> 11
        else -> 0
    }

    fun exportPdf() {
        val current = (_state.value as? MealPlanUiState.Loaded)?.plan ?: return
        viewModelScope.launch {
            val uri = PdfExporter.exportWeeklyPlan(context, current)
            SharingUtils.sharePdf(context, uri, "My weekly KkaloAI plan 📄")
        }
    }
}

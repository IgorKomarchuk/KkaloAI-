package com.kkaloai.app.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.SavedStateHandle
import com.kkaloai.app.R
import com.kkaloai.app.util.AnalyticsManager
import com.kkaloai.app.util.MealDay
import com.kkaloai.app.util.DayWindow
import com.kkaloai.app.worker.MealSyncWorker
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZoneId
import androidx.lifecycle.viewModelScope
import com.kkaloai.app.data.health.HealthConnectManager
import com.kkaloai.app.data.local.BiofeedbackDao
import com.kkaloai.app.data.local.BiofeedbackEntry
import com.kkaloai.app.data.local.HealthGoal
import com.kkaloai.app.data.local.MealDao
import com.kkaloai.app.data.local.MealEntry
import com.kkaloai.app.data.local.UserPreferences
import com.kkaloai.app.data.local.WaterDao
import com.kkaloai.app.data.local.WaterEntry
import com.kkaloai.app.util.TdeeCalculator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

data class DashboardState(
    val date: LocalDate = LocalDate.now(),
    val today: LocalDate = LocalDate.now(),
    val weekCalories: Map<LocalDate, Int> = emptyMap(),
    val meals: List<MealEntry> = emptyList(),
    val plannedMeals: List<MealEntry> = emptyList(),
    val totalCalories: Int = 0,
    val calorieGoal: Int = UserPreferences.DEFAULT_CALORIE_GOAL,
    val totalProtein: Float = 0f,
    val totalCarbs: Float = 0f,
    val totalFats: Float = 0f,
    val proteinGoalG: Int = 100,
    val carbsGoalG: Int = 250,
    val fatsGoalG: Int = 65,
    val isGlp1Mode: Boolean = false,
    val showCarbFocus: Boolean = false,
    val steps: Long = 0,
    val burnedCalories: Int = 0,
    val currentWeightKg: Float? = null,
    val currentStreak: Int = 0,
    val waterMl: Int = 0,
    val waterGoalMl: Int = UserPreferences.DEFAULT_WATER_GOAL_ML,
    val useImperial: Boolean = false,
    val todayBiofeedback: BiofeedbackEntry? = null
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val mealDao: MealDao,
    private val waterDao: WaterDao,
    private val biofeedbackDao: BiofeedbackDao,
    private val userPreferences: UserPreferences,
    private val healthConnectManager: HealthConnectManager,
    private val achievementEngine: com.kkaloai.app.util.AchievementEngine,
    private val analytics: AnalyticsManager,
    private val savedState: SavedStateHandle
) : ViewModel() {

    val achievementUnlocks = achievementEngine.unlocks

    private val selected = savedState.getStateFlow<Long?>("selectedDate", null)
    val recentMeals = mealDao.recentEntries().map { meals ->
        meals.distinctBy { it.name.trim().lowercase() }.take(12)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun selectDate(date: LocalDate) {
        val today = LocalDate.now()
        savedState["selectedDate"] = date.takeIf { it.isBefore(today) }?.toEpochDay()
    }

    data class Notice(val label: Int, val undo: (suspend () -> Unit)? = null)
    private val messages = Channel<Notice>(Channel.BUFFERED)
    val notices = messages.receiveAsFlow()
    private val mutations = Mutex()

    private fun mutate(block: suspend () -> Unit) {
        viewModelScope.launch {
            mutations.withLock {
                try {
                    block()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    messages.send(Notice(R.string.ux_entry_failure))
                }
            }
        }
    }

    private fun enqueueSync() {
        runCatching { MealSyncWorker.enqueue(context) }
    }

    fun undo(notice: Notice) = mutate { notice.undo?.invoke() }

    fun offerUndoForSaved(ids: List<Int>) {
        if (ids.isEmpty()) return
        messages.trySend(Notice(R.string.ux_saved) {
            mealDao.removeEntries(ids)
            enqueueSync()
        })
    }

    fun saveEntry(entry: MealEntry, editing: Boolean, targetEpochDay: Long?) = mutate {
        if (editing) {
            val original = requireNotNull(mealDao.getById(entry.id))
            check(mealDao.updateMeal(entry.copy(timestamp = original.timestamp, isFavorite = original.isFavorite)) == 1)
            enqueueSync()
            messages.send(Notice(R.string.ux_updated) {
                val current = requireNotNull(mealDao.getById(original.id))
                check(mealDao.updateMeal(original.copy(isFavorite = current.isFavorite)) == 1)
                enqueueSync()
            })
        } else {
            val timestamp = MealDay.timestampFor(targetEpochDay)
            val id = mealDao.insertMeal(entry.copy(id = 0, timestamp = timestamp, isPlanned = false)).toInt()
            enqueueSync()
            offerUndoForSaved(listOf(id))
            runCatching {
                if (targetEpochDay == null || targetEpochDay == LocalDate.now().toEpochDay()) userPreferences.updateStreak()
                val count = mealDao.countAll()
                analytics.logMealSaved(entry.calories, 1, isFirst = count == 1)
                achievementEngine.onMealLogged(count)
            }
        }
    }

    fun deleteEntry(meal: MealEntry) = mutate {
        val original = requireNotNull(mealDao.getById(meal.id))
        mealDao.removeEntries(listOf(original.id))
        enqueueSync()
        messages.send(Notice(R.string.ux_removed) {
            mealDao.restoreEntry(original)
            enqueueSync()
        })
    }

    private val _biofeedbackHC = MutableStateFlow(Triple(0L, 0, null as Float?))

    private val calendar = flow {
        while (true) {
            val zone = ZoneId.systemDefault()
            emit(LocalDate.now(zone) to zone)
            kotlinx.coroutines.delay(1000L)
        }
    }.distinctUntilChanged()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<DashboardState> = combine(calendar, selected) { (today, zone), epoch ->
        val date = epoch?.let(LocalDate::ofEpochDay)?.coerceAtMost(today) ?: today
        Triple(date, today, zone)
    }.flatMapLatest { (date, today, zone) ->
        val window = DayWindow.of(date, zone)
        val weekStart = DayWindow.of(today.minusDays(6), zone).start
        val weekEnd = DayWindow.of(today, zone).end
        combine(
        listOf(
            mealDao.getMealsForDay(window.start, window.end),
            mealDao.getPlannedForDay(window.start, window.end),
            userPreferences.calorieGoal,
            userPreferences.isGlp1Mode,
            userPreferences.currentStreak,
            _biofeedbackHC,
            waterDao.getTotalForDay(window.start, window.end),
            userPreferences.waterGoalMl,
            userPreferences.useImperial,
            biofeedbackDao.getLatestForDay(window.start, window.end),
            userPreferences.healthGoal,
            mealDao.getMealsBetween(weekStart, weekEnd - 1).map { rows ->
                rows.filterNot { it.isPlanned }
                    .groupBy { Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() }
                    .mapValues { (_, meals) -> meals.sumOf { it.calories } }
            },
            userPreferences.isHormonalMode
        )
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val meals = values[0] as List<MealEntry>
        @Suppress("UNCHECKED_CAST")
        val planned = values[1] as List<MealEntry>
        val goal = values[2] as Int
        val isGlp1 = values[3] as Boolean
        val streak = values[4] as Int
        @Suppress("UNCHECKED_CAST")
        val bio = values[5] as Triple<Long, Int, Float?>
        val water = values[6] as Int
        val waterGoal = values[7] as Int
        val imperial = values[8] as Boolean
        val biofeedback = values[9] as BiofeedbackEntry?
        val healthGoal = values[10] as HealthGoal
        val macros = TdeeCalculator.calculateMacroGoals(goal, healthGoal)
        DashboardState(
            date = date,
            today = today,
            weekCalories = values[11] as Map<LocalDate, Int>,
            meals = meals,
            plannedMeals = planned,
            totalCalories = meals.sumOf { it.calories },
            calorieGoal = goal,
            totalProtein = meals.sumOf { it.proteins.toDouble() }.toFloat(),
            totalCarbs = meals.sumOf { it.carbs.toDouble() }.toFloat(),
            totalFats = meals.sumOf { it.fats.toDouble() }.toFloat(),
            proteinGoalG = macros.proteinG,
            carbsGoalG = macros.carbsG,
            fatsGoalG = macros.fatsG,
            isGlp1Mode = isGlp1,
            showCarbFocus = values[12] as Boolean,
            steps = bio.first,
            burnedCalories = bio.second,
            currentWeightKg = bio.third,
            currentStreak = streak,
            waterMl = water,
            waterGoalMl = waterGoal,
            useImperial = imperial,
            todayBiofeedback = biofeedback
        )
    } }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DashboardState()
    )

    init {
        refreshBiofeedback()
    }

    fun refreshBiofeedback() {
        viewModelScope.launch {
            try {
              if (healthConnectManager.hasAllPermissions()) {
                val now = Instant.now()
                val start = Instant.ofEpochMilli(com.kkaloai.app.util.DayWindow.of().start)

                val steps = healthConnectManager.readSteps(start, now)
                val burns = healthConnectManager.readCaloriesBurned(start, now).toInt()
                val weight = healthConnectManager.readLatestWeight()?.toFloat()

                _biofeedbackHC.value = Triple(steps, burns, weight)
              }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
              catch (e: Exception) { com.kkaloai.app.util.FileLogger.e("Dashboard", "Health Connect read failed", e) }
        }
    }

    fun addWater(amountMl: Int, targetEpochDay: Long? = null) {
        if (amountMl <= 0) return
        mutate {
            val timestamp = MealDay.timestampFor(targetEpochDay)
            val instant = Instant.ofEpochMilli(timestamp)
            val id = waterDao.insert(WaterEntry(amountMl = amountMl, timestamp = timestamp))
            val clientId = "water-$id-$timestamp"
            messages.send(Notice(R.string.ux_water_saved) {
                waterDao.deleteEntry(id)
                if (healthConnectManager.hasAllPermissions()) healthConnectManager.deleteWater(clientId)
            })
            runCatching {
                val window = DayWindow.of(instant.atZone(ZoneId.systemDefault()).toLocalDate())
                val total = waterDao.getTotalForDay(window.start, window.end).first()
                achievementEngine.onWaterAdded(total, waterDao.getLifetimeTotal())
                if (healthConnectManager.hasAllPermissions()) {
                    healthConnectManager.writeWater(amountMl, instant, clientId)
                }
            }
        }
    }

    fun toggleFavorite(mealId: Int, favorite: Boolean) {
        mutate {
            mealDao.setFavorite(mealId, favorite)
            enqueueSync()
        }
    }

    fun markPlannedEaten(mealId: Int) {
        viewModelScope.launch {
            mealDao.markPlannedEaten(mealId, System.currentTimeMillis())
            com.kkaloai.app.worker.MealSyncWorker.enqueue(context)
            userPreferences.updateStreak()
            val streak = userPreferences.currentStreak.first()
            achievementEngine.onStreak(streak)
        }
    }

    fun saveDailyCheckin(energy: Int, mood: String, symptoms: Set<String>) {
        viewModelScope.launch {
            achievementEngine.onCheckin()
            biofeedbackDao.insert(
                BiofeedbackEntry(
                    energyLevel = energy,
                    mood = mood,
                    symptoms = symptoms.joinToString(",")
                )
            )
        }
    }
}

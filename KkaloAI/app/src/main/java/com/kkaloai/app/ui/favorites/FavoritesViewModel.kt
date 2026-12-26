package com.kkaloai.app.ui.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kkaloai.app.data.health.HealthConnectManager
import com.kkaloai.app.data.local.MealDao
import com.kkaloai.app.data.local.MealEntry
import com.kkaloai.app.data.local.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import com.kkaloai.app.R
import com.kkaloai.app.util.MealDay
import java.time.LocalDate
import java.time.Instant
import javax.inject.Inject

@HiltViewModel
class FavoritesViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val mealDao: MealDao,
    private val userPreferences: UserPreferences,
    private val healthConnectManager: HealthConnectManager
) : ViewModel() {

    val favorites: StateFlow<List<MealEntry>> = mealDao.getFavorites().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val useImperial: StateFlow<Boolean> = userPreferences.useImperial.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving
    private val notices = Channel<Int>(Channel.BUFFERED)
    val messages = notices.receiveAsFlow()

    fun relogMeal(meal: MealEntry, targetEpochDay: Long? = null, onSavedIds: (List<Int>) -> Unit = {}) {
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            val id = try {
                val timestamp = MealDay.timestampFor(targetEpochDay)
                mealDao.insertMeal(meal.copy(id = 0, timestamp = timestamp, isFavorite = true, isPlanned = false)).toInt()
            } catch (e: CancellationException) {
                _isSaving.value = false
                throw e
            } catch (_: Exception) {
                _isSaving.value = false
                notices.send(R.string.favorite_save_failed)
                return@launch
            }
            // A sync or preference failure must not turn a completed local save into a failed save.
            runCatching { com.kkaloai.app.worker.MealSyncWorker.enqueue(context) }
            if (targetEpochDay == null || targetEpochDay == LocalDate.now().toEpochDay()) {
                runCatching { userPreferences.updateStreak() }
            }
            _isSaving.value = false
            onSavedIds(listOf(id))
            notices.trySend(R.string.favorite_added_diary)
        }
    }

    fun unfavorite(id: Int) {
        viewModelScope.launch {
            try {
                mealDao.setFavorite(id, false)
                runCatching { com.kkaloai.app.worker.MealSyncWorker.enqueue(context) }
            } catch (e: CancellationException) { throw e }
              catch (_: Exception) { notices.send(R.string.favorite_update_failed) }
        }
    }
}

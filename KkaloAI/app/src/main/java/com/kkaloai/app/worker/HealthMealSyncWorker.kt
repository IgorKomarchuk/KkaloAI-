package com.kkaloai.app.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.kkaloai.app.data.local.MealDao
import com.kkaloai.app.data.health.HealthConnectManager
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Instant

@HiltWorker
class HealthMealSyncWorker @AssistedInject constructor(
    @Assisted context: Context, @Assisted params: WorkerParameters,
    private val meals: MealDao, private val health: HealthConnectManager
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!health.hasAllPermissions()) return Result.success()
        return try {
            for (removal in meals.healthRemovals()) {
                health.deleteMeal("meal-${removal.mealId}-${removal.timestamp}")
                meals.markHealthRemoved(removal.mealId)
            }
            meals.clearCompletedRemovals()
            meals.getAll().filter { !it.isPlanned }.forEach { meal ->
                health.writeMeal(meal.name, meal.calories, meal.proteins, meal.carbs, meal.fats,
                    Instant.ofEpochMilli(meal.timestamp), clientRecordId = "meal-${meal.id}-${meal.timestamp}")
            }
            Result.success()
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
          catch (e: Exception) { Result.retry() }
    }
    companion object {
        fun enqueue(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork("health-meal-sync", ExistingWorkPolicy.APPEND_OR_REPLACE,
                OneTimeWorkRequestBuilder<HealthMealSyncWorker>().build())
        }
    }
}

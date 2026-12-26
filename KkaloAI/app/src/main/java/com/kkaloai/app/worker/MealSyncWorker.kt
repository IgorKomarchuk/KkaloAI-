package com.kkaloai.app.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.kkaloai.app.data.auth.AuthManager
import com.kkaloai.app.data.local.MealDao
import com.kkaloai.app.data.remote.FirestoreRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class MealSyncWorker @AssistedInject constructor(
    @Assisted context: Context, @Assisted params: WorkerParameters,
    private val auth: AuthManager, private val meals: MealDao,
    private val cloud: FirestoreRepository
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val uid = auth.getUserId() ?: auth.signInAnonymously().getOrNull()?.uid ?: return Result.retry()
        try {
            for (removal in meals.cloudRemovals()) {
                cloud.deleteMeal(uid, removal.mealId)
                meals.markCloudRemoved(removal.mealId)
            }
            meals.clearCompletedRemovals()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            return Result.retry()
        }
        for (meal in meals.getAll()) {
            if (cloud.syncMeal(uid, meal).isFailure) return Result.retry()
        }
        return Result.success()
    }
    companion object {
        fun enqueue(context: Context) {
            HealthMealSyncWorker.enqueue(context)
            val request = OneTimeWorkRequestBuilder<MealSyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("meal-sync", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}

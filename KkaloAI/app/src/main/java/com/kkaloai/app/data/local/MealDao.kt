package com.kkaloai.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MealDao {
    @Query("SELECT * FROM meal_entries WHERE isPlanned = 1")
    suspend fun getAllPlanned(): List<MealEntry>

    @Query("SELECT * FROM meal_entries WHERE id = :mealId LIMIT 1")
    suspend fun getById(mealId: Int): MealEntry?

    @Query("SELECT * FROM meal_entries")
    suspend fun getAll(): List<MealEntry>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMeal(meal: MealEntry): Long

    @Query("SELECT * FROM meal_entries WHERE timestamp >= :startOfDay AND timestamp < :endOfDay AND isPlanned = 0 ORDER BY timestamp DESC")
    fun getMealsForDay(startOfDay: Long, endOfDay: Long = com.kkaloai.app.util.DayWindow.of(java.time.Instant.ofEpochMilli(startOfDay).atZone(java.time.ZoneId.systemDefault()).toLocalDate()).end): Flow<List<MealEntry>>

    @Query("SELECT * FROM meal_entries WHERE timestamp >= :startOfDay AND timestamp < :endOfDay AND isPlanned = 1 ORDER BY timestamp ASC")
    fun getPlannedForDay(startOfDay: Long, endOfDay: Long = com.kkaloai.app.util.DayWindow.of(java.time.Instant.ofEpochMilli(startOfDay).atZone(java.time.ZoneId.systemDefault()).toLocalDate()).end): Flow<List<MealEntry>>

    @Query("SELECT * FROM meal_entries WHERE timestamp >= :start AND timestamp <= :end ORDER BY timestamp DESC")
    fun getMealsBetween(start: Long, end: Long): Flow<List<MealEntry>>

    @Query("SELECT * FROM meal_entries WHERE timestamp >= :start AND timestamp <= :end AND isPlanned = 0 ORDER BY timestamp ASC")
    suspend fun getMealsBetweenSync(start: Long, end: Long): List<MealEntry>

    @Query("SELECT SUM(calories) FROM meal_entries WHERE timestamp >= :startOfDay AND timestamp < :endOfDay AND isPlanned = 0")
    fun getTotalCaloriesForDay(startOfDay: Long, endOfDay: Long = com.kkaloai.app.util.DayWindow.of(java.time.Instant.ofEpochMilli(startOfDay).atZone(java.time.ZoneId.systemDefault()).toLocalDate()).end): Flow<Int?>

    @Query("SELECT * FROM meal_entries WHERE isPlanned = 0 ORDER BY timestamp DESC, id DESC LIMIT 80")
    fun recentEntries(): Flow<List<MealEntry>>

    @Update
    suspend fun updateMeal(meal: MealEntry): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun queueRemoval(removal: PendingMealRemoval)

    @Query("SELECT * FROM pending_meal_removals WHERE cloudDone = 0")
    suspend fun cloudRemovals(): List<PendingMealRemoval>

    @Query("SELECT * FROM pending_meal_removals WHERE healthDone = 0")
    suspend fun healthRemovals(): List<PendingMealRemoval>

    @Query("UPDATE pending_meal_removals SET cloudDone = 1 WHERE mealId = :id")
    suspend fun markCloudRemoved(id: Int)

    @Query("UPDATE pending_meal_removals SET healthDone = 1 WHERE mealId = :id")
    suspend fun markHealthRemoved(id: Int)

    @Query("DELETE FROM pending_meal_removals WHERE cloudDone = 1 AND healthDone = 1")
    suspend fun clearCompletedRemovals()

    @Query("DELETE FROM pending_meal_removals WHERE mealId = :id")
    suspend fun cancelRemoval(id: Int)

    @Query("DELETE FROM meal_entries WHERE id = :mealId")
    suspend fun deleteRow(mealId: Int)

    @Transaction
    suspend fun removeEntries(ids: List<Int>) {
        for (id in ids) {
            val meal = getById(id) ?: continue
            queueRemoval(PendingMealRemoval(id, meal.timestamp))
            deleteRow(id)
        }
    }

    @Transaction
    suspend fun restoreEntry(meal: MealEntry) {
        cancelRemoval(meal.id)
        insertMeal(meal)
    }

    // Favorites are presented once per name, even after adding the same dish several times.
    @Query("""UPDATE meal_entries SET isFavorite = :favorite WHERE id = :mealId
        OR (:favorite = 0 AND name = (SELECT name FROM meal_entries WHERE id = :mealId))""")
    suspend fun setFavorite(mealId: Int, favorite: Boolean)

    @Query("UPDATE meal_entries SET isPlanned = 0, timestamp = :now WHERE id = :mealId")
    suspend fun markPlannedEaten(mealId: Int, now: Long)

    @Query("""SELECT * FROM meal_entries AS meal WHERE isFavorite = 1 AND id = (
        SELECT id FROM meal_entries WHERE isFavorite = 1 AND name = meal.name
        ORDER BY timestamp DESC, id DESC LIMIT 1
    ) ORDER BY timestamp DESC, id DESC""")
    fun getFavorites(): Flow<List<MealEntry>>

    @Query("SELECT * FROM meal_entries WHERE timestamp >= :start AND timestamp <= :end AND isPlanned = 0")
    suspend fun getRangeForStats(start: Long, end: Long): List<MealEntry>

    @Query("SELECT COUNT(*) FROM meal_entries WHERE isPlanned = 0")
    suspend fun countAll(): Int
}

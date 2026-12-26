package com.kkaloai.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WaterDao {
    @Query("SELECT COALESCE(SUM(amountMl), 0) FROM water_entries")
    suspend fun getLifetimeTotal(): Int

    @Insert
    suspend fun insert(entry: WaterEntry): Long

    @Query("DELETE FROM water_entries WHERE id = :id")
    suspend fun deleteEntry(id: Long)

    @Query("SELECT COALESCE(SUM(amountMl), 0) FROM water_entries WHERE timestamp >= :startOfDay AND timestamp < :endOfDay")
    fun getTotalForDay(startOfDay: Long, endOfDay: Long = com.kkaloai.app.util.DayWindow.of(java.time.Instant.ofEpochMilli(startOfDay).atZone(java.time.ZoneId.systemDefault()).toLocalDate()).end): Flow<Int>

    @Query("DELETE FROM water_entries WHERE timestamp >= :startOfDay AND timestamp < :endOfDay")
    suspend fun clearDay(startOfDay: Long, endOfDay: Long = com.kkaloai.app.util.DayWindow.of(java.time.Instant.ofEpochMilli(startOfDay).atZone(java.time.ZoneId.systemDefault()).toLocalDate()).end)
}

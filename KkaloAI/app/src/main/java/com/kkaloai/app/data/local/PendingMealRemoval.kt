package com.kkaloai.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Keep only the identifiers needed to remove an entry from both sync targets. */
@Entity(tableName = "pending_meal_removals")
data class PendingMealRemoval(
    @PrimaryKey val mealId: Int,
    val timestamp: Long,
    val cloudDone: Boolean = false,
    val healthDone: Boolean = false
)

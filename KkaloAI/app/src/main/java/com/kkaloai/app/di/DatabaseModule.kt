package com.kkaloai.app.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.kkaloai.app.data.local.AchievementDao
import com.kkaloai.app.data.local.BiofeedbackDao
import com.kkaloai.app.data.local.KkaloAiDatabase
import com.kkaloai.app.data.local.MealDao
import com.kkaloai.app.data.local.WaterDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("ALTER TABLE meal_entries ADD COLUMN amountGrams REAL")
            database.execSQL("CREATE TABLE IF NOT EXISTS pending_meal_removals (mealId INTEGER NOT NULL, timestamp INTEGER NOT NULL, cloudDone INTEGER NOT NULL, healthDone INTEGER NOT NULL, PRIMARY KEY(mealId))")
        }
    }

    private val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(database: SupportSQLiteDatabase) {
            // Schema unchanged. Version bump removes destructive migration for current installs.
        }
    }
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): KkaloAiDatabase {
        return Room.databaseBuilder(
            context,
            KkaloAiDatabase::class.java,
            "kkaloai_db"
        )
            .addMigrations(MIGRATION_4_5, MIGRATION_5_6)
            .fallbackToDestructiveMigrationFrom(1, 2, 3)
            .build()
    }

    @Provides
    fun provideMealDao(database: KkaloAiDatabase): MealDao = database.mealDao()

    @Provides
    fun provideWaterDao(database: KkaloAiDatabase): WaterDao = database.waterDao()

    @Provides
    fun provideBiofeedbackDao(database: KkaloAiDatabase): BiofeedbackDao = database.biofeedbackDao()

    @Provides
    fun provideAchievementDao(database: KkaloAiDatabase): AchievementDao = database.achievementDao()
}

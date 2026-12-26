package com.kkaloai.app.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kkaloai.app.di.DatabaseModule
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MealQuantityMigrationTest {
    @Test fun existingRowsAndNullableAmountsSurviveMigration() {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(InstrumentationRegistry.getInstrumentation().targetContext)
                .name(null).callback(object : SupportSQLiteOpenHelper.Callback(5) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE meal_entries (id INTEGER NOT NULL PRIMARY KEY, name TEXT NOT NULL, calories INTEGER NOT NULL)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                }).build()
        )
        try {
            val db = helper.writableDatabase
            db.execSQL("INSERT INTO meal_entries(id,name,calories) VALUES(7,'Saved rice',200)")
            DatabaseModule.MIGRATION_5_6.migrate(db)
            db.query("SELECT id,name,calories,amountGrams FROM meal_entries").use { row ->
                assertTrue(row.moveToFirst())
                assertEquals(7, row.getInt(0))
                assertEquals("Saved rice", row.getString(1))
                assertEquals(200, row.getInt(2))
                assertTrue(row.isNull(3))
            }
            db.execSQL("UPDATE meal_entries SET amountGrams=150 WHERE id=7")
            db.execSQL("INSERT INTO pending_meal_removals(mealId,timestamp,cloudDone,healthDone) VALUES(7,123,0,0)")
            db.query("SELECT timestamp,cloudDone,healthDone FROM pending_meal_removals WHERE mealId=7").use { row ->
                assertTrue(row.moveToFirst())
                assertEquals(123L, row.getLong(0))
                assertEquals(0, row.getInt(1))
                assertEquals(0, row.getInt(2))
            }
        } finally { helper.close() }
    }
}

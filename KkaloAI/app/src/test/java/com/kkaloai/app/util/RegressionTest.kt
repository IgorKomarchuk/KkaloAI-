package com.kkaloai.app.util

import com.google.gson.Gson
import com.kkaloai.app.data.model.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class RegressionTest {
    @Test fun localDayExcludesTomorrow() {
        val day = DayWindow.of(LocalDate.of(2026, 9, 13), ZoneId.of("Europe/Kyiv"))
        assertEquals(24 * 3600000L, day.end - day.start)
        assertTrue(day.start < day.end)
        assertEquals(day.end, DayWindow.of(LocalDate.of(2026, 9, 14), ZoneId.of("Europe/Kyiv")).start)
    }
    @Test fun springDayHas23Hours() {
        val day = DayWindow.of(LocalDate.of(2026, 3, 29), ZoneId.of("Europe/Kyiv"))
        assertEquals(23 * 3600000L, day.end - day.start)
    }
    @Test fun autumnDayHas25Hours() {
        val day = DayWindow.of(LocalDate.of(2026, 10, 25), ZoneId.of("Europe/Kyiv"))
        assertEquals(25 * 3600000L, day.end - day.start)
    }
    @Test fun emptyJsonIsRejected() {
        val response = Gson().fromJson("{}", GeminiFoodResponse::class.java)
        assertThrows(IllegalArgumentException::class.java) { FoodResponseValidator.validate(response) }
    }
    @Test fun nullItemsAreRejected() {
        val response = Gson().fromJson("{\"items\":null,\"summary\":\"x\"}", GeminiFoodResponse::class.java)
        assertThrows(IllegalArgumentException::class.java) { FoodResponseValidator.validate(response) }
    }
    private fun food(calories: Int = 100, protein: Float = 3f) = GeminiFoodResponse(
        listOf(FoodRecognitionResult(name="Apple", calories=calories, proteins=protein, carbs=20f, fats=1f, confidence=.9f)),100,summary="Apple")
    @Test fun validFoodPasses() { FoodResponseValidator.validate(food()) }
    @Test fun negativeCaloriesRejected() {
        assertThrows(IllegalArgumentException::class.java) { FoodResponseValidator.validate(food(-1)) }
    }
    @Test fun nonFiniteMacrosRejected() {
        assertThrows(IllegalArgumentException::class.java) { FoodResponseValidator.validate(food(protein=Float.NaN)) }
    }
    @Test fun invalidMenuRejected() {
        assertThrows(IllegalArgumentException::class.java) { FoodResponseValidator.validate(MenuScanResponse(listOf(MenuItem("Food",100,11)),"Menu")) }
    }
    @Test fun nullReportCollectionsAreRejectedAfterDeserialization() {
        val response = Gson().fromJson(
            """{"summary":"Week","insights":null,"recommendations":[],"personalizedRecipes":[]}""",
            WeeklyReport::class.java
        )
        assertThrows(IllegalArgumentException::class.java) { FoodResponseValidator.validate(response) }
    }
    @Test fun nullFridgeIngredientsAreRejectedAfterDeserialization() {
        val response = Gson().fromJson(
            """{"detectedItems":["Apple"],"summary":"Fruit","suggestions":[{"name":"Salad","briefSteps":"Cut","whyGoodForUser":"Fruit","ingredientsAvailable":null,"ingredientsMissing":[],"estimatedKcalPerServing":100}]}""",
            FridgeScanResponse::class.java
        )
        assertThrows(IllegalArgumentException::class.java) { FoodResponseValidator.validate(response) }
    }
}

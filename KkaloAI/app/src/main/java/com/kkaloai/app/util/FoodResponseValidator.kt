package com.kkaloai.app.util

import com.kkaloai.app.data.model.*

object FoodResponseValidator {
    private fun check(ok: Boolean) = require(ok) { "Invalid JSON response fields" }
    private fun text(value: String?) = check(!value.isNullOrBlank())
    private fun item(item: FoodRecognitionResult?) {
        requireNotNull(item) { "Invalid JSON food item" }
        text(item.name)
        check(item.calories >= 0)
        check(listOf(item.proteins, item.carbs, item.fats).all { it.isFinite() && it >= 0 })
        check(item.confidence.isFinite() && item.confidence in 0f..1f)
    }
    fun validate(value: Any) {
        when (value) {
            is GeminiFoodResponse -> {
                check(!value.items.isNullOrEmpty()); value.items.forEach { item(it) }; text(value.summary)
            }
            is RecipeScanResponse -> {
                text(value.recipeName); check(value.servings > 0); item(value.perServing)
                check(!value.ingredients.isNullOrEmpty()); text(value.summary)
            }
            is MenuScanResponse -> {
                check(!value.items.isNullOrEmpty()); text(value.summary)
                value.items.forEach { text(it.name); check(it.estimatedCalories >= 0 && it.healthScore in 1..10) }
            }
            is FridgeScanResponse -> {
                check(!value.detectedItems.isNullOrEmpty()); check(!value.suggestions.isNullOrEmpty()); text(value.summary)
                value.suggestions.forEach { text(it.name); text(it.briefSteps); text(it.whyGoodForUser)
                    check(it.ingredientsAvailable != null && it.ingredientsMissing != null && it.estimatedKcalPerServing >= 0) }
            }
            is WeeklyMealPlanResponse -> {
                check(!value.days.isNullOrEmpty()); text(value.summary)
                value.days.forEach { day -> text(day.dayLabel); check(!day.meals.isNullOrEmpty())
                    day.meals.forEach { meal -> text(meal.name); check(meal.calories >= 0)
                        check(listOf(meal.proteins, meal.carbs, meal.fats).all { it.isFinite() && it >= 0 })
                        check(meal.timeOfDay in listOf("breakfast", "lunch", "snack", "dinner")) }
                }
            }
            is WeeklyReport -> {
                text(value.summary)
                check(value.insights != null && value.recommendations != null && value.personalizedRecipes != null)
            }
        }
    }
}

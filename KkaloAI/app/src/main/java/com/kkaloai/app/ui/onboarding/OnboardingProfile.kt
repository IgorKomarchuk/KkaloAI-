package com.kkaloai.app.ui.onboarding

import com.kkaloai.app.data.local.ActivityLevel
import com.kkaloai.app.data.local.HealthGoal
import com.kkaloai.app.data.local.Sex
import com.kkaloai.app.util.TdeeCalculator
import kotlin.math.roundToInt

enum class ProfileField { AGE, HEIGHT, WEIGHT }

data class OnboardingProfileValues(
    val age: Int,
    val heightCm: Int,
    val weightKg: Float,
    val sex: Sex,
    val activity: ActivityLevel,
    val weeklyRateKg: Float
)

/** Optional personalization never replaces a saved profile or manual target when skipped. */
data class OnboardingProfileDraft(
    val goal: HealthGoal = HealthGoal.LOSS,
    val personalize: Boolean = false,
    val age: String = "",
    val heightCm: String = "",
    val weightKg: String = "",
    val sex: Sex = Sex.FEMALE,
    val activity: ActivityLevel = ActivityLevel.LIGHT,
    val weeklyRateKg: Float = 0.5f
) {
    fun errors(): Set<ProfileField> {
        if (!personalize) return emptySet()
        return buildSet {
            if (age.trim().toIntOrNull()?.let { it in 13..100 } != true) add(ProfileField.AGE)
            if (heightCm.trim().toIntOrNull()?.let { it in 120..230 } != true) add(ProfileField.HEIGHT)
            if (weightKg.trim().replace(',', '.').toFloatOrNull()?.let { it.isFinite() && it in 35f..250f } != true) {
                add(ProfileField.WEIGHT)
            }
        }
    }

    fun valuesForSaving(): OnboardingProfileValues? {
        if (!personalize || errors().isNotEmpty()) return null
        return OnboardingProfileValues(
            age.trim().toInt(), heightCm.trim().toInt(), weightKg.trim().replace(',', '.').toFloat(),
            sex, activity, weeklyRateKg
        )
    }

    fun targetCalories(existingTarget: Int): Int {
        val values = valuesForSaving() ?: return existingTarget
        return TdeeCalculator.calculateDailyCalories(
            sex = values.sex, age = values.age, heightCm = values.heightCm, weightKg = values.weightKg,
            activity = values.activity, goal = goal, weeklyRateKg = values.weeklyRateKg
        )
    }
}

data class OnboardingSampleNutrition(val calories: Int, val proteinG: Int, val fatG: Int, val carbsG: Int)

/** Static teaching example only: no repository, AI call, database entry or cloud sync. */
object OnboardingFoodSample {
    fun forPortion(portion: Float): OnboardingSampleNutrition {
        val scale = if (portion.isFinite()) portion.coerceIn(0.5f, 2f) else 1f
        return OnboardingSampleNutrition(
            (530 * scale).roundToInt(), (34 * scale).roundToInt(),
            (28 * scale).roundToInt(), (36 * scale).roundToInt()
        )
    }
}

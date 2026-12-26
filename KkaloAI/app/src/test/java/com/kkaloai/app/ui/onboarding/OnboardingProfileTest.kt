package com.kkaloai.app.ui.onboarding

import com.kkaloai.app.data.local.HealthGoal
import org.junit.Assert.*
import org.junit.Test

class OnboardingProfileTest {
    @Test fun optionalProfileKeepsExistingCalorieTarget() {
        val draft = OnboardingProfileDraft(personalize = false, goal = HealthGoal.BULK)
        assertTrue(draft.errors().isEmpty())
        assertEquals(2150, draft.targetCalories(2150))
        assertNull(draft.valuesForSaving())
    }

    @Test fun personalizedProfileRequiresValidInputs() {
        val draft = OnboardingProfileDraft(personalize = true, age = "", heightCm = "170", weightKg = "NaN")
        assertEquals(setOf(ProfileField.AGE, ProfileField.WEIGHT), draft.errors())
        assertNull(draft.valuesForSaving())
    }

    @Test fun decimalCommaIsAcceptedWithoutLosingPrecision() {
        val draft = OnboardingProfileDraft(personalize = true, age = "28", heightCm = "170", weightKg = "70,5")
        assertTrue(draft.errors().isEmpty())
        assertEquals(70.5f, draft.valuesForSaving()!!.weightKg, 0.001f)
    }

    @Test fun outOfRangeProfileDoesNotSilentlyClamp() {
        val draft = OnboardingProfileDraft(personalize = true, age = "101", heightCm = "119", weightKg = "251")
        assertEquals(setOf(ProfileField.AGE, ProfileField.HEIGHT, ProfileField.WEIGHT), draft.errors())
        assertNull(draft.valuesForSaving())
    }

    @Test fun sampleScalesBothCaloriesAndMacrosWithoutPersistentEntry() {
        val half = OnboardingFoodSample.forPortion(0.5f)
        assertEquals(265, half.calories)
        assertEquals(17, half.proteinG)
        assertEquals(14, half.fatG)
        assertEquals(18, half.carbsG)
        assertEquals(795, OnboardingFoodSample.forPortion(1.5f).calories)
    }

    @Test fun sampleBoundsAreFiniteAndNonNegative() {
        assertEquals(OnboardingFoodSample.forPortion(1f), OnboardingFoodSample.forPortion(Float.NaN))
        assertEquals(265, OnboardingFoodSample.forPortion(-2f).calories)
        assertEquals(1060, OnboardingFoodSample.forPortion(5f).calories)
    }
}

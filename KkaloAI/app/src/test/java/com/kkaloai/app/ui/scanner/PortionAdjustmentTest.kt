package com.kkaloai.app.ui.scanner

import com.kkaloai.app.data.model.FoodRecognitionResult
import org.junit.Assert.*
import org.junit.Test

class PortionAdjustmentTest {
    private fun food(grams: Float? = null) = FoodRecognitionResult(
        name = "Rice", calories = 200, proteins = 4f, carbs = 40f, fats = 2f,
        confidence = .9f, amountGrams = grams
    )

    @Test fun `100 gram barcode basis scales each nutrient to consumed grams`() {
        val adjusted = PortionAdjustment(food(100f)).copy(quantity = "150").result()
        assertEquals(300, adjusted.calories)
        assertEquals(6f, adjusted.proteins, .001f)
        assertEquals(60f, adjusted.carbs, .001f)
        assertEquals(3f, adjusted.fats, .001f)
        assertEquals(150f, adjusted.amountGrams!!, .001f)
    }

    @Test fun `unweighed food uses percentage without inventing grams`() {
        val adjusted = PortionAdjustment(food()).copy(quantity = "50").result()
        assertEquals(100, adjusted.calories)
        assertNull(adjusted.amountGrams)
    }

    @Test fun `shortcuts use the original portion rather than compounding changes`() {
        val editor = PortionAdjustment(food(80f)).withMultiplier(2f).withMultiplier(.5f)
        assertEquals(40f, editor.result().amountGrams!!, .001f)
        assertEquals(100, editor.result().calories)
    }

    @Test fun `renaming and adjusting one item does not change another`() {
        val rice = PortionAdjustment(food()).copy(name = "Brown rice", quantity = "150").result()
        val original = food(100f)
        assertEquals("Brown rice", rice.name)
        assertEquals(300, rice.calories)
        assertEquals(200, PortionAdjustment(original).result().calories)
    }

    @Test fun `invalid amounts and blank names cannot be saved`() {
        for (value in listOf("", "0", "-5", "NaN", "Infinity", "abc", "100001", "1e-100")) {
            assertFalse(value, PortionAdjustment(food(100f)).copy(quantity = value).isValid)
        }
        assertFalse(PortionAdjustment(food()).copy(name = " ").isValid)
        assertTrue(PortionAdjustment(food(100f)).copy(quantity = "12,5").isValid)
    }

    @Test fun `invalid original weight cannot enable gram editing`() {
        assertFalse(PortionAdjustment(food(Float.NaN)).hasWeight)
        assertFalse(PortionAdjustment(food(-1f)).hasWeight)
    }

    @Test fun `scaling cannot silently overflow calories`() {
        assertFalse(PortionAdjustment(food().copy(calories = Int.MAX_VALUE)).copy(quantity = "200").isValid)
    }
}

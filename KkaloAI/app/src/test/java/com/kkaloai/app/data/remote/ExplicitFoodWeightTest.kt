package com.kkaloai.app.data.remote

import com.google.gson.Gson
import com.kkaloai.app.data.model.FoodRecognitionResult
import org.junit.Assert.*
import org.junit.Test

class ExplicitFoodWeightTest {
    @Test fun `estimated and invented gram weights are discarded`() {
        assertNull(explicitGrams(200f, "A bowl of soup"))
        assertNull(explicitGrams(200f, "150 g rice"))
        assertNull(explicitGrams(Float.NaN, "150 g rice"))
        assertNull(explicitGrams(-1f, "rice"))
    }

    @Test fun `explicit english and ukrainian gram quantities are retained`() {
        assertEquals(150f, explicitGrams(150f, "150 grams of rice")!!, .001f)
        assertEquals(12.5f, explicitGrams(12.5f, "12,5 г масла")!!, .001f)
        assertEquals(200f, explicitGrams(200f, "200 грамів картоплі")!!, .001f)
    }

    @Test fun `other units or numbers embedded in a word cannot establish grams`() {
        assertNull(explicitGrams(100f, "100 grapes"))
        assertNull(explicitGrams(100f, "A100g"))
        assertNull(explicitGrams(1000f, "1 kg of flour"))
    }

    @Test fun `old recognition json retains an unknown weight`() {
        val food = Gson().fromJson("""{"name":"Rice","calories":200,"proteins":4,"carbs":40,"fats":2,"confidence":0.9}""", FoodRecognitionResult::class.java)
        assertNull(food.amountGrams)
        assertEquals(200, food.calories)
    }
}

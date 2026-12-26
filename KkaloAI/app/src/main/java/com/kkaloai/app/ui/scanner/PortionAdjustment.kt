package com.kkaloai.app.ui.scanner

import com.kkaloai.app.data.model.FoodRecognitionResult
import kotlin.math.roundToInt

/** Always scale from the unchanged source item, never from an already rounded edit. */
data class PortionAdjustment(
    val original: FoodRecognitionResult,
    val name: String = original.name,
    val quantity: String = initialQuantity(original)
) {
    val hasWeight: Boolean get() = original.amountGrams?.let { it.isFinite() && it > 0f && it <= 100_000f } == true
    private val amount: Double? get() = quantity.trim().replace(',', '.').toDoubleOrNull()
    private val multiplier: Double? get() = amount?.div(if (hasWeight) original.amountGrams!!.toDouble() else 100.0)
    val isValid: Boolean get() {
        val value = amount ?: return false
        val scale = multiplier ?: return false
        return name.isNotBlank() && name.trim().length <= 200 && value.isFinite() && value.toFloat().isFinite() && value.toFloat() > 0f && value <= 100_000 &&
            scale.isFinite() && original.calories >= 0 && original.calories * scale <= Int.MAX_VALUE &&
            listOf(original.proteins, original.carbs, original.fats).all {
                it.isFinite() && it >= 0 && (it * scale).isFinite() && it * scale <= Float.MAX_VALUE
            }
    }

    fun withMultiplier(value: Float): PortionAdjustment {
        require(value.isFinite() && value > 0)
        return copy(quantity = quantityText((if (hasWeight) original.amountGrams!! else 100f) * value))
    }

    fun result(): FoodRecognitionResult {
        require(isValid) { "Invalid portion or food name" }
        val scale = multiplier!!
        return original.copy(
            name = name.trim(), calories = (original.calories * scale).roundToInt(),
            proteins = (original.proteins * scale).toFloat(), carbs = (original.carbs * scale).toFloat(),
            fats = (original.fats * scale).toFloat(),
            amountGrams = if (hasWeight) amount!!.toFloat() else null,
            servingSize = if (hasWeight) "${quantityText(amount!!.toFloat())} g" else original.servingSize
        )
    }

    companion object {
        private fun initialQuantity(item: FoodRecognitionResult): String = item.amountGrams
            ?.takeIf { it.isFinite() && it > 0f && it <= 100_000f }?.let(::quantityText) ?: "100"

        private fun quantityText(value: Float): String = if (value % 1f == 0f) value.toLong().toString() else value.toString()
    }
}

package com.desikcal.app.domain.usecase

import com.desikcal.app.domain.model.FoodItem
import com.desikcal.app.domain.model.IndianUnit
import com.desikcal.app.domain.model.MealItem
import com.desikcal.app.domain.model.NutritionSource
import java.util.UUID
import javax.inject.Inject
import kotlin.math.roundToInt

class ScalePortionUseCase @Inject constructor() {

    operator fun invoke(
        food: FoodItem,
        unit: IndianUnit,
        quantity: Double,
        addedOilGheeTbsp: Double = 0.0,
        itemId: String = UUID.randomUUID().toString()
    ): MealItem {
        require(quantity >= 0.0) { "Quantity must be non-negative." }
        require(addedOilGheeTbsp >= 0.0) { "Added oil/ghee must be non-negative." }

        val gramsPerUnit = if (unit == IndianUnit.PIECE || unit == food.defaultUnit) {
            food.defaultUnitGrams
        } else {
            unit.defaultGrams
        }

        val grams = quantity * gramsPerUnit
        val factor = grams / 100.0
        val effectiveOilTbsp = if (addedOilGheeTbsp > 0.0) addedOilGheeTbsp else 0.0

        val calories = food.caloriesPer100g * factor + effectiveOilTbsp * OIL_KCAL_PER_TBSP
        val proteinG = food.proteinPer100g * factor
        val carbsG = food.carbsPer100g * factor
        val fatG = food.fatPer100g * factor + effectiveOilTbsp * OIL_FAT_G_PER_TBSP
        val fiberG = food.fiberPer100g * factor

        return MealItem(
            itemId = itemId,
            foodId = food.foodId,
            name = food.name,
            unit = unit,
            quantity = quantity,
            grams = roundOneDecimal(grams),
            addedOilGheeTbsp = effectiveOilTbsp,
            calories = calories.roundToInt(),
            proteinG = roundOneDecimal(proteinG),
            carbsG = roundOneDecimal(carbsG),
            fatG = roundOneDecimal(fatG),
            fiberG = roundOneDecimal(fiberG),
            source = NutritionSource.IFCT_VERIFIED,
            confidence = 1.0,
            includesOilOrTadka = food.includesOilOrTadka
        )
    }

    private fun roundOneDecimal(value: Double): Double =
        (value * 10.0).roundToInt() / 10.0

    companion object {
        const val OIL_KCAL_PER_TBSP = 120.0
        const val OIL_FAT_G_PER_TBSP = 13.5
    }
}

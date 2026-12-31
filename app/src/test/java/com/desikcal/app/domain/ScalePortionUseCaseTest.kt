package com.desikcal.app.domain

import com.desikcal.app.domain.model.DietaryPref
import com.desikcal.app.domain.model.FoodItem
import com.desikcal.app.domain.model.IndianUnit
import com.desikcal.app.domain.model.NutritionSource
import com.desikcal.app.domain.usecase.ScalePortionUseCase
import org.junit.Assert.assertEquals
import org.junit.Test

class ScalePortionUseCaseTest {

    private val useCase = ScalePortionUseCase()

    private val dalTadka = FoodItem(
        foodId = "dal_tadka",
        name = "Dal Tadka",
        aliases = listOf("yellow dal"),
        category = "dal",
        dietaryType = DietaryPref.VEG,
        caloriesPer100g = 120.0,
        proteinPer100g = 6.0,
        carbsPer100g = 16.0,
        fatPer100g = 3.5,
        fiberPer100g = 4.0,
        defaultUnit = IndianUnit.KATORI,
        defaultUnitGrams = 150.0,
        includesOilOrTadka = true
    )

    private val roti = FoodItem(
        foodId = "wheat_roti",
        name = "Wheat Roti",
        aliases = listOf("chapati", "phulka"),
        category = "bread",
        dietaryType = DietaryPref.VEG,
        caloriesPer100g = 297.0,
        proteinPer100g = 9.0,
        carbsPer100g = 56.0,
        fatPer100g = 3.7,
        fiberPer100g = 8.0,
        defaultUnit = IndianUnit.ROTI,
        defaultUnitGrams = 35.0,
        includesOilOrTadka = false
    )

    private val idli = FoodItem(
        foodId = "idli",
        name = "Idli",
        aliases = listOf("rice idli"),
        category = "breakfast",
        dietaryType = DietaryPref.VEG,
        caloriesPer100g = 146.0,
        proteinPer100g = 4.5,
        carbsPer100g = 29.0,
        fatPer100g = 0.8,
        fiberPer100g = 1.5,
        defaultUnit = IndianUnit.PIECE,
        defaultUnitGrams = 40.0,
        includesOilOrTadka = false
    )

    @Test
    fun katori_uses150GramsAndScalesMacros() {
        val item = useCase(food = dalTadka, unit = IndianUnit.KATORI, quantity = 1.0)

        assertEquals(150.0, item.grams, 0.01)
        assertEquals(180, item.calories)
        assertEquals(9.0, item.proteinG, 0.01)
        assertEquals(24.0, item.carbsG, 0.01)
        assertEquals(5.3, item.fatG, 0.01)
        assertEquals(6.0, item.fiberG, 0.01)
        assertEquals(NutritionSource.IFCT_VERIFIED, item.source)
        assertEquals(true, item.includesOilOrTadka)
    }

    @Test
    fun roti_uses35GramsPerUnit() {
        val item = useCase(food = roti, unit = IndianUnit.ROTI, quantity = 2.0)

        assertEquals(70.0, item.grams, 0.01)
        assertEquals(208, item.calories)
        assertEquals(6.3, item.proteinG, 0.01)
        assertEquals(39.2, item.carbsG, 0.01)
        assertEquals(2.6, item.fatG, 0.01)
        assertEquals(5.6, item.fiberG, 0.01)
    }

    @Test
    fun piece_usesFoodSpecificDefaultUnitGrams() {
        val item = useCase(food = idli, unit = IndianUnit.PIECE, quantity = 3.0)

        assertEquals(120.0, item.grams, 0.01)
        assertEquals(175, item.calories)
        assertEquals(5.4, item.proteinG, 0.01)
        assertEquals(34.8, item.carbsG, 0.01)
        assertEquals(1.0, item.fatG, 0.01)
        assertEquals(1.8, item.fiberG, 0.01)
    }

    @Test
    fun addedOilGheeTbsp_adds120KcalAnd13Point5GramsFatPerTbsp() {
        val withoutOil = useCase(food = dalTadka, unit = IndianUnit.KATORI, quantity = 1.0)
        val withOil = useCase(
            food = dalTadka,
            unit = IndianUnit.KATORI,
            quantity = 1.0,
            addedOilGheeTbsp = 1.0
        )

        assertEquals(1.0, withOil.addedOilGheeTbsp, 0.01)
        assertEquals(withoutOil.calories + 120, withOil.calories)
        assertEquals(withoutOil.fatG + 13.5, withOil.fatG, 0.01)
        assertEquals(withoutOil.proteinG, withOil.proteinG, 0.01)
        assertEquals(withoutOil.carbsG, withOil.carbsG, 0.01)
        assertEquals(withoutOil.fiberG, withOil.fiberG, 0.01)
    }
}

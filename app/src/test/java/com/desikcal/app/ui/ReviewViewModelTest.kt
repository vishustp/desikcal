package com.desikcal.app.ui

import androidx.lifecycle.SavedStateHandle
import com.desikcal.app.data.repository.FoodRepository
import com.desikcal.app.data.repository.MealRepository
import com.desikcal.app.domain.model.DietaryPref
import com.desikcal.app.domain.model.FoodItem
import com.desikcal.app.domain.model.IndianUnit
import com.desikcal.app.domain.model.MealItem
import com.desikcal.app.domain.model.MealSlot
import com.desikcal.app.domain.model.NutritionSource
import com.desikcal.app.domain.usecase.ScalePortionUseCase
import com.desikcal.app.ui.review.MealDraft
import com.desikcal.app.ui.review.ReviewDraftHolder
import com.desikcal.app.ui.review.ReviewViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var reviewDraftHolder: ReviewDraftHolder
    private lateinit var mealRepository: MealRepository
    private lateinit var foodRepository: FoodRepository
    private lateinit var scalePortionUseCase: ScalePortionUseCase

    private val rotiFood = FoodItem(
        foodId = "roti_wheat",
        name = "Whole Wheat Roti",
        aliases = listOf("chapati", "phulka"),
        category = "Breads",
        dietaryType = DietaryPref.VEG,
        caloriesPer100g = 300.0,
        proteinPer100g = 10.0,
        carbsPer100g = 60.0,
        fatPer100g = 2.0,
        fiberPer100g = 8.0,
        defaultUnit = IndianUnit.ROTI,
        defaultUnitGrams = 35.0,
        includesOilOrTadka = false
    )

    private val initialRotiItem = MealItem(
        itemId = "item-roti",
        foodId = "roti_wheat",
        name = "Whole Wheat Roti",
        unit = IndianUnit.ROTI,
        quantity = 2.0,
        grams = 70.0,
        addedOilGheeTbsp = 0.0,
        calories = 210,
        proteinG = 7.0,
        carbsG = 42.0,
        fatG = 1.4,
        fiberG = 5.6,
        source = NutritionSource.IFCT_VERIFIED
    )

    private val initialDalItem = MealItem(
        itemId = "item-dal",
        foodId = null,
        name = "Dal Tadka",
        unit = IndianUnit.KATORI,
        quantity = 1.0,
        grams = 150.0,
        addedOilGheeTbsp = 0.0,
        calories = 180,
        proteinG = 9.0,
        carbsG = 22.0,
        fatG = 6.0,
        fiberG = 5.0,
        source = NutritionSource.AI_ESTIMATED,
        confidence = 0.85
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        reviewDraftHolder = ReviewDraftHolder()
        mealRepository = mockk(relaxed = true)
        foodRepository = mockk(relaxed = true)
        scalePortionUseCase = ScalePortionUseCase()

        reviewDraftHolder.setDraft(
            MealDraft(
                mealId = "meal-1",
                mealSlot = MealSlot.LUNCH,
                dateKey = "2026-12-31",
                items = listOf(initialRotiItem, initialDalItem)
            )
        )

        coEvery { foodRepository.getFoodById("roti_wheat") } returns rotiFood
        coEvery { mealRepository.saveMeal(any()) } returns Unit
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): ReviewViewModel =
        ReviewViewModel(
            savedStateHandle = SavedStateHandle(
                mapOf("mealId" to "meal-1", "mealSlot" to MealSlot.LUNCH.wireName)
            ),
            reviewDraftHolder = reviewDraftHolder,
            mealRepository = mealRepository,
            foodRepository = foodRepository,
            scalePortionUseCase = scalePortionUseCase
        )

    @Test
    fun `stepping quantity up from 2 rotis to 3 rotis recalculates item and total macros`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(390, viewModel.uiState.value.totals.calories)

        viewModel.stepQuantity("item-roti", +1)
        advanceUntilIdle()

        val updatedRoti = viewModel.uiState.value.items.first { it.itemId == "item-roti" }
        assertEquals(3.0, updatedRoti.quantity, 0.01)
        assertEquals(105.0, updatedRoti.grams, 0.01)
        assertEquals(315, updatedRoti.calories)
        assertEquals(10.5, updatedRoti.proteinG, 0.01)
        assertEquals(495, viewModel.uiState.value.totals.calories)

        viewModel.stepQuantity("item-roti", -1)
        advanceUntilIdle()

        val steppedBack = viewModel.uiState.value.items.first { it.itemId == "item-roti" }
        assertEquals(2.0, steppedBack.quantity, 0.01)
        assertEquals(210, steppedBack.calories)
        assertEquals(390, viewModel.uiState.value.totals.calories)
    }

    @Test
    fun `incrementing addedOilGheeTbsp by 1 adds 120 kcal and 13_5g fat`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        val beforeDal = viewModel.uiState.value.items.first { it.itemId == "item-dal" }
        val beforeTotalCalories = viewModel.uiState.value.totals.calories
        val beforeTotalFat = viewModel.uiState.value.totals.fatG

        viewModel.stepAddedOilGhee("item-dal", +1.0)
        advanceUntilIdle()

        val afterDal = viewModel.uiState.value.items.first { it.itemId == "item-dal" }
        assertEquals(1.0, afterDal.addedOilGheeTbsp, 0.01)
        assertEquals(beforeDal.calories + 120, afterDal.calories)
        assertEquals(beforeDal.fatG + 13.5, afterDal.fatG, 0.01)
        assertEquals(beforeTotalCalories + 120, viewModel.uiState.value.totals.calories)
        assertEquals(beforeTotalFat + 13.5, viewModel.uiState.value.totals.fatG, 0.01)
    }

    @Test
    fun `removing an item updates totals and saveMeal invokes mealRepository`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.removeItem("item-dal")
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.items.size)
        assertEquals(210, viewModel.uiState.value.totals.calories)

        viewModel.saveMeal()
        advanceUntilIdle()

        coVerify(exactly = 1) {
            mealRepository.saveMeal(match { meal ->
                meal.mealId == "meal-1" &&
                    meal.mealSlot == MealSlot.LUNCH &&
                    meal.items.size == 1 &&
                    meal.items.first().itemId == "item-roti"
            })
        }
        assertNull(reviewDraftHolder.getDraft())
    }
}

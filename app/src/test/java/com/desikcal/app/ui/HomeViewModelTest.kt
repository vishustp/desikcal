package com.desikcal.app.ui

import app.cash.turbine.test
import com.desikcal.app.data.remote.AuthDataSource
import com.desikcal.app.data.repository.FoodRepository
import com.desikcal.app.data.repository.MealRepository
import com.desikcal.app.data.repository.UserRepository
import com.desikcal.app.domain.model.ActivityLevel
import com.desikcal.app.domain.model.DietaryPref
import com.desikcal.app.domain.model.GoalType
import com.desikcal.app.domain.model.IndianUnit
import com.desikcal.app.domain.model.Meal
import com.desikcal.app.domain.model.MealItem
import com.desikcal.app.domain.model.MealSlot
import com.desikcal.app.domain.model.NutritionSource
import com.desikcal.app.domain.model.NutritionTargets
import com.desikcal.app.domain.model.Sex
import com.desikcal.app.domain.model.UserProfile
import com.desikcal.app.ui.home.HomeUiState
import com.desikcal.app.ui.home.HomeViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var authDataSource: AuthDataSource
    private lateinit var userRepository: UserRepository
    private lateinit var mealRepository: MealRepository
    private lateinit var foodRepository: FoodRepository

    private val testUid = "user-1"
    private val today = LocalDate.now(HomeUiState.IST_ZONE)
    private val todayKey = today.toString()

    private val sampleProfile = UserProfile(
        uid = testUid,
        displayName = "Aarav",
        age = 28,
        sex = Sex.MALE,
        heightCm = 175.0,
        weightKg = 72.0,
        activityLevel = ActivityLevel.MODERATE,
        goalType = GoalType.MAINTAIN,
        dietaryPref = DietaryPref.VEG,
        dailyTargets = NutritionTargets(
            calories = 2000,
            proteinG = 100,
            carbsG = 250,
            fatG = 60
        ),
        updatedAt = 1000L
    )

    private fun sampleMeal(
        mealId: String,
        slot: MealSlot,
        dateKey: String = todayKey,
        calories: Int,
        proteinG: Double,
        carbsG: Double,
        fatG: Double,
        fiberG: Double
    ): Meal = Meal(
        mealId = mealId,
        dateKey = dateKey,
        mealSlot = slot,
        loggedAt = 1000L,
        items = listOf(
            MealItem(
                itemId = "$mealId-item-1",
                foodId = "dal_tadka",
                name = "Test Dish",
                unit = IndianUnit.KATORI,
                quantity = 1.0,
                grams = 150.0,
                calories = calories,
                proteinG = proteinG,
                carbsG = carbsG,
                fatG = fatG,
                fiberG = fiberG,
                source = NutritionSource.IFCT_VERIFIED
            )
        ),
        updatedAt = 1000L
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        authDataSource = mockk(relaxed = true)
        userRepository = mockk(relaxed = true)
        mealRepository = mockk(relaxed = true)
        foodRepository = mockk(relaxed = true)

        every { authDataSource.observeAuthState() } returns flowOf(testUid)
        every { userRepository.observeProfile(testUid) } returns flowOf(sampleProfile)
        coEvery { foodRepository.ensureSeeded() } returns 0
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `uiState computes daily totals, remaining calories, macro progress, and grouped slots`() = runTest {
        val meals = listOf(
            sampleMeal(
                mealId = "m1",
                slot = MealSlot.BREAKFAST,
                calories = 400,
                proteinG = 15.0,
                carbsG = 60.0,
                fatG = 12.0,
                fiberG = 6.0
            ),
            sampleMeal(
                mealId = "m2",
                slot = MealSlot.LUNCH,
                calories = 600,
                proteinG = 35.0,
                carbsG = 65.0,
                fatG = 18.0,
                fiberG = 9.0
            )
        )
        every { mealRepository.observeMealsByDate(testUid, todayKey) } returns flowOf(meals)

        val viewModel = HomeViewModel(
            authDataSource = authDataSource,
            userRepository = userRepository,
            mealRepository = mealRepository,
            foodRepository = foodRepository
        )

        viewModel.uiState.test {
            awaitItem() // initial default state
            advanceUntilIdle()
            val state = awaitItem()

            assertFalse(state.isLoading)
            assertEquals(1000, state.totals.calories)
            assertEquals(50.0, state.totals.proteinG, 0.01)
            assertEquals(125.0, state.totals.carbsG, 0.01)
            assertEquals(30.0, state.totals.fatG, 0.01)
            assertEquals(15.0, state.totals.fiberG, 0.01)

            assertEquals(1000, state.remainingCalories)
            assertEquals(0.5f, state.calorieProgress, 0.001f)
            assertEquals(0.5f, state.proteinProgress, 0.001f)
            assertEquals(0.5f, state.carbsProgress, 0.001f)
            assertEquals(0.5f, state.fatProgress, 0.001f)
            assertEquals(0.5f, state.fiberProgress, 0.001f)

            assertEquals(4, state.mealsBySlot.size)
            assertEquals(1, state.mealsBySlot[MealSlot.BREAKFAST]?.size)
            assertEquals(1, state.mealsBySlot[MealSlot.LUNCH]?.size)
            assertEquals(0, state.mealsBySlot[MealSlot.DINNER]?.size)
            assertEquals(0, state.mealsBySlot[MealSlot.SNACK]?.size)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `uiState clamps progress fractions to 1f when exceeding targets and allows negative remaining`() = runTest {
        val meals = listOf(
            sampleMeal(
                mealId = "m-big",
                slot = MealSlot.DINNER,
                calories = 2400,
                proteinG = 140.0,
                carbsG = 300.0,
                fatG = 90.0,
                fiberG = 40.0
            )
        )
        every { mealRepository.observeMealsByDate(testUid, todayKey) } returns flowOf(meals)

        val viewModel = HomeViewModel(
            authDataSource = authDataSource,
            userRepository = userRepository,
            mealRepository = mealRepository,
            foodRepository = foodRepository
        )

        viewModel.uiState.test {
            awaitItem()
            advanceUntilIdle()
            val state = awaitItem()

            assertEquals(-400, state.remainingCalories)
            assertEquals(1f, state.calorieProgress, 0.001f)
            assertEquals(1f, state.proteinProgress, 0.001f)
            assertEquals(1f, state.carbsProgress, 0.001f)
            assertEquals(1f, state.fatProgress, 0.001f)
            assertEquals(1f, state.fiberProgress, 0.001f)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `selectPreviousDay updates dateKey and deleteMeal delegates to repository`() = runTest {
        val yesterdayKey = today.minusDays(1).toString()
        val yesterdayMeals = listOf(
            sampleMeal(
                mealId = "m-yest",
                slot = MealSlot.SNACK,
                dateKey = yesterdayKey,
                calories = 250,
                proteinG = 8.0,
                carbsG = 30.0,
                fatG = 10.0,
                fiberG = 3.0
            )
        )
        every { mealRepository.observeMealsByDate(testUid, todayKey) } returns flowOf(emptyList())
        every { mealRepository.observeMealsByDate(testUid, yesterdayKey) } returns flowOf(yesterdayMeals)
        coEvery { mealRepository.deleteMeal("m-yest") } returns Unit

        val viewModel = HomeViewModel(
            authDataSource = authDataSource,
            userRepository = userRepository,
            mealRepository = mealRepository,
            foodRepository = foodRepository
        )

        viewModel.uiState.test {
            awaitItem()
            advanceUntilIdle()
            val todayState = awaitItem()
            assertTrue(todayState.isToday)
            assertEquals(0, todayState.totals.calories)

            viewModel.selectPreviousDay()
            advanceUntilIdle()
            val yesterdayState = awaitItem()
            assertEquals(yesterdayKey, yesterdayState.dateKey)
            assertFalse(yesterdayState.isToday)
            assertEquals(250, yesterdayState.totals.calories)
            assertEquals(1, yesterdayState.mealsBySlot[MealSlot.SNACK]?.size)

            cancelAndIgnoreRemainingEvents()
        }

        viewModel.deleteMeal("m-yest")
        advanceUntilIdle()
        coVerify(exactly = 1) { mealRepository.deleteMeal("m-yest") }
    }
}

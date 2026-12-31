package com.desikcal.app.data.local

import android.content.Context
import android.content.res.AssetManager
import com.desikcal.app.data.local.dao.FoodDao
import com.desikcal.app.data.local.db.FoodSeedLoader
import com.desikcal.app.data.local.entity.MealWithItems
import com.desikcal.app.domain.model.ActivityLevel
import com.desikcal.app.domain.model.DietaryPref
import com.desikcal.app.domain.model.FoodItem
import com.desikcal.app.domain.model.GoalType
import com.desikcal.app.domain.model.IndianUnit
import com.desikcal.app.domain.model.Meal
import com.desikcal.app.domain.model.MealItem
import com.desikcal.app.domain.model.MealSlot
import com.desikcal.app.domain.model.NutritionSource
import com.desikcal.app.domain.model.NutritionTargets
import com.desikcal.app.domain.model.Sex
import com.desikcal.app.domain.model.SyncStatus
import com.desikcal.app.domain.model.UserProfile
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File

class FoodSeedAndMapperTest {

    private fun readSeedAssetText(): String {
        val candidates = listOf(
            File("src/main/assets/indian_foods_seed.json"),
            File("app/src/main/assets/indian_foods_seed.json")
        )
        val seedFile = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate indian_foods_seed.json in ${candidates.map { it.path }}")
        return seedFile.readText(Charsets.UTF_8)
    }

    @Test
    fun parseSeedJson_loadsAllIfctFoodsWithAliasesAndOilFlags() {
        val entities = FoodSeedLoader.parseSeedJson(readSeedAssetText())

        assertEquals(64, entities.size)
        val dalTadka = entities.first { it.foodId == "dal_tadka" }.toDomain()
        assertEquals("Dal Tadka", dalTadka.name)
        assertTrue(dalTadka.aliases.contains("yellow dal"))
        assertTrue(dalTadka.includesOilOrTadka)
        assertEquals(DietaryPref.VEG, dalTadka.dietaryType)
        assertEquals(IndianUnit.KATORI, dalTadka.defaultUnit)
        assertEquals(150.0, dalTadka.defaultUnitGrams, 0.01)
    }

    @Test
    fun seedIfEmpty_skipsInsertWhenDatabaseAlreadyPopulated() = runTest {
        val context = mockk<Context>()
        val foodDao = mockk<FoodDao>(relaxed = true)
        coEvery { foodDao.count() } returns 64

        val loader = FoodSeedLoader(context = context, foodDao = foodDao)
        val inserted = loader.seedIfEmpty()

        assertEquals(0, inserted)
        coVerify(exactly = 0) { foodDao.insertAll(any()) }
    }

    @Test
    fun seedIfEmpty_insertsAllFoodsWhenDatabaseIsEmpty() = runTest {
        val seedText = readSeedAssetText()
        val assetManager = mockk<AssetManager>()
        val context = mockk<Context>()
        val foodDao = mockk<FoodDao>(relaxed = true)

        every { context.assets } returns assetManager
        every { assetManager.open(FoodSeedLoader.SEED_ASSET_NAME) } returns
            ByteArrayInputStream(seedText.toByteArray(Charsets.UTF_8))
        coEvery { foodDao.count() } returns 0

        val loader = FoodSeedLoader(context = context, foodDao = foodDao)
        val inserted = loader.seedIfEmpty()

        assertEquals(64, inserted)
        coVerify(exactly = 1) { foodDao.insertAll(match { it.size == 64 }) }
    }

    @Test
    fun foodItem_roundTripPreservesAliasesAndNutrition() {
        val original = FoodItem(
            foodId = "wheat_roti",
            name = "Wheat Roti",
            aliases = listOf("chapati", "phulka", "roti"),
            category = "breads",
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

        val roundTripped = original.toEntity().toDomain()
        assertEquals(original, roundTripped)
    }

    @Test
    fun userProfile_roundTripPreservesEnumsAndTargets() {
        val original = UserProfile(
            uid = "user-123",
            displayName = "Aarav",
            age = 29,
            sex = Sex.MALE,
            heightCm = 175.0,
            weightKg = 74.5,
            activityLevel = ActivityLevel.MODERATE,
            goalType = GoalType.LOSE,
            dietaryPref = DietaryPref.EGGETARIAN,
            dailyTargets = NutritionTargets(
                calories = 2050,
                proteinG = 130,
                carbsG = 230,
                fatG = 65
            ),
            updatedAt = 1_735_689_600_000L
        )

        val roundTripped = original.toEntity().toDomain()
        assertEquals(original, roundTripped)
    }

    @Test
    fun meal_roundTripPreservesDeletedTombstoneAndItems() {
        val original = Meal(
            mealId = "meal-1",
            dateKey = "2026-12-31",
            mealSlot = MealSlot.LUNCH,
            loggedAt = 1_735_690_000_000L,
            photoLocalPath = "/data/local/meal.jpg",
            photoStoragePath = "users/user-123/meals/meal-1.jpg",
            items = listOf(
                MealItem(
                    itemId = "item-1",
                    foodId = "dal_tadka",
                    name = "Dal Tadka",
                    unit = IndianUnit.KATORI,
                    quantity = 1.0,
                    grams = 150.0,
                    addedOilGheeTbsp = 0.5,
                    calories = 237,
                    proteinG = 8.1,
                    carbsG = 21.3,
                    fatG = 13.1,
                    fiberG = 5.3,
                    source = NutritionSource.IFCT_VERIFIED,
                    confidence = 1.0,
                    includesOilOrTadka = true
                )
            ),
            syncStatus = SyncStatus.DELETED,
            updatedAt = 1_735_690_500_000L
        )

        val withItems = MealWithItems(
            meal = original.toEntity(uid = "user-123"),
            items = original.toItemEntities()
        )
        val roundTripped = withItems.toDomain()

        assertEquals(original, roundTripped)
        assertEquals(SyncStatus.DELETED, roundTripped.syncStatus)
        assertEquals("user-123", withItems.meal.uid)
    }
}

package com.desikcal.app.data.local

import com.desikcal.app.data.local.entity.FoodItemEntity
import com.desikcal.app.data.local.entity.MealEntity
import com.desikcal.app.data.local.entity.MealItemEntity
import com.desikcal.app.data.local.entity.MealWithItems
import com.desikcal.app.data.local.entity.UserProfileEntity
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
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val mapperJson = Json {
    ignoreUnknownKeys = true
}

internal fun encodeAliases(aliases: List<String>): String =
    mapperJson.encodeToString(aliases)

internal fun decodeAliases(aliasesJson: String): List<String> =
    if (aliasesJson.isBlank()) {
        emptyList()
    } else {
        runCatching { mapperJson.decodeFromString<List<String>>(aliasesJson) }
            .getOrDefault(emptyList())
    }

fun UserProfileEntity.toDomain(): UserProfile = UserProfile(
    uid = uid,
    displayName = displayName,
    age = age,
    sex = Sex.entries.firstOrNull { it.name == sex } ?: Sex.MALE,
    heightCm = heightCm,
    weightKg = weightKg,
    activityLevel = ActivityLevel.entries.firstOrNull { it.name == activityLevel }
        ?: ActivityLevel.MODERATE,
    goalType = GoalType.entries.firstOrNull { it.name == goalType } ?: GoalType.MAINTAIN,
    dietaryPref = DietaryPref.fromWireName(dietaryPref),
    dailyTargets = NutritionTargets(
        calories = targetCalories,
        proteinG = targetProteinG,
        carbsG = targetCarbsG,
        fatG = targetFatG
    ),
    updatedAt = updatedAt
)

fun UserProfile.toEntity(): UserProfileEntity = UserProfileEntity(
    uid = uid,
    displayName = displayName,
    age = age,
    sex = sex.name,
    heightCm = heightCm,
    weightKg = weightKg,
    activityLevel = activityLevel.name,
    goalType = goalType.name,
    dietaryPref = dietaryPref.wireName,
    targetCalories = dailyTargets.calories,
    targetProteinG = dailyTargets.proteinG,
    targetCarbsG = dailyTargets.carbsG,
    targetFatG = dailyTargets.fatG,
    updatedAt = updatedAt
)

fun FoodItemEntity.toDomain(): FoodItem = FoodItem(
    foodId = foodId,
    name = name,
    aliases = decodeAliases(aliasesJson),
    category = category,
    dietaryType = DietaryPref.fromWireName(dietaryType),
    caloriesPer100g = caloriesPer100g,
    proteinPer100g = proteinPer100g,
    carbsPer100g = carbsPer100g,
    fatPer100g = fatPer100g,
    fiberPer100g = fiberPer100g,
    defaultUnit = IndianUnit.fromWireName(defaultUnit),
    defaultUnitGrams = defaultUnitGrams,
    includesOilOrTadka = includesOilOrTadka
)

fun FoodItem.toEntity(): FoodItemEntity = FoodItemEntity(
    foodId = foodId,
    name = name,
    aliasesJson = encodeAliases(aliases),
    category = category,
    dietaryType = dietaryType.wireName,
    caloriesPer100g = caloriesPer100g,
    proteinPer100g = proteinPer100g,
    carbsPer100g = carbsPer100g,
    fatPer100g = fatPer100g,
    fiberPer100g = fiberPer100g,
    defaultUnit = defaultUnit.wireName,
    defaultUnitGrams = defaultUnitGrams,
    includesOilOrTadka = includesOilOrTadka
)

fun MealItemEntity.toDomain(): MealItem = MealItem(
    itemId = itemId,
    foodId = foodId,
    name = name,
    unit = IndianUnit.fromWireName(unit),
    quantity = quantity,
    grams = grams,
    addedOilGheeTbsp = addedOilGheeTbsp,
    calories = calories,
    proteinG = proteinG,
    carbsG = carbsG,
    fatG = fatG,
    fiberG = fiberG,
    source = NutritionSource.fromWireName(source),
    confidence = confidence,
    includesOilOrTadka = includesOilOrTadka
)

fun MealItem.toEntity(mealId: String): MealItemEntity = MealItemEntity(
    itemId = itemId,
    mealId = mealId,
    foodId = foodId,
    name = name,
    unit = unit.wireName,
    quantity = quantity,
    grams = grams,
    addedOilGheeTbsp = addedOilGheeTbsp,
    calories = calories,
    proteinG = proteinG,
    carbsG = carbsG,
    fatG = fatG,
    fiberG = fiberG,
    source = source.wireName,
    confidence = confidence,
    includesOilOrTadka = includesOilOrTadka
)

fun MealWithItems.toDomain(): Meal = Meal(
    mealId = meal.mealId,
    dateKey = meal.dateKey,
    mealSlot = MealSlot.fromWireName(meal.mealSlot),
    loggedAt = meal.loggedAt,
    photoLocalPath = meal.photoLocalPath,
    photoStoragePath = meal.photoStoragePath,
    items = items.map { it.toDomain() },
    syncStatus = SyncStatus.entries.firstOrNull { it.name == meal.syncStatus }
        ?: SyncStatus.PENDING,
    updatedAt = meal.updatedAt
)

fun Meal.toEntity(uid: String): MealEntity = MealEntity(
    mealId = mealId,
    uid = uid,
    dateKey = dateKey,
    mealSlot = mealSlot.wireName,
    loggedAt = loggedAt,
    photoLocalPath = photoLocalPath,
    photoStoragePath = photoStoragePath,
    syncStatus = syncStatus.name,
    updatedAt = updatedAt
)

fun Meal.toItemEntities(): List<MealItemEntity> =
    items.map { it.toEntity(mealId = mealId) }

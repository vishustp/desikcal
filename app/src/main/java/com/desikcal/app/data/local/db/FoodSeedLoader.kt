package com.desikcal.app.data.local.db

import android.content.Context
import com.desikcal.app.data.local.dao.FoodDao
import com.desikcal.app.data.local.entity.FoodItemEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class SeedFoodDto(
    val foodId: String,
    val name: String,
    val aliases: List<String> = emptyList(),
    val category: String,
    val dietaryType: String,
    val caloriesPer100g: Double,
    val proteinPer100g: Double,
    val carbsPer100g: Double,
    val fatPer100g: Double,
    val fiberPer100g: Double,
    val defaultUnit: String,
    val defaultUnitGrams: Double,
    val includesOilOrTadka: Boolean
)

@Singleton
class FoodSeedLoader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val foodDao: FoodDao
) {

    suspend fun seedIfEmpty(): Int = withContext(Dispatchers.IO) {
        if (foodDao.count() > 0) {
            return@withContext 0
        }

        val rawJson = context.assets.open(SEED_ASSET_NAME)
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }

        val entities = parseSeedJson(rawJson)
        if (entities.isNotEmpty()) {
            foodDao.insertAll(entities)
        }
        entities.size
    }

    companion object {
        const val SEED_ASSET_NAME = "indian_foods_seed.json"

        private val json = Json {
            ignoreUnknownKeys = true
        }

        fun parseSeedJson(rawJson: String): List<FoodItemEntity> {
            val dtos = json.decodeFromString<List<SeedFoodDto>>(rawJson)
            return dtos.map { dto ->
                FoodItemEntity(
                    foodId = dto.foodId,
                    name = dto.name,
                    aliasesJson = json.encodeToString(dto.aliases),
                    category = dto.category,
                    dietaryType = dto.dietaryType,
                    caloriesPer100g = dto.caloriesPer100g,
                    proteinPer100g = dto.proteinPer100g,
                    carbsPer100g = dto.carbsPer100g,
                    fatPer100g = dto.fatPer100g,
                    fiberPer100g = dto.fiberPer100g,
                    defaultUnit = dto.defaultUnit,
                    defaultUnitGrams = dto.defaultUnitGrams,
                    includesOilOrTadka = dto.includesOilOrTadka
                )
            }
        }
    }
}

package com.desikcal.app.data.repository

import com.desikcal.app.data.local.dao.FoodDao
import com.desikcal.app.data.local.db.FoodSeedLoader
import com.desikcal.app.data.local.toDomain
import com.desikcal.app.data.local.toEntity
import com.desikcal.app.domain.model.DietaryPref
import com.desikcal.app.domain.model.FoodItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FoodRepository @Inject constructor(
    private val foodDao: FoodDao,
    private val seedLoader: FoodSeedLoader
) {

    fun searchFoods(query: String, dietaryPref: DietaryPref?): Flow<List<FoodItem>> {
        val dietaryTypes = compatibleDietaryTypes(dietaryPref)
        return foodDao.searchFoods(query.trim(), dietaryTypes)
            .map { entities -> entities.map { it.toDomain() } }
    }

    suspend fun getFoodById(foodId: String): FoodItem? =
        foodDao.getFoodById(foodId)?.toDomain()

    suspend fun addCustomFood(food: FoodItem) {
        foodDao.insert(food.toEntity())
    }

    suspend fun ensureSeeded(): Int = seedLoader.seedIfEmpty()

    companion object {
        fun compatibleDietaryTypes(dietaryPref: DietaryPref?): List<String>? =
            when (dietaryPref) {
                DietaryPref.JAIN -> listOf("jain")
                DietaryPref.VEGAN -> listOf("vegan", "jain")
                DietaryPref.VEG -> listOf("veg", "vegan", "jain")
                DietaryPref.EGGETARIAN -> listOf("veg", "vegan", "jain", "eggetarian")
                DietaryPref.NON_VEG, null -> null
            }
    }
}

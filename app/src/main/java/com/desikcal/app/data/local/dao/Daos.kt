package com.desikcal.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.desikcal.app.data.local.entity.FoodItemEntity
import com.desikcal.app.data.local.entity.MealEntity
import com.desikcal.app.data.local.entity.MealItemEntity
import com.desikcal.app.data.local.entity.MealWithItems
import com.desikcal.app.data.local.entity.UserProfileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UserProfileDao {

    @Query("SELECT * FROM user_profile WHERE uid = :uid LIMIT 1")
    fun observeProfile(uid: String): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE uid = :uid LIMIT 1")
    suspend fun getProfile(uid: String): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: UserProfileEntity)

    @Query("DELETE FROM user_profile")
    suspend fun clearAll()
}

@Dao
interface FoodDao {

    @Query(
        """
        SELECT * FROM foods_indian
        WHERE (:query = ''
            OR LOWER(name) LIKE '%' || LOWER(:query) || '%'
            OR LOWER(aliasesJson) LIKE '%' || LOWER(:query) || '%')
        ORDER BY name ASC
        """
    )
    fun searchFoodsAll(query: String): Flow<List<FoodItemEntity>>

    @Query(
        """
        SELECT * FROM foods_indian
        WHERE (:query = ''
            OR LOWER(name) LIKE '%' || LOWER(:query) || '%'
            OR LOWER(aliasesJson) LIKE '%' || LOWER(:query) || '%')
          AND dietaryType IN (:dietaryTypes)
        ORDER BY name ASC
        """
    )
    fun searchFoodsFiltered(query: String, dietaryTypes: List<String>): Flow<List<FoodItemEntity>>

    fun searchFoods(query: String, dietaryTypes: List<String>? = null): Flow<List<FoodItemEntity>> =
        if (dietaryTypes.isNullOrEmpty()) {
            searchFoodsAll(query)
        } else {
            searchFoodsFiltered(query, dietaryTypes)
        }

    @Query("SELECT * FROM foods_indian WHERE foodId = :foodId LIMIT 1")
    suspend fun getFoodById(foodId: String): FoodItemEntity?

    @Query("SELECT COUNT(*) FROM foods_indian")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(foods: List<FoodItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(food: FoodItemEntity)
}

@Dao
interface MealDao {

    @Transaction
    @Query(
        """
        SELECT * FROM meals
        WHERE uid = :uid
          AND dateKey = :date
          AND syncStatus != 'DELETED'
        ORDER BY loggedAt ASC
        """
    )
    fun observeMealsByDate(uid: String, date: String): Flow<List<MealWithItems>>

    @Transaction
    @Query(
        """
        SELECT * FROM meals
        WHERE uid = :uid
          AND dateKey BETWEEN :startDate AND :endDate
          AND syncStatus != 'DELETED'
        ORDER BY dateKey ASC, loggedAt ASC
        """
    )
    fun observeMealsInRange(
        uid: String,
        startDate: String,
        endDate: String
    ): Flow<List<MealWithItems>>

    @Transaction
    @Query(
        """
        SELECT * FROM meals
        WHERE uid = :uid
          AND syncStatus IN ('PENDING', 'DELETED')
        ORDER BY updatedAt ASC
        """
    )
    suspend fun getPendingSyncMeals(uid: String): List<MealWithItems>

    @Transaction
    @Query("SELECT * FROM meals WHERE mealId = :mealId LIMIT 1")
    suspend fun getMealById(mealId: String): MealWithItems?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMeal(meal: MealEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<MealItemEntity>)

    @Query("DELETE FROM meal_items WHERE mealId = :mealId")
    suspend fun deleteItemsForMeal(mealId: String)

    @Transaction
    suspend fun upsertMealWithItems(meal: MealEntity, items: List<MealItemEntity>) {
        upsertMeal(meal)
        deleteItemsForMeal(meal.mealId)
        if (items.isNotEmpty()) {
            insertItems(items)
        }
    }

    @Query("UPDATE meals SET syncStatus = 'DELETED', updatedAt = :updatedAt WHERE mealId = :mealId")
    suspend fun markDeleted(mealId: String, updatedAt: Long)

    @Query("UPDATE meals SET syncStatus = 'SYNCED' WHERE mealId = :mealId")
    suspend fun markSynced(mealId: String)

    @Query("DELETE FROM meals WHERE mealId = :mealId")
    suspend fun deleteHard(mealId: String)

    @Query("DELETE FROM meals")
    suspend fun clearAll()
}

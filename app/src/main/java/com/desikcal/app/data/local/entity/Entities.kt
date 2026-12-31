package com.desikcal.app.data.local.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val uid: String,
    val displayName: String,
    val age: Int,
    val sex: String,
    val heightCm: Double,
    val weightKg: Double,
    val activityLevel: String,
    val goalType: String,
    val dietaryPref: String,
    val targetCalories: Int,
    val targetProteinG: Int,
    val targetCarbsG: Int,
    val targetFatG: Int,
    val updatedAt: Long
)

@Entity(
    tableName = "foods_indian",
    indices = [
        Index(value = ["name"]),
        Index(value = ["dietaryType"])
    ]
)
data class FoodItemEntity(
    @PrimaryKey val foodId: String,
    val name: String,
    val aliasesJson: String,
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

@Entity(
    tableName = "meals",
    indices = [
        Index(value = ["uid", "dateKey"]),
        Index(value = ["uid", "syncStatus"])
    ]
)
data class MealEntity(
    @PrimaryKey val mealId: String,
    val uid: String,
    val dateKey: String,
    val mealSlot: String,
    val loggedAt: Long,
    val photoLocalPath: String? = null,
    val photoStoragePath: String? = null,
    val syncStatus: String,
    val updatedAt: Long
)

@Entity(
    tableName = "meal_items",
    foreignKeys = [
        ForeignKey(
            entity = MealEntity::class,
            parentColumns = ["mealId"],
            childColumns = ["mealId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["mealId"])]
)
data class MealItemEntity(
    @PrimaryKey val itemId: String,
    val mealId: String,
    val foodId: String? = null,
    val name: String,
    val unit: String,
    val quantity: Double,
    val grams: Double,
    val addedOilGheeTbsp: Double = 0.0,
    val calories: Int,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val fiberG: Double,
    val source: String,
    val confidence: Double = 1.0,
    val includesOilOrTadka: Boolean = false
)

data class MealWithItems(
    @Embedded val meal: MealEntity,
    @Relation(
        parentColumn = "mealId",
        entityColumn = "mealId"
    )
    val items: List<MealItemEntity>
)

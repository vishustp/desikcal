package com.desikcal.app.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.desikcal.app.data.local.dao.FoodDao
import com.desikcal.app.data.local.dao.MealDao
import com.desikcal.app.data.local.dao.UserProfileDao
import com.desikcal.app.data.local.entity.FoodItemEntity
import com.desikcal.app.data.local.entity.MealEntity
import com.desikcal.app.data.local.entity.MealItemEntity
import com.desikcal.app.data.local.entity.UserProfileEntity

@Database(
    entities = [
        UserProfileEntity::class,
        FoodItemEntity::class,
        MealEntity::class,
        MealItemEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userProfileDao(): UserProfileDao
    abstract fun foodDao(): FoodDao
    abstract fun mealDao(): MealDao

    companion object {
        const val DATABASE_NAME = "desikcal.db"
    }
}

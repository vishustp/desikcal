package com.desikcal.app.data.local.db

import android.content.Context
import androidx.room.Room
import com.desikcal.app.data.local.dao.FoodDao
import com.desikcal.app.data.local.dao.MealDao
import com.desikcal.app.data.local.dao.UserProfileDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(
        @ApplicationContext context: Context
    ): AppDatabase = Room.databaseBuilder(
        context,
        AppDatabase::class.java,
        AppDatabase.DATABASE_NAME
    )
        .fallbackToDestructiveMigration()
        .build()

    @Provides
    fun provideUserProfileDao(database: AppDatabase): UserProfileDao =
        database.userProfileDao()

    @Provides
    fun provideFoodDao(database: AppDatabase): FoodDao =
        database.foodDao()

    @Provides
    fun provideMealDao(database: AppDatabase): MealDao =
        database.mealDao()
}

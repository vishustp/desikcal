package com.desikcal.app.data.repository

import com.desikcal.app.core.util.AppError
import com.desikcal.app.data.local.dao.MealDao
import com.desikcal.app.data.local.toDomain
import com.desikcal.app.data.local.toEntity
import com.desikcal.app.data.local.toItemEntities
import com.desikcal.app.data.remote.AuthDataSource
import com.desikcal.app.data.remote.MealRemoteDataSource
import com.desikcal.app.data.sync.SyncScheduler
import com.desikcal.app.domain.model.Meal
import com.desikcal.app.domain.model.SyncStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MealRepository @Inject constructor(
    private val mealDao: MealDao,
    private val remoteDataSource: MealRemoteDataSource,
    private val authDataSource: AuthDataSource,
    private val syncScheduler: SyncScheduler
) {

    fun observeMealsByDate(uid: String, date: String): Flow<List<Meal>> =
        mealDao.observeMealsByDate(uid, date)
            .map { rows -> rows.map { it.toDomain() } }

    fun observeMealsInRange(
        uid: String,
        startDate: String,
        endDate: String
    ): Flow<List<Meal>> =
        mealDao.observeMealsInRange(uid, startDate, endDate)
            .map { rows -> rows.map { it.toDomain() } }

    suspend fun saveMeal(meal: Meal) {
        val uid = authDataSource.currentUid ?: throw AppError.Unauthenticated
        val now = System.currentTimeMillis()
        val pendingMeal = meal.copy(
            syncStatus = SyncStatus.PENDING,
            updatedAt = now
        )
        mealDao.upsertMealWithItems(
            meal = pendingMeal.toEntity(uid),
            items = pendingMeal.toItemEntities()
        )
        syncScheduler.enqueueMealSync()
    }

    suspend fun deleteMeal(mealId: String) {
        val now = System.currentTimeMillis()
        mealDao.markDeleted(mealId, now)
        syncScheduler.enqueueMealSync()
    }

    suspend fun syncPending(uid: String): Result<Unit> {
        var firstError: Throwable? = null

        val pendingMeals = try {
            mealDao.getPendingSyncMeals(uid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Result.failure(mapSyncError(e))
        }

        for (mealWithItems in pendingMeals) {
            val localMeal = mealWithItems.toDomain()
            try {
                when (localMeal.syncStatus) {
                    SyncStatus.PENDING -> {
                        val remoteUpdatedAt = remoteDataSource.getMealUpdatedAt(uid, localMeal.mealId)
                        if (remoteUpdatedAt == null || localMeal.updatedAt >= remoteUpdatedAt) {
                            remoteDataSource.upsertMeal(uid, localMeal)
                            mealDao.markSynced(localMeal.mealId)
                        } else {
                            // Remote is strictly newer (last-write-wins): reconcile later.
                            mealDao.markSynced(localMeal.mealId)
                        }
                    }

                    SyncStatus.DELETED -> {
                        remoteDataSource.deleteMeal(uid, localMeal.mealId)
                        mealDao.deleteHard(localMeal.mealId)
                    }

                    SyncStatus.SYNCED -> Unit
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (firstError == null) {
                    firstError = mapSyncError(e)
                }
            }
        }

        return if (firstError != null) {
            Result.failure(firstError)
        } else {
            Result.success(Unit)
        }
    }

    suspend fun reconcileRecent(uid: String, daysBack: Int = 30): Result<Unit> = try {
        val startDateKey = LocalDate.now(IST_ZONE)
            .minusDays(daysBack.toLong())
            .toString()

        val remoteMeals = remoteDataSource.fetchMealsSince(uid, startDateKey)

        for (remoteMeal in remoteMeals) {
            val local = mealDao.getMealById(remoteMeal.mealId)?.toDomain()
            val shouldSkip = when {
                local == null -> false
                local.syncStatus == SyncStatus.DELETED -> local.updatedAt >= remoteMeal.updatedAt
                local.syncStatus == SyncStatus.PENDING -> local.updatedAt >= remoteMeal.updatedAt
                else -> local.updatedAt >= remoteMeal.updatedAt
            }

            if (!shouldSkip) {
                val syncedMeal = remoteMeal.copy(
                    photoLocalPath = local?.photoLocalPath,
                    syncStatus = SyncStatus.SYNCED
                )
                mealDao.upsertMealWithItems(
                    meal = syncedMeal.toEntity(uid),
                    items = syncedMeal.toItemEntities()
                )
            }
        }

        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(mapSyncError(e))
    }

    private fun mapSyncError(error: Throwable): Throwable = when (error) {
        is AppError -> error
        is IOException -> AppError.Offline
        else -> AppError.ServerError(error.message ?: "Sync failed.", error)
    }

    companion object {
        private val IST_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")
    }
}

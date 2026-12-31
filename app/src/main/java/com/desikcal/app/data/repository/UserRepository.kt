package com.desikcal.app.data.repository

import com.desikcal.app.core.util.AppError
import com.desikcal.app.data.local.dao.MealDao
import com.desikcal.app.data.local.dao.UserProfileDao
import com.desikcal.app.data.local.toDomain
import com.desikcal.app.data.local.toEntity
import com.desikcal.app.data.remote.AnalyzeMealApi
import com.desikcal.app.data.remote.AuthDataSource
import com.desikcal.app.data.remote.MealRemoteDataSource
import com.desikcal.app.domain.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserRepository @Inject constructor(
    private val userProfileDao: UserProfileDao,
    private val mealDao: MealDao,
    private val firestore: FirebaseFirestore,
    private val analyzeMealApi: AnalyzeMealApi,
    private val authDataSource: AuthDataSource
) {

    fun observeProfile(uid: String): Flow<UserProfile?> =
        userProfileDao.observeProfile(uid).map { it?.toDomain() }

    suspend fun saveProfile(profile: UserProfile): Result<Unit> {
        val updatedProfile = profile.copy(updatedAt = System.currentTimeMillis())
        userProfileDao.upsert(updatedProfile.toEntity())

        return try {
            val payload = hashMapOf(
                "uid" to updatedProfile.uid,
                "displayName" to updatedProfile.displayName,
                "age" to updatedProfile.age,
                "sex" to updatedProfile.sex.name,
                "heightCm" to updatedProfile.heightCm,
                "weightKg" to updatedProfile.weightKg,
                "activityLevel" to updatedProfile.activityLevel.name,
                "goalType" to updatedProfile.goalType.name,
                "dietaryPref" to updatedProfile.dietaryPref.wireName,
                "dailyTargets" to hashMapOf(
                    "calories" to updatedProfile.dailyTargets.calories,
                    "proteinG" to updatedProfile.dailyTargets.proteinG,
                    "carbsG" to updatedProfile.dailyTargets.carbsG,
                    "fatG" to updatedProfile.dailyTargets.fatG
                ),
                "updatedAt" to updatedProfile.updatedAt
            )

            firestore.collection(MealRemoteDataSource.USERS_COLLECTION)
                .document(updatedProfile.uid)
                .set(payload, SetOptions.merge())
                .await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Result.failure(AppError.Offline)
        } catch (e: Exception) {
            Result.failure(AppError.ServerError(e.message ?: "Failed to sync profile.", e))
        }
    }

    suspend fun deleteAccountAndLocalData(): Result<Unit> {
        val remoteResult = analyzeMealApi.deleteUserAccount()
        if (remoteResult.isFailure) {
            return remoteResult
        }

        mealDao.clearAll()
        userProfileDao.clearAll()
        authDataSource.signOut()

        return Result.success(Unit)
    }
}

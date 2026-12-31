package com.desikcal.app.data.remote

import com.desikcal.app.core.util.AppError
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.storageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MealPhotoStorageDataSource @Inject constructor(
    private val storage: FirebaseStorage
) {

    suspend fun uploadMealPhoto(
        uid: String,
        mealId: String,
        jpegBytes: ByteArray
    ): Result<String> {
        val storagePath = "users/$uid/meals/$mealId.jpg"
        return try {
            val metadata = storageMetadata {
                contentType = "image/jpeg"
            }
            storage.reference
                .child(storagePath)
                .putBytes(jpegBytes, metadata)
                .await()
            Result.success(storagePath)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Result.failure(AppError.Offline)
        } catch (e: Exception) {
            Result.failure(AppError.ServerError(e.message ?: "Photo upload failed.", e))
        }
    }

    suspend fun deleteMealPhoto(storagePath: String): Result<Unit> = try {
        storage.reference.child(storagePath).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        Result.failure(AppError.Offline)
    } catch (e: Exception) {
        Result.failure(AppError.ServerError(e.message ?: "Photo deletion failed.", e))
    }
}

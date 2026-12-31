package com.desikcal.app.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.desikcal.app.core.util.AppError
import com.desikcal.app.data.remote.AuthDataSource
import com.desikcal.app.data.repository.MealRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.IOException

@HiltWorker
class MealSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val authDataSource: AuthDataSource,
    private val mealRepository: MealRepository
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val uid = authDataSource.currentUid ?: return Result.success()
        val syncResult = mealRepository.syncPending(uid)

        return syncResult.fold(
            onSuccess = { Result.success() },
            onFailure = { error ->
                if (isTransientFailure(error)) {
                    Result.retry()
                } else {
                    Result.failure()
                }
            }
        )
    }

    private fun isTransientFailure(error: Throwable): Boolean =
        error is AppError.Offline ||
            error is AppError.ServerError ||
            error is IOException
}

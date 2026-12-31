package com.desikcal.app.ui.scan

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desikcal.app.core.media.ImageCompressor
import com.desikcal.app.core.util.AppError
import com.desikcal.app.data.remote.AnalyzeMealApi
import com.desikcal.app.data.remote.AuthDataSource
import com.desikcal.app.data.remote.MealPhotoStorageDataSource
import com.desikcal.app.data.repository.UserRepository
import com.desikcal.app.domain.model.DietaryPref
import com.desikcal.app.domain.model.MealSlot
import com.desikcal.app.ui.home.HomeUiState
import com.desikcal.app.ui.review.MealDraft
import com.desikcal.app.ui.review.ReviewDraftHolder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

enum class ScanErrorKind {
    OFFLINE,
    QUOTA_EXCEEDED,
    NON_FOOD,
    SERVER,
    UNKNOWN
}

sealed interface ScanUiState {
    data object Idle : ScanUiState

    data class Analyzing(
        val message: String = "Analyzing your meal…"
    ) : ScanUiState

    data class Error(
        val kind: ScanErrorKind,
        val message: String,
        val canRetry: Boolean
    ) : ScanUiState
}

sealed interface ScanEvent {
    data class NavigateToReview(
        val mealId: String,
        val mealSlot: MealSlot
    ) : ScanEvent
}

@HiltViewModel
class ScanViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val imageCompressor: ImageCompressor,
    private val authDataSource: AuthDataSource,
    private val photoStorageDataSource: MealPhotoStorageDataSource,
    private val analyzeMealApi: AnalyzeMealApi,
    private val userRepository: UserRepository,
    private val reviewDraftHolder: ReviewDraftHolder
) : ViewModel() {

    val mealSlot: MealSlot = MealSlot.fromWireName(
        savedStateHandle.get<String>("mealSlot") ?: MealSlot.SNACK.wireName
    )

    private val _uiState = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    private val _events = Channel<ScanEvent>(Channel.BUFFERED)
    val events: Flow<ScanEvent> = _events.receiveAsFlow()

    private var lastCompressedBytes: ByteArray? = null
    private var lastLocalPhotoPath: String? = null

    fun onPhotoCaptured(file: File) {
        viewModelScope.launch {
            _uiState.value = ScanUiState.Analyzing("Optimizing photo…")
            val compressedResult = imageCompressor.compressFile(file)
            val jpegBytes = compressedResult.getOrElse { error ->
                _uiState.value = ScanUiState.Error(
                    kind = ScanErrorKind.UNKNOWN,
                    message = error.message ?: "Could not process captured photo.",
                    canRetry = false
                )
                return@launch
            }
            analyzeBytes(jpegBytes, file.absolutePath)
        }
    }

    fun onGalleryImageSelected(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = ScanUiState.Analyzing("Optimizing photo…")
            val compressedResult = imageCompressor.compress(uri)
            val jpegBytes = compressedResult.getOrElse { error ->
                _uiState.value = ScanUiState.Error(
                    kind = ScanErrorKind.UNKNOWN,
                    message = error.message ?: "Could not process selected photo.",
                    canRetry = false
                )
                return@launch
            }
            analyzeBytes(jpegBytes, uri.toString())
        }
    }

    fun analyzeBytes(jpegBytes: ByteArray, localPhotoPath: String? = null) {
        lastCompressedBytes = jpegBytes
        lastLocalPhotoPath = localPhotoPath

        viewModelScope.launch {
            val uid = authDataSource.currentUid
            if (uid == null) {
                _uiState.value = ScanUiState.Error(
                    kind = ScanErrorKind.SERVER,
                    message = AppError.Unauthenticated.message,
                    canRetry = false
                )
                return@launch
            }

            val mealId = UUID.randomUUID().toString()
            _uiState.value = ScanUiState.Analyzing("Uploading meal photo…")

            val uploadResult = photoStorageDataSource.uploadMealPhoto(
                uid = uid,
                mealId = mealId,
                jpegBytes = jpegBytes
            )
            val storagePath = uploadResult.getOrElse { error ->
                _uiState.value = mapErrorToState(error)
                return@launch
            }

            _uiState.value = ScanUiState.Analyzing("Identifying Indian dishes…")

            val dietaryPref = runCatching {
                userRepository.observeProfile(uid).firstOrNull()?.dietaryPref
            }.getOrNull() ?: DietaryPref.VEG

            val analyzeResult = analyzeMealApi.analyze(
                mealId = mealId,
                storagePath = storagePath,
                mealSlot = mealSlot,
                dietaryPref = dietaryPref
            )

            analyzeResult.onSuccess { result ->
                if (result.isNonFood || result.items.isEmpty()) {
                    _uiState.value = ScanUiState.Error(
                        kind = ScanErrorKind.NON_FOOD,
                        message = "No food detected — try a clearer photo.",
                        canRetry = false
                    )
                    return@onSuccess
                }

                val draft = MealDraft(
                    mealId = result.mealId,
                    mealSlot = mealSlot,
                    dateKey = LocalDate.now(HomeUiState.IST_ZONE).toString(),
                    photoLocalPath = localPhotoPath,
                    photoStoragePath = storagePath,
                    items = result.items
                )
                reviewDraftHolder.setDraft(draft)
                _uiState.value = ScanUiState.Idle
                _events.send(ScanEvent.NavigateToReview(result.mealId, mealSlot))
            }.onFailure { error ->
                _uiState.value = mapErrorToState(error)
            }
        }
    }

    fun retry() {
        val bytes = lastCompressedBytes
        if (bytes != null) {
            analyzeBytes(bytes, lastLocalPhotoPath)
        } else {
            resetToIdle()
        }
    }

    fun resetToIdle() {
        _uiState.value = ScanUiState.Idle
    }

    private fun mapErrorToState(error: Throwable): ScanUiState.Error = when (error) {
        is AppError.Offline -> ScanUiState.Error(
            kind = ScanErrorKind.OFFLINE,
            message = "You're offline. Check your connection or log this meal manually with offline search.",
            canRetry = true
        )
        is AppError.QuotaExceeded -> ScanUiState.Error(
            kind = ScanErrorKind.QUOTA_EXCEEDED,
            message = "You've reached today's AI scan limit. Your quota resets tomorrow — search manually for now.",
            canRetry = false
        )
        is AppError.NonFoodPhoto -> ScanUiState.Error(
            kind = ScanErrorKind.NON_FOOD,
            message = "No food detected — try a clearer photo.",
            canRetry = false
        )
        is AppError.ServerError -> ScanUiState.Error(
            kind = ScanErrorKind.SERVER,
            message = error.message,
            canRetry = true
        )
        is AppError.Unauthenticated -> ScanUiState.Error(
            kind = ScanErrorKind.SERVER,
            message = error.message,
            canRetry = false
        )
        else -> ScanUiState.Error(
            kind = ScanErrorKind.UNKNOWN,
            message = error.message ?: "Could not analyze photo. Please try again.",
            canRetry = true
        )
    }
}

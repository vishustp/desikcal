package com.desikcal.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desikcal.app.core.util.AppError
import com.desikcal.app.data.remote.AuthDataSource
import com.desikcal.app.data.repository.UserRepository
import com.desikcal.app.domain.model.DietaryPref
import com.desikcal.app.domain.model.UserProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val profile: UserProfile? = null,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val isDeleting: Boolean = false,
    val showDeleteDialog: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val signedOut: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val authDataSource: AuthDataSource,
    private val userRepository: UserRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            authDataSource.observeAuthState()
                .flatMapLatest { uid ->
                    if (uid == null) flowOf(null) else userRepository.observeProfile(uid)
                }
                .collect { profile ->
                    _uiState.update {
                        it.copy(
                            profile = profile,
                            isLoading = false
                        )
                    }
                }
        }
    }

    fun updateDietaryPref(pref: DietaryPref) {
        val currentProfile = _uiState.value.profile ?: return
        if (currentProfile.dietaryPref == pref) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null, statusMessage = null) }
            val result = userRepository.saveProfile(currentProfile.copy(dietaryPref = pref))
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            statusMessage = "Dietary preference updated to ${pref.label}."
                        )
                    }
                },
                onFailure = { error ->
                    if (error is AppError.Offline) {
                        _uiState.update {
                            it.copy(
                                isSaving = false,
                                statusMessage = "Saved offline. Will sync when online."
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isSaving = false,
                                errorMessage = error.message ?: "Failed to update dietary preference."
                            )
                        }
                    }
                }
            )
        }
    }

    fun signOut() {
        authDataSource.signOut()
        _uiState.update { it.copy(signedOut = true) }
    }

    fun requestDeleteAccount() {
        _uiState.update { it.copy(showDeleteDialog = true) }
    }

    fun dismissDeleteDialog() {
        _uiState.update { it.copy(showDeleteDialog = false) }
    }

    fun confirmDeleteAccount() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    showDeleteDialog = false,
                    isDeleting = true,
                    errorMessage = null,
                    statusMessage = null
                )
            }
            val result = userRepository.deleteAccountAndLocalData()
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isDeleting = false,
                            signedOut = true
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isDeleting = false,
                            errorMessage = error.message ?: "Failed to delete account. Please try again."
                        )
                    }
                }
            )
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
    }
}

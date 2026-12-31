package com.desikcal.app.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desikcal.app.core.util.AppError
import com.desikcal.app.data.remote.AuthDataSource
import com.desikcal.app.data.repository.FoodRepository
import com.desikcal.app.data.repository.UserRepository
import com.desikcal.app.domain.model.ActivityLevel
import com.desikcal.app.domain.model.DietaryPref
import com.desikcal.app.domain.model.GoalType
import com.desikcal.app.domain.model.NutritionTargets
import com.desikcal.app.domain.model.Sex
import com.desikcal.app.domain.model.UserProfile
import com.desikcal.app.domain.usecase.CalculateTdeeUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OnboardingUiState(
    val isLoading: Boolean = false,
    val isSignedIn: Boolean = false,
    val isSignUpMode: Boolean = false,
    val email: String = "",
    val password: String = "",
    val displayName: String = "",
    val ageInput: String = "28",
    val sex: Sex = Sex.MALE,
    val heightCmInput: String = "170",
    val weightKgInput: String = "70",
    val activityLevel: ActivityLevel = ActivityLevel.MODERATE,
    val goalType: GoalType = GoalType.MAINTAIN,
    val dietaryPref: DietaryPref = DietaryPref.VEG,
    val previewTargets: NutritionTargets = NutritionTargets(
        calories = 2400,
        proteinG = 150,
        carbsG = 270,
        fatG = 80
    ),
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val isCompleted: Boolean = false
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val authDataSource: AuthDataSource,
    private val userRepository: UserRepository,
    private val foodRepository: FoodRepository,
    private val calculateTdeeUseCase: CalculateTdeeUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        OnboardingUiState(
            isSignedIn = authDataSource.currentUid != null
        )
    )
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    init {
        recalculateTargets()
        viewModelScope.launch {
            runCatching { foodRepository.ensureSeeded() }
        }
    }

    fun updateEmail(value: String) {
        _uiState.update { it.copy(email = value, errorMessage = null) }
    }

    fun updatePassword(value: String) {
        _uiState.update { it.copy(password = value, errorMessage = null) }
    }

    fun toggleAuthMode() {
        _uiState.update { it.copy(isSignUpMode = !it.isSignUpMode, errorMessage = null) }
    }

    fun updateDisplayName(value: String) {
        _uiState.update { it.copy(displayName = value, errorMessage = null) }
    }

    fun updateAge(value: String) {
        _uiState.update { it.copy(ageInput = value.filter { ch -> ch.isDigit() }, errorMessage = null) }
        recalculateTargets()
    }

    fun updateSex(sex: Sex) {
        _uiState.update { it.copy(sex = sex) }
        recalculateTargets()
    }

    fun updateHeight(value: String) {
        val sanitized = value.filter { ch -> ch.isDigit() || ch == '.' }
        _uiState.update { it.copy(heightCmInput = sanitized, errorMessage = null) }
        recalculateTargets()
    }

    fun updateWeight(value: String) {
        val sanitized = value.filter { ch -> ch.isDigit() || ch == '.' }
        _uiState.update { it.copy(weightKgInput = sanitized, errorMessage = null) }
        recalculateTargets()
    }

    fun updateActivityLevel(level: ActivityLevel) {
        _uiState.update { it.copy(activityLevel = level) }
        recalculateTargets()
    }

    fun updateGoalType(goal: GoalType) {
        _uiState.update { it.copy(goalType = goal) }
        recalculateTargets()
    }

    fun updateDietaryPref(pref: DietaryPref) {
        _uiState.update { it.copy(dietaryPref = pref) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
    }

    fun submitEmailAuth() {
        val state = _uiState.value
        if (state.email.isBlank() || !state.email.contains("@")) {
            _uiState.update { it.copy(errorMessage = "Please enter a valid email address.") }
            return
        }
        if (state.password.length < 6) {
            _uiState.update { it.copy(errorMessage = "Password must be at least 6 characters.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, statusMessage = null) }
            val result = if (state.isSignUpMode) {
                authDataSource.signUpWithEmail(state.email, state.password)
            } else {
                authDataSource.signInWithEmail(state.email, state.password)
            }
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isSignedIn = true,
                            statusMessage = if (state.isSignUpMode) {
                                "Account created and signed in."
                            } else {
                                "Signed in with email."
                            }
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: if (state.isSignUpMode) {
                                "Email sign-up failed."
                            } else {
                                "Email sign-in failed."
                            }
                        )
                    }
                }
            )
        }
    }

    fun signInWithGoogleIdToken(idToken: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = authDataSource.signInWithGoogleIdToken(idToken)
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isSignedIn = true,
                            statusMessage = "Signed in with Google."
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "Google sign-in failed."
                        )
                    }
                }
            )
        }
    }

    fun continueAsGuest() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = authDataSource.signInAnonymously()
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isSignedIn = true,
                            statusMessage = "Signed in as Guest."
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "Guest sign-in failed."
                        )
                    }
                }
            )
        }
    }

    fun completeOnboarding() {
        val state = _uiState.value
        val age = state.ageInput.toIntOrNull()
        val heightCm = state.heightCmInput.toDoubleOrNull()
        val weightKg = state.weightKgInput.toDoubleOrNull()

        if (age == null || age !in 10..120) {
            _uiState.update { it.copy(errorMessage = "Please enter a valid age (10-120).") }
            return
        }
        if (heightCm == null || heightCm !in 80.0..250.0) {
            _uiState.update { it.copy(errorMessage = "Please enter a valid height in cm (80-250).") }
            return
        }
        if (weightKg == null || weightKg !in 20.0..300.0) {
            _uiState.update { it.copy(errorMessage = "Please enter a valid weight in kg (20-300).") }
            return
        }

        val targets = calculateTdeeUseCase(
            age = age,
            sex = state.sex,
            heightCm = heightCm,
            weightKg = weightKg,
            activityLevel = state.activityLevel,
            goalType = state.goalType
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            val uid = authDataSource.currentUid ?: run {
                val anonResult = authDataSource.signInAnonymously()
                anonResult.getOrElse { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "Please sign in to continue."
                        )
                    }
                    return@launch
                }
            }

            val profile = UserProfile(
                uid = uid,
                displayName = state.displayName.trim().ifEmpty { "DesiKcal User" },
                age = age,
                sex = state.sex,
                heightCm = heightCm,
                weightKg = weightKg,
                activityLevel = state.activityLevel,
                goalType = state.goalType,
                dietaryPref = state.dietaryPref,
                dailyTargets = targets,
                updatedAt = System.currentTimeMillis()
            )

            val saveResult = userRepository.saveProfile(profile)
            saveResult.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isSignedIn = true,
                            isCompleted = true
                        )
                    }
                },
                onFailure = { error ->
                    if (error is AppError.Offline) {
                        // Local Room save already succeeded before remote sync failed.
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isSignedIn = true,
                                isCompleted = true,
                                statusMessage = "Saved offline. Will sync when online."
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = error.message ?: "Failed to save profile."
                            )
                        }
                    }
                }
            )
        }
    }

    private fun recalculateTargets() {
        val state = _uiState.value
        val age = state.ageInput.toIntOrNull()?.takeIf { it > 0 } ?: return
        val heightCm = state.heightCmInput.toDoubleOrNull()?.takeIf { it > 0.0 } ?: return
        val weightKg = state.weightKgInput.toDoubleOrNull()?.takeIf { it > 0.0 } ?: return

        val targets = calculateTdeeUseCase(
            age = age,
            sex = state.sex,
            heightCm = heightCm,
            weightKg = weightKg,
            activityLevel = state.activityLevel,
            goalType = state.goalType
        )
        _uiState.update { it.copy(previewTargets = targets) }
    }
}

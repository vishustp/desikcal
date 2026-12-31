package com.desikcal.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desikcal.app.data.remote.AuthDataSource
import com.desikcal.app.data.repository.FoodRepository
import com.desikcal.app.data.repository.MealRepository
import com.desikcal.app.data.repository.UserRepository
import com.desikcal.app.domain.model.MacroTotals
import com.desikcal.app.domain.model.Meal
import com.desikcal.app.domain.model.MealSlot
import com.desikcal.app.domain.model.NutritionTargets
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlin.math.round

data class HomeUiState(
    val selectedDate: LocalDate = LocalDate.now(IST_ZONE),
    val dateKey: String = selectedDate.toString(),
    val isToday: Boolean = true,
    val targets: NutritionTargets = DEFAULT_TARGETS,
    val fiberTargetG: Int = DEFAULT_FIBER_TARGET_G,
    val totals: MacroTotals = MacroTotals(),
    val remainingCalories: Int = DEFAULT_TARGETS.calories,
    val calorieProgress: Float = 0f,
    val proteinProgress: Float = 0f,
    val carbsProgress: Float = 0f,
    val fatProgress: Float = 0f,
    val fiberProgress: Float = 0f,
    val mealsBySlot: Map<MealSlot, List<Meal>> = MealSlot.entries.associateWith { emptyList() },
    val isLoading: Boolean = true,
    val errorMessage: String? = null
) {
    companion object {
        val IST_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")
        const val DEFAULT_FIBER_TARGET_G = 30
        val DEFAULT_TARGETS = NutritionTargets(
            calories = 2000,
            proteinG = 125,
            carbsG = 225,
            fatG = 67
        )
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val authDataSource: AuthDataSource,
    private val userRepository: UserRepository,
    private val mealRepository: MealRepository,
    private val foodRepository: FoodRepository
) : ViewModel() {

    private val selectedDate = MutableStateFlow(LocalDate.now(HomeUiState.IST_ZONE))
    private val errorMessage = MutableStateFlow<String?>(null)

    private val profileFlow = authDataSource.observeAuthState()
        .flatMapLatest { uid ->
            if (uid == null) flowOf(null) else userRepository.observeProfile(uid)
        }

    private val mealsFlow = combine(
        authDataSource.observeAuthState(),
        selectedDate
    ) { uid, date -> uid to date }
        .flatMapLatest { (uid, date) ->
            if (uid == null) {
                flowOf(emptyList())
            } else {
                mealRepository.observeMealsByDate(uid, date.toString())
            }
        }

    val uiState: StateFlow<HomeUiState> = combine(
        selectedDate,
        profileFlow,
        mealsFlow,
        errorMessage
    ) { date, profile, meals, error ->
        buildHomeUiState(
            selectedDate = date,
            targets = profile?.dailyTargets ?: HomeUiState.DEFAULT_TARGETS,
            meals = meals,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    init {
        viewModelScope.launch {
            runCatching { foodRepository.ensureSeeded() }
        }
    }

    fun selectPreviousDay() {
        selectedDate.value = selectedDate.value.minusDays(1)
    }

    fun selectNextDay() {
        selectedDate.value = selectedDate.value.plusDays(1)
    }

    fun selectToday() {
        selectedDate.value = LocalDate.now(HomeUiState.IST_ZONE)
    }

    fun deleteMeal(mealId: String) {
        viewModelScope.launch {
            try {
                mealRepository.deleteMeal(mealId)
                errorMessage.value = null
            } catch (e: Exception) {
                errorMessage.value = e.message ?: "Failed to delete meal."
            }
        }
    }

    fun clearError() {
        errorMessage.value = null
    }

    companion object {
        fun buildHomeUiState(
            selectedDate: LocalDate,
            targets: NutritionTargets,
            meals: List<Meal>,
            errorMessage: String? = null,
            today: LocalDate = LocalDate.now(HomeUiState.IST_ZONE)
        ): HomeUiState {
            val grouped = MealSlot.entries.associateWith { slot ->
                meals.filter { it.mealSlot == slot }
            }

            val totals = MacroTotals(
                calories = meals.sumOf { it.totals.calories },
                proteinG = roundOneDecimal(meals.sumOf { it.totals.proteinG }),
                carbsG = roundOneDecimal(meals.sumOf { it.totals.carbsG }),
                fatG = roundOneDecimal(meals.sumOf { it.totals.fatG }),
                fiberG = roundOneDecimal(meals.sumOf { it.totals.fiberG })
            )

            val safeCalorieTarget = targets.calories.coerceAtLeast(1)
            val safeProteinTarget = targets.proteinG.coerceAtLeast(1)
            val safeCarbsTarget = targets.carbsG.coerceAtLeast(1)
            val safeFatTarget = targets.fatG.coerceAtLeast(1)
            val fiberTarget = HomeUiState.DEFAULT_FIBER_TARGET_G

            return HomeUiState(
                selectedDate = selectedDate,
                dateKey = selectedDate.toString(),
                isToday = selectedDate == today,
                targets = targets,
                fiberTargetG = fiberTarget,
                totals = totals,
                remainingCalories = targets.calories - totals.calories,
                calorieProgress = (totals.calories.toFloat() / safeCalorieTarget).coerceIn(0f, 1f),
                proteinProgress = (totals.proteinG.toFloat() / safeProteinTarget).coerceIn(0f, 1f),
                carbsProgress = (totals.carbsG.toFloat() / safeCarbsTarget).coerceIn(0f, 1f),
                fatProgress = (totals.fatG.toFloat() / safeFatTarget).coerceIn(0f, 1f),
                fiberProgress = (totals.fiberG.toFloat() / fiberTarget).coerceIn(0f, 1f),
                mealsBySlot = grouped,
                isLoading = false,
                errorMessage = errorMessage
            )
        }

        private fun roundOneDecimal(value: Double): Double = round(value * 10.0) / 10.0
    }
}

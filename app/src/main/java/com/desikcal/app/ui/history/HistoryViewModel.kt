package com.desikcal.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desikcal.app.data.remote.AuthDataSource
import com.desikcal.app.data.repository.MealRepository
import com.desikcal.app.data.repository.UserRepository
import com.desikcal.app.domain.model.MacroTotals
import com.desikcal.app.domain.model.Meal
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlin.math.round
import kotlin.math.roundToInt

enum class HistoryRange(val days: Int, val label: String) {
    SEVEN_DAYS(7, "7 Days"),
    THIRTY_DAYS(30, "30 Days")
}

data class DailyCaloriePoint(
    val dateKey: String,
    val label: String,
    val calories: Int,
    val macros: MacroTotals
)

data class HistoryUiState(
    val selectedRange: HistoryRange = HistoryRange.SEVEN_DAYS,
    val dailyPoints: List<DailyCaloriePoint> = emptyList(),
    val targetCalories: Int = 2000,
    val averageCalories: Int = 0,
    val averageProteinG: Double = 0.0,
    val averageCarbsG: Double = 0.0,
    val averageFatG: Double = 0.0,
    val averageFiberG: Double = 0.0,
    val daysLogged: Int = 0,
    val isLoading: Boolean = true
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val authDataSource: AuthDataSource,
    private val userRepository: UserRepository,
    private val mealRepository: MealRepository
) : ViewModel() {

    private val selectedRange = MutableStateFlow(HistoryRange.SEVEN_DAYS)

    private val profileFlow = authDataSource.observeAuthState()
        .flatMapLatest { uid ->
            if (uid == null) flowOf(null) else userRepository.observeProfile(uid)
        }

    private val mealsInRangeFlow = combine(
        authDataSource.observeAuthState(),
        selectedRange
    ) { uid, range -> uid to range }
        .flatMapLatest { (uid, range) ->
            if (uid == null) {
                flowOf(emptyList())
            } else {
                val end = LocalDate.now(IST_ZONE)
                val start = end.minusDays((range.days - 1).toLong())
                mealRepository.observeMealsInRange(uid, start.toString(), end.toString())
            }
        }

    val uiState: StateFlow<HistoryUiState> = combine(
        selectedRange,
        profileFlow,
        mealsInRangeFlow
    ) { range, profile, meals ->
        buildHistoryUiState(
            range = range,
            targetCalories = profile?.dailyTargets?.calories ?: 2000,
            meals = meals
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HistoryUiState()
    )

    fun selectRange(range: HistoryRange) {
        selectedRange.value = range
    }

    companion object {
        private val IST_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")
        private val SHORT_DAY_FORMAT = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)
        private val SHORT_DATE_FORMAT = DateTimeFormatter.ofPattern("d/M", Locale.ENGLISH)

        fun buildHistoryUiState(
            range: HistoryRange,
            targetCalories: Int,
            meals: List<Meal>,
            today: LocalDate = LocalDate.now(IST_ZONE)
        ): HistoryUiState {
            val mealsByDate = meals.groupBy { it.dateKey }
            val start = today.minusDays((range.days - 1).toLong())
            val formatter = if (range == HistoryRange.SEVEN_DAYS) SHORT_DAY_FORMAT else SHORT_DATE_FORMAT

            val points = (0 until range.days).map { offset ->
                val date = start.plusDays(offset.toLong())
                val key = date.toString()
                val dayMeals = mealsByDate[key].orEmpty()
                val dayMacros = MacroTotals(
                    calories = dayMeals.sumOf { it.totals.calories },
                    proteinG = roundOneDecimal(dayMeals.sumOf { it.totals.proteinG }),
                    carbsG = roundOneDecimal(dayMeals.sumOf { it.totals.carbsG }),
                    fatG = roundOneDecimal(dayMeals.sumOf { it.totals.fatG }),
                    fiberG = roundOneDecimal(dayMeals.sumOf { it.totals.fiberG })
                )
                DailyCaloriePoint(
                    dateKey = key,
                    label = date.format(formatter),
                    calories = dayMacros.calories,
                    macros = dayMacros
                )
            }

            val loggedPoints = points.filter { it.calories > 0 }
            val loggedCount = loggedPoints.size

            return HistoryUiState(
                selectedRange = range,
                dailyPoints = points,
                targetCalories = targetCalories,
                averageCalories = if (loggedCount > 0) {
                    (loggedPoints.sumOf { it.calories }.toDouble() / loggedCount).roundToInt()
                } else 0,
                averageProteinG = if (loggedCount > 0) {
                    roundOneDecimal(loggedPoints.sumOf { it.macros.proteinG } / loggedCount)
                } else 0.0,
                averageCarbsG = if (loggedCount > 0) {
                    roundOneDecimal(loggedPoints.sumOf { it.macros.carbsG } / loggedCount)
                } else 0.0,
                averageFatG = if (loggedCount > 0) {
                    roundOneDecimal(loggedPoints.sumOf { it.macros.fatG } / loggedCount)
                } else 0.0,
                averageFiberG = if (loggedCount > 0) {
                    roundOneDecimal(loggedPoints.sumOf { it.macros.fiberG } / loggedCount)
                } else 0.0,
                daysLogged = loggedCount,
                isLoading = false
            )
        }

        private fun roundOneDecimal(value: Double): Double = round(value * 10.0) / 10.0
    }
}

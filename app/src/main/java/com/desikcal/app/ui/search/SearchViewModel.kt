package com.desikcal.app.ui.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desikcal.app.data.remote.AuthDataSource
import com.desikcal.app.data.repository.FoodRepository
import com.desikcal.app.data.repository.MealRepository
import com.desikcal.app.data.repository.UserRepository
import com.desikcal.app.domain.model.DietaryPref
import com.desikcal.app.domain.model.FoodItem
import com.desikcal.app.domain.model.IndianUnit
import com.desikcal.app.domain.model.Meal
import com.desikcal.app.domain.model.MealSlot
import com.desikcal.app.domain.model.NutritionSource
import com.desikcal.app.domain.usecase.ScalePortionUseCase
import com.desikcal.app.ui.home.HomeUiState
import com.desikcal.app.ui.review.ReviewDraftHolder
import com.desikcal.app.ui.review.ReviewViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import kotlin.math.round

data class PortionSelection(
    val food: FoodItem,
    val unit: IndianUnit,
    val quantity: Double,
    val addedOilGheeTbsp: Double = 0.0
)

sealed interface SearchEvent {
    data object NavigateBackToReview : SearchEvent
    data object NavigateHome : SearchEvent
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val authDataSource: AuthDataSource,
    private val userRepository: UserRepository,
    private val foodRepository: FoodRepository,
    private val scalePortionUseCase: ScalePortionUseCase,
    private val mealRepository: MealRepository,
    private val reviewDraftHolder: ReviewDraftHolder
) : ViewModel() {

    val mealSlot: MealSlot = MealSlot.fromWireName(
        savedStateHandle.get<String>("mealSlot") ?: MealSlot.SNACK.wireName
    )

    val isAddingToDraft: Boolean
        get() = reviewDraftHolder.getDraft() != null

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _selection = MutableStateFlow<PortionSelection?>(null)
    val selection: StateFlow<PortionSelection?> = _selection.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _events = Channel<SearchEvent>(Channel.BUFFERED)
    val events: Flow<SearchEvent> = _events.receiveAsFlow()

    private val dietaryPrefFlow: Flow<DietaryPref?> = authDataSource.observeAuthState()
        .flatMapLatest { uid ->
            if (uid == null) flowOf(null) else userRepository.observeProfile(uid)
        }
        .map { profile -> profile?.dietaryPref }

    val results: StateFlow<List<FoodItem>> = combine(
        _query.debounce(200).distinctUntilChanged(),
        dietaryPrefFlow
    ) { searchQuery, dietaryPref ->
        searchQuery to dietaryPref
    }
        .flatMapLatest { (searchQuery, dietaryPref) ->
            foodRepository.searchFoods(searchQuery, dietaryPref)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    init {
        viewModelScope.launch {
            runCatching { foodRepository.ensureSeeded() }
        }
    }

    fun onQueryChange(newQuery: String) {
        _query.value = newQuery
    }

    fun selectFood(food: FoodItem) {
        _selection.value = PortionSelection(
            food = food,
            unit = food.defaultUnit,
            quantity = ReviewViewModel.defaultQuantityFor(food.defaultUnit),
            addedOilGheeTbsp = 0.0
        )
    }

    fun dismissSelection() {
        _selection.value = null
    }

    fun updateSelectionUnit(unit: IndianUnit) {
        _selection.update { current ->
            current?.copy(
                unit = unit,
                quantity = ReviewViewModel.defaultQuantityFor(unit)
            )
        }
    }

    fun stepSelectionQuantity(direction: Int) {
        _selection.update { current ->
            if (current == null) return@update null
            val step = ReviewViewModel.stepSizeFor(current.unit)
            val newQty = roundOneDecimal((current.quantity + direction * step).coerceAtLeast(step))
            current.copy(quantity = newQty)
        }
    }

    fun stepSelectionOilGhee(deltaTbsp: Double) {
        _selection.update { current ->
            if (current == null) return@update null
            val newOil = roundOneDecimal((current.addedOilGheeTbsp + deltaTbsp).coerceAtLeast(0.0))
            current.copy(addedOilGheeTbsp = newOil)
        }
    }

    fun previewSelectedItem(current: PortionSelection) =
        scalePortionUseCase(
            food = current.food,
            unit = current.unit,
            quantity = current.quantity,
            addedOilGheeTbsp = current.addedOilGheeTbsp
        ).copy(
            source = if (current.food.foodId.startsWith(CUSTOM_FOOD_PREFIX)) {
                NutritionSource.USER_CUSTOM
            } else {
                NutritionSource.IFCT_VERIFIED
            }
        )

    fun confirmSelection() {
        val current = _selection.value ?: return
        if (_isSaving.value) return

        val mealItem = previewSelectedItem(current)

        if (reviewDraftHolder.getDraft() != null) {
            reviewDraftHolder.addItem(mealItem)
            _selection.value = null
            viewModelScope.launch {
                _events.send(SearchEvent.NavigateBackToReview)
            }
            return
        }

        viewModelScope.launch {
            _isSaving.value = true
            _errorMessage.value = null
            val now = System.currentTimeMillis()
            val meal = Meal(
                mealId = UUID.randomUUID().toString(),
                dateKey = LocalDate.now(HomeUiState.IST_ZONE).toString(),
                mealSlot = mealSlot,
                loggedAt = now,
                items = listOf(mealItem),
                updatedAt = now
            )

            try {
                mealRepository.saveMeal(meal)
                _selection.value = null
                _isSaving.value = false
                _events.send(SearchEvent.NavigateHome)
            } catch (e: Exception) {
                _isSaving.value = false
                _errorMessage.value = e.message ?: "Failed to save meal."
            }
        }
    }

    fun addCustomFood(
        name: String,
        category: String,
        dietaryType: DietaryPref,
        caloriesPer100g: Double,
        proteinPer100g: Double,
        carbsPer100g: Double,
        fatPer100g: Double,
        fiberPer100g: Double,
        defaultUnit: IndianUnit,
        defaultUnitGrams: Double
    ) {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            _errorMessage.value = "Please enter a food name."
            return
        }

        val customFood = FoodItem(
            foodId = "$CUSTOM_FOOD_PREFIX${UUID.randomUUID()}",
            name = trimmedName,
            aliases = listOf(trimmedName.lowercase()),
            category = category.trim().ifEmpty { "Custom" },
            dietaryType = dietaryType,
            caloriesPer100g = caloriesPer100g.coerceAtLeast(0.0),
            proteinPer100g = proteinPer100g.coerceAtLeast(0.0),
            carbsPer100g = carbsPer100g.coerceAtLeast(0.0),
            fatPer100g = fatPer100g.coerceAtLeast(0.0),
            fiberPer100g = fiberPer100g.coerceAtLeast(0.0),
            defaultUnit = defaultUnit,
            defaultUnitGrams = defaultUnitGrams.coerceAtLeast(1.0),
            includesOilOrTadka = false
        )

        viewModelScope.launch {
            try {
                foodRepository.addCustomFood(customFood)
                selectFood(customFood)
            } catch (e: Exception) {
                _errorMessage.value = e.message ?: "Could not save custom food."
            }
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    private fun roundOneDecimal(value: Double): Double = round(value * 10.0) / 10.0

    companion object {
        const val CUSTOM_FOOD_PREFIX = "custom_"
    }
}

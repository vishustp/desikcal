package com.desikcal.app.ui.review

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desikcal.app.data.repository.FoodRepository
import com.desikcal.app.data.repository.MealRepository
import com.desikcal.app.domain.model.IndianUnit
import com.desikcal.app.domain.model.MacroTotals
import com.desikcal.app.domain.model.Meal
import com.desikcal.app.domain.model.MealItem
import com.desikcal.app.domain.model.MealSlot
import com.desikcal.app.domain.usecase.ScalePortionUseCase
import com.desikcal.app.ui.home.HomeUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject
import kotlin.math.round
import kotlin.math.roundToInt

data class ReviewUiState(
    val mealId: String = "",
    val mealSlot: MealSlot = MealSlot.SNACK,
    val dateKey: String = LocalDate.now(HomeUiState.IST_ZONE).toString(),
    val photoLocalPath: String? = null,
    val photoStoragePath: String? = null,
    val items: List<MealItem> = emptyList(),
    val totals: MacroTotals = MacroTotals(),
    val isSaving: Boolean = false,
    val errorMessage: String? = null
)

sealed interface ReviewEvent {
    data object NavigateHome : ReviewEvent
}

@HiltViewModel
class ReviewViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val reviewDraftHolder: ReviewDraftHolder,
    private val mealRepository: MealRepository,
    private val foodRepository: FoodRepository,
    private val scalePortionUseCase: ScalePortionUseCase
) : ViewModel() {

    private val argMealId: String = savedStateHandle.get<String>("mealId").orEmpty()
    private val argMealSlot: MealSlot = MealSlot.fromWireName(
        savedStateHandle.get<String>("mealSlot") ?: MealSlot.SNACK.wireName
    )

    private val _uiState = MutableStateFlow(
        ReviewUiState(
            mealId = argMealId,
            mealSlot = argMealSlot
        )
    )
    val uiState: StateFlow<ReviewUiState> = _uiState.asStateFlow()

    private val _events = Channel<ReviewEvent>(Channel.BUFFERED)
    val events: Flow<ReviewEvent> = _events.receiveAsFlow()

    init {
        viewModelScope.launch {
            reviewDraftHolder.draftFlow.collect { draft ->
                if (draft != null) {
                    _uiState.update { current ->
                        current.copy(
                            mealId = draft.mealId,
                            mealSlot = draft.mealSlot,
                            dateKey = draft.dateKey,
                            photoLocalPath = draft.photoLocalPath,
                            photoStoragePath = draft.photoStoragePath,
                            items = draft.items,
                            totals = computeTotals(draft.items)
                        )
                    }
                }
            }
        }
    }

    fun stepQuantity(itemId: String, direction: Int) {
        val item = _uiState.value.items.firstOrNull { it.itemId == itemId } ?: return
        val step = stepSizeFor(item.unit)
        val newQuantity = roundOneDecimal((item.quantity + direction * step).coerceAtLeast(step))
        if (newQuantity == item.quantity) return

        viewModelScope.launch {
            val updated = recalculateItem(
                item = item,
                newUnit = item.unit,
                newQuantity = newQuantity,
                newAddedOilGheeTbsp = item.addedOilGheeTbsp
            )
            replaceItem(updated)
        }
    }

    fun updateUnit(itemId: String, newUnit: IndianUnit) {
        val item = _uiState.value.items.firstOrNull { it.itemId == itemId } ?: return
        if (item.unit == newUnit) return

        viewModelScope.launch {
            val defaultQuantity = defaultQuantityFor(newUnit)
            val updated = recalculateItem(
                item = item,
                newUnit = newUnit,
                newQuantity = defaultQuantity,
                newAddedOilGheeTbsp = item.addedOilGheeTbsp
            )
            replaceItem(updated)
        }
    }

    fun stepAddedOilGhee(itemId: String, deltaTbsp: Double) {
        val item = _uiState.value.items.firstOrNull { it.itemId == itemId } ?: return
        val newOilTbsp = roundOneDecimal((item.addedOilGheeTbsp + deltaTbsp).coerceAtLeast(0.0))
        if (newOilTbsp == item.addedOilGheeTbsp) return

        viewModelScope.launch {
            val updated = recalculateItem(
                item = item,
                newUnit = item.unit,
                newQuantity = item.quantity,
                newAddedOilGheeTbsp = newOilTbsp
            )
            replaceItem(updated)
        }
    }

    fun removeItem(itemId: String) {
        val updatedItems = _uiState.value.items.filterNot { it.itemId == itemId }
        applyItems(updatedItems)
    }

    fun discardDraft() {
        reviewDraftHolder.clear()
    }

    fun saveMeal() {
        val state = _uiState.value
        if (state.items.isEmpty() || state.isSaving) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val now = System.currentTimeMillis()
            val meal = Meal(
                mealId = state.mealId.ifBlank { java.util.UUID.randomUUID().toString() },
                dateKey = state.dateKey,
                mealSlot = state.mealSlot,
                loggedAt = now,
                photoLocalPath = state.photoLocalPath,
                photoStoragePath = state.photoStoragePath,
                items = state.items,
                updatedAt = now
            )

            try {
                mealRepository.saveMeal(meal)
                reviewDraftHolder.clear()
                _uiState.update { it.copy(isSaving = false) }
                _events.send(ReviewEvent.NavigateHome)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = e.message ?: "Could not save meal. Please try again."
                    )
                }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private suspend fun recalculateItem(
        item: MealItem,
        newUnit: IndianUnit,
        newQuantity: Double,
        newAddedOilGheeTbsp: Double
    ): MealItem {
        val food = item.foodId?.let { runCatching { foodRepository.getFoodById(it) }.getOrNull() }
        if (food != null) {
            return scalePortionUseCase(
                food = food,
                unit = newUnit,
                quantity = newQuantity,
                addedOilGheeTbsp = newAddedOilGheeTbsp,
                itemId = item.itemId
            ).copy(
                source = item.source,
                confidence = item.confidence
            )
        }

        val oldGrams = item.grams.coerceAtLeast(0.0)
        val gramsPerUnit = if (newUnit == item.unit && item.quantity > 0.0 && oldGrams > 0.0) {
            oldGrams / item.quantity
        } else {
            newUnit.defaultGrams
        }
        val newGrams = newQuantity * gramsPerUnit
        val ratio = if (oldGrams > 0.0) newGrams / oldGrams else 1.0

        val baseCalories = (item.calories - item.addedOilGheeTbsp * ScalePortionUseCase.OIL_KCAL_PER_TBSP)
            .coerceAtLeast(0.0)
        val baseFatG = (item.fatG - item.addedOilGheeTbsp * ScalePortionUseCase.OIL_FAT_G_PER_TBSP)
            .coerceAtLeast(0.0)

        val newCalories = baseCalories * ratio + newAddedOilGheeTbsp * ScalePortionUseCase.OIL_KCAL_PER_TBSP
        val newProteinG = item.proteinG * ratio
        val newCarbsG = item.carbsG * ratio
        val newFatG = baseFatG * ratio + newAddedOilGheeTbsp * ScalePortionUseCase.OIL_FAT_G_PER_TBSP
        val newFiberG = item.fiberG * ratio

        return item.copy(
            unit = newUnit,
            quantity = newQuantity,
            grams = roundOneDecimal(newGrams),
            addedOilGheeTbsp = newAddedOilGheeTbsp,
            calories = newCalories.roundToInt(),
            proteinG = roundOneDecimal(newProteinG),
            carbsG = roundOneDecimal(newCarbsG),
            fatG = roundOneDecimal(newFatG),
            fiberG = roundOneDecimal(newFiberG)
        )
    }

    private fun replaceItem(updatedItem: MealItem) {
        val updatedItems = _uiState.value.items.map { existing ->
            if (existing.itemId == updatedItem.itemId) updatedItem else existing
        }
        applyItems(updatedItems)
    }

    private fun applyItems(updatedItems: List<MealItem>) {
        if (reviewDraftHolder.getDraft() != null) {
            reviewDraftHolder.updateItems(updatedItems)
        }
        _uiState.update { current ->
            current.copy(
                items = updatedItems,
                totals = computeTotals(updatedItems)
            )
        }
    }

    companion object {
        fun stepSizeFor(unit: IndianUnit): Double = when (unit) {
            IndianUnit.KATORI,
            IndianUnit.BOWL,
            IndianUnit.PLATE,
            IndianUnit.CUP,
            IndianUnit.TBSP -> 0.5
            IndianUnit.ROTI,
            IndianUnit.PIECE -> 1.0
            IndianUnit.GRAM -> 10.0
        }

        fun defaultQuantityFor(unit: IndianUnit): Double = when (unit) {
            IndianUnit.GRAM -> 100.0
            else -> 1.0
        }

        fun computeTotals(items: List<MealItem>): MacroTotals = MacroTotals(
            calories = items.sumOf { it.calories },
            proteinG = roundOneDecimal(items.sumOf { it.proteinG }),
            carbsG = roundOneDecimal(items.sumOf { it.carbsG }),
            fatG = roundOneDecimal(items.sumOf { it.fatG }),
            fiberG = roundOneDecimal(items.sumOf { it.fiberG })
        )

        private fun roundOneDecimal(value: Double): Double = round(value * 10.0) / 10.0
    }
}

package com.desikcal.app.ui.review

import com.desikcal.app.domain.model.MealItem
import com.desikcal.app.domain.model.MealSlot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

data class MealDraft(
    val mealId: String,
    val mealSlot: MealSlot,
    val dateKey: String,
    val photoLocalPath: String? = null,
    val photoStoragePath: String? = null,
    val items: List<MealItem>,
    val loggedAt: Long = System.currentTimeMillis()
)

@Singleton
class ReviewDraftHolder @Inject constructor() {

    private val _draftFlow = MutableStateFlow<MealDraft?>(null)
    val draftFlow: StateFlow<MealDraft?> = _draftFlow.asStateFlow()

    fun setDraft(draft: MealDraft) {
        _draftFlow.value = draft
    }

    fun getDraft(): MealDraft? = _draftFlow.value

    fun updateItems(items: List<MealItem>) {
        _draftFlow.update { current ->
            current?.copy(items = items)
        }
    }

    fun addItem(item: MealItem) {
        _draftFlow.update { current ->
            current?.copy(items = current.items + item)
        }
    }

    fun clear() {
        _draftFlow.value = null
    }
}

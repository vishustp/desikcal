package com.desikcal.app.data.remote

import com.desikcal.app.core.util.AppError
import com.desikcal.app.domain.model.DietaryPref
import com.desikcal.app.domain.model.IndianUnit
import com.desikcal.app.domain.model.MacroTotals
import com.desikcal.app.domain.model.MealItem
import com.desikcal.app.domain.model.MealSlot
import com.desikcal.app.domain.model.NutritionSource
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class AnalyzeMealResult(
    val mealId: String,
    val isNonFood: Boolean,
    val items: List<MealItem>,
    val totals: MacroTotals,
    val quotaUsed: Int,
    val quotaLimit: Int
)

@Singleton
class AnalyzeMealApi @Inject constructor(
    private val functions: FirebaseFunctions
) {

    suspend fun analyze(
        mealId: String,
        storagePath: String,
        mealSlot: MealSlot,
        dietaryPref: DietaryPref
    ): Result<AnalyzeMealResult> {
        val payload = hashMapOf(
            "mealId" to mealId,
            "storagePath" to storagePath,
            "mealSlot" to mealSlot.wireName,
            "dietaryPref" to dietaryPref.wireName
        )

        return try {
            val response = functions
                .getHttpsCallable(ANALYZE_MEAL_FUNCTION)
                .call(payload)
                .await()

            @Suppress("UNCHECKED_CAST")
            val data = response.data as? Map<String, Any?>
                ?: return Result.failure(
                    AppError.ServerError("Invalid response from meal analyzer.")
                )

            val parsed = parseAnalyzeMealResponse(fallbackMealId = mealId, data = data)
            if (parsed.isNonFood) {
                Result.failure(AppError.NonFoodPhoto)
            } else {
                Result.success(parsed)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFunctionsException) {
            Result.failure(mapFunctionsException(e))
        } catch (e: IOException) {
            Result.failure(AppError.Offline)
        } catch (e: Exception) {
            Result.failure(AppError.Unknown(e.message ?: "Meal analysis failed.", e))
        }
    }

    suspend fun deleteUserAccount(): Result<Unit> = try {
        functions
            .getHttpsCallable(DELETE_ACCOUNT_FUNCTION)
            .call()
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseFunctionsException) {
        Result.failure(mapFunctionsException(e))
    } catch (e: IOException) {
        Result.failure(AppError.Offline)
    } catch (e: Exception) {
        Result.failure(AppError.Unknown(e.message ?: "Account deletion failed.", e))
    }

    internal fun mapFunctionsException(e: FirebaseFunctionsException): AppError =
        when (e.code) {
            FirebaseFunctionsException.Code.UNAUTHENTICATED -> AppError.Unauthenticated
            FirebaseFunctionsException.Code.RESOURCE_EXHAUSTED ->
                AppError.QuotaExceeded(
                    e.message ?: "Daily AI scan limit reached. Try again tomorrow or log manually."
                )
            FirebaseFunctionsException.Code.UNAVAILABLE,
            FirebaseFunctionsException.Code.DEADLINE_EXCEEDED -> AppError.Offline
            FirebaseFunctionsException.Code.PERMISSION_DENIED ->
                AppError.ServerError(e.message ?: "Permission denied.", e)
            FirebaseFunctionsException.Code.INVALID_ARGUMENT,
            FirebaseFunctionsException.Code.NOT_FOUND,
            FirebaseFunctionsException.Code.FAILED_PRECONDITION,
            FirebaseFunctionsException.Code.ABORTED,
            FirebaseFunctionsException.Code.INTERNAL ->
                AppError.ServerError(
                    e.message ?: "Could not analyze photo right now. Please retry.",
                    e
                )
            else -> AppError.Unknown(e.message ?: "An unexpected error occurred.", e)
        }

    private fun parseAnalyzeMealResponse(
        fallbackMealId: String,
        data: Map<String, Any?>
    ): AnalyzeMealResult {
        val mealId = data["mealId"] as? String ?: fallbackMealId
        val isNonFood = data["isNonFood"] as? Boolean ?: false

        @Suppress("UNCHECKED_CAST")
        val rawItems = data["items"] as? List<Map<String, Any?>> ?: emptyList()
        val items = rawItems.map { item ->
            MealItem(
                itemId = item["itemId"] as? String ?: UUID.randomUUID().toString(),
                foodId = item["foodId"] as? String,
                name = item["name"] as? String ?: "Unknown dish",
                unit = IndianUnit.fromWireName(item["unit"] as? String ?: "g"),
                quantity = (item["quantity"] as? Number)?.toDouble() ?: 1.0,
                grams = (item["grams"] as? Number)?.toDouble() ?: 0.0,
                addedOilGheeTbsp = (item["addedOilGheeTbsp"] as? Number)?.toDouble() ?: 0.0,
                calories = (item["calories"] as? Number)?.toInt() ?: 0,
                proteinG = (item["proteinG"] as? Number)?.toDouble() ?: 0.0,
                carbsG = (item["carbsG"] as? Number)?.toDouble() ?: 0.0,
                fatG = (item["fatG"] as? Number)?.toDouble() ?: 0.0,
                fiberG = (item["fiberG"] as? Number)?.toDouble() ?: 0.0,
                source = NutritionSource.fromWireName(
                    item["source"] as? String ?: NutritionSource.AI_ESTIMATED.wireName
                ),
                confidence = (item["confidence"] as? Number)?.toDouble() ?: 0.7,
                includesOilOrTadka = item["includesOilOrTadka"] as? Boolean ?: false
            )
        }

        @Suppress("UNCHECKED_CAST")
        val rawTotals = data["totals"] as? Map<String, Any?>
        val totals = if (rawTotals != null) {
            MacroTotals(
                calories = (rawTotals["calories"] as? Number)?.toInt() ?: 0,
                proteinG = (rawTotals["proteinG"] as? Number)?.toDouble() ?: 0.0,
                carbsG = (rawTotals["carbsG"] as? Number)?.toDouble() ?: 0.0,
                fatG = (rawTotals["fatG"] as? Number)?.toDouble() ?: 0.0,
                fiberG = (rawTotals["fiberG"] as? Number)?.toDouble() ?: 0.0
            )
        } else {
            MacroTotals(
                calories = items.sumOf { it.calories },
                proteinG = items.sumOf { it.proteinG },
                carbsG = items.sumOf { it.carbsG },
                fatG = items.sumOf { it.fatG },
                fiberG = items.sumOf { it.fiberG }
            )
        }

        return AnalyzeMealResult(
            mealId = mealId,
            isNonFood = isNonFood,
            items = items,
            totals = totals,
            quotaUsed = (data["quotaUsed"] as? Number)?.toInt() ?: 0,
            quotaLimit = (data["quotaLimit"] as? Number)?.toInt() ?: 0
        )
    }

    companion object {
        const val ANALYZE_MEAL_FUNCTION = "analyzeMealPhoto"
        const val DELETE_ACCOUNT_FUNCTION = "deleteUserAccount"
    }
}

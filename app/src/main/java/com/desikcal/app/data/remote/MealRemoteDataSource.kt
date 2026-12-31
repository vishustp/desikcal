package com.desikcal.app.data.remote

import com.desikcal.app.domain.model.IndianUnit
import com.desikcal.app.domain.model.Meal
import com.desikcal.app.domain.model.MealItem
import com.desikcal.app.domain.model.MealSlot
import com.desikcal.app.domain.model.NutritionSource
import com.desikcal.app.domain.model.SyncStatus
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MealRemoteDataSource @Inject constructor(
    private val firestore: FirebaseFirestore
) {

    private fun mealsCollection(uid: String) =
        firestore.collection(USERS_COLLECTION)
            .document(uid)
            .collection(MEALS_COLLECTION)

    suspend fun getMealUpdatedAt(uid: String, mealId: String): Long? {
        val snapshot = mealsCollection(uid).document(mealId).get().await()
        return if (snapshot.exists()) snapshot.getLong("updatedAt") else null
    }

    suspend fun upsertMeal(uid: String, meal: Meal) {
        val itemsList = meal.items.map { item ->
            hashMapOf(
                "itemId" to item.itemId,
                "foodId" to item.foodId,
                "name" to item.name,
                "unit" to item.unit.wireName,
                "quantity" to item.quantity,
                "grams" to item.grams,
                "addedOilGheeTbsp" to item.addedOilGheeTbsp,
                "calories" to item.calories,
                "proteinG" to item.proteinG,
                "carbsG" to item.carbsG,
                "fatG" to item.fatG,
                "fiberG" to item.fiberG,
                "source" to item.source.wireName,
                "confidence" to item.confidence,
                "includesOilOrTadka" to item.includesOilOrTadka
            )
        }

        val totals = meal.totals
        val payload = hashMapOf(
            "mealId" to meal.mealId,
            "dateKey" to meal.dateKey,
            "mealSlot" to meal.mealSlot.wireName,
            "loggedAt" to meal.loggedAt,
            "photoStoragePath" to meal.photoStoragePath,
            "updatedAt" to meal.updatedAt,
            "items" to itemsList,
            "totals" to hashMapOf(
                "calories" to totals.calories,
                "proteinG" to totals.proteinG,
                "carbsG" to totals.carbsG,
                "fatG" to totals.fatG,
                "fiberG" to totals.fiberG
            )
        )

        mealsCollection(uid)
            .document(meal.mealId)
            .set(payload, SetOptions.merge())
            .await()
    }

    suspend fun deleteMeal(uid: String, mealId: String) {
        mealsCollection(uid)
            .document(mealId)
            .delete()
            .await()
    }

    suspend fun fetchMealsSince(uid: String, startDateKey: String): List<Meal> {
        val snapshot = mealsCollection(uid)
            .whereGreaterThanOrEqualTo("dateKey", startDateKey)
            .get()
            .await()

        return snapshot.documents.mapNotNull { doc ->
            val mealId = doc.getString("mealId") ?: doc.id
            val dateKey = doc.getString("dateKey") ?: return@mapNotNull null
            val mealSlot = MealSlot.fromWireName(doc.getString("mealSlot") ?: "snack")
            val loggedAt = doc.getLong("loggedAt") ?: 0L
            val updatedAt = doc.getLong("updatedAt") ?: loggedAt
            val photoStoragePath = doc.getString("photoStoragePath")

            @Suppress("UNCHECKED_CAST")
            val rawItems = doc.get("items") as? List<Map<String, Any?>> ?: emptyList()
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
                    confidence = (item["confidence"] as? Number)?.toDouble() ?: 1.0,
                    includesOilOrTadka = item["includesOilOrTadka"] as? Boolean ?: false
                )
            }

            Meal(
                mealId = mealId,
                dateKey = dateKey,
                mealSlot = mealSlot,
                loggedAt = loggedAt,
                photoLocalPath = null,
                photoStoragePath = photoStoragePath,
                items = items,
                syncStatus = SyncStatus.SYNCED,
                updatedAt = updatedAt
            )
        }
    }

    companion object {
        const val USERS_COLLECTION = "users"
        const val MEALS_COLLECTION = "meals"
    }
}

package com.desikcal.app.domain.model

enum class IndianUnit(
    val wireName: String,
    val label: String,
    val defaultGrams: Double
) {
    KATORI("katori", "katori", 150.0),
    BOWL("bowl", "bowl", 250.0),
    PLATE("plate", "plate", 300.0),
    ROTI("roti", "roti", 35.0),
    PIECE("piece", "piece", 50.0),
    CUP("cup", "cup", 200.0),
    TBSP("tbsp", "tbsp", 15.0),
    GRAM("g", "g", 1.0);

    companion object {
        fun fromWireName(value: String): IndianUnit =
            entries.firstOrNull { it.wireName == value } ?: GRAM
    }
}

enum class DietaryPref(val wireName: String, val label: String) {
    VEG("veg", "Vegetarian"),
    EGGETARIAN("eggetarian", "Eggetarian"),
    NON_VEG("non_veg", "Non-Vegetarian"),
    VEGAN("vegan", "Vegan"),
    JAIN("jain", "Jain");

    companion object {
        fun fromWireName(value: String): DietaryPref =
            entries.firstOrNull { it.wireName == value } ?: VEG
    }
}

enum class MealSlot(val wireName: String, val label: String) {
    BREAKFAST("breakfast", "Breakfast"),
    LUNCH("lunch", "Lunch"),
    DINNER("dinner", "Dinner"),
    SNACK("snack", "Snack");

    companion object {
        fun fromWireName(value: String): MealSlot =
            entries.firstOrNull { it.wireName == value } ?: SNACK
    }
}

enum class Sex {
    MALE,
    FEMALE
}

enum class ActivityLevel(val multiplier: Double, val label: String) {
    SEDENTARY(1.2, "Sedentary"),
    LIGHT(1.375, "Lightly Active"),
    MODERATE(1.55, "Moderately Active"),
    ACTIVE(1.725, "Active"),
    VERY_ACTIVE(1.9, "Very Active")
}

enum class GoalType(val calorieDelta: Int, val label: String) {
    LOSE(-400, "Lose Weight"),
    MAINTAIN(0, "Maintain Weight"),
    GAIN(300, "Gain Weight")
}

enum class NutritionSource(val wireName: String) {
    IFCT_VERIFIED("ifct_verified"),
    AI_ESTIMATED("ai_estimated"),
    USER_CUSTOM("user_custom");

    companion object {
        fun fromWireName(value: String): NutritionSource =
            entries.firstOrNull { it.wireName == value } ?: AI_ESTIMATED
    }
}

enum class SyncStatus {
    PENDING,
    SYNCED,
    DELETED
}

data class MacroTotals(
    val calories: Int = 0,
    val proteinG: Double = 0.0,
    val carbsG: Double = 0.0,
    val fatG: Double = 0.0,
    val fiberG: Double = 0.0
)

data class NutritionTargets(
    val calories: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int
)

data class UserProfile(
    val uid: String,
    val displayName: String,
    val age: Int,
    val sex: Sex,
    val heightCm: Double,
    val weightKg: Double,
    val activityLevel: ActivityLevel,
    val goalType: GoalType,
    val dietaryPref: DietaryPref,
    val dailyTargets: NutritionTargets,
    val updatedAt: Long
)

data class FoodItem(
    val foodId: String,
    val name: String,
    val aliases: List<String> = emptyList(),
    val category: String,
    val dietaryType: DietaryPref,
    val caloriesPer100g: Double,
    val proteinPer100g: Double,
    val carbsPer100g: Double,
    val fatPer100g: Double,
    val fiberPer100g: Double,
    val defaultUnit: IndianUnit,
    val defaultUnitGrams: Double,
    val includesOilOrTadka: Boolean
)

data class MealItem(
    val itemId: String,
    val foodId: String?,
    val name: String,
    val unit: IndianUnit,
    val quantity: Double,
    val grams: Double,
    val addedOilGheeTbsp: Double = 0.0,
    val calories: Int,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val fiberG: Double,
    val source: NutritionSource,
    val confidence: Double = 1.0,
    val includesOilOrTadka: Boolean = false
)

data class Meal(
    val mealId: String,
    val dateKey: String,
    val mealSlot: MealSlot,
    val loggedAt: Long,
    val photoLocalPath: String? = null,
    val photoStoragePath: String? = null,
    val items: List<MealItem>,
    val syncStatus: SyncStatus = SyncStatus.PENDING,
    val updatedAt: Long
) {
    val totals: MacroTotals
        get() = MacroTotals(
            calories = items.sumOf { it.calories },
            proteinG = roundOneDecimal(items.sumOf { it.proteinG }),
            carbsG = roundOneDecimal(items.sumOf { it.carbsG }),
            fatG = roundOneDecimal(items.sumOf { it.fatG }),
            fiberG = roundOneDecimal(items.sumOf { it.fiberG })
        )

    private fun roundOneDecimal(value: Double): Double =
        kotlin.math.round(value * 10.0) / 10.0
}

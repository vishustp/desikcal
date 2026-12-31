package com.desikcal.app.domain.usecase

import com.desikcal.app.domain.model.ActivityLevel
import com.desikcal.app.domain.model.GoalType
import com.desikcal.app.domain.model.NutritionTargets
import com.desikcal.app.domain.model.Sex
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.roundToInt

class CalculateTdeeUseCase @Inject constructor() {

    operator fun invoke(
        age: Int,
        sex: Sex,
        heightCm: Double,
        weightKg: Double,
        activityLevel: ActivityLevel,
        goalType: GoalType
    ): NutritionTargets {
        require(age > 0) { "Age must be positive." }
        require(heightCm > 0.0) { "Height must be positive." }
        require(weightKg > 0.0) { "Weight must be positive." }

        val sexOffset = when (sex) {
            Sex.MALE -> 5.0
            Sex.FEMALE -> -161.0
        }

        val bmr = 10.0 * weightKg + 6.25 * heightCm - 5.0 * age + sexOffset
        val tdee = bmr * activityLevel.multiplier
        val targetCalories = max(MIN_CALORIES, (tdee + goalType.calorieDelta).roundToInt())

        val proteinG = ((targetCalories * PROTEIN_RATIO) / KCAL_PER_GRAM_PROTEIN).roundToInt()
        val carbsG = ((targetCalories * CARBS_RATIO) / KCAL_PER_GRAM_CARBS).roundToInt()
        val fatG = ((targetCalories * FAT_RATIO) / KCAL_PER_GRAM_FAT).roundToInt()

        return NutritionTargets(
            calories = targetCalories,
            proteinG = proteinG,
            carbsG = carbsG,
            fatG = fatG
        )
    }

    companion object {
        const val MIN_CALORIES = 1200
        private const val PROTEIN_RATIO = 0.25
        private const val CARBS_RATIO = 0.45
        private const val FAT_RATIO = 0.30
        private const val KCAL_PER_GRAM_PROTEIN = 4.0
        private const val KCAL_PER_GRAM_CARBS = 4.0
        private const val KCAL_PER_GRAM_FAT = 9.0
    }
}

package com.desikcal.app.domain

import com.desikcal.app.domain.model.ActivityLevel
import com.desikcal.app.domain.model.GoalType
import com.desikcal.app.domain.model.Sex
import com.desikcal.app.domain.usecase.CalculateTdeeUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CalculateTdeeUseCaseTest {

    private val useCase = CalculateTdeeUseCase()

    @Test
    fun maleMaintain_computesMifflinStJeorAndMacroSplit() {
        val result = useCase(
            age = 30,
            sex = Sex.MALE,
            heightCm = 175.0,
            weightKg = 75.0,
            activityLevel = ActivityLevel.MODERATE,
            goalType = GoalType.MAINTAIN
        )

        // BMR = 10*75 + 6.25*175 - 5*30 + 5 = 1698.75
        // TDEE = 1698.75 * 1.55 = 2633.0625 -> 2633
        assertEquals(2633, result.calories)
        assertEquals(165, result.proteinG)
        assertEquals(296, result.carbsG)
        assertEquals(88, result.fatG)

        val macroCalories = result.proteinG * 4 + result.carbsG * 4 + result.fatG * 9
        assertTrue(
            "Expected macro calories ($macroCalories) close to target (${result.calories})",
            abs(macroCalories - result.calories) <= 15
        )
    }

    @Test
    fun femaleMaintain_usesFemaleBmrOffset() {
        val result = useCase(
            age = 28,
            sex = Sex.FEMALE,
            heightCm = 160.0,
            weightKg = 58.0,
            activityLevel = ActivityLevel.LIGHT,
            goalType = GoalType.MAINTAIN
        )

        // BMR = 10*58 + 6.25*160 - 5*28 - 161 = 1279.0
        // TDEE = 1279.0 * 1.375 = 1758.625 -> 1759
        assertEquals(1759, result.calories)
    }

    @Test
    fun goalDeltas_applyLoseMaintainGainOffsets() {
        val maintain = useCase(
            age = 28,
            sex = Sex.FEMALE,
            heightCm = 160.0,
            weightKg = 58.0,
            activityLevel = ActivityLevel.LIGHT,
            goalType = GoalType.MAINTAIN
        )
        val lose = useCase(
            age = 28,
            sex = Sex.FEMALE,
            heightCm = 160.0,
            weightKg = 58.0,
            activityLevel = ActivityLevel.LIGHT,
            goalType = GoalType.LOSE
        )
        val gain = useCase(
            age = 28,
            sex = Sex.FEMALE,
            heightCm = 160.0,
            weightKg = 58.0,
            activityLevel = ActivityLevel.LIGHT,
            goalType = GoalType.GAIN
        )

        assertEquals(maintain.calories - 400, lose.calories)
        assertEquals(maintain.calories + 300, gain.calories)
    }

    @Test
    fun activityMultiplier_scalesCaloriesProperly() {
        val sedentary = useCase(
            age = 28,
            sex = Sex.FEMALE,
            heightCm = 160.0,
            weightKg = 58.0,
            activityLevel = ActivityLevel.SEDENTARY,
            goalType = GoalType.MAINTAIN
        )
        val veryActive = useCase(
            age = 28,
            sex = Sex.FEMALE,
            heightCm = 160.0,
            weightKg = 58.0,
            activityLevel = ActivityLevel.VERY_ACTIVE,
            goalType = GoalType.MAINTAIN
        )

        assertEquals(1535, sedentary.calories)
        assertEquals(2430, veryActive.calories)
    }

    @Test
    fun veryLowTdee_isFlooredAt1200Kcal() {
        val result = useCase(
            age = 55,
            sex = Sex.FEMALE,
            heightCm = 150.0,
            weightKg = 40.0,
            activityLevel = ActivityLevel.SEDENTARY,
            goalType = GoalType.LOSE
        )

        assertEquals(CalculateTdeeUseCase.MIN_CALORIES, result.calories)
        assertEquals(75, result.proteinG)
        assertEquals(135, result.carbsG)
        assertEquals(40, result.fatG)
    }
}

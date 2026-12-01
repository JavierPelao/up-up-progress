package com.upupprogress.app.data.model

import java.math.BigDecimal
import java.time.LocalDate

/** La identidad solo se usa para comprobar la respuesta; no se envía al servidor. */
data class ProfileGoalUpdate(
    val userId: String,
    val activityLevel: String,
    val goalType: String,
    val nutritionGoalMode: String,
    val targets: NutritionTargets,
    val weightKg: BigDecimal? = null,
    val measuredOn: LocalDate? = null,
) {
    init {
        require(userId.isNotBlank())
        require(activityLevel in setOf("light", "high", "very_high"))
        require(goalType in setOf("gain_muscle", "lose_weight", "maintain_weight"))
        require(nutritionGoalMode in setOf("manual", "automatic"))
        require(targets.caloriesKcal in 1..20_000)
        require(listOf(targets.proteinGrams, targets.carbsGrams, targets.fatGrams).all {
            it >= BigDecimal.ZERO && it <= BigDecimal("5000") && it.stripTrailingZeros().scale() <= 2
        })
        require((weightKg == null) == (measuredOn == null))
        require(weightKg == null || (weightKg > BigDecimal.ZERO &&
            weightKg <= BigDecimal("999.99") && weightKg.stripTrailingZeros().scale() <= 2))
    }

    fun matchesWeight(status: OnboardingStatus): Boolean = weightKg == null ||
        (status.weightKg?.compareTo(weightKg) == 0 && status.measuredOn == measuredOn)

    fun matchesGoal(status: OnboardingStatus): Boolean {
        val saved = status.targets ?: return false
        return status.nutritionGoalMode == nutritionGoalMode && status.activityLevel == activityLevel &&
            status.goalType == goalType && saved.caloriesKcal == targets.caloriesKcal &&
            saved.proteinGrams.compareTo(targets.proteinGrams) == 0 &&
            saved.carbsGrams.compareTo(targets.carbsGrams) == 0 &&
            saved.fatGrams.compareTo(targets.fatGrams) == 0
    }

    fun matches(status: OnboardingStatus): Boolean =
        status.userId == userId && status.isComplete && matchesWeight(status) && matchesGoal(status)
}

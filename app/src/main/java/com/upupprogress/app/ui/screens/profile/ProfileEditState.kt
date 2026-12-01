package com.upupprogress.app.ui.screens.profile

import com.upupprogress.app.data.model.NutritionTargets
import com.upupprogress.app.data.model.OnboardingStatus
import com.upupprogress.app.data.model.ProfileGoalUpdate
import com.upupprogress.app.ui.screens.onboarding.*
import com.upupprogress.app.ui.screens.registration.toForm
import java.time.LocalDate

enum class ProfileEditSection(val title: String) {
    ACTIVITY("Actividad y objetivo"), NUTRITION("Configuración nutricional")
}

data class ProfileEditState(
    val section: ProfileEditSection,
    val form: OnboardingFormState,
    val updateWeight: Boolean = false,
    val isSaving: Boolean = false,
    val errors: Map<OnboardingField, String> = emptyMap(),
    val error: String? = null,
    val saveDate: LocalDate? = null,
)

internal fun OnboardingStatus.profileForm(): OnboardingFormState = toForm().copy(
    // Al pasar de Automático a Manual se ofrecen los valores actuales, sin inventar otros.
    manualNutritionDraft = targets?.let {
        ManualNutritionDraft(it.caloriesKcal.toString(), it.proteinGrams.toPlainString(),
            it.carbsGrams.toPlainString(), it.fatGrams.toPlainString())
    } ?: ManualNutritionDraft(),
)

internal fun ProfileEditState.validationErrors(): Map<OnboardingField, String> {
    val fields = mutableSetOf(OnboardingField.ACTIVITY, OnboardingField.GOAL, OnboardingField.NUTRITION_MODE)
    if (updateWeight || form.nutritionGoalMode == NutritionGoalModeUi.AUTOMATIC) fields += OnboardingField.WEIGHT
    if (form.nutritionGoalMode == NutritionGoalModeUi.AUTOMATIC) fields += setOf(
        OnboardingField.FORMULA_SEX, OnboardingField.AGE, OnboardingField.HEIGHT, OnboardingField.AUTOMATIC_TARGETS,
    ) else fields += setOf(
        OnboardingField.DAILY_CALORIES, OnboardingField.PROTEIN, OnboardingField.CARBS, OnboardingField.FAT,
    )
    return validateOnboardingForm(form).filterKeys { it in fields }
}

internal fun ProfileEditState.toUpdate(userId: String, date: LocalDate): ProfileGoalUpdate {
    require(validationErrors().isEmpty())
    val automatic = (form.automaticNutritionResultOrNull() as? AutomaticNutritionResult.Estimated)?.estimate
    val manual = form.manualNutritionTargetsOrNull()
    val targets = if (automatic != null) NutritionTargets(
        automatic.caloriesKcal, automatic.proteinGrams, automatic.carbsGrams, automatic.fatGrams,
    ) else requireNotNull(manual).let { NutritionTargets(it.caloriesKcal, it.proteinGrams, it.carbsGrams, it.fatGrams) }
    return ProfileGoalUpdate(
        userId = userId,
        activityLevel = requireNotNull(form.activityLevel).backendValue,
        goalType = requireNotNull(form.personalGoal).backendValue,
        nutritionGoalMode = if (form.nutritionGoalMode == NutritionGoalModeUi.AUTOMATIC) "automatic" else "manual",
        targets = targets,
        weightKg = if (updateWeight) requireNotNull(form.weightHundredthsKg).toBigDecimal().movePointLeft(2) else null,
        measuredOn = if (updateWeight) date else null,
    )
}

package com.upupprogress.app.ui.screens.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.upupprogress.app.ui.screens.onboarding.*
import com.upupprogress.app.ui.theme.UpUpProgressTheme

@Composable
internal fun ProfileEditDialog(
    state: ProfileEditState,
    onFormChange: (OnboardingFormState) -> Unit,
    onUpdateWeight: (Boolean) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
) {
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !state.isSaving,
            dismissOnClickOutside = !state.isSaving,
        ),
    ) {
        ProfileEditContent(state, onFormChange, onUpdateWeight, onSave, onCancel)
    }
}

@Composable
private fun ProfileEditContent(
    state: ProfileEditState,
    onFormChange: (OnboardingFormState) -> Unit,
    onUpdateWeight: (Boolean) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
) {
    var weightPickerVisible by rememberSaveable(state.section) { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().imePadding().padding(horizontal = 20.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center) {
        Surface(
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column {
                Text(
                    state.section.title,
                    modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primary).padding(20.dp),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary, textAlign = TextAlign.Center,
                )
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (state.isSaving) {
                        CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                        Text("Guardando y comprobando tus cambios…")
                    } else if (state.section == ProfileEditSection.ACTIVITY) {
                        Text("Actividad física", style = MaterialTheme.typography.titleMedium)
                        OnboardingStepFields(OnboardingStep.ACTIVITY, state.form, state.errors, onFormChange, {})
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Text("Objetivo personal", style = MaterialTheme.typography.titleMedium)
                        OnboardingStepFields(OnboardingStep.GOAL, state.form, state.errors, onFormChange, {})
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(
                            Modifier.fillMaxWidth().toggleable(
                                value = state.updateWeight, role = Role.Checkbox,
                                onValueChange = onUpdateWeight,
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Checkbox(checked = state.updateWeight, onCheckedChange = null)
                            Text("Actualizar mi peso", style = MaterialTheme.typography.bodyLarge)
                        }
                        if (state.updateWeight) {
                            NumericSelection(
                                label = "Peso actual (kg)",
                                value = state.form.weightHundredthsKg?.let { formatOnboardingWeight(it) + " kg" },
                                errorMessage = state.errors[OnboardingField.WEIGHT],
                                onClick = { weightPickerVisible = true },
                            )
                            Text("Se registrará con la fecha de hoy. Si ya registraste un peso hoy, se actualizará ese valor.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (state.form.nutritionGoalMode == NutritionGoalModeUi.AUTOMATIC) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            AutomaticNutritionSummary(state.form.automaticNutritionResultOrNull())
                        } else {
                            Text("Tus calorías y macronutrientes manuales se conservarán.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        Text(
                            "Peso de referencia: " + (state.form.weightHundredthsKg?.let {
                                formatOnboardingWeight(it) + " kg"
                            } ?: "No disponible"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OnboardingNutritionFields(
                            form = state.form, errors = state.errors,
                            onModeSelected = { onFormChange(state.form.copy(nutritionGoalMode = it)) },
                            onManualInputChanged = { field, value ->
                                onFormChange(state.form.copy(
                                    manualNutritionDraft = state.form.manualNutritionDraft.withValue(field, value),
                                ))
                            },
                        )
                    }
                    if (!state.isSaving) {
                        val visibleFields = if (state.section == ProfileEditSection.ACTIVITY) setOf(
                            OnboardingField.ACTIVITY, OnboardingField.GOAL,
                        ) + if (state.updateWeight) setOf(OnboardingField.WEIGHT) else emptySet()
                        else setOf(OnboardingField.NUTRITION_MODE, OnboardingField.DAILY_CALORIES,
                            OnboardingField.PROTEIN, OnboardingField.CARBS, OnboardingField.FAT)
                        state.errors.filterKeys { it !in visibleFields }.values.distinct().forEach { FieldError(it) }
                        FieldError(state.error)
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = onSave, enabled = !state.isSaving,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) { Text("Guardar", maxLines = 1) }
                    OutlinedButton(
                        onClick = onCancel, enabled = !state.isSaving,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (state.isSaving) MaterialTheme.colorScheme.outlineVariant
                            else MaterialTheme.colorScheme.primary),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) { Text("Cancelar", maxLines = 1) }
                }
            }
        }
    }
    if (weightPickerVisible && !state.isSaving) OnboardingNumberPicker(
        field = OnboardingNumberField.WEIGHT,
        initialValue = state.form.weightHundredthsKg,
        onDismiss = { weightPickerVisible = false },
        onValueSelected = {
            onFormChange(state.form.copy(weightHundredthsKg = it))
            weightPickerVisible = false
        },
    )
}

@Preview(name = "Editar actividad y peso", widthDp = 390, heightDp = 850, showBackground = true)
@Preview(name = "Editar actividad compacta", widthDp = 320, heightDp = 640, fontScale = 1.3f, showBackground = true)
@Composable
private fun ProfileActivityEditPreview() {
    ProfileEditorPreview(ProfileEditSection.ACTIVITY)
}

@Preview(name = "Editar metas nutricionales", widthDp = 390, heightDp = 850, showBackground = true)
@Preview(name = "Editar nutrición compacta", widthDp = 320, heightDp = 640, fontScale = 1.3f, showBackground = true)
@Composable
private fun ProfileNutritionEditPreview() {
    ProfileEditorPreview(ProfileEditSection.NUTRITION)
}

@Composable
private fun ProfileEditorPreview(section: ProfileEditSection) {
    var state by remember { mutableStateOf(ProfileEditState(
        section, OnboardingFormState(
            name = "Ejemplo", sexForFormula = FormulaSexUi.MALE, ageYears = 30, heightCm = 175,
            weightHundredthsKg = 7000, activityLevel = ActivityLevelUi.ACTIVE,
            personalGoal = PersonalGoalUi.MAINTAIN_WEIGHT, nutritionGoalMode = NutritionGoalModeUi.MANUAL,
            manualNutritionDraft = ManualNutritionDraft("2200", "140", "250", "70"),
        ), updateWeight = section == ProfileEditSection.ACTIVITY,
    )) }
    UpUpProgressTheme {
        ProfileEditContent(state, { state = state.copy(form = it) }, { state = state.copy(updateWeight = it) }, {}, {})
    }
}

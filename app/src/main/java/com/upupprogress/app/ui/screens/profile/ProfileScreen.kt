package com.upupprogress.app.ui.screens.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.upupprogress.app.data.model.NutritionTargets
import com.upupprogress.app.data.model.OnboardingStatus
import com.upupprogress.app.ui.screens.training.editExerciseIcon
import com.upupprogress.app.ui.screens.onboarding.OnboardingFormState
import com.upupprogress.app.ui.screens.onboarding.ActivityLevelUi
import com.upupprogress.app.ui.screens.onboarding.FormulaSexUi
import com.upupprogress.app.ui.screens.onboarding.PersonalGoalUi
import com.upupprogress.app.ui.theme.UpUpProgressTheme
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Muestra datos confirmados y edita metas mediante el flujo existente. No recibe credenciales. */
@Composable
fun ProfileScreen(
    status: OnboardingStatus,
    email: String,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
    isSigningOut: Boolean = false,
    editorState: ProfileEditState? = null,
    onEdit: (ProfileEditSection) -> Unit = {},
    onEditorChange: (OnboardingFormState) -> Unit = {},
    onUpdateWeight: (Boolean) -> Unit = {},
    onSave: () -> Unit = {},
    onCancelEdit: () -> Unit = {},
) {
    fun BigDecimal.displayNumber() = stripTrailingZeros().toPlainString().replace('.', ',')
    fun BigDecimal.displayGrams() = setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',')
    Box(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = 600.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
        ) {
            Column(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                ProfileAccount(status.displayName, email)
                ProfileSection("Datos físicos") {
                    ProfileValue("Sexo para la fórmula",
                        FormulaSexUi.entries.firstOrNull { it.backendValue == status.sexForFormula }?.label)
                    ProfileValue("Edad", status.ageYears?.let { "$it años" })
                    ProfileValue("Estatura", status.heightCm?.let { "${it.displayNumber()} cm" })
                    ProfileValue("Último peso registrado", status.weightKg?.let { "${it.displayNumber()} kg" })
                    ProfileValue("Fecha del peso", status.measuredOn?.format(DateTimeFormatter.ofPattern("dd-MM-yyyy")))
                }
                ProfileSection("Actividad y objetivo", onEdit = { onEdit(ProfileEditSection.ACTIVITY) }) {
                    ProfileValue("Actividad física",
                        ActivityLevelUi.entries.firstOrNull { it.backendValue == status.activityLevel }?.label)
                    ProfileValue("Objetivo personal",
                        PersonalGoalUi.entries.firstOrNull { it.backendValue == status.goalType }?.label)
                }
                ProfileSection("Configuración nutricional", onEdit = { onEdit(ProfileEditSection.NUTRITION) }) {
                    ProfileValue("Modalidad", when (status.nutritionGoalMode) {
                        "manual" -> "Manual"
                        "automatic" -> "Automática"
                        else -> null
                    })
                    ProfileValue("Calorías diarias", status.targets?.caloriesKcal?.let { "$it kcal" })
                    ProfileValue("Proteínas", status.targets?.proteinGrams?.let { "${it.displayGrams()} g" })
                    ProfileValue("Carbohidratos", status.targets?.carbsGrams?.let { "${it.displayGrams()} g" })
                    ProfileValue("Grasas", status.targets?.fatGrams?.let { "${it.displayGrams()} g" })
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                OutlinedButton(
                    onClick = onSignOut, enabled = !isSigningOut,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (isSigningOut) MaterialTheme.colorScheme.outlineVariant
                        else MaterialTheme.colorScheme.primary),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                ) { Text(if (isSigningOut) "Cerrando sesión…" else "Cerrar sesión") }
            }
        }
    }
    editorState?.let { ProfileEditDialog(it, onEditorChange, onUpdateWeight, onSave, onCancelEdit) }
}

@Composable
private fun ProfileAccount(name: String?, email: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
    ) {
        Row(
            Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Datos de cuenta", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(name?.takeIf { it.isNotBlank() } ?: "No disponible",
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() })
                Text(email.takeIf { it.isNotBlank() } ?: "No disponible",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ProfileSection(
    title: String,
    onEdit: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().then(
                    if (onEdit != null) Modifier.heightIn(min = 28.dp).clickable(
                        role = Role.Button, onClickLabel = "Editar $title", onClick = onEdit,
                    ) else Modifier,
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f, fill = false).semantics { heading() })
                if (onEdit != null) Icon(
                    editExerciseIcon, contentDescription = null,
                    modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
        content()
    }
}

@Composable
private fun ProfileValue(label: String, value: String?) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value?.takeIf { it.isNotBlank() } ?: "No disponible",
            modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium, textAlign = TextAlign.End)
    }
}

@Preview(name = "Perfil", showBackground = true, widthDp = 390, heightDp = 1400)
@Preview(name = "Perfil compacto", showBackground = true, widthDp = 320, heightDp = 640, fontScale = 1.3f)
@Composable
private fun ProfilePreview() {
    UpUpProgressTheme {
        ProfileScreen(
            status = OnboardingStatus(
                isComplete = true, displayName = "Ejemplo", ageYears = 30,
                heightCm = BigDecimal("175"), sexForFormula = "male",
                weightKg = BigDecimal("70"), measuredOn = LocalDate.of(2026, 11, 8),
                activityLevel = "high", goalType = "maintain_weight", nutritionGoalMode = "automatic",
                targets = NutritionTargets(2473, BigDecimal("126.00"), BigDecimal("306.78"), BigDecimal("82.43")),
            ),
            email = "ejemplo@example.invalid", onSignOut = {},
        )
    }
}

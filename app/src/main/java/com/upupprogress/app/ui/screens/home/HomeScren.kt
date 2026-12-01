package com.upupprogress.app.ui.screens.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import com.upupprogress.app.ui.screens.nutrition.BarcodeIcon
import com.upupprogress.app.ui.screens.nutrition.FoodSearchIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.upupprogress.app.data.model.*
import com.upupprogress.app.ui.components.NutritionSummaryCard
import com.upupprogress.app.ui.screens.nutrition.FoodDiaryStatus
import com.upupprogress.app.ui.theme.UpUpProgressTheme
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    targets: NutritionTargets,
    diary: FoodDay?,
    isNutritionLoading: Boolean,
    nutritionError: String?,
    onRetryNutrition: () -> Unit,
    onScanFood: () -> Unit,
    onSearchFood: () -> Unit,
    onCreateRoutine: () -> Unit,
    onViewNutrition: () -> Unit,
    modifier: Modifier = Modifier,
    hasRoutines: Boolean = false,
    todaySession: WorkoutSession? = null,
    today: LocalDate = LocalDate.now(),
    isTrainingLoading: Boolean = false,
    trainingError: String? = null,
    onOpenTraining: () -> Unit = onCreateRoutine,
    displayName: String? = null,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentTime by produceState(initialValue = LocalTime.now(), lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                value = LocalTime.now()
                delay((60_000L - System.currentTimeMillis() % 60_000L).milliseconds)
            }
        }
    }
    Column(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).verticalScroll(rememberScrollState())
            .padding(vertical = 16.dp),
    ) {
        Text(
            text = homeGreeting(displayName, currentTime.hour),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
        )
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            WorkoutTodayCard(onCreateRoutine, onOpenTraining, hasRoutines, todaySession, today,
                isTrainingLoading, trainingError)
            NutritionTodayCard(
                targets, diary, isNutritionLoading, nutritionError, onRetryNutrition,
                onScanFood, onSearchFood, onViewNutrition,
            )
        }
    }
}

internal fun homeGreeting(displayName: String?, hour: Int): String {
    require(hour in 0..23)
    val greeting = when (hour) {
        in 6..11 -> "Buen día"
        in 12..19 -> "Buenas tardes"
        else -> "Buenas noches"
    }
    val name = displayName?.trim()?.takeIf { it.isNotEmpty() }
    return if (name == null) greeting else "$greeting, $name"
}

@Composable
private fun WorkoutTodayCard(
    onCreateRoutine: () -> Unit,
    onOpenTraining: () -> Unit,
    hasRoutines: Boolean,
    session: WorkoutSession?,
    today: LocalDate,
    isLoading: Boolean = false,
    error: String? = null,
) {
    val date = today.format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Locale.forLanguageTag("es-CL")))
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Entrenamiento de hoy",
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = MaterialTheme.typography.titleLarge.fontSize * 1.05f,
                    fontWeight = FontWeight.SemiBold)
                Text(date, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (session != null) {
                        Text(session.routineName, modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        session.routineDescription?.takeIf { it.isNotBlank() }?.let { description ->
                            Text(description, style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${session.completedExerciseCount} de ${session.exercises.size} ejercicios completados",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text(
                            when {
                                isLoading -> "Cargando entrenamiento…"
                                error != null -> "No se pudo consultar el entrenamiento de hoy."
                                hasRoutines -> "Selecciona una rutina para realizar hoy."
                                else -> "Tu rutina aún no ha sido creada, pincha el botón de abajo para crear rutina."
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (session != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (session.isFinished) Color(0xFFE8F5E9) else Color(0xFFFFF3CD),
                            contentColor = if (session.isFinished) Color(0xFF2E7D32) else Color(0xFF947000),
                        ) {
                            Text(
                                if (session.isFinished) "✓ Finalizada" else "En progreso",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            TextButton(
                                onClick = onOpenTraining,
                                modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 40.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                            ) {
                                Text(if (session.isFinished) "Ver entrenamiento →" else "Continuar entrenamiento →")
                            }
                        }
                    } else {
                        Button(
                            onClick = if (hasRoutines) onOpenTraining else onCreateRoutine,
                            enabled = !isLoading && error == null,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary),
                        ) { Text(if (hasRoutines) "Elegir rutina" else "Crear rutina") }
                    }
                }
            }
        }
    }
}


@Composable
private fun NutritionTodayCard(
    targets: NutritionTargets,
    diary: FoodDay?,
    isLoading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onScan: () -> Unit,
    onSearch: () -> Unit,
    onViewNutrition: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Nutrición de hoy", Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.titleLarge,
                        fontSize = MaterialTheme.typography.titleLarge.fontSize * 1.05f,
                        fontWeight = FontWeight.SemiBold)
                    VerticalDivider(
                        modifier = Modifier.height(24.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    TextButton(
                        onClick = onViewNutrition,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    ) { Text("Ver detalle →") }
                }
                NutritionSummaryCard(diary?.consumed, if (diary != null) diary.targets else targets)
            }
            if (isLoading || error != null) FoodDiaryStatus(isLoading, error, onRetry)
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FoodActionButton("Escanear alimento por código de barra", BarcodeIcon, onScan, Modifier.weight(1f))
                FoodActionButton("Buscar alimentos", FoodSearchIcon, onSearch, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun FoodActionButton(title: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxHeight().heightIn(min = 90.dp),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(12.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
            Text(title, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
        }
    }
}


@Preview(name = "Entrenamiento de Inicio", showBackground = true, backgroundColor = 0xFFFFF7ED, widthDp = 390)
@Preview(name = "Entrenamiento de Inicio compacto", showBackground = true, backgroundColor = 0xFFFFF7ED,
    widthDp = 320, fontScale = 1.3f)
@Composable
private fun WorkoutTodayPreview() {
    val day = LocalDate.of(2026, 11, 30)
    val session = WorkoutSession(
        "preview", day.toString(), "routine", "Empuje",
        listOf(
            WorkoutExercise("one", "press", "Press Banca", 1, 3, 10, "completed"),
            WorkoutExercise("two", "incline", "Press inclinado", 2, 3, 10),
            WorkoutExercise("three", "shoulder", "Press militar", 3, 3, 10),
        ),
        "Trabajo de pecho, hombros y tríceps. Mantén una técnica controlada en cada serie.",
    )
    UpUpProgressTheme {
        WorkoutTodayCard({}, {}, true, session, day)
    }
}

@Preview(name = "Nutrición de Inicio", showBackground = true, backgroundColor = 0xFFFFF7ED, widthDp = 390)
@Preview(name = "Nutrición de Inicio compacta", showBackground = true, backgroundColor = 0xFFFFF7ED, widthDp = 320, fontScale = 1.3f)
@Composable
private fun NutritionTodayPreview() {
    UpUpProgressTheme {
        NutritionTodayCard(
            targets = NutritionTargets(2200, BigDecimal("140"), BigDecimal("260"), BigDecimal("70")),
            diary = FoodDay(LocalDate.of(2026, 11, 25), emptyList(),
                NutritionTargets(2200, BigDecimal("140"), BigDecimal("260"), BigDecimal("70"))),
            isLoading = false, error = null, onRetry = {}, onScan = {}, onSearch = {}, onViewNutrition = {},
        )
    }
}

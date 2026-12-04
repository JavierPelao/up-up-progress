package com.upupprogress.app.ui.screens.training

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.upupprogress.app.data.model.PlannedExercise
import com.upupprogress.app.data.model.RoutinePlan
import com.upupprogress.app.ui.theme.UpUpProgressTheme
import java.time.LocalDate

@Composable
fun RoutineDetailsScreen(
    state: TrainingUiState,
    onChooseRoutine: (String) -> Unit,
    onRetrySelection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.selectionRequest != null && state.isBusy) {
        RoutineSelectionLoading(modifier)
        return
    }
    val routine = state.viewedRoutine
    LazyColumn(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.isLoading || state.isBusy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        state.error?.let { message -> item { Text(message, color = MaterialTheme.colorScheme.error) } }
        if (state.selectionRequest != null) item {
            Text("No se ha podido confirmar el inicio. Comprueba el resultado antes de volver a intentarlo.")
            Button(onClick = onRetrySelection, enabled = !state.isBusy) { Text("Comprobar inicio") }
        }
        if (routine == null) item { Text("No se pudo encontrar esta rutina. Vuelve a la lista y actualízala.") }
        else {
            item {
                Card(
                    Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(routine.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        routine.description?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Text(
                            "${routine.exercises.size} ejercicios · ${routine.exercises.sumOf { it.plannedSets }} series totales",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)) }
            item { Text("Ejercicios", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold) }
            itemsIndexed(routine.exercises, key = { _, item -> item.id }) { index, exercise ->
                Card(
                    Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            modifier = Modifier.size(32.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    (index + 1).toString(), style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(exercise.name, style = MaterialTheme.typography.titleMedium)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            Text(
                                "${exercise.plannedSets} series · ${exercise.plannedReps} reps",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
            item { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)) }
            if (state.selectedDate != state.today) item {
                Text("Vuelve a hoy para realizar esta rutina.")
            }
            item {
                Button(
                    onClick = { onChooseRoutine(routine.id) },
                    enabled = state.canChooseRoutine && routine.exercises.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text("Realizar rutina") }
            }
        }
    }
}

@Preview(name = "Detalle de rutina", showBackground = true, widthDp = 390, heightDp = 780)
@Composable
private fun RoutineDetailsPreview() {
    val day = LocalDate.of(2026, 11, 11)
    val routine = RoutinePlan("preview", "Piernas", "Fuerza y estabilidad", listOf(
        PlannedExercise(name = "Sentadilla", plannedSets = 4, plannedReps = 10),
        PlannedExercise(name = "Prensa", plannedSets = 3, plannedReps = 12),
        PlannedExercise(name = "Elevación de talones", plannedSets = 3, plannedReps = 15),
    ))
    UpUpProgressTheme {
        RoutineDetailsScreen(
            TrainingUiState(page = TrainingPage.ROUTINE_DETAILS, selectedDate = day, today = day,
                routines = listOf(routine), viewedRoutineId = routine.id),
            onChooseRoutine = {}, onRetrySelection = {},
        )
    }
}

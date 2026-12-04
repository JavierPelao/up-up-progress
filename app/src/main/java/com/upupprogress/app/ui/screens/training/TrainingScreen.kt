package com.upupprogress.app.ui.screens.training

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.upupprogress.app.data.model.PlannedExercise
import com.upupprogress.app.data.model.RoutinePlan
import com.upupprogress.app.data.model.WorkoutSession
import com.upupprogress.app.ui.components.SkeletonBar
import com.upupprogress.app.ui.components.skeletonBrush
import com.upupprogress.app.ui.screens.nutrition.NutritionWeekSelector
import com.upupprogress.app.ui.theme.UpUpProgressTheme
import java.time.Instant
import java.time.ZoneOffset
import java.time.LocalDate

private val OpenWorkoutIcon = ImageVector.Builder("OpenWorkout", 24.dp, 24.dp, 24f, 24f).apply {
    path(
        fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    ) {
        moveTo(4f, 12f)
        horizontalLineTo(20f)
        moveTo(14f, 6f)
        lineTo(20f, 12f)
        lineTo(14f, 18f)
    }
}.build()

@Preview(name = "Cargando rutina seleccionada", widthDp = 360, heightDp = 640)
@Composable
private fun RoutineSelectionLoadingPreview() {
    UpUpProgressTheme { RoutineSelectionLoading() }
}

@Composable
internal fun RoutineSelectionLoading(modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, androidx.compose.ui.Alignment.CenterVertically),
        ) {
            Text("Cargando rutina seleccionada...", textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium)
            CircularProgressIndicator(Modifier.size(40.dp), strokeWidth = 4.dp)
        }
    }
}

@Composable
fun TrainingScreen(
    state: TrainingUiState,
    onCreateRoutine: () -> Unit,
    onChooseRoutine: (String) -> Unit,
    onViewRoutine: (String) -> Unit,
    onOpenSession: (String) -> Unit,
    onDateSelected: (LocalDate) -> Unit,
    onRefresh: () -> Unit,
    onRetrySelection: () -> Unit,
    modifier: Modifier = Modifier,
    onToggleManagement: () -> Unit = {},
    onEditRoutine: (String) -> Unit = {},
    onArchiveRoutine: (String) -> Unit = {},
    onRetryArchive: () -> Unit = {},
    onCancelRoutine: () -> Unit = {},
    onRetryCancelRoutine: () -> Unit = {},
) {
    if (state.selectionRequest != null && state.isBusy) {
        RoutineSelectionLoading(modifier)
        return
    }
    val visibleSessions = state.sessions.filter { state.selectedDate == state.today || it.hasRecordedData }
    val returnSession = state.activeSession?.takeIf { state.changingRoutine && !state.isManagingRoutines }
    val showLibraryActions = state.selectedDate == state.today &&
        !state.isManagingRoutines && !state.changingRoutine
    Column(modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!state.isManagingRoutines && !state.changingRoutine) item {
                Box(Modifier.padding(horizontal = 16.dp)) {
                    TrainingDateHeader(state.selectedDate, state.today, onDateSelected, recordedDates = state.recordedDates)
                }
            }
            state.weekError?.let { message -> item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text(message, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onRefresh, enabled = !state.isBusy) { Text("Reintentar indicadores") }
                }
            } }
            if (state.isBusy || (state.isLoading && state.selectedDate != state.today)) item {
                LinearProgressIndicator(Modifier.padding(horizontal = 16.dp).fillMaxWidth())
            }
            state.error?.let { message -> item {
                Text(message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp))
                TextButton(onClick = onRefresh, enabled = !state.isBusy, modifier = Modifier.padding(horizontal = 16.dp)) { Text("Actualizar") }
            } }
            if (state.selectionRequest != null) item {
                Text("Hay un cambio de rutina sin confirmar. Compruébalo antes de realizar otro cambio.", modifier = Modifier.padding(horizontal = 16.dp))
                Button(onClick = onRetrySelection, enabled = !state.isBusy, modifier = Modifier.padding(horizontal = 16.dp)) { Text("Comprobar cambio") }
            }
            if (state.pendingArchiveId != null) item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text("La eliminación no está confirmada. Comprueba el resultado antes de continuar.")
                    Button(onClick = onRetryArchive, enabled = !state.isBusy) { Text("Comprobar eliminación") }
                }
            }
            if (state.pendingSeries && state.pendingCancelSessionId == null) item {
                Text("Hay series pendientes de confirmar. Abre el entrenamiento para revisarlas.",
                    color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp))
            }
            if (state.selectedDate != state.today && !state.isLoading) {
                item { Text("Entrenamientos registrados", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp)) }
                if (visibleSessions.isEmpty()) item { Text("No hay entrenamientos registrados para esta fecha.", modifier = Modifier.padding(horizontal = 16.dp)) }
                visibleSessions.forEach { session -> item(key = "session:${session.id}") {
                    Card(
                        Modifier.padding(horizontal = 16.dp).fillMaxWidth(), shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(session.routineName, style = MaterialTheme.typography.titleMedium)
                            Text("${session.exercises.sumOf { it.sets.size }} series registradas")
                            OutlinedButton(onClick = { onOpenSession(session.id) }, enabled = !state.isBusy) {
                                Text("Ver historial")
                            }
                        }
                    }
                } }
            }
            if (state.selectedDate == state.today && state.isLoading && state.error == null) item {
                RoutineLibrarySkeleton(state.routines.size, state.isManagingRoutines)
            }
            if (state.selectedDate == state.today && !state.isLoading && state.error == null) item {
                key(state.isManagingRoutines, state.changingRoutine) {
                    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
                    AnimatedVisibility(visibleState = visible, enter = fadeIn(tween(280))) {
                Card(
                    Modifier.fillMaxWidth(), shape = RoundedCornerShape(0.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    if (!state.isManagingRoutines && !state.changingRoutine) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.primary)
                    }
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (!state.isManagingRoutines && !state.hasFinishedTrainingToday) {
                            Text(
                                if (state.changingRoutine) "Selecciona otra rutina para hoy"
                                else "Selecciona la rutina que realizarás hoy",
                                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (state.hasFinishedTrainingToday && !state.isManagingRoutines) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, Color(0xFF2E7D32).copy(alpha = 0.4f)),
                            ) {
                                Column(
                                    Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        "Ya finalizaste tu entrenamiento de hoy. Puedes consultar, crear, gestionar rutinas y revisar tu entrenamiento finalizado ",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    state.sessions.firstOrNull { it.performedOn == state.today.toString() && it.isFinished }?.let { finished ->
                                        Button(
                                            onClick = { onOpenSession(finished.id) }, enabled = !state.isBusy,
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFF2E7D32),
                                                contentColor = Color.White,
                                            ),
                                        ) {
                                            Text("Ver entrenamiento finalizado", modifier = Modifier.weight(1f, fill = false))
                                            Spacer(Modifier.width(8.dp))
                                            Icon(OpenWorkoutIcon, contentDescription = null, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                        Text(
                            when (state.routines.size) {
                                0 -> "Todavía no has creado una rutina."
                                1 -> "Tienes 1 rutina registrada"
                                else -> "Tienes ${state.routines.size} rutinas registradas"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                        )
                        state.routines.forEach { routine ->
                            val card = TrainingRoutineUi(routine.id, routine.name, routine.description,
                                routine.exercises.size, routine.exercises.sumOf { it.plannedSets })
                            RoutineSelectionCard(card, state.canChooseRoutine,
                                onChoose = { onChooseRoutine(card.id) },
                                onView = { onViewRoutine(card.id) },
                                viewEnabled = !state.isBusy,
                                managing = state.isManagingRoutines, canManage = state.canManageRoutines,
                                onEdit = { onEditRoutine(card.id) }, onArchive = { onArchiveRoutine(card.id) },
                            )
                        }
                    }
                    if (!state.isManagingRoutines && !state.changingRoutine) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.primary)
                    }
                }
                    }
                }
            }

        }
        if (state.pendingCancelSessionId != null || returnSession?.isFinished == false) {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    OutlinedButton(
                        onClick = if (state.pendingCancelSessionId != null) onRetryCancelRoutine else onCancelRoutine,
                        enabled = !state.isBusy && !state.isLoading && state.selectionRequest == null &&
                            state.pendingArchiveId == null && (!state.pendingSeries || state.pendingCancelSessionId != null),
                        modifier = Modifier.padding(16.dp).fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                        border = BorderStroke(1.dp, if (!state.isBusy && !state.isLoading &&
                            state.selectionRequest == null && state.pendingArchiveId == null &&
                            (!state.pendingSeries || state.pendingCancelSessionId != null))
                            MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                            else MaterialTheme.colorScheme.outlineVariant),
                    ) { Text(if (state.pendingCancelSessionId != null) "Comprobar cancelación" else "Cancelar rutina actual") }
                }
            }
        }
        if (showLibraryActions) {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp).height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = onCreateRoutine,
                            modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp),
                            enabled = !state.isBusy && !state.isLoading && state.selectionRequest == null &&
                                state.pendingArchiveId == null && !state.pendingSeries,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.primary,
                            ),
                        ) { Text("+ Crear rutina") }
                        if (state.routines.isNotEmpty()) OutlinedButton(
                            onClick = onToggleManagement, enabled = state.canManageRoutines,
                            modifier = Modifier.fillMaxHeight().heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            border = BorderStroke(1.dp, if (state.canManageRoutines) Color(0xFFFFC9AF)
                                else MaterialTheme.colorScheme.outlineVariant),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = Color(0xFF9A2600),
                            ),
                        ) {
                            Icon(editExerciseIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Gestionar")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoutineLibrarySkeleton(loadedCount: Int, managing: Boolean) {
    val brush = skeletonBrush(true, MaterialTheme.colorScheme.outlineVariant)
    Card(
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "Cargando rutinas" },
        shape = RoundedCornerShape(0.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SkeletonBar(Modifier.fillMaxWidth(0.7f).height(20.dp), brush)
            repeat(loadedCount.coerceIn(1, 3)) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SkeletonBar(Modifier.fillMaxWidth(0.6f).height(24.dp), brush)
                        SkeletonBar(Modifier.fillMaxWidth(0.88f).height(16.dp), brush)
                        SkeletonBar(Modifier.fillMaxWidth(0.52f).height(16.dp), brush)
                        if (!managing) SkeletonBar(Modifier.fillMaxWidth().height(1.dp), brush)
                        SkeletonBar(Modifier.fillMaxWidth().height(if (managing) 48.dp else 40.dp), brush)
                    }
                }
            }
        }
    }
}

@Composable
private fun RoutineSelectionCard(
    card: TrainingRoutineUi,
    canChoose: Boolean,
    onChoose: () -> Unit,
    onView: () -> Unit,
    viewEnabled: Boolean,
    managing: Boolean,
    canManage: Boolean,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
) {
    Card(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (managing || (canChoose && card.exerciseCount > 0)) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                card.name,
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            )
            card.description?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                "${card.exerciseCount} ${if (card.exerciseCount == 1) "ejercicio" else "ejercicios"} · " +
                    "${card.totalSets} ${if (card.totalSets == 1) "serie total" else "series totales"}",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (!managing) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (managing) {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        OutlinedButton(
                            onClick = onEdit, enabled = canManage,
                            modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp),
                            shape = RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.primary,
                            ),
                            border = BorderStroke(1.dp, if (canManage) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant),
                        ) { Text("Editar") }
                        OutlinedButton(
                            onClick = onArchive, enabled = canManage,
                            modifier = Modifier.width(48.dp).fillMaxHeight().heightIn(min = 48.dp),
                            shape = RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp),
                            contentPadding = PaddingValues(0.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            ),
                            border = BorderStroke(1.dp, if (canManage) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.outlineVariant),
                        ) { Icon(deleteTrainingItemIcon, contentDescription = "Eliminar ${card.name}") }
                    }
                } else {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        Button(
                            onClick = onChoose, enabled = canChoose && card.exerciseCount > 0,
                            modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 40.dp),
                            shape = RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        ) { Text("Realizar rutina") }
                        OutlinedButton(
                            onClick = onView, enabled = viewEnabled,
                            modifier = Modifier.fillMaxHeight().heightIn(min = 40.dp),
                            shape = RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        ) { Text("Ver") }
                    }
                }
            }
        }
    }
}

/** Conserva el selector semanal y el calendario existentes, también durante el entrenamiento. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TrainingDateHeader(selectedDate: LocalDate, today: LocalDate, onDateSelected: (LocalDate) -> Unit,
    recordedDates: Set<LocalDate> = emptySet()) {
    var calendarOpen by remember { mutableStateOf(false) }
    NutritionWeekSelector(
        selectedDate = selectedDate, today = today,
        recordedDates = recordedDates, recordedDescription = "Con entrenamiento registrado",
        onDateSelected = onDateSelected,
        onOpenCalendar = { calendarOpen = true },
    )
    if (calendarOpen) {
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = 1900..today.year,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) =
                    Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate() <= today
            },
        )
        DatePickerDialog(
            onDismissRequest = { calendarOpen = false },
            confirmButton = { TextButton(onClick = {
                picker.selectedDateMillis?.let {
                    onDateSelected(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                }
                calendarOpen = false
            }, enabled = picker.selectedDateMillis != null) { Text("Ver fecha") } },
            dismissButton = { TextButton(onClick = { calendarOpen = false }) { Text("Cancelar") } },
        ) { DatePicker(picker) }
    }
}

@Preview(name = "Rutinas cargando", showBackground = true, widthDp = 390, heightDp = 900)
@Preview(name = "Rutinas cargando compactas", showBackground = true, widthDp = 320, heightDp = 720, fontScale = 1.3f)
@Composable
private fun TrainingLibraryLoadingPreview() {
    val day = LocalDate.of(2026, 11, 11)
    val routines = listOf(
        RoutinePlan("legs", "Piernas", "Fuerza y estabilidad", emptyList()),
        RoutinePlan("torso", "Torso", "Pecho, espalda y brazos", emptyList()),
    )
    UpUpProgressTheme {
        TrainingScreen(
            TrainingUiState(selectedDate = day, today = day, routines = routines,
                isLoading = true, changingRoutine = true),
            onCreateRoutine = {}, onChooseRoutine = {}, onViewRoutine = {}, onOpenSession = {},
            onDateSelected = {}, onRefresh = {}, onRetrySelection = {},
        )
    }
}

@Preview(name = "Gestionar rutinas cargando", showBackground = true, widthDp = 390, heightDp = 780)
@Composable
private fun RoutineManagementLoadingPreview() {
    val day = LocalDate.of(2026, 11, 11)
    val routine = RoutinePlan("legs", "Piernas", "Fuerza y estabilidad", emptyList())
    UpUpProgressTheme {
        TrainingScreen(
            TrainingUiState(selectedDate = day, today = day, routines = listOf(routine),
                isLoading = true, isManagingRoutines = true),
            onCreateRoutine = {}, onChooseRoutine = {}, onViewRoutine = {}, onOpenSession = {},
            onDateSelected = {}, onRefresh = {}, onRetrySelection = {},
        )
    }
}

@Preview(name = "Rutinas", showBackground = true, widthDp = 390, heightDp = 900)
@Preview(name = "Rutinas compacto", showBackground = true, widthDp = 320, heightDp = 720, fontScale = 1.3f)
@Composable
private fun TrainingLibraryPreview() {
    val day = LocalDate.of(2026, 11, 11)
    val routines = listOf(
        RoutinePlan("legs", "Piernas", "Fuerza y estabilidad", listOf(
            PlannedExercise(name = "Sentadilla", plannedSets = 4, plannedReps = 10),
            PlannedExercise(name = "Prensa", plannedSets = 3, plannedReps = 12),
        )),
        RoutinePlan("torso", "Torso", "Pecho, espalda y brazos", listOf(
            PlannedExercise(name = "Press de banca", plannedSets = 3, plannedReps = 10),
            PlannedExercise(name = "Remo", plannedSets = 3, plannedReps = 12),
        )),
    )
    UpUpProgressTheme {
        TrainingScreen(
            TrainingUiState(selectedDate = day, today = day, routines = routines),
            onCreateRoutine = {}, onChooseRoutine = {}, onViewRoutine = {}, onOpenSession = {},
            onDateSelected = {}, onRefresh = {}, onRetrySelection = {},
        )
    }
}

@Preview(name = "Editar rutinas", showBackground = true, widthDp = 390, heightDp = 780)
@Preview(name = "Editar rutinas compacto", showBackground = true, widthDp = 320, heightDp = 720, fontScale = 1.3f)
@Composable
private fun RoutineManagementPreview() {
    val day = LocalDate.of(2026, 11, 11)
    val routine = RoutinePlan("preview", "Piernas", "Fuerza y estabilidad", listOf(
        PlannedExercise(name = "Sentadilla", plannedSets = 4, plannedReps = 10),
        PlannedExercise(name = "Prensa", plannedSets = 3, plannedReps = 12),
    ))
    UpUpProgressTheme {
        TrainingScreen(
            TrainingUiState(selectedDate = day, today = day, routines = listOf(routine), isManagingRoutines = true),
            onCreateRoutine = {}, onChooseRoutine = {}, onViewRoutine = {}, onOpenSession = {},
            onDateSelected = {}, onRefresh = {}, onRetrySelection = {},
        )
    }
}

@Preview(name = "Seleccionar otra rutina", showBackground = true, widthDp = 390, heightDp = 780)
@Composable
private fun ChangeRoutinePreview() {
    val day = LocalDate.of(2026, 11, 11)
    val routine = RoutinePlan("preview", "Piernas", "Fuerza y estabilidad", listOf(
        PlannedExercise(name = "Sentadilla", plannedSets = 4, plannedReps = 10),
    ))
    val session = WorkoutSession("session", day.toString(), routine.id, routine.name, emptyList())
    UpUpProgressTheme {
        TrainingScreen(
            TrainingUiState(selectedDate = day, today = day, routines = listOf(routine),
                changingRoutine = true, sessions = listOf(session), activeSessionId = session.id),
            onCreateRoutine = {}, onChooseRoutine = {}, onViewRoutine = {}, onOpenSession = {},
            onDateSelected = {}, onRefresh = {}, onRetrySelection = {},
        )
    }
}

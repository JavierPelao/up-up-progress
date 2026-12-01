package com.upupprogress.app.ui.screens.training

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.upupprogress.app.ui.components.AppAlertDialog
import com.upupprogress.app.ui.theme.UpUpProgressTheme
import com.upupprogress.app.data.model.*
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun WorkoutScreen(
    state: TrainingUiState,
    onChangeRoutine: () -> Unit,
    onEditSeries: (String, Int, String?, String?) -> Unit,
    onRetrySeries: (String, Int) -> Unit,
    onDiscardSeriesEdit: (String, Int) -> Unit,
    onMarkExercise: (String, String) -> Unit,
    modifier: Modifier = Modifier,
    onDateSelected: (LocalDate) -> Unit = {},
    onRefresh: () -> Unit = {},
    onRetryPreviousWeek: () -> Unit = {},
    onFinishRoutine: (Boolean) -> Unit = {},
    onRetryFinish: () -> Unit = {},
    onOpenLibrary: () -> Unit = {},
) {
    val session = state.activeSession
    var confirmChange by rememberSaveable(session?.id) { mutableStateOf(false) }
    if (confirmChange && session != null) AppAlertDialog(
        onDismissRequest = { confirmChange = false },
        title = "¿Cambiar de rutina?",
        text = { Text("¿Estás seguro de que deseas cambiar de rutina? El progreso de la rutina actual se perderá cuando selecciones otra.") },
        confirmText = "Aceptar", confirmEnabled = !state.isBusy && !state.pendingSeries,
        onConfirm = { confirmChange = false; onChangeRoutine() },
    )
    var confirmFinish by rememberSaveable(session?.id) { mutableStateOf(false) }
    val pendingExercises = session?.exercises?.filter { it.completionStatus == "pending" }.orEmpty()
    if (confirmFinish && session != null) AppAlertDialog(
        onDismissRequest = { confirmFinish = false },
        title = "¿Terminar la rutina?",
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Todavía tienes ${pendingExercises.size} ejercicios pendientes. Puede que hayas olvidado completarlos u omitirlos.")
                pendingExercises.forEach { Text("• ${it.name}") }
                Text("Si terminas igualmente, quedarán omitidos. Las series que ya registraste se conservarán.")
            }
        },
        confirmText = "Terminar igualmente", dismissText = "Volver al entrenamiento",
        onConfirm = { confirmFinish = false; onFinishRoutine(true) },
        confirmEnabled = !state.isBusy && !state.pendingSeries,
    )
    val editable = state.selectedDate == state.today && !state.isBusy && !state.isLoading &&
        state.selectionRequest == null && state.pendingFinishSessionId == null && session?.isFinished != true
    Column(modifier.fillMaxSize().imePadding()) {
    LazyColumn(
        Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                TrainingDateHeader(state.selectedDate, state.today, onDateSelected,
                showReturnToToday = session == null, recordedDates = state.recordedDates)
            }
        }
        state.weekError?.let { message -> item {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                Text(message, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = onRefresh, enabled = !state.isBusy) { Text("Reintentar indicadores") }
            }
        } }
        if (state.isLoading || state.isBusy) item {
            Box(Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
        if (session == null && !state.isLoading) item {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                Text("Actualiza la lista para consultar el entrenamiento.")
                TextButton(onClick = onRefresh, enabled = !state.isBusy) { Text("Actualizar") }
            }
        }
        state.error?.let { item {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                Text(it, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = onRefresh, enabled = !state.isBusy && !state.pendingSeries) { Text("Actualizar") }
            }
        } }
        if (session != null) {
            item {
                Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
                    .padding(start = 8.dp, end = 8.dp, top = 0.dp, bottom = 14.dp)) {
                    Card(
                        Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(2.dp, if (session.isFinished) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary),
                    ) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val day = state.selectedDate.dayOfWeek
                                .getDisplayName(TextStyle.FULL, Locale.forLanguageTag("es-CL"))
                                .replaceFirstChar { it.titlecase(Locale.forLanguageTag("es-CL")) }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(day, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(session.routineName,
                                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                }
                                if (state.selectedDate == state.today && session.isFinished) Text(
                                    "FINALIZADA",
                                    color = Color(0xFF2E7D32),
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                                )
                                else if (state.selectedDate == state.today) TextButton(
                                    onClick = {
                                        if (session.hasRecordedData) confirmChange = true else onChangeRoutine()
                                    },
                                    enabled = editable && !state.pendingSeries,
                                ) { Text("Cambiar/cancelar", maxLines = 1, softWrap = false) }
                                else TextButton(onClick = { onDateSelected(state.today) }, enabled = !state.isBusy,
                                    modifier = Modifier.widthIn(max = 128.dp)) { Text("Volver a hoy") }
                            }
                            session.routineDescription?.takeIf { it.isNotBlank() }?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            item {
                Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 20.dp).padding(bottom = 14.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (state.selectedDate == state.today) "Ejercicios del día" else "Ejercicios registrados",
                            modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "${session.exercises.size} ${if (session.exercises.size == 1) "ejercicio" else "ejercicios"}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            session.exercises.forEach { exercise -> item(key = exercise.id) {
                Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp).padding(bottom = 14.dp)) {
                    WorkoutExerciseCard(
                        exercise, state, editable, onEditSeries, onRetrySeries, onDiscardSeriesEdit, onMarkExercise,
                        onRetryPreviousWeek,
                    )
                }
            } }
            if (!session.isFinished) item {
                Column(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state.selectedDate == state.today || session.isFinished) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                    when {
                        state.pendingFinishSessionId == session.id -> Button(
                            onClick = onRetryFinish, enabled = !state.isBusy,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(if (state.isBusy) "Confirmando…" else "Comprobar finalización") }
                        state.selectedDate == state.today -> {
                            Text(
                                "Desliza para finalizar la rutina",
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FinishRoutineSlider(
                                sessionId = session.id,
                                enabled = editable && !state.pendingSeries && session.exercises.isNotEmpty(),
                                onFinish = {
                                    if (pendingExercises.isNotEmpty()) confirmFinish = true else onFinishRoutine(false)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
    if (session?.isFinished == true) {
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 3.dp) {
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                OutlinedButton(
                    onClick = onOpenLibrary,
                    enabled = !state.isBusy && !state.isLoading && !state.pendingSeries,
                    modifier = Modifier.padding(16.dp).fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                ) { Text("Volver a la biblioteca de rutinas") }
            }
        }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FinishRoutineSlider(sessionId: String, enabled: Boolean, onFinish: () -> Unit) {
    var progress by rememberSaveable(sessionId) { mutableStateOf(0f) }
    val interactionSource = remember { MutableInteractionSource() }
    val isDragging by interactionSource.collectIsDraggedAsState()
    val completionColor = Color(0xFF2E7D32)
    val primary = if (isDragging || progress > 0f) completionColor else MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.primaryContainer
    val surfaceColor = MaterialTheme.colorScheme.surface
    val foreground = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f)
    Surface(
        modifier = Modifier.fillMaxWidth().height(64.dp),
        shape = RoundedCornerShape(50),
        border = BorderStroke(2.dp, primary.copy(alpha = if (enabled) 1f else 0.38f)),
        color = trackColor,
    ) {
        Box(
            Modifier.background(Brush.horizontalGradient(listOf(trackColor, surfaceColor)))
                .drawBehind {
                    if (progress > 0f) {
                        // El relleno sigue el centro de la flecha: 6 dp de margen y 24 dp de radio.
                        val thumbInset = 30.dp.toPx().coerceAtMost(size.width / 2f)
                        val filledWidth = thumbInset + (size.width - 2f * thumbInset) * progress
                        drawRect(
                            color = completionColor.copy(alpha = if (enabled) 0.25f else 0.1f),
                            size = Size(filledWidth, size.height),
                        )
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (isDragging || progress > 0f) "Finalizar" else "Rutina en Progreso",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = foreground,
            )
            Slider(
                value = progress, enabled = enabled,
                interactionSource = interactionSource,
                onValueChange = { progress = it },
                onValueChangeFinished = {
                    val shouldFinish = progress >= 0.95f
                    progress = 0f
                    if (shouldFinish && enabled) onFinish()
                },
                modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp).semantics {
                    contentDescription = "Desliza hasta el final para terminar la rutina"
                },
                track = { Box(Modifier.fillMaxWidth().height(4.dp)) },
                thumb = {
                    Surface(
                        modifier = Modifier.size(48.dp),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, primary.copy(alpha = if (enabled) 1f else 0.38f)),
                        shadowElevation = if (enabled) 3.dp else 0.dp,
                        color = if (enabled) primary else trackColor,
                    ) {
                        Box(
                            Modifier,
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("➜", style = MaterialTheme.typography.headlineSmall,
                                color = if (enabled) MaterialTheme.colorScheme.onPrimary else foreground)
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun WorkoutExerciseCard(
    exercise: WorkoutExercise,
    state: TrainingUiState,
    editable: Boolean,
    onEditSeries: (String, Int, String?, String?) -> Unit,
    onRetrySeries: (String, Int) -> Unit,
    onDiscardSeriesEdit: (String, Int) -> Unit,
    onMarkExercise: (String, String) -> Unit,
    onRetryPreviousWeek: () -> Unit,
) {
    val completedColor = Color(0xFF2E7D32)
    val skippedColor = MaterialTheme.colorScheme.error
    var confirmCompletion by rememberSaveable(exercise.id) { mutableStateOf(false) }
    val missingSeries = (1..exercise.plannedSets).count { n -> exercise.sets.none { it.number == n } }
    if (confirmCompletion) {
        AppAlertDialog(
            onDismissRequest = { confirmCompletion = false },
            title = "¿Completar el ejercicio?",
            text = {
                Text(
                    "Te ${if (missingSeries == 1) "queda 1 serie" else "quedan $missingSeries series"} sin registrar en " +
                        "«${exercise.name}». Si continúas, se guardarán con 0 repeticiones y 0 kg. " +
                        "Las series ya registradas se conservarán.",
                )
            },
            confirmText = "Completar ejercicio", confirmEnabled = editable && !state.pendingSeries,
            onConfirm = { confirmCompletion = false; onMarkExercise(exercise.id, "completed") },
        )
    }
    Card(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.size(38.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(exercise.position.toString(), color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        exercise.name.trimStart().replaceFirstChar { it.titlecase(Locale.forLanguageTag("es-CL")) },
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    )
                    if (exercise.plannedReps > 0) Text(
                        "${exercise.plannedSets} series de ${exercise.plannedReps} repeticiones",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (state.selectedDate == state.today) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        WorkoutStatusButton(
                            symbol = "✓", description = if (exercise.completionStatus == "completed")
                                "Desmarcar completado: ${exercise.name}" else "Completar ${exercise.name}",
                            selected = exercise.completionStatus == "completed", color = completedColor,
                            enabled = editable && !state.pendingSeries && exercise.plannedSets > 0,
                            onClick = {
                                if (exercise.completionStatus != "completed" && missingSeries > 0) confirmCompletion = true
                                else onMarkExercise(exercise.id, "completed")
                            },
                        )
                        WorkoutStatusButton(
                            symbol = "×", description = if (exercise.completionStatus == "skipped")
                                "Desmarcar omitido: ${exercise.name}" else "Omitir ${exercise.name}",
                            selected = exercise.completionStatus == "skipped", color = skippedColor,
                            enabled = editable && !state.pendingSeries,
                            onClick = { onMarkExercise(exercise.id, "skipped") },
                        )
                    }
                    if (exercise.completionStatus != "pending") {
                        val statusColor = if (exercise.completionStatus == "completed") completedColor else skippedColor
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = statusColor.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, statusColor),
                        ) {
                            Text(
                                if (exercise.completionStatus == "completed") "Completado" else "Omitido",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall, color = statusColor,
                            )
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val numbers = if (editable) (1..exercise.plannedSets).toList() else exercise.sets.map { it.number }.sorted()
                numbers.forEach { number ->
                    val recorded = exercise.sets.firstOrNull { it.number == number }
                    val input = state.inputs["${exercise.id}:$number"] ?: TrainingSeriesInput(
                        recorded?.weightKg.orEmpty(), recorded?.reps?.toString().orEmpty(),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${number}ª serie", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TrainingNumberField(
                                value = input.weight,
                                label = "kg", description = "Peso en kg, serie $number, ${exercise.name}",
                                enabled = editable && !input.saving && !input.uncertain,
                                keyboardType = KeyboardType.Decimal, modifier = Modifier,
                                onValueChange = { onEditSeries(exercise.id, number, it, null) },
                            )
                            TrainingNumberField(
                                value = input.reps,
                                label = "reps", description = "Repeticiones, serie $number, ${exercise.name}",
                                enabled = editable && !input.saving && !input.uncertain,
                                keyboardType = KeyboardType.Number, modifier = Modifier,
                                onValueChange = { onEditSeries(exercise.id, number, null, it) },
                            )
                        }
                        if (input.saving) Text(
                            "Guardando…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        input.error?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        }
                        if (editable && input.error != null) {
                            TextButton(
                                onClick = { onRetrySeries(exercise.id, number) },
                            ) { Text("Reintentar guardado") }
                        }
                    }
                }
            }
            if (!editable && exercise.sets.isEmpty()) Text("Sin series registradas.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val references = previousWeekReference(
                state.previousWeekHistory[exercise.exerciseId].orEmpty(),
                exercise.exerciseId, LocalDate.parse(state.activeSession?.performedOn ?: state.selectedDate.toString()),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Semana pasada", style = MaterialTheme.typography.titleSmall)
                if (references.isNotEmpty() && !state.isLoadingPreviousWeek && state.previousWeekError == null) {
                    Text(
                        "· " + references.first().first().performedOn.format(
                            java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            when {
                state.isLoadingPreviousWeek -> Text("Consultando registros…",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                state.previousWeekError != null -> {
                    Text(state.previousWeekError, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onRetryPreviousWeek) { Text("Reintentar") }
                }
                else -> {
                    if (references.isEmpty()) Text(
                        "Sin series registradas la semana anterior.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    references.forEachIndexed { index, records ->
                        if (references.size > 1) Text(
                            "Registro ${index + 1}",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            records.forEach { record ->
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("${record.set.number}ª serie", style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        PreviousWeekValue(record.set.weightKg, "kg")
                                        PreviousWeekValue(record.set.reps.toString(), "reps")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviousWeekValue(value: String, unit: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color(0xFFF1F1F1),
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Text("$value $unit", modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun WorkoutStatusButton(
    symbol: String,
    description: String,
    selected: Boolean,
    color: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    OutlinedIconButton(
        onClick = onClick, enabled = enabled,
        modifier = Modifier.size(40.dp).semantics {
            contentDescription = description
            this.selected = selected
        },
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (selected) color else MaterialTheme.colorScheme.outlineVariant),
        colors = IconButtonDefaults.outlinedIconButtonColors(
            containerColor = if (selected) color else Color.Transparent,
            contentColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            disabledContainerColor = if (selected) color else Color.Transparent,
            disabledContentColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        ),
    ) {
        Text(symbol, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun TrainingNumberField(
    value: String, label: String, description: String, enabled: Boolean,
    keyboardType: KeyboardType, modifier: Modifier, onValueChange: (String) -> Unit,
) {
    val textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface)
    val textMeasurer = rememberTextMeasurer()
    val numberWidth = textMeasurer.measure(value.ifEmpty { "—" }, textStyle, maxLines = 1).size.width
    val unitWidth = textMeasurer.measure(label, textStyle, maxLines = 1).size.width
    // Incluye el espacio interior, la separación de la unidad y el cursor.
    val fieldWidth = (with(LocalDensity.current) { (numberWidth + unitWidth).toDp() } + 16.dp)
        .coerceAtLeast(48.dp)
    BasicTextField(
        value = value, onValueChange = onValueChange, enabled = enabled, singleLine = true,
        textStyle = textStyle,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = modifier.width(fieldWidth).heightIn(min = 48.dp)
            .background(MaterialTheme.colorScheme.background, RoundedCornerShape(8.dp))
            .semantics { contentDescription = description },
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text("—", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    inner()
                }
                Text(label, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        },
    )
}

@Preview(name = "Terminar rutina", showBackground = true, widthDp = 390)
@Composable
private fun FinishRoutinePreview() {
    UpUpProgressTheme {
        Box(Modifier.padding(16.dp)) {
            FinishRoutineSlider(sessionId = "preview", enabled = true, onFinish = {})
        }
    }
}

@Preview(name = "Entrenamiento finalizado", showBackground = true, widthDp = 390, heightDp = 800)
@Preview(name = "Entrenamiento finalizado compacto", showBackground = true, widthDp = 320, heightDp = 640, fontScale = 1.3f)
@Composable
private fun FinishedWorkoutPreview() {
    val date = LocalDate.of(2026, 11, 30)
    val session = WorkoutSession(
        "finished-preview", date.toString(), "routine", "Empuje",
        (1..8).map { index ->
            WorkoutExercise("exercise-$index", "catalog-$index", "Ejercicio $index", index, 1, 10,
                "completed", listOf(RecordedTrainingSet("set-$index", 1, "20", 10)))
        },
        finishedAt = "2026-11-30T12:00:00Z",
    )
    UpUpProgressTheme {
        WorkoutScreen(
            TrainingUiState(page = TrainingPage.WORKOUT, selectedDate = date, today = date,
                sessions = listOf(session), activeSessionId = session.id),
            onChangeRoutine = {}, onEditSeries = { _, _, _, _ -> },
            onRetrySeries = { _, _ -> }, onDiscardSeriesEdit = { _, _ -> }, onMarkExercise = { _, _ -> },
        )
    }
}

@Preview(name = "Entrenamiento", showBackground = true, widthDp = 390, heightDp = 850)
@Preview(name = "Entrenamiento compacto", showBackground = true, widthDp = 320, heightDp = 640, fontScale = 1.3f)
@Composable
private fun WorkoutPreview() {
    val date = LocalDate.of(2026, 11, 10)
    val session = WorkoutSession("preview", date.toString(), "routine", "Piernas", listOf(
        WorkoutExercise("first", "squat", "Sentadilla", 1, 3, 10,
            completionStatus = "completed",
            sets = (1..3).map { RecordedTrainingSet("set-$it", it, "20", 10) }),
        WorkoutExercise("second", "legpress", "Prensa", 2, 3, 12, completionStatus = "skipped"),
    ), routineDescription = "Trabajo de piernas y glúteos. Mantener una técnica controlada.")
    UpUpProgressTheme {
        WorkoutScreen(
            TrainingUiState(page = TrainingPage.WORKOUT, selectedDate = date, today = date,
                sessions = listOf(session), activeSessionId = session.id,
                previousWeekHistory = mapOf("squat" to (1..3).map { number ->
                    ExerciseSetRecord(
                        userId = "preview", sessionId = "previous-preview", routineId = "routine",
                        performedOn = date.minusWeeks(1), workoutExerciseId = "previous-squat",
                        exerciseId = "squat", exerciseName = "Sentadilla", completionStatus = "pending",
                        set = RecordedTrainingSet("previous-$number", number, "20", 8),
                    )
                })),
            onChangeRoutine = {}, onEditSeries = { _, _, _, _ -> },
            onRetrySeries = { _, _ -> }, onDiscardSeriesEdit = { _, _ -> }, onMarkExercise = { _, _ -> },
        )
    }
}

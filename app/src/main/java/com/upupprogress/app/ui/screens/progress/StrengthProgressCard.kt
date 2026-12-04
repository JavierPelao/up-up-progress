package com.upupprogress.app.ui.screens.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.upupprogress.app.data.model.TrainingPeriod
import com.upupprogress.app.data.model.ExerciseCatalogItem
import com.upupprogress.app.data.model.TrainingInputLimits
import com.upupprogress.app.ui.components.AppAlertDialog
import com.upupprogress.app.ui.screens.nutrition.FoodSearchIcon
import com.upupprogress.app.ui.screens.training.canSearchExercises
import com.upupprogress.app.ui.screens.training.searchExerciseCatalog
import java.math.BigDecimal
import java.time.format.DateTimeFormatter
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun StrengthProgressCard(
    state: StrengthProgressUiState,
    onExerciseSelected: (String) -> Unit,
    onPeriodSelected: (TrainingPeriod) -> Unit,
    onPointSelected: (StrengthChartPoint) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    onRangeSelected: (LocalDate) -> Unit = {},
    header: @Composable () -> Unit = {},
) {
    var exerciseExpanded by remember { mutableStateOf(false) }
    var exerciseEditing by remember { mutableStateOf(false) }
    var exerciseFocused by remember { mutableStateOf(false) }
    // Cierra las sugerencias al seleccionar, pero sigue sincronizando el campo con el teclado.
    var selectionClosed by remember { mutableStateOf(false) }
    var exerciseLimit by remember { mutableIntStateOf(4) }
    var exerciseQuery by remember { mutableStateOf(TextFieldValue()) }
    val focusManager = LocalFocusManager.current
    var dateExpanded by remember { mutableStateOf(false) }
    val selected = state.exercises.firstOrNull { it.id == state.selectedExerciseId }
    LaunchedEffect(state.selectedExerciseId, selected?.name, state.isLoading) {
        if (!exerciseEditing && !state.isLoading) {
            exerciseQuery = TextFieldValue(selected?.name.orEmpty())
        }
    }
    val through = state.historyThrough ?: state.progress?.throughInclusive
    val range = state.selectedRange ?: through
    val dateMeasurer = rememberTextMeasurer()
    val dateStyle = MaterialTheme.typography.labelLarge
    val density = LocalDensity.current
    // Reservar siempre el espacio del mes más largo, incluso al mostrar solo el año.
    val dateSelectorWidth = remember(dateStyle, density) {
        val formatter = DateTimeFormatter.ofPattern("MMM uuuu", ProgressLocale)
        val textWidth = (1..12).maxOf { month ->
            dateMeasurer.measure(LocalDate.of(8888, month, 1).format(formatter), dateStyle).size.width
        }
        val arrowWidth = dateMeasurer.measure("⌄", dateStyle).size.width
        with(density) { (textWidth + arrowWidth).toDp() + 20.dp }
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(
            Modifier.fillMaxWidth().then(
                if (state.exercises.isNotEmpty()) Modifier.border(
                    1.dp, MaterialTheme.colorScheme.primary,
                    RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                ) else Modifier,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
        if (state.exercises.isEmpty()) header()
        if (state.exercises.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
            ) {
            header()
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
            ExposedDropdownMenuBox(
                expanded = exerciseExpanded,
                onExpandedChange = { if (!selectionClosed) exerciseExpanded = it },
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedTextField(
                    value = exerciseQuery,
                    onValueChange = { updated ->
                        if (updated.text.length <= TrainingInputLimits.MAX_NAME) {
                            if (!selectionClosed && updated.text != exerciseQuery.text) {
                                exerciseEditing = true
                                exerciseLimit = 4
                            }
                            exerciseQuery = updated
                            if (!selectionClosed) exerciseExpanded = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                        .focusProperties { canFocus = !selectionClosed }
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable)
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                selectionClosed = false
                            }
                        }
                        .onFocusChanged { focus ->
                            if (focus.isFocused && !exerciseFocused && !selectionClosed) {
                                exerciseQuery = exerciseQuery.copy(selection = TextRange(0, exerciseQuery.text.length))
                                exerciseEditing = false
                                exerciseExpanded = true
                            }
                            exerciseFocused = focus.isFocused
                        }
                        .testTag("strength-exercise-selector")
                        .semantics { contentDescription = "Buscar ejercicio por nombre" },
                    singleLine = true,
                    shape = RoundedCornerShape(50),
                    placeholder = { Text("Selecciona un ejercicio…", maxLines = 1) },
                    leadingIcon = { Icon(FoodSearchIcon, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { selectionClosed = false; exerciseExpanded = true }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.primary,
                    ),
                )
                val searchText = if (exerciseEditing) exerciseQuery.text else ""
                val recordedById = remember(state.exercises) { state.exercises.associateBy { it.id } }
                val matches = remember(state.exercises, searchText) {
                    if (searchText.isBlank()) state.exercises.sortedBy { it.name.lowercase() }
                    else searchExerciseCatalog(state.exercises.map { ExerciseCatalogItem(it.id, it.name) }, searchText)
                        .mapNotNull { recordedById[it.id] }
                }
                ExposedDropdownMenu(
                    expanded = exerciseExpanded,
                    onDismissRequest = {
                        exerciseExpanded = false
                        selectionClosed = true
                        exerciseEditing = false
                        exerciseQuery = TextFieldValue(selected?.name.orEmpty())
                        focusManager.clearFocus()
                    },
                    modifier = Modifier.heightIn(max = 240.dp),
                    shape = RoundedCornerShape(12.dp),
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    if (searchText.isNotBlank() && !canSearchExercises(searchText)) {
                        DropdownMenuItem(
                            text = { Text("Escribe al menos dos letras o números.") },
                            enabled = false, onClick = {},
                        )
                    } else if (matches.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text("No hay ejercicios registrados que coincidan.") },
                            enabled = false, onClick = {},
                        )
                    } else {
                        matches.take(exerciseLimit).forEach { exercise ->
                            DropdownMenuItem(
                                modifier = Modifier.testTag("strength-exercise-result-${exercise.id}"),
                                text = { Text(exercise.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                onClick = {
                                    exerciseQuery = TextFieldValue(exercise.name)
                                    exerciseEditing = false
                                    exerciseExpanded = false
                                    selectionClosed = true
                                    focusManager.clearFocus(force = true)
                                    onExerciseSelected(exercise.id)
                                },
                            )
                        }
                        if (matches.size > exerciseLimit) {
                            DropdownMenuItem(
                                text = { Text("Más ejercicios (${matches.size - exerciseLimit})",
                                    color = MaterialTheme.colorScheme.primary) },
                                onClick = { exerciseLimit += 8 },
                            )
                        }
                    }
                }
            }
            if (exerciseEditing && selected != null && exerciseQuery.text != selected.name) {
                Text("Mostrando datos de: ${selected.name}", modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Ver progreso por:", maxLines = 1,
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))) {
                    TrainingPeriod.entries.forEach { period ->
                        val active = state.period == period
                        Box(
                            Modifier.widthIn(min = 52.dp).heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .selectable(selected = active, role = Role.Tab, onClick = { onPeriodSelected(period) })
                                .testTag("strength-period-selector-$period").padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(if (period == TrainingPeriod.WEEK) "Mes" else "Año",
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                if (selected != null && through != null && range != null) {
                    val first = if (state.period == TrainingPeriod.WEEK) selected.firstPerformedOn.withDayOfMonth(1)
                        else selected.firstPerformedOn.withDayOfYear(1)
                    val last = if (state.period == TrainingPeriod.WEEK) through.withDayOfMonth(1) else through.withDayOfYear(1)
                    val dates = remember(first, last, state.period) {
                        generateSequence(last) {
                            if (state.period == TrainingPeriod.WEEK) it.minusMonths(1) else it.minusYears(1)
                        }.takeWhile { it >= first }.toList()
                    }
                    Box {
                        OutlinedButton(onClick = { dateExpanded = true },
                            modifier = Modifier.width(dateSelectorWidth).heightIn(min = 48.dp).testTag("strength-date-selector"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Text(range.format(DateTimeFormatter.ofPattern(
                                if (state.period == TrainingPeriod.WEEK) "MMM uuuu" else "uuuu", ProgressLocale)),
                                modifier = Modifier.weight(1f), maxLines = 1,
                                color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(4.dp))
                            Text("⌄", color = MaterialTheme.colorScheme.primary)
                        }
                        DropdownMenu(
                            expanded = dateExpanded,
                            onDismissRequest = { dateExpanded = false },
                            modifier = Modifier.heightIn(max = 320.dp),
                            shape = RoundedCornerShape(12.dp),
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            dates.forEach { date ->
                                DropdownMenuItem(
                                    text = { Text(date.format(DateTimeFormatter.ofPattern(
                                        if (state.period == TrainingPeriod.WEEK) "MMMM uuuu" else "uuuu", ProgressLocale))) },
                                    onClick = { dateExpanded = false; onRangeSelected(date) },
                                )
                            }
                        }
                    }
                }
                }
            }
            if (state.isLoading) StrengthLoadingStatus(Modifier.padding(top = 6.dp))
            state.progress?.let { progress ->
                val maximum = progress.points.mapNotNull { it.maximumLoad?.value }.maxOrNull()
                val estimate = progress.points.mapNotNull { it.estimatedOneRepMax?.value }.maxOrNull()
                Column(Modifier.fillMaxWidth().padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                    Text("MEJORES MARCAS DEL PERÍODO", modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StrengthBestCard("Carga real", maximum, "Peso registrado", MaterialTheme.colorScheme.primary, Modifier.weight(1f), indicatorOnRight = true)
                        StrengthBestCard("1RM estimado", estimate, "Máximo teórico · 1 rep.", EstimatedStrengthColor, Modifier.weight(1f))
                    }
                }
            }
            }
            }
        }
        when {
            state.isLoading -> {
                if (state.exercises.isEmpty()) StrengthLoadingStatus()
            }
            state.error != null -> {
                Text(state.error, color = MaterialTheme.colorScheme.error)
                OutlinedButton(onClick = onRefresh) { Text("Reintentar") }
            }
            state.exercises.isEmpty() -> {
                Text("Aún no tienes ejercicios registrados.", style = MaterialTheme.typography.bodyLarge)
                Text("Registra tus series en Rutinas para consultar aquí tu evolución.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            state.progress != null -> {
                val progress = state.progress
                val maximum = progress.points.mapNotNull { it.maximumLoad?.value }.maxOrNull()
                val estimate = progress.points.mapNotNull { it.estimatedOneRepMax?.value }.maxOrNull()
                Card(shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text("Carga (kg)", style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("|", style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline)
                            Text(if (state.period == TrainingPeriod.WEEK) "Mejor marca por semana" else "Mejor marca por mes",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (maximum == null && estimate == null) {
                            Text("No hay series registradas para este período.",
                                style = MaterialTheme.typography.bodyMedium)
                        } else {
                            StrengthLineChart(progress, onPointSelected)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                StrengthLegend(StrengthMetric.MAXIMUM_LOAD)
                                StrengthLegend(StrengthMetric.ESTIMATED_ONE_REP_MAX)
                            }
                            Text("Toca un punto para ver la serie original. Desliza para recorrer el gráfico.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                            Row(Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                                val infoColor = MaterialTheme.colorScheme.primary
                                Canvas(Modifier.padding(top = 2.dp).size(20.dp)) {
                                    drawCircle(infoColor, radius = size.minDimension / 2 - 1.dp.toPx(),
                                        style = Stroke(1.5.dp.toPx()))
                                    drawCircle(infoColor, radius = 1.dp.toPx(),
                                        center = androidx.compose.ui.geometry.Offset(center.x, size.height * 0.3f))
                                    drawLine(infoColor,
                                        start = androidx.compose.ui.geometry.Offset(center.x, size.height * 0.47f),
                                        end = androidx.compose.ui.geometry.Offset(center.x, size.height * 0.72f),
                                        strokeWidth = 1.8.dp.toPx())
                                }
                                Text(
                                    if (estimate == null && maximum != null)
                                        "No hay series válidas para estimar 1RM: se necesitan cargas positivas y de 1 a 12 repeticiones."
                                    else "El 1RM se calcula con peso y repeticiones. Es una estimación, no una carga máxima levantada.",
                                    Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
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
private fun StrengthLoadingStatus(modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        Text("Cargando...", style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun StrengthBestCard(label: String, value: BigDecimal?, caption: String, color: Color, modifier: Modifier, indicatorOnRight: Boolean = false) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                if (!indicatorOnRight) Box(Modifier.width(4.dp).height(20.dp).clip(RoundedCornerShape(2.dp)).background(color))
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (indicatorOnRight) Box(Modifier.width(4.dp).height(20.dp).clip(RoundedCornerShape(2.dp)).background(color))
            }
            Text(value?.let { "${formatProgressNumber(it)} kg" } ?: "—",
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(caption, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StrengthLegend(metric: StrengthMetric) {
    val color = if (metric == StrengthMetric.MAXIMUM_LOAD) MaterialTheme.colorScheme.primary else EstimatedStrengthColor
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.size(12.dp)) {
            if (metric == StrengthMetric.MAXIMUM_LOAD) drawCircle(color, 4.dp.toPx())
            else {
                val r = 5.dp.toPx()
                val diamond = Path().apply {
                    moveTo(center.x, center.y - r); lineTo(center.x + r, center.y)
                    lineTo(center.x, center.y + r); lineTo(center.x - r, center.y); close()
                }
                drawPath(diamond, color, style = Stroke(2.dp.toPx()))
            }
        }
        Text(if (metric == StrengthMetric.MAXIMUM_LOAD) "Carga registrada" else metric.label,
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun StrengthPointDetails(point: StrengthChartPoint, onDismiss: () -> Unit) {
    val source = point.measurement.source
    val metricColor = if (point.metric == StrengthMetric.MAXIMUM_LOAD)
        MaterialTheme.colorScheme.primary else EstimatedStrengthColor
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = source.exerciseName,
        text = {
            ProgressDetail("Fecha del registro", source.performedOn.format(
                DateTimeFormatter.ofPattern("d 'de' MMMM 'de' uuuu", ProgressLocale)))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProgressDetail("Indicador", point.metric.label)
                    Text("${formatProgressNumber(point.measurement.value)} kg",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold, color = metricColor)
                }
            }
            Text("Serie registrada", style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            StrengthSourceDetail("Peso utilizado", "${formatProgressNumber(BigDecimal(source.set.weightKg))} kg")
            StrengthSourceDetail("Repeticiones realizadas", source.set.reps.toString())
            StrengthSourceDetail("Número de serie", source.set.number.toString())
            if (point.metric == StrengthMetric.ESTIMATED_ONE_REP_MAX) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = EstimatedStrengthColor.copy(alpha = 0.08f),
                ) {
                    Text("Estimación a partir de esta serie; no representa un levantamiento máximo realizado.",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall, color = EstimatedStrengthColor)
                }
            }
        },
        confirmText = "Cerrar",
        onConfirm = onDismiss,
        dismissText = null,
    )
}

@Composable
private fun StrengthSourceDetail(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun ProgressDetail(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
    }
}

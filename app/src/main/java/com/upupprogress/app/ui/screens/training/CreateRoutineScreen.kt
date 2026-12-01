package com.upupprogress.app.ui.screens.training

import com.upupprogress.app.ui.components.AppAlertDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.background
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import com.upupprogress.app.ui.screens.nutrition.FoodSearchIcon
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.upupprogress.app.ui.theme.UpUpProgressTheme
import com.upupprogress.app.data.model.*

@Composable
fun CreateRoutineScreen(
    draft: RoutineDraft,
    catalog: List<ExerciseCatalogItem>,
    isSaving: Boolean,
    error: String?,
    onNameChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onPutExercise: (PlannedExercise) -> Unit,
    onRemoveExercise: (String) -> Unit,
    onMoveExercise: (String, String) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    editingLocked: Boolean = false,
    isEditingRoutine: Boolean = false,
) {
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var exerciseDialog by rememberSaveable { mutableStateOf(false) }
    var routineInfoDialog by rememberSaveable(draft.id) { mutableStateOf(false) }
    var removingId by rememberSaveable { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val dragScope = rememberCoroutineScope()
    var autoScrollJob by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(Unit) { onDispose { autoScrollJob?.cancel() } }

    LazyColumn(
        modifier = modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .imePadding(),
        state = listState, contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(if (isEditingRoutine) "Modifica tu rutina. Los entrenamientos ya iniciados conservarán sus ejercicios y registros."
                else "Elige tus ejercicios y define sus series, repeticiones y orden.",
                style = MaterialTheme.typography.bodyMedium)
        }
        if (isEditingRoutine) item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            draft.name, modifier = Modifier.weight(1f).padding(top = 18.dp),
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                        )
                        OutlinedIconButton(
                            onClick = { routineInfoDialog = true },
                            enabled = !isSaving && !editingLocked,
                            modifier = Modifier.size(48.dp),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(
                                1.dp, if (!isSaving && !editingLocked) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            colors = IconButtonDefaults.outlinedIconButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                        ) {
                            Icon(editExerciseIcon, contentDescription = "Editar nombre y descripción de la rutina")
                        }
                    }
                    draft.description.takeIf { it.isNotBlank() }?.let {
                        Text(it, modifier = Modifier.padding(horizontal = 16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                    Text(
                        "${draft.exercises.size} ejercicios · ${draft.exercises.sumOf { it.plannedSets }} series totales",
                        modifier = Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        } else {
            item {
                OutlinedTextField(
                    value = draft.name, onValueChange = onNameChange, enabled = !isSaving && !editingLocked,
                    label = { Text("Nombre del entrenamiento") }, placeholder = { Text("Ej.: Piernas") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                )
            }
            item {
                OutlinedTextField(
                    value = draft.description, onValueChange = onDescriptionChange, enabled = !isSaving && !editingLocked,
                    label = { Text("Descripción (opcional)") }, modifier = Modifier.fillMaxWidth(),
                    minLines = 2, maxLines = 5,
                )
            }
        }
        item {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
        item { Text("Ejercicios", style = MaterialTheme.typography.titleLarge) }
        itemsIndexed(draft.exercises, key = { _, exercise -> exercise.id }) { index, exercise ->
            Card(
                modifier = Modifier.fillMaxWidth()
                    .semantics {
                        customActions = listOfNotNull(
                            if (index > 0) CustomAccessibilityAction("Subir ejercicio") {
                                if (!isSaving && !editingLocked) onMoveExercise(exercise.id, draft.exercises[index - 1].id)
                                !isSaving && !editingLocked
                            } else null,
                            if (index < draft.exercises.lastIndex) CustomAccessibilityAction("Bajar ejercicio") {
                                if (!isSaving && !editingLocked) onMoveExercise(exercise.id, draft.exercises[index + 1].id)
                                !isSaving && !editingLocked
                            } else null,
                        )
                    }
                    .pointerInput(exercise.id, isSaving, editingLocked) {
                        if (!isSaving && !editingLocked) detectDragGesturesAfterLongPress(
                            onDragStart = { offset ->
                                draggingId = exercise.id
                                dragY = (listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == exercise.id }?.offset ?: 0) + offset.y
                                autoScrollJob?.cancel()
                                autoScrollJob = dragScope.launch {
                                    while (isActive && draggingId == exercise.id) {
                                        withFrameNanos { }
                                        val info = listState.layoutInfo
                                        val edge = 48.dp.toPx()
                                        val delta = when {
                                            dragY < info.viewportStartOffset + edge -> -12f
                                            dragY > info.viewportEndOffset - edge -> 12f
                                            else -> 0f
                                        }
                                        if (delta != 0f) {
                                            listState.scrollBy(delta)
                                            val target = listState.layoutInfo.visibleItemsInfo.firstOrNull {
                                                it.key != exercise.id && dragY in it.offset.toFloat()..(it.offset + it.size).toFloat()
                                            }?.key as? String
                                            if (target != null && draft.exercises.any { it.id == target }) onMoveExercise(exercise.id, target)
                                        }
                                    }
                                }
                            },
                            onDragEnd = { draggingId = null; autoScrollJob?.cancel() },
                            onDragCancel = { draggingId = null; autoScrollJob?.cancel() },
                            onDrag = { change, amount ->
                                change.consume()
                                dragY += amount.y
                                val target = listState.layoutInfo.visibleItemsInfo.firstOrNull {
                                    it.key != exercise.id && dragY in it.offset.toFloat()..(it.offset + it.size).toFloat()
                                }?.key as? String
                                if (target != null && draft.exercises.any { it.id == target }) {
                                    onMoveExercise(exercise.id, target)
                                }
                            },
                        )
                    },
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                ),
                colors = CardDefaults.cardColors(
                    containerColor = if (draggingId == exercise.id) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surface,
                ),
            ) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 10.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Row(
                            Modifier.weight(1f).padding(top = 4.dp),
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
                                        (index + 1).toString(),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(exercise.name, style = MaterialTheme.typography.titleMedium)
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                )
                                Text(
                                    "${exercise.plannedSets} series · ${exercise.plannedReps} reps",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedIconButton(
                                onClick = { editingId = exercise.id; exerciseDialog = true },
                                enabled = !isSaving && !editingLocked,
                                modifier = Modifier.size(48.dp),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(
                                    1.dp, if (!isSaving && !editingLocked) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant,
                                ),
                                colors = IconButtonDefaults.outlinedIconButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                            ) {
                                Icon(editExerciseIcon, contentDescription = "Editar ${exercise.name}")
                            }
                            FilledIconButton(
                                onClick = { removingId = exercise.id },
                                enabled = !isSaving && !editingLocked,
                                modifier = Modifier.size(48.dp),
                                shape = RoundedCornerShape(8.dp),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError,
                                ),
                            ) {
                                Icon(deleteTrainingItemIcon, contentDescription = "Quitar ${exercise.name}")
                            }
                        }
                    }
                }
            }
        }
        if (draft.exercises.size >= 2) item {
            Text(
                "Puede cambiar el orden de los ejercicios seleccionados arrastrando el ejercicio con el dedo.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        item {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
        item {
            OutlinedButton(
                onClick = { editingId = null; exerciseDialog = true },
                enabled = !isSaving && !editingLocked && draft.exercises.size < TrainingInputLimits.MAX_EXERCISES,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text("+ Añadir ejercicio") }
        }
        error?.let { message -> item { Text(message, color = MaterialTheme.colorScheme.error) } }
        item {
            Button(
                onClick = onSave, enabled = draft.isValid && !isSaving,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(if (isSaving) "Guardando…" else if (isEditingRoutine) "Guardar cambios" else "Guardar rutina") }
        }
        item { TextButton(onClick = onCancel, enabled = !isSaving, modifier = Modifier.fillMaxWidth()) { Text("Cancelar") } }
    }

    if (routineInfoDialog && isEditingRoutine) {
        RoutineInformationDialog(
            draft = draft, enabled = !isSaving && !editingLocked,
            onDismiss = { routineInfoDialog = false },
            onApply = { name, description ->
                onNameChange(name)
                onDescriptionChange(description)
                routineInfoDialog = false
            },
        )
    }
    if (exerciseDialog) {
        key(editingId) {
            RoutineExerciseDialog(
                initial = draft.exercises.firstOrNull { it.id == editingId }, catalog = catalog,
                onCancel = { exerciseDialog = false },
                onAccept = { onPutExercise(it); exerciseDialog = false },
            )
        }
    }
    removingId?.let { id ->
        val exercise = draft.exercises.firstOrNull { it.id == id }
        if (exercise != null) AppAlertDialog(
            onDismissRequest = { removingId = null },
            title = "Quitar ejercicio",
            text = { Text("¿Realmente desea quitar el ejercicio ${exercise.name}?") },
            confirmText = "Aceptar", onConfirm = { onRemoveExercise(id); removingId = null },
            destructive = true,
        )
    }
}


@Composable
private fun RoutineInformationDialog(
    draft: RoutineDraft,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onApply: (String, String) -> Unit,
) {
    var name by rememberSaveable(draft.id) { mutableStateOf(draft.name) }
    var description by rememberSaveable(draft.id) { mutableStateOf(draft.description) }
    val validName = name.trim().length in 1..TrainingInputLimits.MAX_NAME
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar rutina") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= TrainingInputLimits.MAX_NAME) name = it },
                    label = { Text("Nombre del entrenamiento") },
                    singleLine = true, enabled = enabled,
                    isError = !validName,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= TrainingInputLimits.MAX_DESCRIPTION) description = it },
                    label = { Text("Descripción (opcional)") },
                    minLines = 2, maxLines = 5, enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onApply(name.trim(), description) },
                enabled = enabled && validName,
            ) { Text("Aplicar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

private fun exerciseActionIcon(name: String, draw: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        path(
            fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        ) { draw() }
    }.build()

internal val editExerciseIcon = exerciseActionIcon("EditExercise") {
    moveTo(4f, 16f)
    lineTo(15f, 5f)
    lineTo(19f, 9f)
    lineTo(8f, 20f)
    lineTo(4f, 20f)
    close()
    moveTo(13f, 7f)
    lineTo(17f, 11f)
}

internal val deleteTrainingItemIcon = exerciseActionIcon("DeleteExercise") {
    moveTo(4f, 6f)
    horizontalLineTo(20f)
    moveTo(9f, 6f)
    verticalLineTo(3f)
    horizontalLineTo(15f)
    verticalLineTo(6f)
    moveTo(6f, 6f)
    lineTo(7f, 21f)
    horizontalLineTo(17f)
    lineTo(18f, 6f)
    moveTo(10f, 10f)
    verticalLineTo(17f)
    moveTo(14f, 10f)
    verticalLineTo(17f)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoutineExerciseDialog(
    initial: PlannedExercise?,
    catalog: List<ExerciseCatalogItem>,
    onCancel: () -> Unit,
    onAccept: (PlannedExercise) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var selectedExerciseId by rememberSaveable { mutableStateOf(initial?.exerciseId) }
    var showResults by rememberSaveable { mutableStateOf(initial?.exerciseId == null) }
    var resultLimit by rememberSaveable(name) { mutableIntStateOf(4) }
    var sets by rememberSaveable { mutableStateOf(initial?.plannedSets?.toString().orEmpty()) }
    var reps by rememberSaveable { mutableStateOf(initial?.plannedReps?.toString().orEmpty()) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val setsFocus = remember { FocusRequester() }
    val repsFocus = remember { FocusRequester() }
    val focusScope = rememberCoroutineScope()
    fun focusSeries() {
        focusScope.launch {
            withFrameNanos { }
            setsFocus.requestFocus()
            keyboard?.show()
        }
    }
    val matches = remember(catalog, name) { searchExerciseCatalog(catalog, name) }
    val canSearch = canSearchExercises(name)
    val search = { resultLimit = maxOf(resultLimit, 8); showResults = true }
    val expanded = showResults && canSearch
    val setsNumber = sets.toIntOrNull()
    val repsNumber = reps.toIntOrNull()
    val valid = name.trim().length in 1..TrainingInputLimits.MAX_NAME &&
        setsNumber != null && setsNumber in 1..TrainingInputLimits.MAX_SETS &&
        repsNumber != null && repsNumber in 1..TrainingInputLimits.MAX_REPS
    AppAlertDialog(
        onDismissRequest = onCancel,
        title = if (initial == null) "Añadir ejercicio" else "Editar ejercicio",
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LaunchedEffect(Unit) {
                    if (initial != null) {
                        showResults = false
                        setsFocus.requestFocus()
                        keyboard?.show()
                    }
                }
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { showResults = it },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            if (it.length <= TrainingInputLimits.MAX_NAME) {
                                name = it
                                selectedExerciseId = null
                                showResults = true
                            }
                        },
                        placeholder = { Text("Nombre del ejercicio", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        shape = RoundedCornerShape(percent = 50),
                        leadingIcon = { Icon(FoodSearchIcon, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth()
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable)
                            .semantics { contentDescription = "Buscar ejercicio por nombre" },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { if (canSearch) search() }),
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { showResults = false },
                        modifier = Modifier.heightIn(max = 240.dp),
                        shape = RoundedCornerShape(12.dp),
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        if (matches.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("Sin coincidencias. Puedes usar este nombre como ejercicio propio.",
                                    style = MaterialTheme.typography.bodyMedium) },
                                enabled = false,
                                onClick = {},
                            )
                        } else {
                            matches.take(resultLimit).forEach { match ->
                                DropdownMenuItem(
                                    text = { Text(match.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                    onClick = {
                                        name = match.name
                                        selectedExerciseId = match.id
                                        showResults = false
                                        focusSeries()
                                    },
                                )
                            }
                            if (matches.size > resultLimit) {
                                DropdownMenuItem(
                                    text = { Text("Más ejercicios (${matches.size - resultLimit})",
                                        color = MaterialTheme.colorScheme.primary) },
                                    onClick = { resultLimit += 8 },
                                )
                            }
                        }
                    }
                }
                if (selectedExerciseId != null && !showResults) {
                    Text("Ejercicio seleccionado", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary)
                } else if (name.isNotBlank() && !canSearch) {
                    Text("Escribe al menos dos letras o números para buscar.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    RoutineExerciseCount(
                        value = sets, onValueChange = { sets = it }, label = "Series",
                        maximum = TrainingInputLimits.MAX_SETS, maxDigits = 2,
                        focusRequester = setsFocus, imeAction = ImeAction.Next,
                        onKeyboardAction = { repsFocus.requestFocus() },
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("×", style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        RoutineExerciseCount(
                            value = reps, onValueChange = { reps = it }, label = "Repeticiones",
                            maximum = TrainingInputLimits.MAX_REPS, maxDigits = 4,
                            focusRequester = repsFocus, imeAction = ImeAction.Done,
                            onKeyboardAction = { focusManager.clearFocus(); keyboard?.hide() },
                        )
                    }
                }
                Text(
                    "Series: 1–${TrainingInputLimits.MAX_SETS} · Repeticiones: 1–${TrainingInputLimits.MAX_REPS}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmText = if (initial == null) "Agregar" else "Guardar cambios",
        confirmEnabled = valid,
        onConfirm = {
            onAccept(routineExerciseFromInput(
                initial, catalog, name, selectedExerciseId,
                requireNotNull(setsNumber), requireNotNull(repsNumber),
            ))
        },
    )
}

@Composable
private fun RoutineExerciseCount(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    maximum: Int,
    maxDigits: Int,
    focusRequester: FocusRequester,
    imeAction: ImeAction,
    onKeyboardAction: () -> Unit,
) {
    var input by remember { mutableStateOf(TextFieldValue(value)) }
    var focused by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val textStyle = MaterialTheme.typography.bodyLarge.copy(
        color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center,
    )
    val textWidth = rememberTextMeasurer().measure(
        input.text.ifEmpty { "—" }, textStyle, maxLines = 1,
    ).size.width
    val fieldWidth = (with(LocalDensity.current) { textWidth.toDp() } + 32.dp).coerceAtLeast(48.dp)
    val invalid = value.isNotBlank() && value.toIntOrNull()?.let { it !in 1..maximum } != false
    val borderColor = when {
        invalid -> MaterialTheme.colorScheme.error
        focused -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outline
    }
    LaunchedEffect(value) {
        if (input.text != value) input = TextFieldValue(value, TextRange(value.length))
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = input,
            onValueChange = {
                if (it.text.length <= maxDigits && it.text.all(Char::isDigit)) {
                    input = it
                    onValueChange(it.text)
                }
            },
            modifier = Modifier
                .width(fieldWidth)
                .heightIn(min = 48.dp)
                .focusRequester(focusRequester)
                .onFocusChanged {
                    if (it.isFocused && !focused) input = input.copy(selection = TextRange(0, input.text.length))
                    focused = it.isFocused
                }
                .semantics { contentDescription = label }
                .border(if (focused) 2.dp else 1.dp, borderColor, RoundedCornerShape(8.dp)),
            textStyle = textStyle,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = imeAction),
            keyboardActions = KeyboardActions(
                onNext = { onKeyboardAction() },
                onDone = { onKeyboardAction() },
            ),
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                    if (value.isEmpty()) Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    inner()
                }
            },
        )
        Text(
            label,
            modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp)
                .clickable(role = Role.Button, onClickLabel = "Editar $label") {
                    focusRequester.requestFocus()
                    keyboard?.show()
                }.wrapContentHeight(Alignment.CenterVertically),
            style = MaterialTheme.typography.bodyMedium,
            color = if (invalid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Preview(name = "Ancho de los casilleros", showBackground = true, widthDp = 390)
@Preview(name = "Ancho con texto ampliado", showBackground = true, widthDp = 320, fontScale = 1.3f)
@Composable
private fun RoutineCountWidthPreview() {
    UpUpProgressTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf("1", "10", "1000").forEach { number ->
                RoutineExerciseCount(
                    value = number, onValueChange = {}, label = "Repeticiones",
                    maximum = TrainingInputLimits.MAX_REPS, maxDigits = 4,
                    focusRequester = remember { FocusRequester() },
                    imeAction = ImeAction.Done, onKeyboardAction = {},
                )
            }
        }
    }
}

@Preview(name = "Añadir ejercicio", showBackground = true, widthDp = 390, heightDp = 700)
@Preview(name = "Añadir ejercicio compacto", showBackground = true, widthDp = 320, heightDp = 640, fontScale = 1.3f)
@Composable
private fun AddRoutineExercisePreview() {
    UpUpProgressTheme {
        RoutineExerciseDialog(
            initial = null,
            catalog = emptyList(),
            onCancel = {}, onAccept = {},
        )
    }
}

@Preview(name = "Buscar ejercicios", showBackground = true, widthDp = 390, heightDp = 800)
@Preview(name = "Buscar ejercicios compacto", showBackground = true, widthDp = 320, heightDp = 640, fontScale = 1.3f)
@Composable
private fun ExerciseSearchPreview() {
    UpUpProgressTheme {
        RoutineExerciseDialog(
            initial = PlannedExercise("preview", name = "Press", plannedSets = 3, plannedReps = 10),
            catalog = listOf(
                ExerciseCatalogItem("bench", "Press Banca"),
                ExerciseCatalogItem("incline", "Press inclinado"),
                ExerciseCatalogItem("shoulder", "Press militar"),
            ),
            onCancel = {}, onAccept = {},
        )
    }
}

@Preview(name = "Crear rutina", showBackground = true, widthDp = 390, heightDp = 850)
@Composable
private fun CreateRoutinePreview() {
    UpUpProgressTheme {
        CreateRoutineScreen(
            draft = RoutineDraft(
                id = "preview", name = "Pecho y brazos", description = "Rutina de ejemplo",
                exercises = listOf(
                    PlannedExercise(id = "one", name = "Press de banca", plannedSets = 3, plannedReps = 10),
                    PlannedExercise(id = "two", name = "Press inclinado", plannedSets = 3, plannedReps = 12),
                ),
            ),
            catalog = emptyList(), isSaving = false, error = null,
            onNameChange = {}, onDescriptionChange = {}, onPutExercise = {},
            onRemoveExercise = {}, onMoveExercise = { _, _ -> }, onSave = {}, onCancel = {},
        )
    }
}

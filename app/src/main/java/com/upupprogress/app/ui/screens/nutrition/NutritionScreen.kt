package com.upupprogress.app.ui.screens.nutrition

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.upupprogress.app.data.model.*
import com.upupprogress.app.ui.components.AppAlertDialog
import com.upupprogress.app.ui.components.FoodEntrySkeleton
import com.upupprogress.app.ui.components.NutritionSummaryCard
import com.upupprogress.app.ui.components.NutritionSummarySkeleton
import com.upupprogress.app.ui.components.formatFoodNumber
import com.upupprogress.app.ui.theme.UpUpProgressTheme
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.Instant

private enum class HistoricalFoodAction { ADD, SCAN }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NutritionScreen(
    state: FoodDiaryUiState,
    onDateSelected: (LocalDate) -> Unit,
    onRegisterFood: () -> Unit,
    onScan: () -> Unit,
    onEditFood: (FoodEntry) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var calendarOpen by remember { mutableStateOf(false) }
    var historicalAction by remember(state.selectedDate) { mutableStateOf<HistoricalFoodAction?>(null) }
    fun requestFoodAction(action: HistoricalFoodAction) {
        if (state.selectedDate != state.todayDate) historicalAction = action
        else if (action == HistoricalFoodAction.ADD) onRegisterFood() else onScan()
    }
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 600.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(top = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                NutritionWeekSelector(
                    selectedDate = state.selectedDate,
                    today = state.todayDate,
                    recordedDates = state.recordedDates,
                    onDateSelected = onDateSelected,
                    onOpenCalendar = { calendarOpen = true },
                )
                state.weekError?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onRefresh) { Text("Reintentar indicadores") }
                }
            }
            Column(
                Modifier.fillMaxWidth().background(
                    MaterialTheme.colorScheme.surface,
                    RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                ),
            ) {
                Crossfade(
                    targetState = state.isLoading && state.selectedDay == null,
                    animationSpec = tween(280),
                    label = "Resumen nutricional",
                ) { waiting ->
                    if (waiting) {
                        NutritionSummarySkeleton(modifier = Modifier.padding(horizontal = 16.dp))
                    } else {
                        NutritionSummaryCard(
                            state.selectedDay?.consumed, state.selectedDay?.targets,
                            modifier = Modifier.padding(horizontal = 16.dp),
                            showBorder = true,
                            singleLineGrams = true,
                        )
                    }
                }
                Column(Modifier.fillMaxWidth().heightIn(min = 300.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Alimentos consumidos",
                                style = MaterialTheme.typography.titleLarge,
                            )
                            OutlinedButton(
                                onClick = { requestFoodAction(HistoricalFoodAction.ADD) },
                                enabled = state.selectedDay != null && !state.isLoading && !state.isSaving,
                                modifier = Modifier.heightIn(min = 28.dp),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    contentColor = MaterialTheme.colorScheme.primary,
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (state.selectedDay != null && !state.isLoading && !state.isSaving)
                                        MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant,
                                ),
                            ) { Text("+ Agregar") }
                        }
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )
                        if (state.isLoading || state.error != null) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                FoodDiaryStatus(state.isLoading, state.error, onRefresh)
                            }
                        }
                        when {
                            state.selectedDay == null && state.isLoading -> repeat(2) { FoodEntrySkeleton() }
                            state.selectedDay == null -> Text("No se pudo consultar esta fecha.")
                            state.selectedDay.entries.isEmpty() -> Text("No hay alimentos registrados para esta fecha.",
                                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            else -> state.selectedDay.entries.forEach { entry ->
                                key(state.selectedDate, entry.id) {
                                    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
                                    AnimatedVisibility(visibleState = visible, enter = fadeIn(tween(280))) {
                                        FoodEntryCard(entry, !state.isLoading && !state.isSaving) { onEditFood(entry) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (state.selectedDay != null && !state.isLoading && !state.isSaving &&
            !state.isLookingUp && state.pendingDate == null && !state.scannerVisible && !calendarOpen
        ) {
            FloatingActionButton(
                onClick = { requestFoodAction(HistoricalFoodAction.SCAN) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).size(56.dp),
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(BarcodeIcon, contentDescription = "Escanear código de barras", modifier = Modifier.size(24.dp))
            }
        }
    }
    if (calendarOpen) {
        val picker = key(state.todayDate) { rememberDatePickerState(
            initialSelectedDateMillis = state.selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = 1900..state.todayDate.year,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate() <= state.todayDate
            },
        ) }
        DatePickerDialog(
            onDismissRequest = { calendarOpen = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let {
                        onDateSelected(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    calendarOpen = false
                }, enabled = picker.selectedDateMillis != null) { Text("Ver fecha") }
            },
            dismissButton = { TextButton(onClick = { calendarOpen = false }) { Text("Cancelar") } },
        ) { DatePicker(picker) }
    }
    historicalAction?.let { action ->
        HistoricalFoodWarning(
            canContinue = state.selectedDay?.date == state.selectedDate && !state.isLoading && !state.isSaving,
            onDismiss = { historicalAction = null },
            onConfirm = {
                historicalAction = null
                if (state.selectedDay?.date == state.selectedDate && !state.isLoading && !state.isSaving) {
                    if (action == HistoricalFoodAction.ADD) onRegisterFood() else onScan()
                }
            },
        )
    }
}

@Composable
private fun HistoricalFoodWarning(
    canContinue: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = "Agregar en otra fecha",
        text = { Text("El alimento que registrarás no corresponde a la fecha de hoy. ¿Deseas continuar?") },
        confirmText = "Continuar",
        onConfirm = onConfirm,
        dismissText = "Volver",
        confirmEnabled = canContinue,
    )
}

@Composable
fun FoodDiaryStatus(isLoading: Boolean, error: String?, onRefresh: () -> Unit) {
    if (isLoading) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text("Cargando alimentos…", style = MaterialTheme.typography.bodySmall)
        }
    }
    error?.let {
        Text(it, color = MaterialTheme.colorScheme.error)
        TextButton(onClick = onRefresh, enabled = !isLoading) { Text("Reintentar") }
    }
}

@Composable
private fun FoodEntryCard(entry: FoodEntry, enabled: Boolean, onClick: () -> Unit) {
    val consumed = entry.consumed
    // El redondeo afecta solo la etiqueta; los cálculos conservan sus decimales.
    val calories = formatFoodNumber(consumed.calories?.setScale(0, RoundingMode.HALF_UP))
    val calorieStyle = MaterialTheme.typography.titleLarge.copy(
        fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold,
    )
    val textMeasurer = rememberTextMeasurer()
    val calorieWidth = with(LocalDensity.current) { 50.dp.roundToPx() }
    val measuredWidth = textMeasurer.measure(calories, calorieStyle, softWrap = false, maxLines = 1).size.width
    val calorieScale = (calorieWidth.toFloat() / measuredWidth.coerceAtLeast(1)).coerceAtMost(1f)
    Card(
        onClick = onClick, enabled = enabled,
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, Color(0xFFFFD8C4)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(72.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(5.dp, MaterialTheme.colorScheme.primary),
            ) {
                Column(
                    Modifier.padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        calories,
                        style = calorieStyle,
                        fontSize = calorieStyle.fontSize * calorieScale,
                        lineHeight = calorieStyle.lineHeight * calorieScale,
                        softWrap = false, maxLines = 1,
                    )
                    Text("kcal", style = MaterialTheme.typography.bodyMedium,
                        fontSize = 11.sp, lineHeight = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Box(Modifier.weight(1f)) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(entry.name, modifier = Modifier.padding(end = 48.dp),
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${entry.meal.label} · ${formatFoodNumber(entry.quantity)} ${entry.unit}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FoodMacro("Proteínas", consumed.protein, Color(0xFF4285F4))
                        FoodMacro("Carbs", consumed.carbs, Color(0xFF2E7D32))
                        FoodMacro("Grasas", consumed.fat, Color(0xFFF9A825))
                    }
                }
                IconButton(
                    onClick = onClick, enabled = enabled,
                    modifier = Modifier.align(Alignment.TopEnd).size(48.dp).semantics {
                        contentDescription = "Editar o eliminar ${entry.name}"
                    },
                ) {
                    val iconColor = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.outline
                    Canvas(Modifier.size(24.dp).offset(y = (-14).dp)) {
                        listOf(0.2f, 0.5f, 0.8f).forEach { x ->
                            drawCircle(iconColor, 1.5.dp.toPx(), Offset(size.width * x, center.y))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FoodMacro(label: String, grams: BigDecimal?, color: Color) {
    Column(
        Modifier.width(IntrinsicSize.Max).widthIn(min = 76.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = buildAnnotatedString {
                append("$label ")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append("${formatFoodNumber(grams)} g")
                }
            },
            style = MaterialTheme.typography.bodyMedium, fontSize = 11.sp,
            color = Color.Black,
        )
        Box(Modifier.fillMaxWidth().height(4.dp).background(
            if (grams != null) color else MaterialTheme.colorScheme.outlineVariant,
            RoundedCornerShape(50),
        ))
    }
}

@Preview(name = "Alimentos consumidos", showBackground = true, widthDp = 390)
@Preview(name = "Alimentos consumidos compacto", showBackground = true, widthDp = 320, fontScale = 1.3f)
@Composable
private fun FoodEntryCardPreview() {
    val entry = FoodEntry(
        "preview", "preview", "oats", LocalDate.of(2026, 12, 2), MealType.SNACK,
        BigDecimal("100"), "g", "Avena con leche",
        FoodNutrients(BigDecimal("300"), BigDecimal("12"), BigDecimal("45"), BigDecimal("8")),
    )
    UpUpProgressTheme {
        Column(
            Modifier.background(MaterialTheme.colorScheme.background).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FoodEntryCard(entry, true, {})
            FoodEntryCard(entry.copy(
                name = "Pan de molde integral con semillas y cereales",
                quantity = BigDecimal("37.5"), meal = MealType.BREAKFAST,
                perHundred = FoodNutrients(BigDecimal("128"), BigDecimal("6.4"), BigDecimal("21.3"), BigDecimal("1.5")),
            ), true, {})
            // 2.499,93 kcal se presenta como 2.500, sin recortar el número.
            FoodEntryCard(entry.copy(quantity = BigDecimal("833.31")), true, {})
        }
    }
}

@Preview(name = "Aviso de alimento en otra fecha", showBackground = true, widthDp = 390, heightDp = 390)
@Preview(name = "Aviso en pantalla compacta", showBackground = true, widthDp = 320, heightDp = 470, fontScale = 1.3f)
@Composable
private fun HistoricalFoodWarningPreview() {
    UpUpProgressTheme {
        HistoricalFoodWarning(true, {}, {})
    }
}

@Preview(name = "Nutrición cargando", showBackground = true, widthDp = 390, heightDp = 850)
@Preview(name = "Nutrición cargando compacta", showBackground = true, widthDp = 320, heightDp = 640, fontScale = 1.3f)
@Composable
private fun NutritionLoadingPreview() {
    UpUpProgressTheme {
        NutritionScreen(
            FoodDiaryUiState(todayDate = LocalDate.of(2026, 11, 8), isLoading = true),
            onDateSelected = {}, onRegisterFood = {}, onScan = {}, onEditFood = {}, onRefresh = {},
        )
    }
}

@Preview(name = "Nutrición con alimentos", showBackground = true, widthDp = 390, heightDp = 850)
@Preview(name = "Nutrición compacta", showBackground = true, widthDp = 320, heightDp = 640, fontScale = 1.3f)
@Composable
private fun NutritionScreenPreview() {
    val date = LocalDate.of(2026, 11, 8)
    val day = FoodDay(date, listOf(
        FoodEntry("example", "preview", "bread", date, MealType.BREAKFAST, BigDecimal("100"), "g",
            "Pan molde castaño integral", FoodNutrients(BigDecimal("128"), BigDecimal("6.40"), BigDecimal("21.30"), BigDecimal("1.50")))
    ), NutritionTargets(2200, BigDecimal("140"), BigDecimal("260"), BigDecimal("70")))
    UpUpProgressTheme {
        NutritionScreen(FoodDiaryUiState(todayDate = date, selectedDay = day, today = day),
            onDateSelected = {}, onRegisterFood = {}, onScan = {}, onEditFood = {}, onRefresh = {})
    }
}

@Preview(name = "Nutrición · Fecha sin alimentos", showBackground = true, widthDp = 390, heightDp = 850)
@Preview(name = "Nutrición · Fecha sin alimentos compacta", showBackground = true, widthDp = 320, heightDp = 850, fontScale = 1.3f)
@Composable
private fun NutritionEmptyDayPreview() {
    val today = LocalDate.of(2026, 11, 8)
    val selectedDate = today.minusDays(1)
    UpUpProgressTheme {
        NutritionScreen(
            FoodDiaryUiState(todayDate = today, selectedDate = selectedDate,
                selectedDay = FoodDay(selectedDate, emptyList(),
                    NutritionTargets(2200, BigDecimal("140"), BigDecimal("260"), BigDecimal("70")))),
            onDateSelected = {}, onRegisterFood = {}, onScan = {}, onEditFood = {}, onRefresh = {},
        )
    }
}

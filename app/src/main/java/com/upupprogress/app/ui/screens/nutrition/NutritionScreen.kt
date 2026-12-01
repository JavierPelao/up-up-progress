package com.upupprogress.app.ui.screens.nutrition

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.upupprogress.app.data.model.*
import com.upupprogress.app.ui.components.NutritionSummaryCard
import com.upupprogress.app.ui.components.formatFoodNumber
import com.upupprogress.app.ui.theme.UpUpProgressTheme
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.Instant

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
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                NutritionSummaryCard(
                    state.selectedDay?.consumed, state.selectedDay?.targets,
                    modifier = Modifier.padding(horizontal = 4.dp),
                    showBorder = true,
                )
                if (state.isLoading || state.error != null) {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        FoodDiaryStatus(state.isLoading, state.error, onRefresh)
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
                                onClick = onRegisterFood,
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
                        when {
                            state.selectedDay == null -> Text(if (state.isLoading) "Cargando alimentos…" else "No se pudo consultar esta fecha.")
                            state.selectedDay.entries.isEmpty() -> Text("No hay alimentos registrados para esta fecha.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            else -> state.selectedDay.entries.forEach { entry ->
                                FoodEntryCard(entry, !state.isLoading && !state.isSaving) { onEditFood(entry) }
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
                onClick = onScan,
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
}

@Composable
fun FoodDiaryStatus(isLoading: Boolean, error: String?, onRefresh: () -> Unit) {
    if (isLoading) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text("Actualizando alimentos…", style = MaterialTheme.typography.bodySmall)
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
    Card(
        onClick = onClick, enabled = enabled,
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(entry.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("${entry.meal.label} · ${formatFoodNumber(entry.quantity)} ${entry.unit}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FoodMacro("P", consumed.protein, Color(0xFF4285F4), Modifier.weight(1f))
                    FoodMacro("C", consumed.carbs, Color(0xFF2E7D32), Modifier.weight(1f))
                    FoodMacro("G", consumed.fat, Color(0xFFF9A825), Modifier.weight(1f))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Calorías", style = MaterialTheme.typography.labelSmall)
                Text(formatFoodNumber(consumed.calories), style = MaterialTheme.typography.titleMedium)
                Text("kcal", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun FoodMacro(label: String, grams: BigDecimal?, color: Color, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("$label: ${formatFoodNumber(grams, 2)} g", style = MaterialTheme.typography.labelSmall)
        Box(Modifier.fillMaxWidth().height(3.dp).background(color))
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

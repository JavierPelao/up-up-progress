package com.upupprogress.app.ui.screens.nutrition

import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.upupprogress.app.data.model.*
import com.upupprogress.app.ui.components.AppAlertDialog
import com.upupprogress.app.ui.components.formatFoodNumber
import com.upupprogress.app.ui.theme.UpUpProgressTheme
import java.math.BigDecimal
import java.time.LocalDate

@Composable
fun FoodProductDialog(
    state: FoodDiaryUiState,
    onQuantityChange: (String) -> Unit,
    onMealChange: (MealType) -> Unit,
    onAdd: () -> Unit,
    onCancel: () -> Unit,
    onManualDraftChange: (ManualFoodDraft) -> Unit = {},
    onDelete: () -> Unit = {},
    onRetryLookup: () -> Unit = {},
) {
    Dialog(
        onDismissRequest = { if (!state.isSaving) onCancel() },
        properties = DialogProperties(dismissOnBackPress = !state.isSaving, dismissOnClickOutside = false,
            usePlatformDefaultWidth = false),
    ) {
        FoodProductContent(state, onQuantityChange, onMealChange, onAdd, onCancel, onManualDraftChange, onDelete, onRetryLookup)
    }
}

/** Compartido por el diálogo y Preview para medir el formulario con el ancho real de cada vista previa. */
@Composable
private fun FoodProductContent(
    state: FoodDiaryUiState,
    onQuantityChange: (String) -> Unit,
    onMealChange: (MealType) -> Unit,
    onAdd: () -> Unit,
    onCancel: () -> Unit,
    onManualDraftChange: (ManualFoodDraft) -> Unit = {},
    onDelete: () -> Unit = {},
    onRetryLookup: () -> Unit = {},
) {
    val product = state.manualDraft?.toProduct() ?: state.product
    val lookupPending = product == null && state.lookupBarcode != null
    val quantity = parseFoodQuantity(state.quantity)
    val values = quantity?.let { product?.perHundred?.forQuantity(it) }
    var mealMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember(state.editingEntry?.id) { mutableStateOf(false) }
        Box(Modifier.fillMaxSize().imePadding().padding(24.dp), contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column {
                    product?.let {
                        Column(
                            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primary)
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            val draft = state.manualDraft
                            if (draft != null) {
                                Text(
                                    "Agregar alimento",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    textAlign = TextAlign.Center,
                                )
                            } else {
                                Text(
                                    it.name?.takeIf(String::isNotBlank) ?: "Producto sin nombre",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                )
                                it.brand?.takeIf(String::isNotBlank)?.let { brand ->
                                    Text(brand, style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimary, textAlign = TextAlign.Center,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                    }
                    Column(
                        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (state.isLookingUp) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator()
                                Text("Consultando producto…", textAlign = TextAlign.Center)
                            }
                        }
                        state.manualDraft?.let { draft ->
                            ManualProductFields(draft, !state.isSaving && !state.saveAttempted, onManualDraftChange)
                            ManualFoodFields(draft, !state.isSaving && !state.saveAttempted, onManualDraftChange)
                        }
                        product?.let {
                            if (state.manualDraft == null) {
                                Text("Valores de referencia por " + (it.basis?.let { basis -> "100 ${basis.unit}" } ?: "medida no definida"))
                            } else {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            OutlinedTextField(
                                value = state.quantity, onValueChange = onQuantityChange,
                                label = { Text("Cantidad consumida (${it.basis?.unit ?: "g/ml"})") },
                                enabled = !state.isSaving && !state.saveAttempted, singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                isError = quantity == null,
                                supportingText = if (quantity == null) { { Text("Ingresa una cantidad mayor que cero, con hasta dos decimales.") } } else null,
                            )
                            Text("Para la cantidad (${it.basis?.unit ?: "g/ml"}) seleccionada",
                                style = MaterialTheme.typography.titleSmall)
                            listOf(
                                MaterialTheme.colorScheme.primary to "Calorías: ${formatFoodNumber(values?.calories)} kcal",
                                Color(0xFF4285F4) to "Proteínas: ${formatFoodNumber(values?.protein, 2)} g",
                                Color(0xFF2E7D32) to "Carbohidratos: ${formatFoodNumber(values?.carbs, 2)} g",
                                Color(0xFFF9A825) to "Grasas: ${formatFoodNumber(values?.fat, 2)} g",
                            ).forEach { (color, label) ->
                                Row(verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(Modifier.size(8.dp).background(color, CircleShape))
                                    Text(label)
                                }
                            }
                            Box {
                                OutlinedButton(onClick = { mealMenu = true }, enabled = !state.isSaving && !state.saveAttempted,
                                    modifier = Modifier.fillMaxWidth()) { Text("Comida: ${state.meal.label}") }
                                DropdownMenu(expanded = mealMenu, onDismissRequest = { mealMenu = false }) {
                                    MealType.entries.forEach { meal ->
                                        DropdownMenuItem(text = { Text(meal.label) }, onClick = {
                                            onMealChange(meal); mealMenu = false
                                        })
                                    }
                                }
                            }
                            state.manualDraft?.let { draft ->
                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                )
                                Text("¿Quieres compartir este producto con la comunidad?",
                                    style = MaterialTheme.typography.titleSmall)
                                Text("Ayudarás a otros usuarios a encontrar alimentos más rápido. Revisaremos el producto antes de publicarlo.",
                                    style = MaterialTheme.typography.bodyMedium)
                                Row(Modifier.fillMaxWidth().selectableGroup()) {
                                    listOf(true to "Sí", false to "No").forEach { (share, label) ->
                                        Row(
                                            Modifier.weight(1f).heightIn(min = 48.dp)
                                                .selectable(
                                                    selected = draft.contributionRequested == share,
                                                    enabled = !state.isSaving && !state.saveAttempted,
                                                    role = Role.RadioButton,
                                                    onClick = { onManualDraftChange(draft.copy(contributionRequested = share)) },
                                                ),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            RadioButton(selected = draft.contributionRequested == share,
                                                onClick = null, enabled = !state.isSaving && !state.saveAttempted)
                                            Text(label)
                                        }
                                    }
                                }
                            }
                            if (!it.canRecord && state.editingEntry == null && state.manualDraft == null) Text(
                                "Falta el nombre, la base de medida o algún valor nutricional. No se puede calcular y guardar este producto todavía.",
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        state.dialogError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        if (state.isSaving) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    if (state.isDeleting) "Eliminando alimento…" else "Guardando alimento…",
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = if (lookupPending) onRetryLookup else onAdd,
                            enabled = if (lookupPending) {
                                state.canRetryLookup && !state.isLookingUp && !state.isSaving
                            } else {
                                (state.editingEntry != null || product?.canRecord == true) &&
                                    state.manualDraft?.canRecord != false && quantity != null &&
                                    !state.isLookingUp && !state.isSaving && !state.isDeleting
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = if (state.editingEntry != null) 4.dp else 12.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) {
                            if (lookupPending) {
                                Text("Reintentar", textAlign = TextAlign.Center)
                            } else if (state.editingEntry != null) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    itemVerticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(SaveFoodIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text("Guardar", textAlign = TextAlign.Center)
                                }
                            } else {
                                Text("Agregar alimento", textAlign = TextAlign.Center)
                            }
                        }
                        OutlinedButton(
                            onClick = onCancel, enabled = !state.isSaving,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.primary,
                            ),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (!state.isSaving) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            contentPadding = PaddingValues(horizontal = if (state.editingEntry != null) 4.dp else 8.dp, vertical = 8.dp),
                        ) { Text("Cancelar") }
                        if (state.editingEntry != null) {
                            OutlinedIconButton(
                                onClick = { confirmDelete = true },
                                enabled = !state.isSaving && (!state.saveAttempted || state.isDeleting),
                                modifier = Modifier.size(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = IconButtonDefaults.outlinedIconButtonColors(
                                    contentColor = MaterialTheme.colorScheme.primary),
                                border = androidx.compose.foundation.BorderStroke(1.dp,
                                    if (!state.isSaving && (!state.saveAttempted || state.isDeleting))
                                        MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Icon(DeleteFoodIcon, contentDescription = "Eliminar alimento", modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }
            }
        }
    if (confirmDelete && state.editingEntry != null) {
        AppAlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = "¿Eliminar alimento?",
            text = { Text("Se eliminará «${state.editingEntry.name}» de este día y se actualizarán los totales.") },
            confirmText = "Eliminar", onConfirm = { confirmDelete = false; onDelete() },
            destructive = true,
        )
    }
}

private val SaveFoodIcon = ImageVector.Builder("SaveFood", 24.dp, 24.dp, 24f, 24f).apply {
    path(fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f) {
        moveTo(4f, 3f); lineTo(17f, 3f); lineTo(21f, 7f)
        lineTo(21f, 21f); lineTo(3f, 21f); lineTo(3f, 3f); close()
        moveTo(7f, 3f); lineTo(7f, 9f); lineTo(16f, 9f); lineTo(16f, 3f)
        moveTo(7f, 21f); lineTo(7f, 14f); lineTo(17f, 14f); lineTo(17f, 21f)
    }
}.build()

private val DeleteFoodIcon = ImageVector.Builder("DeleteFood", 24.dp, 24.dp, 24f, 24f).apply {
    path(fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f) {
        moveTo(4f, 6f); lineTo(20f, 6f)
        moveTo(9f, 6f); lineTo(9f, 3f); lineTo(15f, 3f); lineTo(15f, 6f)
        moveTo(6f, 6f); lineTo(7f, 21f); lineTo(17f, 21f); lineTo(18f, 6f)
        moveTo(10f, 10f); lineTo(10f, 17f)
        moveTo(14f, 10f); lineTo(14f, 17f)
    }
}.build()

@Composable
private fun ManualProductFields(draft: ManualFoodDraft, enabled: Boolean, onChange: (ManualFoodDraft) -> Unit) {
    OutlinedTextField(
        value = draft.name, onValueChange = { onChange(draft.copy(name = it)) },
        label = { Text("Nombre del producto") },
        enabled = enabled, modifier = Modifier.fillMaxWidth(), singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
            disabledContainerColor = Color.White,
        ),
    )
    OutlinedTextField(
        value = draft.brand, onValueChange = { onChange(draft.copy(brand = it)) },
        label = { Text(if (draft.contributionRequested) "Marca (obligatoria)" else "Marca (opcional)") },
        isError = draft.contributionRequested && draft.brand.isBlank(),
        supportingText = if (draft.contributionRequested && draft.brand.isBlank()) {
            { Text("Ingresa la marca para compartir este producto.") }
        } else null,
        enabled = enabled, modifier = Modifier.fillMaxWidth(), singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
            disabledContainerColor = Color.White,
        ),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManualFoodFields(draft: ManualFoodDraft, enabled: Boolean, onChange: (ManualFoodDraft) -> Unit) {
    Text("Valores de referencia por 100 ${draft.basis.unit}", style = MaterialTheme.typography.bodyLarge)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        NutritionBasis.entries.forEach { basis ->
            FilterChip(
                selected = draft.basis == basis, enabled = enabled,
                onClick = { onChange(draft.copy(basis = basis)) },
                label = { Text("Por 100 ${basis.unit}") },
            )
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fieldWidth = if (maxWidth >= 292.dp) (maxWidth - 12.dp) / 2 else maxWidth
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            maxItemsInEachRow = 2,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ManualNutrientField("Calorías", "kcal", draft.calories, enabled,
                Modifier.width(fieldWidth)) { onChange(draft.copy(calories = it)) }
            ManualNutrientField("Proteínas", "g", draft.protein, enabled,
                Modifier.width(fieldWidth)) { onChange(draft.copy(protein = it)) }
            ManualNutrientField("Carbohidratos", "g", draft.carbs, enabled,
                Modifier.width(fieldWidth)) { onChange(draft.copy(carbs = it)) }
            ManualNutrientField("Grasas", "g", draft.fat, enabled,
                Modifier.width(fieldWidth)) { onChange(draft.copy(fat = it)) }
        }
    }
}

@Composable
private fun ManualNutrientField(
    label: String, unit: String, value: String, enabled: Boolean, modifier: Modifier, onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value, onValueChange = onChange,
        label = { Text(label, style = MaterialTheme.typography.bodySmall) },
        suffix = { Text(unit) },
        enabled = enabled, modifier = modifier, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        isError = value.isNotEmpty() && parseFoodNutrient(value) == null,
    )
}

@Preview(name = "Editar consumo", showBackground = true, backgroundColor = 0xFF666666, widthDp = 390, heightDp = 850)
@Preview(name = "Editar consumo compacto", showBackground = true, backgroundColor = 0xFF666666, widthDp = 320, heightDp = 640, fontScale = 1.3f)
@Composable
private fun FoodEditPreview() {
    val entry = FoodEntry("preview", "preview", "product", LocalDate.of(2026, 11, 23),
        MealType.LUNCH, BigDecimal("150"), "g", "Arroz integral",
        FoodNutrients(BigDecimal("130"), BigDecimal("2.7"), BigDecimal("28"), BigDecimal("0.3")))
    UpUpProgressTheme {
        FoodProductContent(
            state = FoodDiaryUiState(
                editingEntry = entry, pendingDate = entry.date, quantity = "150", meal = entry.meal,
                product = FoodProduct(entry.productId, null, entry.name, null,
                    NutritionBasis.PER_100_GRAMS, entry.perHundred),
            ),
            onQuantityChange = {}, onMealChange = {}, onAdd = {}, onCancel = {}, onDelete = {},
        )
    }
}

@Preview(name = "Alimento manual", showBackground = true, backgroundColor = 0xFF666666, widthDp = 390, heightDp = 850)
@Preview(name = "Alimento manual compacto", showBackground = true, backgroundColor = 0xFF666666, widthDp = 320, heightDp = 640, fontScale = 1.3f)
@Composable
private fun ManualFoodPreview() {
    UpUpProgressTheme {
        FoodProductContent(
            state = FoodDiaryUiState(
                pendingDate = LocalDate.of(2026, 11, 19),
                manualDraft = ManualFoodDraft("preview", "Leche entera", "Marca de ejemplo",
                    NutritionBasis.PER_100_MILLILITERS, "80", "3,2", "4,8", "4,5"),
                quantity = "250",
            ),
            onQuantityChange = {}, onMealChange = {}, onAdd = {}, onCancel = {},
        )
    }
}

@Preview(name = "Colaborar sin marca", showBackground = true, backgroundColor = 0xFF666666, widthDp = 390, heightDp = 1400)
@Composable
private fun ManualFoodContributionPreview() {
    UpUpProgressTheme {
        FoodProductContent(
            state = FoodDiaryUiState(
                manualDraft = ManualFoodDraft("preview", "Leche entera",
                    calories = "80", protein = "3.2", carbs = "4.8", fat = "4.5",
                    contributionRequested = true),
                quantity = "250",
            ),
            onQuantityChange = {}, onMealChange = {}, onAdd = {}, onCancel = {},
        )
    }
}

@Preview(name = "Confirmar alimento", showBackground = true, widthDp = 390, heightDp = 850)
@Preview(name = "Confirmar alimento texto grande", showBackground = true, widthDp = 390, heightDp = 850, fontScale = 1.3f)
@Composable
private fun FoodProductPreview() {
    UpUpProgressTheme {
        FoodProductDialog(
            FoodDiaryUiState(
                pendingDate = LocalDate.of(2026, 11, 8),
                product = FoodProduct(null, "1234567890123", "Leche natural entera", "Marca de ejemplo",
                    NutritionBasis.PER_100_MILLILITERS, FoodNutrients(BigDecimal("80"), BigDecimal("3.2"), BigDecimal("4.8"), BigDecimal("4.5"))),
                quantity = "100", meal = MealType.SNACK,
            ),
            onQuantityChange = {}, onMealChange = {}, onAdd = {}, onCancel = {},
        )
    }
}

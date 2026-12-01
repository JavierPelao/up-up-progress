package com.upupprogress.app.ui.screens.nutrition

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.upupprogress.app.data.model.*
import com.upupprogress.app.ui.components.AppHeader
import com.upupprogress.app.ui.theme.UpUpProgressTheme
import java.math.BigDecimal
import java.time.LocalDate

@Composable
fun AddFoodScreen(
    diaryState: FoodDiaryUiState,
    searchState: FoodSearchState,
    onScan: () -> Unit,
    onManual: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSelect: (FoodSearchItem) -> Unit,
    onRetryLocal: () -> Unit,
    onMoreLocal: () -> Unit,
    onMoreExternal: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = diaryState.selectedDay != null && !diaryState.isLoading &&
        !diaryState.isSaving && diaryState.pendingDate == null && !diaryState.scannerVisible
    Box(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = 600.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(vertical = 0.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (diaryState.isLoading || diaryState.error != null) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    FoodDiaryStatus(diaryState.isLoading, diaryState.error, onRefresh)
                }
            }
            FoodSearchPanel(
                state = searchState, enabled = enabled,
                onQueryChange = onQueryChange, onSearch = onSearch, onSelect = onSelect,
                onRetryLocal = onRetryLocal, onMoreLocal = onMoreLocal, onMoreExternal = onMoreExternal,
                entryActions = {
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onScan, enabled = enabled,
                            modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 32.dp),
                            shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) {
                            Icon(BarcodeIcon, contentDescription = null, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Escanear código de barra", modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                        }
                        OutlinedButton(
                            onClick = onManual, enabled = enabled,
                            modifier = Modifier.weight(0.7f).fillMaxHeight().heightIn(min = 32.dp),
                            shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        ) {
                            Icon(ManualFoodIcon, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Agregar manual", modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                        }
                    }
                },
            )
        }
    }
}

private val ManualFoodIcon = ImageVector.Builder("ManualFood", 24.dp, 24.dp, 24f, 24f).apply {
    path(
        fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.7f,
        strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    ) {
        moveTo(13f, 3f)
        lineTo(4f, 3f)
        lineTo(4f, 21f)
        lineTo(18f, 21f)
        lineTo(18f, 17f)
        moveTo(7f, 7f)
        lineTo(10f, 7f)
        moveTo(7f, 11f)
        lineTo(9f, 11f)
        moveTo(10f, 17f)
        lineTo(11f, 13f)
        lineTo(20f, 4f)
        lineTo(23f, 7f)
        lineTo(14f, 16f)
        close()
        moveTo(18f, 6f)
        lineTo(21f, 9f)
    }
}.build()

internal val BarcodeIcon = ImageVector.Builder("Barcode", 24.dp, 24.dp, 24f, 24f).apply {
    path(fill = SolidColor(Color.Black)) {
        listOf(2f to 2f, 6f to 1f, 9f to 2f, 13f to 1f, 16f to 2f, 20f to 2f).forEach { (x, width) ->
            moveTo(x, 4f)
            lineTo(x + width, 4f)
            lineTo(x + width, 20f)
            lineTo(x, 20f)
            close()
        }
    }
}.build()

@Preview(name = "Agregar alimento", showBackground = true, widthDp = 390, heightDp = 850)
@Preview(name = "Agregar alimento compacto", showBackground = true, widthDp = 320, heightDp = 700, fontScale = 1.3f)
@Composable
private fun AddFoodPreview() {
    val product = FoodProduct("preview", null, "Leche natural entera", "Marca de ejemplo",
        NutritionBasis.PER_100_MILLILITERS,
        FoodNutrients(BigDecimal("80"), BigDecimal("3.2"), BigDecimal("4.8"), BigDecimal("4.5")))
    UpUpProgressTheme {
        Column {
            AppHeader(title = "Agregar alimento", onBack = {})
            AddFoodScreen(
                diaryState = FoodDiaryUiState(
                    showAddFood = true, selectedDay = FoodDay(LocalDate.of(2026, 11, 23), emptyList(), null)),
                searchState = FoodSearchState(query = "Leche", local = listOf(product),
                    external = listOf(product.copy(id = null, barcode = "0012345678905",
                        name = "Leche semidescremada", brand = "Otra marca")),
                    localSearched = true, externalSearched = true),
                onScan = {}, onManual = {}, onQueryChange = {}, onSearch = {}, onSelect = {},
                onRetryLocal = {}, onMoreLocal = {}, onMoreExternal = {}, onRefresh = {},
                modifier = Modifier.weight(1f),
            )
        }
    }
}

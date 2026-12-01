package com.upupprogress.app.ui.screens.nutrition

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.upupprogress.app.data.model.*
import com.upupprogress.app.ui.theme.UpUpProgressTheme
import java.math.BigDecimal

@Composable
fun FoodSearchPanel(
    state: FoodSearchState,
    enabled: Boolean,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSelect: (FoodSearchItem) -> Unit,
    onRetryLocal: () -> Unit,
    onMoreLocal: () -> Unit,
    onMoreExternal: () -> Unit,
    entryActions: @Composable () -> Unit = {},
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = state.query, onValueChange = onQueryChange,
                        placeholder = { Text("Alimento o marca", maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                        shape = RoundedCornerShape(percent = 50),
                        leadingIcon = { Icon(FoodSearchIcon, contentDescription = null) },
                        modifier = Modifier.weight(1f).semantics {
                            contentDescription = "Buscar alimento por nombre o marca"
                        },
                        singleLine = true, enabled = enabled,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            if (enabled && state.canSearch && !state.isExternalLoading) onSearch()
                        }),
                    )
                    TextButton(onClick = onSearch, enabled = enabled && state.canSearch && !state.isExternalLoading) {
                        Text("Buscar")
                    }
                }
                entryActions()
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp), shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Alimentos encontrados", style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterHorizontally))
                if (state.query.isBlank()) {
                    Text("Los resultados de tu búsqueda aparecerán aquí.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!state.canSearch && state.query.isNotBlank()) {
                    Text("Escribe al menos dos letras o números.", style = MaterialTheme.typography.bodySmall)
                }
                if (state.isLocalLoading) Text("Buscando en nuestro catálogo…", style = MaterialTheme.typography.bodySmall)
                state.localError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onRetryLocal, enabled = enabled && !state.isLocalLoading) { Text("Reintentar catálogo") }
                }
                if (state.canSearch && !state.isLocalLoading && !state.isExternalLoading && !state.externalSearched) {
                    if (state.localSearched && state.local.isEmpty() && state.localError == null) {
                        Text("No encontramos productos en nuestro catálogo. Pulsa Buscar para ampliar la búsqueda.",
                            style = MaterialTheme.typography.bodyMedium)
                    } else if (state.showHint) {
                        Text("¿No encuentras tu producto? Pulsa Buscar para ver más resultados.",
                            style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (state.isExternalLoading) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Ampliando búsqueda…", style = MaterialTheme.typography.bodySmall)
                    }
                }
                state.externalError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                state.results.forEach { item ->
                    OutlinedCard(
                        onClick = { onSelect(item) }, enabled = enabled,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.product.name ?: "Producto sin nombre", fontWeight = FontWeight.SemiBold)
                            item.product.brand?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                            Text(item.source.label + (item.product.basis?.let { " · Por 100 ${it.unit}" } ?: " · Referencia no definida"),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (!item.product.canRecord) Text("Información incompleta", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (state.localHasMore) TextButton(onClick = onMoreLocal, enabled = enabled && !state.isLocalLoading) {
                    Text("Más de nuestro catálogo")
                }
                if (state.externalHasMore) TextButton(onClick = onMoreExternal, enabled = enabled && !state.isExternalLoading) {
                    Text("Más de Open Food Facts")
                }
                if (state.externalSearched && !state.isExternalLoading && state.externalError == null && state.external.isEmpty()) {
                    Text("No encontramos más productos en Open Food Facts.", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

internal val FoodSearchIcon = ImageVector.Builder("FoodSearch", 24.dp, 24.dp, 24f, 24f).apply {
    path(
        fill = null, stroke = SolidColor(Color.Black),
        strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round,
    ) {
        moveTo(3f, 10f)
        arcTo(7f, 7f, 0f, false, true, 17f, 10f)
        arcTo(7f, 7f, 0f, false, true, 3f, 10f)
        moveTo(15f, 15f)
        lineTo(21f, 21f)
    }
}.build()

@Preview(name = "Búsqueda de alimentos", showBackground = true, widthDp = 390)
@Preview(name = "Búsqueda compacta", showBackground = true, widthDp = 320, fontScale = 1.3f)
@Composable
private fun FoodSearchPreview() {
    UpUpProgressTheme {
        Surface {
            Box(Modifier.padding(16.dp)) {
                FoodSearchPanel(
                    FoodSearchState(query = "Leche", localSearched = true, showHint = true,
                        local = listOf(FoodProduct("preview", null, "Leche entera", "Marca de ejemplo",
                            NutritionBasis.PER_100_MILLILITERS,
                            FoodNutrients(BigDecimal("80"), BigDecimal("3.2"), BigDecimal("4.8"), BigDecimal("4.5"))))),
                    enabled = true, onQueryChange = {}, onSearch = {}, onSelect = {},
                    onRetryLocal = {}, onMoreLocal = {}, onMoreExternal = {},
                )
            }
        }
    }
}

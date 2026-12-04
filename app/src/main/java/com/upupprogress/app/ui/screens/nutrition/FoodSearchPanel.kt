package com.upupprogress.app.ui.screens.nutrition

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import android.os.Build
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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
import com.upupprogress.app.ui.components.FoodSearchResultSkeleton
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
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    var keyboardDismissed by remember { mutableStateOf(false) }
    LaunchedEffect(keyboardDismissed) {
        if (keyboardDismissed) {
            withFrameNanos { }
            keyboard?.hide()
            view.context.getSystemService(InputMethodManager::class.java)
                ?.hideSoftInputFromWindow(view.windowToken, 0)
        }
    }
    fun search() {
        if (!enabled || !state.canSearch || state.isExternalLoading) return
        // Android 8 puede devolver el foco al campo al cambiar la ventana del teclado.
        keyboardDismissed = Build.VERSION.SDK_INT == Build.VERSION_CODES.O
        keyboard?.hide()
        focusManager.clearFocus(force = true)
        onSearch()
    }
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
                        modifier = Modifier.weight(1f)
                            .focusProperties { canFocus = !keyboardDismissed }
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    keyboardDismissed = false
                                }
                            }
                            .semantics { contentDescription = "Buscar alimento por nombre o marca" },
                        singleLine = true, enabled = enabled,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { search() }),
                    )
                    TextButton(onClick = ::search, enabled = enabled && state.canSearch && !state.isExternalLoading) {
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
                    Text(
                        "Los resultados de tu búsqueda aparecerán aquí.",
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
                if (!state.canSearch && state.query.isNotBlank()) {
                    Text(
                        "Escribe al menos dos letras o números.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
                if (state.isLocalLoading) Text(
                    "Buscando en nuestro catálogo…",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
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
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
                if (state.isExternalLoading) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    ) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Ampliando búsqueda…", style = MaterialTheme.typography.bodySmall)
                    }
                }
                state.externalError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                val results = state.results
                results.forEach { item ->
                    key(state.query, item.source, item.product.id, item.product.barcode) {
                        val visible = remember { MutableTransitionState(false).apply { targetState = true } }
                        AnimatedVisibility(visibleState = visible, enter = fadeIn(tween(280))) {
                            FoodSearchResultCard(item, enabled) { onSelect(item) }
                        }
                    }
                }
                if (state.isLocalLoading || state.isExternalLoading) {
                    repeat(if (results.isEmpty()) 3 else 2) { FoodSearchResultSkeleton() }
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

@Composable
private fun FoodSearchResultCard(item: FoodSearchItem, enabled: Boolean, onClick: () -> Unit) {
    OutlinedCard(
        onClick = onClick, enabled = enabled,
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

@Preview(name = "Buscando en catálogo", showBackground = true, widthDp = 390)
@Preview(name = "Buscando en catálogo compacto", showBackground = true, widthDp = 320, fontScale = 1.3f)
@Composable
private fun FoodSearchLocalLoadingPreview() { FoodSearchLoadingPreview(external = false) }

@Preview(name = "Ampliando búsqueda", showBackground = true, widthDp = 390)
@Composable
private fun FoodSearchExternalLoadingPreview() { FoodSearchLoadingPreview(external = true) }

@Composable
private fun FoodSearchLoadingPreview(external: Boolean) {
    val product = FoodProduct("preview", null, "Leche entera", "Marca de ejemplo",
        NutritionBasis.PER_100_MILLILITERS,
        FoodNutrients(BigDecimal("80"), BigDecimal("3.2"), BigDecimal("4.8"), BigDecimal("4.5")))
    UpUpProgressTheme {
        Surface {
            Box(Modifier.padding(16.dp)) {
                FoodSearchPanel(
                    FoodSearchState(query = "Leche", isLocalLoading = !external, isExternalLoading = external,
                        localSearched = external, externalSearched = external,
                        local = if (external) listOf(product) else emptyList()),
                    enabled = true, onQueryChange = {}, onSearch = {}, onSelect = {},
                    onRetryLocal = {}, onMoreLocal = {}, onMoreExternal = {},
                )
            }
        }
    }
}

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

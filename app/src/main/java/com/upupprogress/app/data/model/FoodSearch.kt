package com.upupprogress.app.data.model

/** Las búsquedas nunca crean productos; cada resultado conserva su procedencia. */
enum class FoodSearchSource(val label: String) {
    CATALOG("Nuestro catálogo"), OPEN_FOOD_FACTS("Open Food Facts"),
}
data class FoodSearchItem(val product: FoodProduct, val source: FoodSearchSource)
data class FoodSearchPage(val products: List<FoodProduct>, val hasMore: Boolean)
data class FoodSearchState(
    val query: String = "",
    val local: List<FoodProduct> = emptyList(),
    val external: List<FoodProduct> = emptyList(),
    val localPage: Int = 0,
    val externalPage: Int = 0,
    val localHasMore: Boolean = false,
    val externalHasMore: Boolean = false,
    val isLocalLoading: Boolean = false,
    val isExternalLoading: Boolean = false,
    val localSearched: Boolean = false,
    val externalSearched: Boolean = false,
    val showHint: Boolean = false,
    val localError: String? = null,
    val externalError: String? = null,
) {
    val canSearch: Boolean get() = normalizeFoodSearch(query).length >= 2
    val results: List<FoodSearchItem> get() {
        val barcodes = local.mapNotNull { it.barcode }.toSet()
        return local.map { FoodSearchItem(it, FoodSearchSource.CATALOG) } +
            external.filter { it.barcode !in barcodes }.map { FoodSearchItem(it, FoodSearchSource.OPEN_FOOD_FACTS) }
    }
}

/** Sin metacaracteres de filtros: busca texto, no expresiones de PostgREST/SQL. */
fun normalizeFoodSearch(value: String): String = value
    .replace(Regex("[^\\p{L}\\p{N}\\s'-]"), " ")
    .trim().replace(Regex("\\s+"), " ").take(80)

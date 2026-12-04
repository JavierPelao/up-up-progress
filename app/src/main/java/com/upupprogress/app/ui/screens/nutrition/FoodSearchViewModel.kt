package com.upupprogress.app.ui.screens.nutrition

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.upupprogress.app.data.model.*
import com.upupprogress.app.data.repository.FoodDiaryRepository
import com.upupprogress.app.data.repository.FoodSearchGateway
import com.upupprogress.app.data.repository.FoodReadException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class FoodSearchViewModel internal constructor(
    private val repository: FoodSearchGateway,
    private val nowMillis: () -> Long = { System.nanoTime() / 1_000_000 },
) : ViewModel() {
    constructor() : this(FoodDiaryRepository())
    private val mutableState = MutableStateFlow(FoodSearchState())
    val uiState = mutableState.asStateFlow()
    private var owner: String? = null
    private var generation = 0L
    private var localJob: Job? = null
    private var externalJob: Job? = null
    private var hintJob: Job? = null
    private var nextExternalAt = Long.MIN_VALUE

    fun activate(userId: String) {
        if (owner == userId) return
        clear()
        owner = userId
    }

    fun clear() {
        generation++
        localJob?.cancel(); externalJob?.cancel(); hintJob?.cancel()
        owner = null
        nextExternalAt = Long.MIN_VALUE
        mutableState.value = FoodSearchState()
    }

    fun changeQuery(value: String) {
        if (owner == null || value.length > 80 || value == mutableState.value.query) return
        generation++
        localJob?.cancel(); externalJob?.cancel(); hintJob?.cancel()
        mutableState.value = FoodSearchState(query = value)
        if (!mutableState.value.canSearch) return
        val version = generation
        hintJob = viewModelScope.launch {
            delay(2_000)
            if (current(version)) mutableState.value = mutableState.value.copy(showHint = true)
        }
        loadLocal(page = 1, debounce = true)
    }

    fun retryLocal() = loadLocal(page = 1, debounce = false)
    fun loadMoreLocal() {
        val state = mutableState.value
        if (state.localHasMore) loadLocal(state.localPage + 1, debounce = false)
    }

    private fun current(version: Long): Boolean =
        version == generation && owner != null && owner == repository.currentUserId()

    private fun loadLocal(page: Int, debounce: Boolean) {
        val state = mutableState.value
        if (owner == null || !state.canSearch || state.isLocalLoading) return
        localJob?.cancel()
        val version = generation
        val term = normalizeFoodSearch(state.query)
        mutableState.value = state.copy(isLocalLoading = true, localError = null)
        localJob = viewModelScope.launch {
            try {
                if (debounce) delay(300)
                val result = withTimeout(15_000) { repository.searchPublished(term, page) }
                ensureActive()
                if (!current(version)) return@launch
                val latest = mutableState.value
                mutableState.value = latest.copy(
                    local = ((if (page == 1) emptyList() else latest.local) + result.products).distinctBy { it.id },
                    localPage = page, localHasMore = result.hasMore,
                    isLocalLoading = false, localSearched = true,
                )
            } catch (error: CancellationException) {
                if (error is TimeoutCancellationException) localFailed(version) else throw error
            } catch (_: Exception) { localFailed(version) }
        }
    }

    private fun localFailed(version: Long) {
        if (current(version)) mutableState.value = mutableState.value.copy(
            isLocalLoading = false, localError = "No se pudo consultar nuestro catálogo. Vuelve a intentar.",
        )
    }

    /** Retira la espera del cliente al salir; no inicia otra petición ni borra resultados confirmados. */
    fun cancelExternalSearch() {
        externalJob?.cancel()
        externalJob = null
        val state = mutableState.value
        if (state.isExternalLoading) mutableState.value = state.copy(
            isExternalLoading = false, externalSearched = state.externalPage > 0,
        )
    }

    fun searchExternal() = loadExternal(1)
    fun loadMoreExternal() {
        val state = mutableState.value
        if (state.externalHasMore) loadExternal(state.externalPage + 1)
    }

    private fun loadExternal(page: Int) {
        val state = mutableState.value
        if (owner == null || !state.canSearch || state.isExternalLoading) return
        if (nowMillis() < nextExternalAt) {
            mutableState.value = state.copy(externalError = "Espera unos segundos antes de ampliar otra búsqueda.")
            return
        }
        nextExternalAt = nowMillis() + 6_500
        externalJob?.cancel()
        val version = generation
        val term = normalizeFoodSearch(state.query)
        mutableState.value = state.copy(isExternalLoading = true, externalError = null, externalSearched = true)
        externalJob = viewModelScope.launch {
            try {
                val result = withTimeout(60_000) { repository.searchExternal(term, page) }
                ensureActive()
                if (!current(version)) return@launch
                val latest = mutableState.value
                mutableState.value = latest.copy(
                    external = ((if (page == 1) emptyList() else latest.external) + result.products).distinctBy { it.barcode },
                    externalPage = page, externalHasMore = result.hasMore,
                    isExternalLoading = false,
                )
            } catch (error: CancellationException) {
                if (error is TimeoutCancellationException) externalFailed(version, null) else throw error
            } catch (error: Exception) { externalFailed(version, error) }
        }
    }

    private fun externalFailed(version: Long, error: Exception?) {
        if (!current(version)) return
        val failure = error as? FoodReadException
        val wait = failure?.retryAfterMillis ?: if (failure?.rateLimited == true) 60_000L else 0L
        val now = nowMillis()
        nextExternalAt = maxOf(nextExternalAt, now + wait.coerceAtMost(Long.MAX_VALUE - now))
        mutableState.value = mutableState.value.copy(
            isExternalLoading = false,
            externalError = when {
                failure?.rateLimited == true ->
                    "Open Food Facts alcanzó su límite de consultas. Espera un momento antes de volver a buscar."
                failure?.sessionInvalid == true -> "No se pudo validar tu sesión. Vuelve a iniciar sesión."
                else -> "No se pudo completar la consulta. Vuelve a intentar"
            },
        )
    }
}

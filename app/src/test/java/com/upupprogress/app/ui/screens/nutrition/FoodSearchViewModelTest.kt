package com.upupprogress.app.ui.screens.nutrition

import com.upupprogress.app.data.model.*
import com.upupprogress.app.data.repository.FoodSearchGateway
import java.io.IOException
import java.math.BigDecimal
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*

@OptIn(ExperimentalCoroutinesApi::class)
class FoodSearchViewModelTest {
    private val product = FoodProduct("local", "0012345678905", "Leche entera", "Marca",
        NutritionBasis.PER_100_MILLILITERS, FoodNutrients(BigDecimal("80"), BigDecimal("3.2"), BigDecimal("4.8"), BigDecimal("4.5")))
    @Before fun before() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun after() { Dispatchers.resetMain() }

    private class Fake(val product: FoodProduct) : FoodSearchGateway {
        var user = "owner"
        val localCalls = mutableListOf<Pair<String, Int>>()
        val externalCalls = mutableListOf<Pair<String, Int>>()
        var gate: CompletableDeferred<Unit>? = null
        var failLocal = false
        var failExternal = false
        override fun currentUserId() = user
        override suspend fun searchPublished(query: String, page: Int): FoodSearchPage {
            localCalls += query to page
            gate?.let { withContext(NonCancellable) { it.await() } }
            if (failLocal) throw IOException()
            return FoodSearchPage(listOf(product.copy(id = query + page, name = query)), page == 1)
        }
        override suspend fun searchExternal(query: String, page: Int): FoodSearchPage {
            externalCalls += query to page
            gate?.let { withContext(NonCancellable) { it.await() } }
            if (failExternal) throw IOException()
            return FoodSearchPage(listOf(product.copy(id = null)), page == 1)
        }
    }

    @Test fun waitsForTypingAndShowsHintAtTwoSecondsWithoutExternalRequests() = runTest {
        val repo = Fake(product)
        val vm = FoodSearchViewModel(repo) { testScheduler.currentTime }
        vm.activate("owner")
        vm.changeQuery("l")
        advanceUntilIdle()
        assertTrue(repo.localCalls.isEmpty())
        vm.changeQuery("le")
        advanceTimeBy(299); runCurrent()
        assertTrue(repo.localCalls.isEmpty())
        vm.changeQuery("leche")
        advanceTimeBy(300); runCurrent()
        assertEquals(listOf("leche" to 1), repo.localCalls)
        assertFalse(vm.uiState.value.showHint)
        advanceTimeBy(1699); runCurrent()
        assertFalse(vm.uiState.value.showHint)
        advanceTimeBy(1); runCurrent()
        assertTrue(vm.uiState.value.showHint)
        assertTrue(repo.externalCalls.isEmpty())
        vm.changeQuery("leche entera")
        assertFalse(vm.uiState.value.showHint)
    }

    @Test fun externalSearchIsExplicitDeduplicatesAndLimitsRepeatedTaps() = runTest {
        val repo = Fake(product)
        val vm = FoodSearchViewModel(repo) { testScheduler.currentTime }
        vm.activate("owner"); vm.changeQuery("leche"); advanceUntilIdle()
        vm.searchExternal(); runCurrent()
        assertEquals(listOf("leche" to 1), repo.externalCalls)
        assertEquals(1, vm.uiState.value.results.size)
        vm.searchExternal(); runCurrent()
        assertEquals(1, repo.externalCalls.size)
        assertNotNull(vm.uiState.value.externalError)
        advanceTimeBy(6500); vm.loadMoreExternal(); advanceUntilIdle()
        assertEquals(listOf("leche" to 1, "leche" to 2), repo.externalCalls)
        assertFalse(vm.uiState.value.externalHasMore)
    }

    @Test fun oldResponsesCannotReplaceTheQueryOrSurviveSignOut() = runTest {
        val repo = Fake(product).apply { gate = CompletableDeferred() }
        val vm = FoodSearchViewModel(repo) { testScheduler.currentTime }
        vm.activate("owner"); vm.changeQuery("viejo")
        advanceTimeBy(300); runCurrent()
        vm.changeQuery("nuevo")
        repo.gate!!.complete(Unit); advanceUntilIdle()
        assertEquals("nuevo", vm.uiState.value.local.single().name)
        repo.gate = CompletableDeferred()
        vm.searchExternal(); runCurrent()
        vm.clear(); repo.user = "other"; vm.activate("other")
        repo.gate!!.complete(Unit); advanceUntilIdle()
        assertEquals(FoodSearchState(), vm.uiState.value)
    }

    @Test fun paginationPreservesPreviousPagesAndErrorsRetainConfirmedResults() = runTest {
        val repo = Fake(product)
        val vm = FoodSearchViewModel(repo) { testScheduler.currentTime }
        vm.activate("owner"); vm.changeQuery("pan"); advanceUntilIdle()
        vm.loadMoreLocal(); advanceUntilIdle()
        assertEquals(listOf("pan" to 1, "pan" to 2), repo.localCalls)
        assertEquals(2, vm.uiState.value.local.size)
        repo.failLocal = true
        vm.retryLocal(); advanceUntilIdle()
        assertEquals(2, vm.uiState.value.local.size)
        assertNotNull(vm.uiState.value.localError)
        repo.failExternal = true
        vm.searchExternal(); advanceUntilIdle()
        assertFalse(vm.uiState.value.isExternalLoading)
        assertNotNull(vm.uiState.value.externalError)
        vm.changeQuery("")
        assertTrue(vm.uiState.value.results.isEmpty())
    }

    @Test fun normalizesFilterMetacharactersAndDoesNotMixOrigins() {
        assertEquals("Leche entera", normalizeFoodSearch(" Leche,(entera)%_ "))
        assertEquals("Café", normalizeFoodSearch("Café"))
        val state = FoodSearchState(local = listOf(product),
            external = listOf(product.copy(id = null), product.copy(id = null, barcode = "01234567")))
        assertEquals(listOf(FoodSearchSource.CATALOG, FoodSearchSource.OPEN_FOOD_FACTS), state.results.map { it.source })
    }
}

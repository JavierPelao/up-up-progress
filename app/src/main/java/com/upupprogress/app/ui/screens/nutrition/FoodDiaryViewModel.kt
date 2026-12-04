package com.upupprogress.app.ui.screens.nutrition

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.upupprogress.app.data.model.*
import com.upupprogress.app.data.repository.FoodDiaryGateway
import com.upupprogress.app.data.repository.FoodDiaryRepository
import com.upupprogress.app.data.repository.FoodReadException
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class FoodDiaryUiState(
    val todayDate: LocalDate = LocalDate.now(),
    val selectedDate: LocalDate = todayDate,
    val selectedDay: FoodDay? = null,
    val recordedDates: Set<LocalDate> = emptySet(),
    val weekError: String? = null,
    val today: FoodDay? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val scannerVisible: Boolean = false,
    val showAddFood: Boolean = false,
    val pendingDate: LocalDate? = null,
    val product: FoodProduct? = null,
    val catalogProductId: String? = null,
    val manualDraft: ManualFoodDraft? = null,
    val editingEntry: FoodEntry? = null,
    val isDeleting: Boolean = false,
    val quantity: String = "100",
    val meal: MealType = MealType.SNACK,
    val isLookingUp: Boolean = false,
    val lookupBarcode: String? = null,
    val canRetryLookup: Boolean = false,
    val lookupNotFound: Boolean = false,
    val isSaving: Boolean = false,
    val saveAttempted: Boolean = false,
    val dialogError: String? = null,
)

class FoodDiaryViewModel internal constructor(
    private val repository: FoodDiaryGateway,
    private val today: () -> LocalDate = { LocalDate.now() },
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val nowMillis: () -> Long = { System.nanoTime() / 1_000_000 },
) : ViewModel() {
    constructor() : this(FoodDiaryRepository())

    private val mutableState = MutableStateFlow(FoodDiaryUiState(todayDate = today()))
    val uiState = mutableState.asStateFlow()
    private var owner: String? = null
    private var loadJob: Job? = null
    private var weekJob: Job? = null
    private var lookupJob: Job? = null
    private var nextLookupAt = Long.MIN_VALUE
    private var saveJob: Job? = null
    private var saveRequest: FoodEntryRequest? = null

    fun activate(userId: String) {
        if (owner == userId) return
        clear()
        owner = userId
        refresh()
    }

    fun clear() {
        loadJob?.cancel()
        weekJob?.cancel()
        lookupJob?.cancel()
        saveJob?.cancel()
        saveRequest = null
        owner = null
        nextLookupAt = Long.MIN_VALUE
        mutableState.value = FoodDiaryUiState(todayDate = today())
    }

    fun selectDate(date: LocalDate) {
        if (date > today() || owner == null) return
        val state = mutableState.value
        val current = today()
        mutableState.value = state.copy(selectedDate = date, selectedDay = null, todayDate = current,
            recordedDates = if (nutritionWeekStart(date) == nutritionWeekStart(state.selectedDate))
                state.recordedDates else emptySet(),
            today = if (current == state.todayDate) state.today else null)
        refresh()
    }

    /** No cambia la fecha objetivo de un alimento que todavía se está ingresando. */
    fun returnToToday() {
        val state = mutableState.value
        if (owner == null || state.showAddFood || state.pendingDate != null ||
            state.scannerVisible || state.isSaving || state.isLookingUp) return
        if (state.selectedDate != today() || state.todayDate != today()) selectDate(today())
    }

    fun onClockChanged() {
        if (owner == null) return
        val current = today()
        val state = mutableState.value
        if (state.todayDate != current) {
            val selected = if (state.selectedDate == state.todayDate || state.selectedDate > current) current else state.selectedDate
            mutableState.value = state.copy(
                todayDate = current, selectedDate = selected, today = null,
                recordedDates = if (nutritionWeekStart(selected) == nutritionWeekStart(state.selectedDate))
                    state.recordedDates else emptySet(),
                selectedDay = if (selected == state.selectedDate) state.selectedDay else null,
            )
            refresh()
        } else if (loadJob?.isActive != true) refresh()
    }

    private fun refreshWeek(userId: String) {
        weekJob?.cancel()
        val start = nutritionWeekStart(mutableState.value.selectedDate)
        val end = minOf(start.plusDays(6), mutableState.value.todayDate)
        mutableState.value = mutableState.value.copy(weekError = null)
        weekJob = viewModelScope.launch {
            try {
                val dates = withTimeout(30_000L) { repository.loadRecordedDates(start, end) }
                ensureOwner(userId)
                check(dates.all { it in start..end })
                if (nutritionWeekStart(mutableState.value.selectedDate) == start) {
                    mutableState.value = mutableState.value.copy(recordedDates = dates, weekError = null)
                }
            } catch (error: CancellationException) {
                if (error is TimeoutCancellationException) weekFailed(userId) else throw error
            } catch (_: Exception) { weekFailed(userId) }
        }
    }

    private fun weekFailed(userId: String) {
        if (owner == userId) mutableState.value = mutableState.value.copy(
            weekError = "No se pudieron actualizar los indicadores de alimentos de la semana.",
        )
    }

    fun refresh() {
        val userId = owner ?: return
        refreshWeek(userId)
        loadJob?.cancel()
        val date = mutableState.value.selectedDate
        val current = mutableState.value.todayDate
        mutableState.value = mutableState.value.copy(isLoading = true, error = null)
        loadJob = viewModelScope.launch {
            try {
                val days = withTimeout(30_000L) {
                    val selected = repository.loadDay(date)
                    val currentDay = if (date == current) selected else repository.loadDay(current)
                    selected to currentDay
                }
                ensureOwner(userId)
                check(days.first.date == date && days.second.date == current)
                check((days.first.entries + days.second.entries).all { it.userId == userId })
                mutableState.value = mutableState.value.copy(selectedDay = days.first, today = days.second, isLoading = false)
            } catch (error: CancellationException) {
                if (error is TimeoutCancellationException) loadFailed(userId) else throw error
            } catch (_: Exception) { loadFailed(userId) }
        }
    }

    private fun loadFailed(userId: String) {
        if (owner == userId) mutableState.value = mutableState.value.copy(
            isLoading = false, error = "No se pudieron actualizar los alimentos. Revisa la conexión y vuelve a intentar.",
        )
    }

    fun openAddFood() {
        val state = mutableState.value
        if (owner == null || state.isSaving || state.pendingDate != null || state.scannerVisible) return
        mutableState.value = state.copy(showAddFood = true)
    }

    fun closeAddFood() {
        if (mutableState.value.isSaving) return
        if (mutableState.value.pendingDate != null || mutableState.value.scannerVisible) cancelProduct()
        mutableState.value = mutableState.value.copy(showAddFood = false)
    }

    fun startScan(forToday: Boolean = false) {
        val state = mutableState.value
        if (owner == null || state.isSaving || state.isLookingUp || state.scannerVisible) return
        saveRequest = null
        mutableState.value = state.copy(
            scannerVisible = true, lookupBarcode = null, canRetryLookup = false, lookupNotFound = false,
            pendingDate = if (forToday) today() else state.selectedDate,
            product = null, catalogProductId = null, manualDraft = null, quantity = "100", meal = MealType.SNACK,
            dialogError = null, saveAttempted = false,
        )
    }

    fun startManual() {
        val state = mutableState.value
        if (owner == null || state.pendingDate != null || state.isSaving || state.isLookingUp || state.scannerVisible) return
        saveRequest = null
        mutableState.value = state.copy(
            pendingDate = state.selectedDate, product = null, catalogProductId = null, manualDraft = ManualFoodDraft(newId()),
            quantity = "100", meal = MealType.SNACK, dialogError = null, saveAttempted = false,
        )
    }

    fun selectSearchProduct(item: FoodSearchItem) {
        val state = mutableState.value
        if (owner == null || state.pendingDate != null || state.isSaving || state.isLookingUp || state.scannerVisible) return
        val product = item.product
        if (item.source == FoodSearchSource.CATALOG && product.id == null) return
        if (item.source == FoodSearchSource.OPEN_FOOD_FACTS && product.barcode?.let(::validFoodBarcode) != true) return
        saveRequest = null
        mutableState.value = state.copy(
            pendingDate = state.selectedDate, product = product, manualDraft = null,
            catalogProductId = product.id.takeIf { item.source == FoodSearchSource.CATALOG },
            quantity = "100", meal = MealType.SNACK, dialogError = null, saveAttempted = false,
        )
    }

    fun editFood(entry: FoodEntry) {
        val state = mutableState.value
        if (owner == null || entry.userId != owner || state.isLoading || state.isSaving ||
            state.pendingDate != null || state.scannerVisible) return
        val original = state.selectedDay?.entries?.firstOrNull { it.id == entry.id } ?: return
        saveRequest = null
        mutableState.value = state.copy(
            editingEntry = original, pendingDate = original.date,
            product = FoodProduct(original.productId, null, original.name, null,
                NutritionBasis.entries.firstOrNull { it.unit == original.unit }, original.perHundred),
            manualDraft = null, catalogProductId = null,
            quantity = original.quantity.toPlainString(), meal = original.meal,
            saveAttempted = false, isDeleting = false, dialogError = null,
        )
    }

    fun deleteFood() = changeRecordedFood(delete = true)

    private fun changeRecordedFood(delete: Boolean) {
        val userId = owner ?: return
        val state = mutableState.value
        val original = state.editingEntry ?: return
        if (state.isSaving || state.isLookingUp || original.userId != userId ||
            (state.saveAttempted && state.isDeleting != delete)) return
        val quantity = if (delete) original.quantity else parseFoodQuantity(state.quantity) ?: return
        mutableState.value = state.copy(isSaving = true, saveAttempted = true,
            isDeleting = delete, dialogError = null)
        saveJob = viewModelScope.launch {
            try {
                val updated = withTimeout(30_000L) {
                    if (delete) { repository.delete(original); null }
                    else repository.update(original, quantity, state.meal)
                }
                ensureOwner(userId)
                updated?.let {
                    check(it.id == original.id && it.userId == userId && it.date == original.date)
                }
                loadJob?.cancel()
                fun FoodDay?.changed(): FoodDay? = if (this?.date == original.date)
                    copy(entries = entries.mapNotNull { if (it.id == original.id) updated else it }) else this
                val latest = mutableState.value
                val selected = latest.selectedDay.changed()
                mutableState.value = latest.copy(
                    selectedDay = selected, today = latest.today.changed(),
                    recordedDates = if (selected?.date == original.date && selected.entries.isEmpty())
                        latest.recordedDates - original.date else latest.recordedDates,
                    editingEntry = null, product = null, pendingDate = null,
                    isSaving = false, saveAttempted = false, isDeleting = false, dialogError = null,
                )
                refresh()
            } catch (error: CancellationException) {
                if (error is TimeoutCancellationException) changeFoodFailed(userId) else throw error
            } catch (_: Exception) { changeFoodFailed(userId) }
        }
    }

    private fun changeFoodFailed(userId: String) {
        if (owner == userId) mutableState.value = mutableState.value.copy(
            isSaving = false,
            dialogError = "No se pudo confirmar el cambio. Reintenta con el mismo botón o cancela y actualiza el diario para comprobar el resultado.",
        )
    }

    fun changeManualDraft(draft: ManualFoodDraft) {
        val state = mutableState.value
        if (state.isSaving || saveRequest != null || draft.productId != state.manualDraft?.productId) return
        if (draft.name.length > 200 || draft.brand.length > 200) return
        if (!listOf(draft.calories, draft.protein, draft.carbs, draft.fat).all(::acceptsFoodQuantityEdit)) return
        mutableState.value = state.copy(manualDraft = draft, dialogError = null)
    }

    fun barcodeScanned(barcode: String?) {
        val userId = owner ?: return
        if (!mutableState.value.scannerVisible || barcode == null || !validFoodBarcode(barcode)) return
        mutableState.value = mutableState.value.copy(scannerVisible = false, lookupBarcode = barcode)
        lookupProduct(barcode, userId)
    }

    fun retryLookup() {
        val userId = owner ?: return
        val state = mutableState.value
        val barcode = state.lookupBarcode ?: return
        if (!state.canRetryLookup || state.isLookingUp || state.isSaving || state.pendingDate == null) return
        if (state.lookupNotFound) {
            mutableState.value = state.copy(
                scannerVisible = true, lookupBarcode = null, canRetryLookup = false,
                lookupNotFound = false, dialogError = null,
            )
        } else {
            lookupProduct(barcode, userId)
        }
    }

    private fun lookupProduct(barcode: String, userId: String) {
        if (nowMillis() < nextLookupAt) {
            mutableState.value = mutableState.value.copy(
                isLookingUp = false, canRetryLookup = true,
                dialogError = "Espera un momento antes de volver a consultar Open Food Facts.",
            )
            return
        }
        lookupJob?.cancel()
        mutableState.value = mutableState.value.copy(isLookingUp = true, canRetryLookup = false, lookupNotFound = false, dialogError = null)
        lookupJob = viewModelScope.launch {
            try {
                val product = withTimeout(60_000L) { repository.lookup(barcode) }
                ensureOwner(userId)
                mutableState.value = mutableState.value.copy(
                    product = product, isLookingUp = false, lookupBarcode = null, canRetryLookup = false,
                )
            } catch (error: CancellationException) {
                if (error is TimeoutCancellationException) lookupFailed(userId, null) else throw error
            } catch (error: Exception) { lookupFailed(userId, error) }
        }
    }

    private fun lookupFailed(userId: String, error: Exception?) {
        if (owner != userId) return
        val failure = error as? FoodReadException
        val wait = failure?.retryAfterMillis ?: if (failure?.rateLimited == true) 60_000L else 0L
        val now = nowMillis()
        nextLookupAt = maxOf(nextLookupAt, now + wait.coerceAtMost(Long.MAX_VALUE - now))
        mutableState.value = mutableState.value.copy(
            isLookingUp = false,
            lookupNotFound = failure?.productNotFound == true,
            canRetryLookup = failure == null || failure.productNotFound ||
                failure.status in listOf(408, 429, 500, 502, 503, 504),
            dialogError = when {
                failure?.productNotFound == true -> "Producto no encontrado. Prueba otro código de barra o intente nuevamente"
                failure?.rateLimited == true ->
                    "Open Food Facts alcanzó su límite de consultas. Espera un momento antes de reintentar."
                failure?.sessionInvalid == true -> "No se pudo validar tu sesión. Vuelve a iniciar sesión."
                else -> "No se pudo completar la consulta. Vuelve a intentar"
            },
        )
    }

    fun changeQuantity(value: String) {
        if (!mutableState.value.isSaving && !mutableState.value.saveAttempted && saveRequest == null && acceptsFoodQuantityEdit(value)) {
            mutableState.value = mutableState.value.copy(quantity = value)
        }
    }

    fun changeMeal(meal: MealType) {
        if (!mutableState.value.isSaving && !mutableState.value.saveAttempted && saveRequest == null) mutableState.value = mutableState.value.copy(meal = meal)
    }

    fun cancelProduct() {
        if (mutableState.value.isSaving) return
        lookupJob?.cancel()
        val uncertain = saveRequest != null || mutableState.value.saveAttempted
        saveRequest = null
        mutableState.value = mutableState.value.copy(
            scannerVisible = false, isLookingUp = false, lookupBarcode = null, canRetryLookup = false, lookupNotFound = false, pendingDate = null, product = null, catalogProductId = null, manualDraft = null,
            editingEntry = null, isDeleting = false,
            dialogError = null, saveAttempted = false,
        )
        if (uncertain) refresh()
    }

    fun saveFood() {
        if (mutableState.value.editingEntry != null) { changeRecordedFood(delete = false); return }
        val userId = owner ?: return
        val state = mutableState.value
        if (state.isSaving || state.isLookingUp) return
        if (state.manualDraft?.canRecord == false) return
        val product = (state.manualDraft?.toProduct() ?: state.product)?.takeIf { it.canRecord } ?: return
        val quantity = parseFoodQuantity(state.quantity) ?: return
        val request = saveRequest ?: FoodEntryRequest(
            newId(), userId, product.barcode.takeIf { state.catalogProductId == null }, requireNotNull(product.basis).unit,
            requireNotNull(state.pendingDate), state.meal, quantity,
            manualProduct = product.takeIf { state.manualDraft != null },
            contributionRequested = state.manualDraft?.contributionRequested == true,
            catalogProductId = state.catalogProductId,
        ).also { saveRequest = it }
        mutableState.value = state.copy(isSaving = true, saveAttempted = true, dialogError = null)
        saveJob = viewModelScope.launch {
            try {
                val entry = withTimeout(45_000L) { repository.record(request) }
                ensureOwner(userId)
                check(entry.userId == userId && entry.id == request.id && entry.date == request.date)
                fun FoodDay?.includingEntry(date: LocalDate): FoodDay? =
                    if (this?.date == date) copy(entries = (entries.filterNot { it.id == entry.id } + entry)) else this
                val latest = mutableState.value
                mutableState.value = latest.copy(
                    showAddFood = false,
                    selectedDay = latest.selectedDay.includingEntry(entry.date),
                    recordedDates = if (nutritionWeekStart(entry.date) == nutritionWeekStart(latest.selectedDate))
                        latest.recordedDates + entry.date else latest.recordedDates,
                    today = latest.today.includingEntry(entry.date),
                    product = null, catalogProductId = null, manualDraft = null, pendingDate = null, isSaving = false, saveAttempted = false, dialogError = null,
                )
                saveRequest = null
                refresh()
            } catch (error: CancellationException) {
                if (error is TimeoutCancellationException) saveFailed(userId) else throw error
            } catch (_: Exception) { saveFailed(userId) }
        }
    }

    private fun saveFailed(userId: String) {
        if (owner == userId) mutableState.value = mutableState.value.copy(
            isSaving = false,
            dialogError = "No se pudo confirmar el guardado. Pulsa Agregar alimento para comprobar y reintentar sin duplicarlo. Si cancelas, revisa la lista: el servidor podría haberlo guardado.",
        )
    }

    private suspend fun ensureOwner(userId: String) {
        currentCoroutineContext().ensureActive()
        if (owner != userId || repository.currentUserId() != userId) throw CancellationException("La sesión cambió")
    }
}

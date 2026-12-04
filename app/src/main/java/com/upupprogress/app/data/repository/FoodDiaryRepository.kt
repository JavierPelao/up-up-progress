package com.upupprogress.app.data.repository

import com.upupprogress.app.data.model.*
import com.upupprogress.app.data.remote.SupabaseClientProvider
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.exceptions.RestException
import io.ktor.client.statement.HttpResponse
import io.ktor.client.plugins.timeout
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.*

interface FoodDiaryGateway {
    fun currentUserId(): String?
    suspend fun loadDay(date: LocalDate): FoodDay
    suspend fun loadRecordedDates(start: LocalDate, end: LocalDate): Set<LocalDate>
    suspend fun lookup(barcode: String): FoodProduct
    suspend fun record(request: FoodEntryRequest): FoodEntry
    suspend fun update(entry: FoodEntry, quantity: java.math.BigDecimal, meal: MealType): FoodEntry
    suspend fun delete(entry: FoodEntry)
}

interface FoodSearchGateway {
    fun currentUserId(): String?
    suspend fun searchPublished(query: String, page: Int): FoodSearchPage
    suspend fun searchExternal(query: String, page: Int): FoodSearchPage
}

private const val ENTRY_COLUMNS = "id,user_id,product_id,consumed_on,meal_type,quantity,unit,product_name_snapshot," +
    "energy_kcal_100_snapshot,protein_g_100_snapshot,carbs_g_100_snapshot,fat_g_100_snapshot"
private const val PRODUCT_COLUMNS = "id,barcode,name,brand,nutrition_basis,energy_kcal_100,protein_g_100,carbs_g_100,fat_g_100"

class FoodDiaryRepository internal constructor(
    private val client: SupabaseClient,
    private val userId: () -> String?,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) : FoodDiaryGateway, FoodSearchGateway {
    constructor() : this(SupabaseClientProvider.client, { SupabaseClientProvider.client.auth.currentUserOrNull()?.id })
    override fun currentUserId(): String? = userId()

    private fun actor(expected: String? = null): String {
        val id = checkNotNull(currentUserId()) { "Inicia sesión para continuar." }
        check(expected == null || expected == id) { "La sesión cambió." }
        return id
    }

    private suspend fun ensureActor(id: String) {
        currentCoroutineContext().ensureActive()
        actor(id)
    }

    override suspend fun searchPublished(query: String, page: Int): FoodSearchPage {
        val term = normalizeFoodSearch(query)
        require(term.length >= 2 && page >= 1)
        val userId = actor()
        val rows = client.from("food_products").select(Columns.raw(PRODUCT_COLUMNS + ",visibility_status")) {
            filter {
                eq("visibility_status", "published")
                or { ilike("name", "%$term%"); ilike("brand", "%$term%") }
            }
            order("name", Order.ASCENDING)
            order("id", Order.ASCENDING)
            val offset = (page.toLong() - 1) * 20
            range(offset, offset + 20)
        }.decodeList<JsonObject>()
        ensureActor(userId)
        check(rows.all { it.string("visibility_status") == "published" })
        return FoodSearchPage(rows.take(20).map { FoodProduct.fromJson(it) }, rows.size > 20)
    }

    override suspend fun searchExternal(query: String, page: Int): FoodSearchPage {
        val term = normalizeFoodSearch(query)
        require(term.length >= 2 && page in 1..50)
        val userId = actor()
        val response = readFoodFunction("search-food-products",
            mapOf("q" to term, "page" to page.toString()), userId)
        val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
        val products = body["products"]?.jsonArray ?: error("Invalid search response")
        val parsed = products.map { FoodProduct.fromJson(it.jsonObject) }
        check(parsed.all { it.id == null && it.barcode?.let(::validFoodBarcode) == true })
        val hasMore = checkNotNull(body["has_more"]?.jsonPrimitive?.takeUnless { it.isString }?.booleanOrNull) {
            "Invalid search response"
        }
        return FoodSearchPage(parsed.distinctBy { it.barcode }, hasMore && page < 50)
    }

    private suspend fun publishedProduct(id: String, userId: String): FoodProduct {
        ensureActor(userId)
        val row = client.from("food_products").select(Columns.raw(PRODUCT_COLUMNS + ",visibility_status")) {
            filter { eq("id", id); eq("visibility_status", "published") }
        }.decodeSingle<JsonObject>()
        ensureActor(userId)
        check(row.string("visibility_status") == "published")
        return FoodProduct.fromJson(row).also { check(it.id == id) }
    }

    override suspend fun lookup(barcode: String): FoodProduct {
        require(validFoodBarcode(barcode))
        val userId = actor()
        val response = readFoodFunction("lookup-food-product", mapOf("barcode" to barcode), userId)
        return FoodProduct.fromJson(Json.parseToJsonElement(response.bodyAsText()).jsonObject, barcode)
    }

    /** Una sola solicitud Android; Supabase controla los intentos contra el proveedor. */
    private suspend fun readFoodFunction(
        function: String, parameters: Map<String, String>, userId: String,
    ): HttpResponse {
        try {
            val response = client.functions.invoke(function) {
                timeout {
                    requestTimeoutMillis = 60_000
                    socketTimeoutMillis = 60_000
                }
                method = HttpMethod.Get
                parameters.forEach { (key, value) -> parameter(key, value) }
            }
            ensureActor(userId)
            if (response.status.value !in 200..299) throw readFailure(
                function, response.status.value, response.headers["Retry-After"], response.bodyAsText(),
            )
            return response
        } catch (error: RestException) {
            ensureActor(userId)
            throw readFailure(function, error.statusCode, error.response.headers["Retry-After"], error.error)
        }
    }

    private fun readFailure(function: String, status: Int, retryAfter: String?, body: String): FoodReadException {
        val notFound = function == "lookup-food-product" && status == 404 && runCatching {
            Json.parseToJsonElement(body).jsonObject.string("error") == "Producto no encontrado"
        }.getOrDefault(false)
        return FoodReadException(status, foodRetryAfterMillis(retryAfter), productNotFound = notFound)
    }

    override suspend fun loadRecordedDates(start: LocalDate, end: LocalDate): Set<LocalDate> {
        require(end >= start && end <= start.plusDays(6))
        val userId = actor()
        val dates = mutableSetOf<LocalDate>()
        var offset = 0L
        do {
            val page = client.from("food_entries").select(Columns.raw("consumed_on")) {
                filter {
                    eq("user_id", userId)
                    and {
                        gte("consumed_on", start.toString())
                        lte("consumed_on", end.toString())
                    }
                }
                order("consumed_on", Order.ASCENDING)
                order("id", Order.ASCENDING)
                range(offset, offset + 499)
            }.decodeList<JsonObject>()
            ensureActor(userId)
            page.forEach {
                val date = LocalDate.parse(requireNotNull(it.string("consumed_on")))
                check(date in start..end)
                dates.add(date)
            }
            offset += 500
        } while (page.size == 500)
        return dates
    }

    override suspend fun loadDay(date: LocalDate): FoodDay {
        val userId = actor()
        val entries = mutableListOf<FoodEntry>()
        var offset = 0L
        do {
            val page = client.from("food_entries").select(Columns.raw(ENTRY_COLUMNS)) {
                filter { eq("user_id", userId); eq("consumed_on", date.toString()) }
                order("created_at", Order.ASCENDING)
                order("id", Order.ASCENDING)
                range(offset, offset + 499)
            }.decodeList<JsonObject>().map(FoodEntry::fromJson)
            ensureActor(userId)
            check(page.all { it.userId == userId && it.date == date })
            entries.addAll(page)
            offset += 500
        } while (page.size == 500)

        val goal = client.from("user_goals").select(Columns.raw(
            "daily_calorie_target,daily_protein_target_g,daily_carbs_target_g,daily_fat_target_g"
        )) {
            filter {
                eq("user_id", userId)
                lt("effective_at", foodDayEndExclusive(date, zone()))
            }
            order("effective_at", Order.DESCENDING)
            order("id", Order.DESCENDING)
            limit(1)
        }.decodeList<JsonObject>().firstOrNull()
        ensureActor(userId)
        val calories = goal?.string("daily_calorie_target")?.toIntOrNull()
        val protein = goal?.decimal("daily_protein_target_g")
        val carbs = goal?.decimal("daily_carbs_target_g")
        val fat = goal?.decimal("daily_fat_target_g")
        val targets = if (calories != null && protein != null && carbs != null && fat != null)
            NutritionTargets(calories, protein, carbs, fat) else null
        return FoodDay(date, entries.distinctBy { it.id }, targets)
    }

    override suspend fun record(request: FoodEntryRequest): FoodEntry {
        actor(request.userId)
        require(listOf(request.barcode != null, request.manualProduct != null, request.catalogProductId != null).count { it } == 1)
        require(!request.contributionRequested || (request.manualProduct != null && !request.manualProduct.brand.isNullOrBlank()))
        findEntry(request)?.let { return verifyEntry(it, request) }
        val product = request.manualProduct?.let { manualProduct(it, request.userId, request.contributionRequested) }
            ?: request.catalogProductId?.let { publishedProduct(it, request.userId) }
            ?: catalogProduct(requireNotNull(request.barcode), request.userId)
        require(product.canRecord && product.basis?.unit == request.unit) { "La información o la unidad del producto cambió. Vuelve a escanearlo." }
        ensureActor(request.userId)
        val saved = try {
            client.from("food_entries").insert(request.toInsert(product)) { select(Columns.raw(ENTRY_COLUMNS)) }
                .decodeSingle<JsonObject>().let(FoodEntry::fromJson)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // Una respuesta perdida no debe repetir el consumo con otro ID.
            val recovered = try { findEntry(request) } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) { null }
            recovered ?: throw error
        }
        ensureActor(request.userId)
        return verifyEntry(saved, request)
    }

    private suspend fun readEntry(entry: FoodEntry): FoodEntry? {
        ensureActor(entry.userId)
        val row = client.from("food_entries").select(Columns.raw(ENTRY_COLUMNS)) {
            filter { eq("id", entry.id); eq("user_id", entry.userId) }
        }.decodeList<JsonObject>().singleOrNull()
        ensureActor(entry.userId)
        return row?.let(FoodEntry::fromJson)
    }

    private fun verifySnapshot(actual: FoodEntry, original: FoodEntry) {
        check(actual.id == original.id && actual.userId == original.userId &&
            actual.productId == original.productId && actual.date == original.date &&
            actual.unit == original.unit && actual.name == original.name)
        fun same(a: java.math.BigDecimal?, b: java.math.BigDecimal?) =
            if (a == null || b == null) a == b else a.compareTo(b) == 0
        check(same(actual.perHundred.calories, original.perHundred.calories) &&
            same(actual.perHundred.protein, original.perHundred.protein) &&
            same(actual.perHundred.carbs, original.perHundred.carbs) &&
            same(actual.perHundred.fat, original.perHundred.fat))
    }

    override suspend fun update(entry: FoodEntry, quantity: java.math.BigDecimal, meal: MealType): FoodEntry {
        actor(entry.userId)
        require(parseFoodQuantity(quantity.toPlainString()) != null)
        val current = checkNotNull(readEntry(entry)) { "El alimento ya no está disponible." }
        verifySnapshot(current, entry)
        if (current.quantity.compareTo(quantity) == 0 && current.meal == meal) return current
        check(current.quantity.compareTo(entry.quantity) == 0 && current.meal == entry.meal) {
            "El consumo cambió. Vuelve a abrirlo."
        }
        val saved = try {
            client.from("food_entries").update(buildJsonObject {
                put("quantity", Json.parseToJsonElement(quantity.toPlainString()))
                put("meal_type", meal.backendValue)
            }) {
                filter {
                    eq("id", entry.id); eq("user_id", entry.userId)
                    eq("quantity", entry.quantity.toPlainString()); eq("meal_type", entry.meal.backendValue)
                }
                select(Columns.raw(ENTRY_COLUMNS))
            }.decodeSingle<JsonObject>().let(FoodEntry::fromJson)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            val recovered = try { readEntry(entry) } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) { null }
            recovered?.takeIf { it.quantity.compareTo(quantity) == 0 && it.meal == meal } ?: throw error
        }
        ensureActor(entry.userId)
        verifySnapshot(saved, entry)
        check(saved.quantity.compareTo(quantity) == 0 && saved.meal == meal)
        return saved
    }

    override suspend fun delete(entry: FoodEntry) {
        actor(entry.userId)
        val current = readEntry(entry) ?: return
        verifySnapshot(current, entry)
        check(current.quantity.compareTo(entry.quantity) == 0 && current.meal == entry.meal) {
            "El consumo cambió. Vuelve a abrirlo."
        }
        try {
            client.from("food_entries").delete {
                filter {
                    eq("id", entry.id); eq("user_id", entry.userId)
                    eq("quantity", entry.quantity.toPlainString()); eq("meal_type", entry.meal.backendValue)
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            val absent = try { readEntry(entry) == null } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) { false }
            if (!absent) throw error
        }
        ensureActor(entry.userId)
        check(readEntry(entry) == null) { "No se pudo confirmar la eliminación." }
    }

    private suspend fun findEntry(request: FoodEntryRequest): FoodEntry? {
        ensureActor(request.userId)
        val row = client.from("food_entries").select(Columns.raw(ENTRY_COLUMNS)) {
            filter { eq("user_id", request.userId); eq("id", request.id) }
            limit(1)
        }.decodeList<JsonObject>().firstOrNull()
        ensureActor(request.userId)
        return row?.let(FoodEntry::fromJson)
    }

    private fun verifyEntry(entry: FoodEntry, request: FoodEntryRequest): FoodEntry {
        check(entry.id == request.id && entry.userId == request.userId && entry.date == request.date &&
            entry.meal == request.meal && entry.unit == request.unit && entry.quantity.compareTo(request.quantity) == 0)
        request.manualProduct?.let { check(entry.productId == it.id) }
        request.catalogProductId?.let { check(entry.productId == it) }
        return entry
    }

    private suspend fun manualProduct(expected: FoodProduct, userId: String, contributionRequested: Boolean): FoodProduct {
        require(expected.barcode == null && expected.id != null && expected.canRecord)
        require(expected.name!!.length <= 200 && (expected.brand?.length ?: 0) <= 200)
        val values = expected.perHundred
        require(listOf(values.calories, values.protein, values.carbs, values.fat).all {
            it != null && parseFoodNutrient(it.toPlainString()) != null
        })
        require(!contributionRequested || !expected.brand.isNullOrBlank())
        val initialStatus = if (contributionRequested) "pending_review" else "private"
        val columns = PRODUCT_COLUMNS + ",created_by,source,visibility_status,contribution_requested"
        suspend fun existing(): JsonObject? {
            ensureActor(userId)
            val row = client.from("food_products").select(Columns.raw(columns)) {
                filter { eq("id", expected.id); eq("created_by", userId) }
                limit(1)
            }.decodeList<JsonObject>().firstOrNull()
            ensureActor(userId)
            return row
        }
        val row = existing() ?: try {
            ensureActor(userId)
            client.from("food_products").insert(buildJsonObject {
                put("id", expected.id)
                put("created_by", userId)
                put("name", expected.name)
                put("brand", expected.brand?.let(::JsonPrimitive) ?: JsonNull)
                put("barcode", JsonNull)
                put("source", "manual")
                put("visibility_status", initialStatus)
                put("contribution_requested", contributionRequested)
                put("nutrition_basis", requireNotNull(expected.basis).backendValue)
                fun number(key: String, value: java.math.BigDecimal?) =
                    put(key, Json.parseToJsonElement(requireNotNull(value).toPlainString()))
                number("energy_kcal_100", values.calories)
                number("protein_g_100", values.protein)
                number("carbs_g_100", values.carbs)
                number("fat_g_100", values.fat)
            }) { select(Columns.raw(columns)) }.decodeSingle<JsonObject>()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // Se conserva el mismo ID de producto si se pierde la respuesta.
            val recovered = try { existing() } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) { null }
            recovered ?: throw error
        }
        ensureActor(userId)
        check(row.string("created_by") == userId && row.string("source") == "manual" &&
            row["contribution_requested"]?.jsonPrimitive?.booleanOrNull == contributionRequested &&
            row.string("visibility_status") in (if (contributionRequested) setOf("pending_review", "published", "rejected") else setOf("private")))
        val product = FoodProduct.fromJson(row)
        check(product.id == expected.id && product.barcode == null && product.name == expected.name &&
            product.brand == expected.brand && product.basis == expected.basis)
        fun same(a: java.math.BigDecimal?, b: java.math.BigDecimal?) =
            a != null && b != null && a.compareTo(b) == 0
        check(same(product.perHundred.calories, values.calories) && same(product.perHundred.protein, values.protein) &&
            same(product.perHundred.carbs, values.carbs) && same(product.perHundred.fat, values.fat))
        return product
    }

    private suspend fun catalogProduct(barcode: String, userId: String): FoodProduct {
        ensureActor(userId)
        try {
            val response = client.functions.invoke(
                function = "sync-food-product",
                body = buildJsonObject { put("barcode", barcode) },
                headers = Headers.build { append(HttpHeaders.ContentType, "application/json") },
            )
            ensureActor(userId)
            val productId = requireNotNull(Json.parseToJsonElement(response.bodyAsText()).jsonObject.string("product_id"))
            val row = client.from("food_products").select(Columns.raw(PRODUCT_COLUMNS)) {
                filter { eq("id", productId) }
                limit(1)
            }.decodeSingle<JsonObject>()
            ensureActor(userId)
            return FoodProduct.fromJson(row, barcode)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // Otro dispositivo pudo sincronizarlo antes, o pudo perderse la respuesta.
            ensureActor(userId)
            val visible = client.from("food_products").select(Columns.raw(PRODUCT_COLUMNS)) {
                filter { eq("barcode", barcode) }
                limit(1)
            }.decodeList<JsonObject>().firstOrNull()
            ensureActor(userId)
            return visible?.let { FoodProduct.fromJson(it, barcode) } ?: throw error
        }
    }
}

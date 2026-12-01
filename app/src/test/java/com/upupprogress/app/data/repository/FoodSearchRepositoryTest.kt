package com.upupprogress.app.data.repository

import com.upupprogress.app.data.model.*
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.functions.Functions
import io.github.jan.supabase.logging.LogLevel
import io.github.jan.supabase.postgrest.Postgrest
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.*

class FoodSearchRepositoryTest {
    private val headers = headersOf(HttpHeaders.ContentType, "application/json")
    private val row = """{"id":"catalog","barcode":null,"name":"Leche","brand":"Marca","nutrition_basis":"100ml",
        "energy_kcal_100":80,"protein_g_100":3.2,"carbs_g_100":4.8,"fat_g_100":4.5,"visibility_status":"published"}"""
    private fun client(engine: MockEngine) = createSupabaseClient("https://example.invalid", "synthetic") {
        httpEngine = engine
        defaultLogLevel = LogLevel.NONE
        osInformation = null
        install(Postgrest) { requireValidSession = false }
        install(Functions) { requireValidSession = false }
    }

    @Test fun localSearchFiltersPublishedAndPagesWithOneExtraRow() = runTest {
        var calls = 0
        val engine = MockEngine { request ->
            calls++
            assertEquals(HttpMethod.Get, request.method)
            assertEquals("/rest/v1/food_products", request.url.encodedPath)
            assertEquals("eq.published", request.url.parameters["visibility_status"])
            assertEquals("(name.ilike.%Leche entera%,brand.ilike.%Leche entera%)", request.url.parameters["or"])
            if (calls == 2) assertTrue(request.url.parameters["offset"] == "20" ||
                request.headers[HttpHeaders.Range]?.startsWith("20-") == true)
            respond(if (calls == 1) List(21) { row }.joinToString(",", "[", "]") else "[$row]",
                HttpStatusCode.OK, headers)
        }
        val client = client(engine)
        try {
            val repo = FoodDiaryRepository(client, { "owner" })
            val first = repo.searchPublished("Leche,(entera)%_", 1)
            assertEquals(20, first.products.size)
            assertTrue(first.hasMore)
            assertFalse(repo.searchPublished("Leche entera", 2).hasMore)
            assertEquals(2, calls)
        } finally { client.close() }
    }

    @Test fun externalSearchUsesOnlyTheAuthenticatedFunctionContract() = runTest {
        val engine = MockEngine { request ->
            assertEquals("/functions/v1/search-food-products", request.url.encodedPath)
            assertEquals(HttpMethod.Get, request.method)
            assertEquals("Leche", request.url.parameters["q"])
            assertEquals("2", request.url.parameters["page"])
            respond("""{"products":[{"id":null,"barcode":"0012345678905","name":"Leche","nutrition_basis":"100ml",
                "energy_kcal_100":80,"protein_g_100":0,"carbs_g_100":null,"fat_g_100":4.5}],"has_more":true}""",
                HttpStatusCode.OK, headers)
        }
        val client = client(engine)
        try {
            val result = FoodDiaryRepository(client, { "owner" }).searchExternal("Leche", 2)
            assertEquals("0012345678905", result.products.single().barcode)
            assertEquals(BigDecimal("0.00"), result.products.single().perHundred.protein)
            assertNull(result.products.single().perHundred.carbs)
            assertTrue(result.hasMore)
        } finally { client.close() }
    }

    @Test fun aPublishedProductWithoutBarcodeIsReusedByIdWithoutCreatingAnotherProduct() = runTest {
        var productReads = 0
        var entryPosts = 0
        val engine = MockEngine { request ->
            when (request.url.encodedPath to request.method) {
                "/rest/v1/food_entries" to HttpMethod.Get -> respond("[]", HttpStatusCode.OK, headers)
                "/rest/v1/food_products" to HttpMethod.Get -> {
                    productReads++
                    assertEquals("eq.catalog", request.url.parameters["id"])
                    assertEquals("eq.published", request.url.parameters["visibility_status"])
                    respond("[$row]", HttpStatusCode.OK, headers)
                }
                "/rest/v1/food_entries" to HttpMethod.Post -> {
                    entryPosts++
                    val raw = Json.parseToJsonElement(request.body.toByteArray().decodeToString())
                    val body = if (raw is JsonArray) raw.single().jsonObject else raw.jsonObject
                    assertEquals("catalog", body["product_id"]!!.jsonPrimitive.content)
                    assertFalse(body.keys.any { it.endsWith("_snapshot") })
                    respond("""[{"id":"entry","user_id":"owner","product_id":"catalog","consumed_on":"2026-11-22",
                        "meal_type":"snack","quantity":50,"unit":"ml","product_name_snapshot":"Leche",
                        "energy_kcal_100_snapshot":80,"protein_g_100_snapshot":3.2,
                        "carbs_g_100_snapshot":4.8,"fat_g_100_snapshot":4.5}]""", HttpStatusCode.Created, headers)
                }
                else -> error("No product insertion or Edge sync expected")
            }
        }
        val client = client(engine)
        try {
            val result = FoodDiaryRepository(client, { "owner" }).record(FoodEntryRequest(
                "entry", "owner", null, "ml", LocalDate.of(2026, 11, 22), MealType.SNACK,
                BigDecimal("50"), catalogProductId = "catalog"))
            assertEquals("catalog", result.productId)
            assertEquals(BigDecimal("40.00"), result.consumed.calories)
            assertEquals(1, productReads); assertEquals(1, entryPosts)
        } finally { client.close() }
    }

    @Test fun unpublishedOrMalformedResultsAreRejected() = runTest {
        val engine = MockEngine { respond("[${row.replace("published", "private")}]", HttpStatusCode.OK, headers) }
        val client = client(engine)
        try {
            assertTrue(runCatching { FoodDiaryRepository(client, { "owner" }).searchPublished("Leche", 1) }
                .exceptionOrNull() is IllegalStateException)
        } finally { client.close() }
    }
}

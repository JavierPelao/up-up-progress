package com.upupprogress.app.data.repository

import com.upupprogress.app.data.model.*
import java.io.IOException
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class ProfileRepositoryTest {
    private val date = LocalDate.of(2026, 11, 30)
    private val targets = NutritionTargets(2200, BigDecimal("140"), BigDecimal("250"), BigDecimal("70"))
    private fun status() = OnboardingStatus(
        true, "owner", "Ejemplo", 30, BigDecimal("175"), "male", BigDecimal("70"), date.minusDays(1),
        "high", "maintain_weight", "manual", targets,
    )
    private class FakeOnboarding(var status: OnboardingStatus) : OnboardingGateway {
        override suspend fun loadStatus() = status
        override suspend fun complete(submission: OnboardingSubmission): OnboardingStatus = error("No se usa el alta")
    }
    private fun update(mode: String = "manual", weight: BigDecimal? = null) = ProfileGoalUpdate(
        "owner", "light", "lose_weight", mode, targets,
        weightKg = weight, measuredOn = if (weight == null) null else date,
    )

    @Test fun manualUpdateUsesExistingActionsAndReadsBackConfirmedValues() = runTest {
        val backend = FakeOnboarding(status())
        val actions = mutableListOf<JsonObject>()
        val change = update(weight = BigDecimal("68.25"))
        val repo = ProfileRepository(backend) { body ->
            actions += body
            assertFalse("userId" in body || "user_id" in body)
            when (body["action"]!!.jsonPrimitive.content) {
                "save_weight" -> {
                    assertEquals("2026-11-30", body["measuredOn"]!!.jsonPrimitive.content)
                    backend.status = backend.status.copy(weightKg = BigDecimal("68.25"), measuredOn = date)
                }
                "save_manual" -> {
                    assertEquals(2200, body["dailyCalorieTarget"]!!.jsonPrimitive.int)
                    backend.status = backend.status.copy(activityLevel = "light", goalType = "lose_weight")
                }
                else -> error("Acción inesperada")
            }
            buildJsonObject {}
        }
        assertTrue(change.matches(repo.updateGoals(change)))
        assertEquals(listOf("save_weight", "save_manual"), actions.map { it["action"]!!.jsonPrimitive.content })
        assertTrue(change.matches(repo.updateGoals(change)))
        assertEquals(2, actions.size) // Reintento sin duplicar peso ni metas.
    }

    @Test fun automaticUpdateNeverSendsClientCalculatedTargets() = runTest {
        val backend = FakeOnboarding(status())
        var calls = 0
        val change = update("automatic")
        val repo = ProfileRepository(backend) { body ->
            calls++
            assertEquals(setOf("action", "activityLevel", "goalType"), body.keys)
            assertEquals("save_automatic", body["action"]!!.jsonPrimitive.content)
            backend.status = backend.status.copy(
                activityLevel = "light", goalType = "lose_weight", nutritionGoalMode = "automatic")
            buildJsonObject {}
        }
        assertTrue(change.matches(repo.updateGoals(change)))
        assertEquals(1, calls)
    }

    @Test fun lostGoalResponseIsConfirmedWithoutAnotherWrite() = runTest {
        val backend = FakeOnboarding(status())
        var calls = 0
        val repo = ProfileRepository(backend) {
            calls++
            backend.status = backend.status.copy(activityLevel = "light", goalType = "lose_weight")
            throw IOException("Respuesta perdida")
        }
        assertTrue(update().matches(repo.updateGoals(update())))
        assertEquals(1, calls)
    }

    @Test fun partialWeightSaveIsReportedAndRetryDoesNotResendTheWeight() = runTest {
        val backend = FakeOnboarding(status())
        var weightWrites = 0
        var failGoal = true
        val change = update(weight = BigDecimal("68"))
        val repo = ProfileRepository(backend) { body ->
            if (body["action"]!!.jsonPrimitive.content == "save_weight") {
                weightWrites++
                backend.status = backend.status.copy(weightKg = BigDecimal("68"), measuredOn = date)
            } else {
                if (failGoal) throw IOException("Sin conexión")
                backend.status = backend.status.copy(activityLevel = "light", goalType = "lose_weight")
            }
            buildJsonObject {}
        }
        val failure = runCatching { repo.updateGoals(change) }.exceptionOrNull() as ProfileUpdateException
        assertEquals(BigDecimal("68"), failure.confirmedStatus!!.weightKg)
        assertTrue(failure.message!!.contains("El peso se guardó"))
        failGoal = false
        assertTrue(change.matches(repo.updateGoals(change)))
        assertEquals(1, weightWrites)
    }

    @Test fun weightSavedBeforeAutomaticCalculationFailureCanStillSwitchToManual() = runTest {
        val backend = FakeOnboarding(status().copy(nutritionGoalMode = "automatic"))
        val repo = ProfileRepository(backend) { body ->
            if (body["action"]!!.jsonPrimitive.content == "save_weight") {
                backend.status = backend.status.copy(weightKg = BigDecimal("25"), measuredOn = date)
                throw IOException("Peso guardado, fuera del rango automático")
            }
            backend.status = backend.status.copy(nutritionGoalMode = "manual",
                activityLevel = "light", goalType = "lose_weight")
            buildJsonObject {}
        }
        val change = update(weight = BigDecimal("25"))
        assertTrue(change.matches(repo.updateGoals(change)))
    }

    @Test fun anotherUsersSnapshotNeverTriggersWrites() = runTest {
        val backend = FakeOnboarding(status().copy(userId = "other"))
        var calls = 0
        val repo = ProfileRepository(backend) { calls++; buildJsonObject {} }
        val failure = runCatching { repo.updateGoals(update()) }.exceptionOrNull() as ProfileUpdateException
        assertEquals(0, calls)
        assertNull(failure.confirmedStatus)
    }

    @Test fun decimalScaleDifferencesDoNotCreateAnotherGoal() = runTest {
        val current = status()
        val repo = ProfileRepository(FakeOnboarding(current)) { error("No debe escribir") }
        val change = ProfileGoalUpdate("owner", "high", "maintain_weight", "manual",
            targets.copy(proteinGrams = BigDecimal("140.00")))
        assertTrue(change.matches(repo.updateGoals(change)))
    }
}

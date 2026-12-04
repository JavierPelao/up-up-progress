package com.upupprogress.app.data.repository

import com.upupprogress.app.data.model.OnboardingStatus
import com.upupprogress.app.data.model.ProfileGoalUpdate
import com.upupprogress.app.data.remote.SupabaseClientProvider
import io.github.jan.supabase.functions.functions
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*

interface ProfileGateway {
    suspend fun updateGoals(update: ProfileGoalUpdate): OnboardingStatus
}

class ProfileUpdateException(
    message: String,
    val confirmedStatus: OnboardingStatus?,
) : IOException(message)

/** Reutiliza nutrition-goals y sus operaciones idempotentes, sin volver a completar el alta. */
class ProfileRepository internal constructor(
    private val onboarding: OnboardingGateway,
    private val invoke: suspend (JsonObject) -> JsonObject,
) : ProfileGateway {
    constructor() : this(OnboardingRepository(), { body ->
        val response = SupabaseClientProvider.client.functions.invoke(
            function = "nutrition-goals",
            body = body,
            headers = Headers.build { append(HttpHeaders.ContentType, "application/json") },
        )
        Json.parseToJsonElement(response.bodyAsText()).jsonObject.also {
            if ("error" in it) throw IOException("No se pudieron guardar los cambios.")
        }
    })

    override suspend fun updateGoals(update: ProfileGoalUpdate): OnboardingStatus {
        var confirmed: OnboardingStatus? = null
        suspend fun loadOwned(): OnboardingStatus = onboarding.loadStatus().also {
            check(it.isComplete && it.userId == update.userId) { "La sesión cambió." }
        }
        try {
            confirmed = loadOwned()
            if (!update.matchesWeight(confirmed)) {
                try {
                    invoke(buildJsonObject {
                        put("action", "save_weight")
                        put("weightKg", Json.parseToJsonElement(requireNotNull(update.weightKg).toPlainString()))
                        put("measuredOn", requireNotNull(update.measuredOn).toString())
                    })
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    // save_weight puede guardar el peso y fallar después al recalcular la meta anterior.
                    confirmed = loadOwned()
                    if (!update.matchesWeight(confirmed)) throw error
                }
                confirmed = loadOwned()
            }
            if (!update.matchesGoal(confirmed)) invoke(update.goalRequest())
            confirmed = loadOwned()
            check(update.matches(confirmed))
            return confirmed
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            val latest = try {
                loadOwned()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                confirmed
            }
            // Una respuesta perdida no implica que el servidor haya rechazado el guardado.
            if (latest != null && update.matches(latest)) return latest
            val weightSaved = update.weightKg != null && latest != null && update.matchesWeight(latest)
            throw ProfileUpdateException(
                if (weightSaved) "El peso se guardó, pero no se pudieron confirmar todas las metas. Puedes reintentar."
                else "No se pudieron confirmar todos los cambios. Revisa la conexión y vuelve a guardar.",
                latest,
            )
        }
    }
}

internal fun ProfileGoalUpdate.goalRequest(): JsonObject = buildJsonObject {
    put("action", if (nutritionGoalMode == "manual") "save_manual" else "save_automatic")
    put("activityLevel", activityLevel)
    put("goalType", goalType)
    if (nutritionGoalMode == "manual") {
        put("dailyCalorieTarget", targets.caloriesKcal)
        put("dailyProteinTargetG", Json.parseToJsonElement(targets.proteinGrams.toPlainString()))
        put("dailyCarbsTargetG", Json.parseToJsonElement(targets.carbsGrams.toPlainString()))
        put("dailyFatTargetG", Json.parseToJsonElement(targets.fatGrams.toPlainString()))
    }
}

package com.upupprogress.app.data.repository

import com.upupprogress.app.data.model.*
import com.upupprogress.app.data.remote.SupabaseClientProvider
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.*
import java.math.BigDecimal
import java.time.LocalDate

interface TrainingProgressGateway {
    fun currentUserId(): String?
    suspend fun loadRecordedExercises(throughInclusive: LocalDate): List<RecordedExercise>
    suspend fun loadExerciseHistory(
        exerciseId: String, fromInclusive: LocalDate, throughInclusive: LocalDate,
    ): List<ExerciseSetRecord>
}

interface TrainingGateway : TrainingProgressGateway {
    suspend fun loadRoutines(): List<RoutinePlan>
    suspend fun loadCatalog(): List<ExerciseCatalogItem>
    suspend fun loadSessions(date: LocalDate, routines: List<RoutinePlan>): List<WorkoutSession>
    suspend fun loadTrainingDates(fromInclusive: LocalDate, throughInclusive: LocalDate): Set<LocalDate>
    suspend fun saveRoutine(draft: RoutineDraft): RoutinePlan
    suspend fun replaceRoutine(originalId: String, draft: RoutineDraft): RoutinePlan
    suspend fun archiveRoutine(id: String)
    suspend fun chooseRoutine(routine: RoutinePlan, date: LocalDate, requestId: String, replaceId: String?): WorkoutSession
    suspend fun saveSet(exerciseId: String, number: Int, weight: BigDecimal, reps: Int): RecordedTrainingSet
    suspend fun completeExercise(exerciseId: String): List<RecordedTrainingSet>
    suspend fun setStatus(exerciseId: String, status: String)
    suspend fun cancelSession(sessionId: String, date: LocalDate)
    suspend fun finishSession(sessionId: String, date: LocalDate, routines: List<RoutinePlan>): WorkoutSession
}

private const val ROUTINE_COLUMNS = "id,user_id,name,description,routine_exercises(id,exercise_id,position,planned_sets,planned_reps,exercises(name))"
// Paginar las series como raíz evita recortar un historial largo en una relación anidada.
private const val HISTORY_COLUMNS = "id,workout_exercise_id,set_number,weight_kg,reps," +
    "workout_exercises!inner(id,session_id,exercise_id,completion_status,exercises(name)," +
    "workout_sessions!inner(id,user_id,routine_id,performed_on))"
private const val SESSION_COLUMNS = "id,user_id,routine_id,performed_on,finished_at,routines(id,name,description,routine_exercises(id,exercise_id,position,planned_sets,planned_reps,exercises(name))),workout_exercises(id,exercise_id,position,completion_status,exercises(name),performed_sets(id,set_number,weight_kg,reps))"

class TrainingRepository internal constructor(
    private val client: SupabaseClient,
    private val actorId: () -> String?,
    private val historyPageSize: Int,
) : TrainingGateway {
    init { require(historyPageSize in 1..500) }
    internal constructor(client: SupabaseClient, actorId: () -> String?) : this(client, actorId, 500)
    constructor() : this(SupabaseClientProvider.client, { SupabaseClientProvider.client.auth.currentUserOrNull()?.id })
    override fun currentUserId(): String? = actorId()
    private fun actor() = checkNotNull(currentUserId()) { "Inicia sesión para continuar." }
    private suspend fun ensureActor(expected: String) {
        currentCoroutineContext().ensureActive()
        check(actor() == expected) { "La sesión cambió." }
    }

    override suspend fun loadRoutines(): List<RoutinePlan> {
        val owner = actor()
        val rows = mutableListOf<JsonObject>()
        var offset = 0L
        do {
            val page = client.from("routines").select(Columns.raw(ROUTINE_COLUMNS)) {
                filter { eq("user_id", owner); eq("is_archived", false) }
                order("name", Order.ASCENDING); order("id", Order.ASCENDING)
                range(offset, offset + 199)
            }.decodeList<JsonObject>()
            ensureActor(owner)
            check(page.all { it.value("user_id") == owner })
            rows.addAll(page); offset += 200
        } while (page.size == 200)
        return rows.map(::routine)
    }

    override suspend fun loadCatalog(): List<ExerciseCatalogItem> {
        val owner = actor()
        val result = mutableListOf<ExerciseCatalogItem>()
        var offset = 0L
        do {
            // RLS solo permite catálogo común y ejercicios propios.
            val page = client.from("exercises").select(Columns.raw("id,name,created_by")) {
                order("name", Order.ASCENDING); order("id", Order.ASCENDING)
                range(offset, offset + 499)
            }.decodeList<JsonObject>()
            ensureActor(owner)
            check(page.all { it.value("created_by") == null || it.value("created_by") == owner })
            result.addAll(page.map { ExerciseCatalogItem(it.required("id"), it.required("name")) })
            offset += 500
        } while (page.size == 500)
        return result
    }

    override suspend fun loadSessions(date: LocalDate, routines: List<RoutinePlan>): List<WorkoutSession> {
        val owner = actor()
        val rows = mutableListOf<JsonObject>()
        var offset = 0L
        do {
            val page = client.from("workout_sessions").select(Columns.raw(SESSION_COLUMNS)) {
                filter { eq("user_id", owner); eq("performed_on", date.toString()) }
                order("created_at", Order.DESCENDING); order("id", Order.DESCENDING)
                range(offset, offset + 199)
            }.decodeList<JsonObject>()
            ensureActor(owner)
            check(page.all { it.value("user_id") == owner && it.value("performed_on") == date.toString() })
            rows.addAll(page); offset += 200
        } while (page.size == 200)
        return rows.map { session(it, routines) }
    }

    /** Historial de sesiones finalizadas o con series efectivas, sin contar solo la planificación. */
    override suspend fun loadTrainingDates(fromInclusive: LocalDate, throughInclusive: LocalDate): Set<LocalDate> {
        require(fromInclusive <= throughInclusive)
        val owner = actor()
        val dates = mutableSetOf<LocalDate>()
        var offset = 0L
        do {
            val page = client.from("performed_sets").select(Columns.raw(
                "id,reps,workout_exercises!inner(workout_sessions!inner(user_id,performed_on))",
            )) {
                filter {
                    gt("reps", 0)
                    eq("workout_exercises.workout_sessions.user_id", owner)
                    and(referencedTable = "workout_exercises.workout_sessions") {
                        gte("performed_on", fromInclusive.toString())
                        lte("performed_on", throughInclusive.toString())
                    }
                }
                order("id", Order.ASCENDING)
                range(offset, offset + historyPageSize - 1)
            }.decodeList<JsonObject>()
            ensureActor(owner)
            page.forEach { row ->
                val session = checkNotNull(row.child("workout_exercises")?.child("workout_sessions"))
                val date = LocalDate.parse(session.required("performed_on"))
                check(session.required("user_id") == owner && date in fromInclusive..throughInclusive)
                check(row.required("reps").toInt() > 0)
                dates.add(date)
            }
            offset += page.size
        } while (page.isNotEmpty())
        // Una finalización confirmada también deja historial aunque no haya series efectivas.
        offset = 0L
        do {
            val page = client.from("workout_sessions").select(Columns.raw(
                "id,user_id,performed_on,finished_at",
            )) {
                filter {
                    eq("user_id", owner)
                    and {
                        gte("performed_on", fromInclusive.toString())
                        lte("performed_on", throughInclusive.toString())
                    }
                }
                order("id", Order.ASCENDING)
                range(offset, offset + historyPageSize - 1)
            }.decodeList<JsonObject>()
            ensureActor(owner)
            page.forEach { row ->
                val date = LocalDate.parse(row.required("performed_on"))
                check(row.required("user_id") == owner && date in fromInclusive..throughInclusive)
                check("finished_at" in row)
                if (row.value("finished_at") != null) dates.add(date)
            }
            offset += page.size
        } while (page.isNotEmpty())
        return dates
    }

    /** El selector usa historial, nunca ejercicios solo planificados ni el catálogo general. */
    override suspend fun loadRecordedExercises(throughInclusive: LocalDate): List<RecordedExercise> {
        val owner = actor()
        val recorded = mutableListOf<RecordedExercise>()
        var offset = 0L
        do {
            val page = client.from("workout_exercises").select(Columns.raw(
                "id,session_id,exercise_id,exercises(name)," +
                    "workout_sessions!inner(id,user_id,performed_on),performed_sets!inner(id)",
            )) {
                filter {
                    eq("workout_sessions.user_id", owner)
                    lte("workout_sessions.performed_on", throughInclusive.toString())
                }
                order("id", Order.ASCENDING)
                range(offset, offset + historyPageSize - 1)
            }.decodeList<JsonObject>()
            ensureActor(owner)
            recorded.addAll(page.map { row ->
                val session = checkNotNull(row.child("workout_sessions"))
                val date = LocalDate.parse(session.required("performed_on"))
                check(session.required("user_id") == owner && date <= throughInclusive)
                check(row.required("session_id") == session.required("id"))
                check(row.objects("performed_sets").isNotEmpty())
                RecordedExercise(row.required("exercise_id"),
                    row.child("exercises")?.value("name") ?: "Ejercicio", date)
            })
            offset += page.size
        } while (page.isNotEmpty())
        return recorded.groupBy { it.id }.values.map { rows ->
            rows.first().copy(firstPerformedOn = rows.minOf { it.firstPerformedOn })
        }.sortedWith(compareBy<RecordedExercise> { it.name.lowercase() }.thenBy { it.id })
    }

    /** Solo lectura; incluye pending/skipped porque ambos pueden conservar series efectivas. */
    override suspend fun loadExerciseHistory(
        exerciseId: String, fromInclusive: LocalDate, throughInclusive: LocalDate,
    ): List<ExerciseSetRecord> {
        require(exerciseId.isNotBlank() && !throughInclusive.isBefore(fromInclusive))
        val owner = actor()
        val result = mutableListOf<ExerciseSetRecord>()
        var offset = 0L
        do {
            val page = client.from("performed_sets").select(Columns.raw(HISTORY_COLUMNS)) {
                filter {
                    eq("workout_exercises.exercise_id", exerciseId)
                    eq("workout_exercises.workout_sessions.user_id", owner)
                    // Agrupar los límites conserva ambos filtros sobre la misma columna en el SDK.
                    and(referencedTable = "workout_exercises.workout_sessions") {
                        gte("performed_on", fromInclusive.toString())
                        lte("performed_on", throughInclusive.toString())
                    }
                }
                order("id", Order.ASCENDING)
                range(offset, offset + historyPageSize - 1)
            }.decodeList<JsonObject>()
            ensureActor(owner)
            result.addAll(page.map { row ->
                val exercise = checkNotNull(row.child("workout_exercises"))
                val session = checkNotNull(exercise.child("workout_sessions"))
                val date = LocalDate.parse(session.required("performed_on"))
                check(session.required("user_id") == owner && exercise.required("exercise_id") == exerciseId)
                check(date in fromInclusive..throughInclusive)
                check(row.required("workout_exercise_id") == exercise.required("id") &&
                    exercise.required("session_id") == session.required("id"))
                ExerciseSetRecord(
                    userId = owner, sessionId = session.required("id"), routineId = session.value("routine_id"),
                    performedOn = date, workoutExerciseId = exercise.required("id"), exerciseId = exerciseId,
                    exerciseName = exercise.child("exercises")?.value("name") ?: "Ejercicio",
                    completionStatus = exercise.value("completion_status") ?: "pending", set = recordedSet(row),
                )
            })
            // Continuar hasta una página vacía también respeta límites del servidor menores que 500.
            offset += page.size
        } while (page.isNotEmpty())
        return result
    }

    override suspend fun saveRoutine(draft: RoutineDraft): RoutinePlan {
        require(draft.isValid)
        val owner = actor()
        val id = client.postgrest.rpc("save_training_routine", buildJsonObject {
            put("p_routine_id", draft.id); put("p_name", draft.name.trim())
            put("p_description", draft.description.trim())
            put("p_exercises", JsonArray(draft.exercises.map { item -> buildJsonObject {
                put("id", item.id); put("exercise_id", item.exerciseId)
                put("name", item.name.trim()); put("planned_sets", item.plannedSets); put("planned_reps", item.plannedReps)
            } }))
        }).decodeAs<String>()
        ensureActor(owner)
        check(id == draft.id)
        val row = client.from("routines").select(Columns.raw(ROUTINE_COLUMNS)) {
            filter { eq("id", id); eq("user_id", owner) }
        }.decodeSingle<JsonObject>()
        ensureActor(owner)
        return routine(row).also { check(it.id == draft.id && it.exercises.size == draft.exercises.size) }
    }

    override suspend fun replaceRoutine(originalId: String, draft: RoutineDraft): RoutinePlan {
        require(draft.isValid && originalId != draft.id)
        val owner = actor()
        val id = client.postgrest.rpc("replace_training_routine", buildJsonObject {
            put("p_original_routine_id", originalId); put("p_routine_id", draft.id)
            put("p_name", draft.name.trim()); put("p_description", draft.description.trim())
            put("p_exercises", JsonArray(draft.exercises.map { item -> buildJsonObject {
                put("id", item.id); put("exercise_id", item.exerciseId); put("name", item.name.trim())
                put("planned_sets", item.plannedSets); put("planned_reps", item.plannedReps)
            } }))
        }).decodeAs<String>()
        ensureActor(owner)
        check(id == draft.id)
        val row = client.from("routines").select(Columns.raw(ROUTINE_COLUMNS)) {
            filter { eq("id", id); eq("user_id", owner) }
        }.decodeSingle<JsonObject>()
        ensureActor(owner)
        return routine(row).also { check(it.id == draft.id && it.exercises.size == draft.exercises.size) }
    }

    override suspend fun archiveRoutine(id: String) {
        val owner = actor()
        val result = client.postgrest.rpc("archive_training_routine", buildJsonObject {
            put("p_routine_id", id)
        }).decodeAs<String>()
        ensureActor(owner)
        check(result == id)
    }

    override suspend fun chooseRoutine(
        routine: RoutinePlan, date: LocalDate, requestId: String, replaceId: String?,
    ): WorkoutSession {
        val owner = actor()
        val id = client.postgrest.rpc("select_training_routine", buildJsonObject {
            put("p_session_id", requestId); put("p_routine_id", routine.id)
            put("p_performed_on", date.toString()); put("p_replace_session_id", replaceId)
        }).decodeAs<String>()
        ensureActor(owner)
        check(id == requestId)
        val row = client.from("workout_sessions").select(Columns.raw(SESSION_COLUMNS)) {
            filter { eq("id", requestId); eq("user_id", owner) }
        }.decodeSingle<JsonObject>()
        ensureActor(owner)
        return session(row, listOf(routine)).also {
            check(it.id == requestId && it.routineId == routine.id && it.performedOn == date.toString())
        }
    }

    override suspend fun saveSet(exerciseId: String, number: Int, weight: BigDecimal, reps: Int): RecordedTrainingSet {
        require(number in 1..TrainingInputLimits.MAX_SETS && reps in 0..TrainingInputLimits.MAX_REPS)
        require(weight >= BigDecimal.ZERO && weight <= BigDecimal("99999.99") && weight.scale() <= 2)
        val owner = actor()
        val row = client.postgrest.rpc("save_training_set", buildJsonObject {
            put("p_workout_exercise_id", exerciseId); put("p_set_number", number)
            put("p_weight_kg", JsonUnquotedLiteral(weight.toPlainString())); put("p_reps", reps)
        }).decodeAs<JsonObject>()
        ensureActor(owner)
        return recordedSet(row).also { check(it.number == number && it.reps == reps && it.weightKg.toBigDecimal().compareTo(weight) == 0) }
    }

    override suspend fun completeExercise(exerciseId: String): List<RecordedTrainingSet> {
        val owner = actor()
        val row = client.postgrest.rpc("complete_training_exercise", buildJsonObject {
            put("p_workout_exercise_id", exerciseId)
        }).decodeAs<JsonObject>()
        ensureActor(owner)
        check(row.required("id") == exerciseId && row.required("completion_status") == "completed")
        return row.objects("performed_sets").map(::recordedSet).sortedBy { it.number }
    }

    override suspend fun setStatus(exerciseId: String, status: String) {
        require(status in setOf("pending", "completed", "skipped"))
        val owner = actor()
        val id = client.postgrest.rpc("set_training_exercise_status", buildJsonObject {
            put("p_workout_exercise_id", exerciseId); put("p_status", status)
        }).decodeAs<String>()
        ensureActor(owner)
        check(id == exerciseId)
    }

    /** El DELETE de la sesión elimina sus ejercicios y series mediante las FK existentes. */
    override suspend fun cancelSession(sessionId: String, date: LocalDate) {
        val owner = actor()
        client.from("workout_sessions").delete {
            filter {
                eq("id", sessionId); eq("user_id", owner); eq("performed_on", date.toString())
                exact("finished_at", null)
            }
        }
        ensureActor(owner)
        val remaining = client.from("workout_sessions").select(Columns.raw("id")) {
            filter { eq("id", sessionId); eq("user_id", owner) }
        }.decodeList<JsonObject>()
        ensureActor(owner)
        check(remaining.isEmpty()) { "No se pudo confirmar la cancelación." }
    }

    override suspend fun finishSession(sessionId: String, date: LocalDate, routines: List<RoutinePlan>): WorkoutSession {
        val owner = actor()
        val id = client.postgrest.rpc("finish_training_session", buildJsonObject {
            put("p_session_id", sessionId)
        }).decodeAs<String>()
        ensureActor(owner)
        check(id == sessionId)
        return loadSessions(date, routines).first { it.id == sessionId }.also {
            check(it.isFinished && it.exercises.none { exercise -> exercise.completionStatus == "pending" })
        }
    }

    private fun routine(row: JsonObject): RoutinePlan = RoutinePlan(
        row.required("id"), row.required("name"), row.value("description"),
        row.objects("routine_exercises").sortedBy { it.required("position").toInt() }.map {
            PlannedExercise(it.required("id"), it.required("exercise_id"), it.child("exercises")?.value("name") ?: "Ejercicio",
                it.required("planned_sets").toInt(), it.required("planned_reps").toInt())
        },
    )

    private fun session(row: JsonObject, routines: List<RoutinePlan>): WorkoutSession {
        // Una versión retirada del listado sigue siendo la plantilla de su sesión histórica.
        val storedPlan = row.child("routines")?.takeIf { it.value("id") != null && it["routine_exercises"] is JsonArray }
        val plan = storedPlan?.let(::routine) ?: routines.firstOrNull { it.id == row.value("routine_id") }
        return WorkoutSession(
            row.required("id"), row.required("performed_on"), row.value("routine_id"),
            row.child("routines")?.value("name") ?: "Rutina registrada",
            row.objects("workout_exercises").sortedBy { it.required("position").toInt() }.map { item ->
                val position = item.required("position").toInt()
                val sets = item.objects("performed_sets").map(::recordedSet).sortedBy { it.number }
                val planned = plan?.exercises?.getOrNull(position - 1)?.takeIf { it.exerciseId == item.value("exercise_id") }
                WorkoutExercise(item.required("id"), item.required("exercise_id"),
                    item.child("exercises")?.value("name") ?: "Ejercicio",
                    position, planned?.plannedSets ?: (sets.maxOfOrNull { it.number } ?: 0),
                    planned?.plannedReps ?: 0, item.value("completion_status") ?: "pending", sets)
            },
            routineDescription = row.child("routines")?.value("description") ?: plan?.description,
            finishedAt = row.value("finished_at"),
        )
    }

    private fun recordedSet(row: JsonObject) = RecordedTrainingSet(
        row.required("id"), row.required("set_number").toInt(), row.required("weight_kg"), row.required("reps").toInt(),
    )
}

private fun JsonObject.value(key: String): String? = (get(key) as? JsonPrimitive)?.contentOrNull
private fun JsonObject.required(key: String): String = requireNotNull(value(key)) { "Respuesta de entrenamiento incompleta." }
private fun JsonObject.objects(key: String) = (get(key) as? JsonArray)?.map { it.jsonObject }.orEmpty()
private fun JsonObject.child(key: String): JsonObject? = when (val child = get(key)) {
    is JsonObject -> child
    is JsonArray -> child.firstOrNull() as? JsonObject
    else -> null
}

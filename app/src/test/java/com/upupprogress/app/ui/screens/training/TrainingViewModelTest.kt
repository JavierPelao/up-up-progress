package com.upupprogress.app.ui.screens.training

import androidx.lifecycle.SavedStateHandle
import com.upupprogress.app.data.model.*
import com.upupprogress.app.data.repository.TrainingGateway
import java.math.BigDecimal
import java.time.LocalDate
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(JUnit4::class)
class TrainingViewModelTest {
    private val day = LocalDate.of(2026, 11, 10)
    private val first = RoutinePlan("one", "Rutina A", "Ejemplo", listOf(
        PlannedExercise("p1", "e1", "Sentadilla", 2, 10),
        PlannedExercise("p2", "e2", "Flexiones", 1, 12),
    ))
    private val second = first.copy(id = "two", name = "Rutina B")
    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun resetMain() { Dispatchers.resetMain() }

    private class Fake(val plans: MutableList<RoutinePlan>) : TrainingGateway {
        var user = "owner"
        val sessions = linkedMapOf<String, WorkoutSession>()
        val selections = mutableListOf<Pair<String,String?>>()
        val weights = mutableListOf<BigDecimal>()
        var loseSelectionResponse = false
        var failSessionLoads = false
        var failStatus = false
        var failHistory = false
        val historyRequests = mutableListOf<Triple<String, LocalDate, LocalDate>>()
        var routineCalls = 0
        var loseEditResponse = false
        var loseArchiveResponse = false
        val edits = mutableMapOf<String, RoutinePlan>()
        val archiveCalls = mutableListOf<String>()
        override fun currentUserId() = user
        override suspend fun loadRoutines() = plans.toList()
        override suspend fun loadCatalog() = emptyList<ExerciseCatalogItem>()
        override suspend fun loadRecordedExercises(throughInclusive: LocalDate) = emptyList<RecordedExercise>()
        override suspend fun loadExerciseHistory(
            exerciseId: String, fromInclusive: LocalDate, throughInclusive: LocalDate,
        ): List<ExerciseSetRecord> {
            historyRequests.add(Triple(exerciseId, fromInclusive, throughInclusive))
            if (failHistory) throw IOException("synthetic history failure")
            return sessions.values.filter {
                LocalDate.parse(it.performedOn) in fromInclusive..throughInclusive
            }.flatMap { session ->
                session.exercises.filter { it.exerciseId == exerciseId }.flatMap { exercise ->
                    exercise.sets.map { set ->
                        ExerciseSetRecord(user, session.id, session.routineId, LocalDate.parse(session.performedOn),
                            exercise.id, exerciseId, exercise.name, exercise.completionStatus, set)
                    }
                }
            }
        }
        override suspend fun loadSessions(date: LocalDate, routines: List<RoutinePlan>): List<WorkoutSession> {
            if (failSessionLoads) throw IOException("synthetic failed session load")
            return sessions.values.filter { it.performedOn == date.toString() }
        }
        override suspend fun loadTrainingDates(fromInclusive: LocalDate, throughInclusive: LocalDate) =
            sessions.values.filter { session ->
                LocalDate.parse(session.performedOn) in fromInclusive..throughInclusive &&
                    (session.isFinished || session.exercises.any { exercise -> exercise.sets.any { it.reps > 0 } })
            }.map { LocalDate.parse(it.performedOn) }.toSet()

        override suspend fun saveRoutine(draft: RoutineDraft): RoutinePlan {
            routineCalls++
            return RoutinePlan(draft.id,draft.name,draft.description,draft.exercises).also {
                if (plans.none { row -> row.id == it.id }) plans.add(it)
            }
        }
        override suspend fun replaceRoutine(originalId: String, draft: RoutineDraft): RoutinePlan {
            val result = edits[draft.id] ?: RoutinePlan(draft.id, draft.name, draft.description, draft.exercises).also {
                plans.removeAll { row -> row.id == originalId }
                plans.add(it)
                edits[draft.id] = it
            }
            if (loseEditResponse) throw IOException("synthetic lost edit response")
            return result
        }
        override suspend fun archiveRoutine(id: String) {
            archiveCalls.add(id)
            plans.removeAll { it.id == id }
            if (loseArchiveResponse) throw IOException("synthetic lost archive response")
        }
        override suspend fun chooseRoutine(routine: RoutinePlan, date: LocalDate, requestId: String, replaceId: String?): WorkoutSession {
            selections.add(requestId to replaceId)
            val result = sessions[requestId] ?: WorkoutSession(
                requestId, date.toString(), routine.id, routine.name,
                routine.exercises.mapIndexed { index, item ->
                    WorkoutExercise("$requestId-$index", item.exerciseId!!, item.name, index+1, item.plannedSets, item.plannedReps)
                },
            ).also {
                sessions.remove(replaceId)
                sessions[requestId] = it
            }
            if (loseSelectionResponse) throw IOException("synthetic lost response")
            return result
        }
        override suspend fun saveSet(exerciseId: String, number: Int, weight: BigDecimal, reps: Int): RecordedTrainingSet {
            weights.add(weight)
            val item = RecordedTrainingSet("$exerciseId:$number",number,weight.toPlainString(),reps)
            sessions.replaceAll { _, session -> session.copy(exercises = session.exercises.map {
                if (it.id == exerciseId) it.copy(sets = it.sets.filterNot { row -> row.number == number } + item,
                    completionStatus = "pending") else it
            }) }
            return item
        }
        override suspend fun completeExercise(exerciseId: String): List<RecordedTrainingSet> {
            if (failStatus) throw IOException("synthetic failed completion")
            val exercise = sessions.values.flatMap { it.exercises }.first { it.id == exerciseId }
            val sets = (1..exercise.plannedSets).map { number ->
                exercise.sets.firstOrNull { it.number == number }
                    ?: RecordedTrainingSet("$exerciseId:$number", number, "0", 0)
            }
            sessions.replaceAll { _, session -> session.copy(exercises = session.exercises.map {
                if (it.id == exerciseId) it.copy(completionStatus = "completed", sets = sets) else it
            }) }
            return sets
        }
        val cancelCalls = mutableListOf<String>()
        var loseCancelResponse = false
        override suspend fun cancelSession(sessionId: String, date: LocalDate) {
            cancelCalls.add(sessionId)
            sessions.remove(sessionId)
            if (loseCancelResponse) throw IOException("synthetic lost cancellation response")
        }

        var loseFinishResponse = false
        var finishCalls = 0
        override suspend fun finishSession(sessionId: String, date: LocalDate, routines: List<RoutinePlan>): WorkoutSession {
            finishCalls++
            val current = sessions.getValue(sessionId)
            val result = if (current.isFinished) current else current.copy(
                finishedAt = "2026-11-10T12:00:00Z",
                exercises = current.exercises.map {
                    if (it.completionStatus == "pending") it.copy(completionStatus = "skipped") else it
                },
            )
            sessions[sessionId] = result
            if (loseFinishResponse) throw IOException("synthetic lost finish response")
            return result
        }

        override suspend fun setStatus(exerciseId: String, status: String) {
            if (failStatus) throw IOException("synthetic failed status update")
            sessions.replaceAll { _, session -> session.copy(exercises = session.exercises.map {
                if (it.id == exerciseId) it.copy(completionStatus = status) else it
            }) }
        }
    }

    @Test fun finishedTrainingCanReturnToLibraryWithoutAllowingAnotherSelection() = runTest {
        val repo = Fake(mutableListOf(first, second))
        val saved = SavedStateHandle()
        val vm = TrainingViewModel(saved, repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.requestRoutine(first.id); advanceUntilIdle()
        vm.finishRoutine(true); advanceUntilIdle()
        val id = vm.uiState.value.activeSessionId
        assertTrue(vm.uiState.value.hasFinishedTrainingToday)
        vm.openRoutineLibrary(); advanceUntilIdle()
        assertEquals(TrainingPage.LIBRARY, vm.uiState.value.page)
        assertFalse(vm.uiState.value.canChooseRoutine)
        assertTrue(vm.uiState.value.canManageRoutines)
        vm.requestRoutine(second.id); vm.changeRoutine()
        assertEquals(1, repo.selections.size)
        vm.viewRoutine(second.id)
        assertEquals(TrainingPage.ROUTINE_DETAILS, vm.uiState.value.page)
        assertFalse(vm.uiState.value.canChooseRoutine)
        vm.requestRoutine(second.id)
        assertEquals(1, repo.selections.size)
        vm.back(); vm.refresh(); advanceUntilIdle()
        assertEquals(TrainingPage.LIBRARY, vm.uiState.value.page)
        vm.startCreate(); vm.back(); advanceUntilIdle()
        assertEquals(TrainingPage.LIBRARY, vm.uiState.value.page)
        vm.toggleRoutineManagement(); vm.back()
        assertEquals(TrainingPage.LIBRARY, vm.uiState.value.page)
        assertFalse(vm.uiState.value.isManagingRoutines)
        val restored = TrainingViewModel(saved, repo, { day })
        restored.activate("owner"); advanceUntilIdle()
        assertEquals(TrainingPage.LIBRARY, restored.uiState.value.page)
        assertFalse(restored.uiState.value.canChooseRoutine)
        restored.openSession(id!!)
        assertEquals(TrainingPage.WORKOUT, restored.uiState.value.page)
        assertTrue(restored.uiState.value.activeSession!!.isFinished)
        val tomorrow = restored.uiState.value.copy(today = day.plusDays(1), selectedDate = day.plusDays(1))
        assertFalse(tomorrow.hasFinishedTrainingToday)
        assertTrue(tomorrow.canChooseRoutine)
        restored.clear(); vm.clear()
    }

    @Test fun finishingStaysOnTheRecordUntilReturningToTheSectionOrForeground() = runTest {
        val repo = Fake(mutableListOf(first))
        val vm = TrainingViewModel(SavedStateHandle(), repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.enterRoutines()
        vm.requestRoutine(first.id); advanceUntilIdle()
        vm.finishRoutine(true); advanceUntilIdle()
        val id = vm.uiState.value.activeSessionId!!
        assertEquals(TrainingPage.WORKOUT, vm.uiState.value.page)
        assertTrue(vm.uiState.value.activeSession!!.isFinished)
        vm.refresh(); advanceUntilIdle()
        assertEquals(TrainingPage.WORKOUT, vm.uiState.value.page)
        // Entrada desde otra sección o primer plano: mismo evento que usa MainActivity.
        vm.enterRoutines(); advanceUntilIdle()
        assertEquals(TrainingPage.LIBRARY, vm.uiState.value.page)
        assertFalse(vm.uiState.value.canChooseRoutine)
        vm.openSession(id)
        assertEquals(TrainingPage.WORKOUT, vm.uiState.value.page)
        vm.refresh(); advanceUntilIdle()
        assertEquals(TrainingPage.WORKOUT, vm.uiState.value.page)
        vm.enterRoutines(); advanceUntilIdle()
        assertEquals(TrainingPage.LIBRARY, vm.uiState.value.page)
        assertEquals(1, repo.finishCalls)
        vm.clear()
    }

    @Test fun reopeningWithAFinishedSessionUsesLibraryWithOrWithoutSavedState() = runTest {
        val repo = Fake(mutableListOf(first))
        val saved = SavedStateHandle()
        val vm = TrainingViewModel(saved, repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.requestRoutine(first.id); advanceUntilIdle()
        vm.finishRoutine(true); advanceUntilIdle()
        assertEquals(TrainingPage.WORKOUT, vm.uiState.value.page)
        val restoredState = SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) })
        val restored = TrainingViewModel(restoredState, repo, { day })
        restored.activate("owner"); advanceUntilIdle()
        assertEquals(TrainingPage.LIBRARY, restored.uiState.value.page)
        assertTrue(restored.uiState.value.activeSession!!.isFinished)
        assertFalse(restored.uiState.value.canChooseRoutine)
        val fresh = TrainingViewModel(SavedStateHandle(), repo, { day })
        fresh.activate("owner")
        fresh.enterRoutines() // Puede llegar mientras la consulta inicial sigue en curso.
        advanceUntilIdle()
        assertEquals(TrainingPage.LIBRARY, fresh.uiState.value.page)
        assertTrue(fresh.uiState.value.activeSession!!.isFinished)
        assertFalse(fresh.uiState.value.canChooseRoutine)
        fresh.openToday(); advanceUntilIdle()
        assertEquals(TrainingPage.LIBRARY, fresh.uiState.value.page)
        fresh.clear(); restored.clear(); vm.clear()
    }

    @Test fun cancelCurrentSessionRequiresConfirmationAndPreservesLibraryAndOtherDates() = runTest {
        val repo = Fake(mutableListOf(first, second))
        val vm = TrainingViewModel(SavedStateHandle(), repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.requestRoutine(first.id); advanceUntilIdle()
        val session = vm.uiState.value.activeSession!!
        val exercise = session.exercises.first()
        vm.editSeries(exercise.id, 1, "70", "8"); advanceUntilIdle()
        repo.sessions["older"] = session.copy(id = "older", performedOn = day.minusDays(1).toString())
        vm.changeRoutine()
        vm.requestCancelRoutine()
        assertEquals(session.id, vm.uiState.value.confirmCancelSessionId)
        assertTrue(repo.cancelCalls.isEmpty())
        vm.dismissCancelRoutine()
        assertTrue(repo.sessions.containsKey(session.id))
        vm.requestCancelRoutine(); vm.confirmCancelRoutine(); vm.confirmCancelRoutine()
        advanceUntilIdle()
        assertEquals(listOf(session.id), repo.cancelCalls)
        assertEquals(setOf("older"), repo.sessions.keys)
        assertEquals(2, repo.plans.size)
        assertEquals(TrainingPage.LIBRARY, vm.uiState.value.page)
        assertFalse(vm.uiState.value.changingRoutine)
        assertTrue(vm.uiState.value.canManageRoutines)
        assertTrue(vm.uiState.value.todaySessions.isEmpty())
        assertFalse(day in vm.uiState.value.recordedDates)
        vm.refresh(); advanceUntilIdle()
        assertEquals(TrainingPage.LIBRARY, vm.uiState.value.page)
        vm.clear()
    }

    @Test fun uncertainCancellationRestoresSameIdAndBlocksOtherOperationsUntilChecked() = runTest {
        val repo = Fake(mutableListOf(first, second))
        val saved = SavedStateHandle()
        val vm = TrainingViewModel(saved, repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.requestRoutine(first.id); advanceUntilIdle()
        val id = vm.uiState.value.activeSessionId!!
        vm.changeRoutine(); vm.requestCancelRoutine()
        repo.loseCancelResponse = true
        vm.confirmCancelRoutine(); advanceUntilIdle()
        assertEquals(id, vm.uiState.value.pendingCancelSessionId)
        assertFalse(vm.uiState.value.canChooseRoutine)
        vm.requestRoutine(second.id); vm.selectDate(day.minusDays(1))
        assertEquals(day, vm.uiState.value.selectedDate)
        val restored = TrainingViewModel(saved, repo, { day })
        restored.activate("owner"); advanceUntilIdle()
        assertEquals(id, restored.uiState.value.pendingCancelSessionId)
        repo.loseCancelResponse = false
        restored.retryCancelRoutine(); advanceUntilIdle()
        assertEquals(listOf(id, id), repo.cancelCalls)
        assertNull(restored.uiState.value.pendingCancelSessionId)
        assertEquals(TrainingPage.LIBRARY, restored.uiState.value.page)
        restored.clear(); vm.clear()
    }

    @Test fun cancellationIsBlockedWithUnconfirmedSeriesOrFinishedTraining() = runTest {
        val repo = Fake(mutableListOf(first))
        val vm = TrainingViewModel(SavedStateHandle(), repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.requestRoutine(first.id); advanceUntilIdle()
        val session = vm.uiState.value.activeSession!!
        vm.changeRoutine()
        vm.editSeries(session.exercises.first().id, 1, "70", "")
        advanceUntilIdle()
        vm.requestCancelRoutine()
        assertNull(vm.uiState.value.confirmCancelSessionId)
        vm.discardSeriesEdit(session.exercises.first().id, 1)
        repo.sessions[session.id] = session.copy(finishedAt = "2026-11-10T12:00:00Z")
        vm.refresh(); advanceUntilIdle()
        vm.requestCancelRoutine()
        assertNull(vm.uiState.value.confirmCancelSessionId)
        assertTrue(repo.cancelCalls.isEmpty())
        vm.clear()
    }

    @Test fun createWithoutWeightsEditReorderRemoveAndSaveOnlyOnce() = runTest {
        val repo = Fake(mutableListOf())
        val vm = TrainingViewModel(SavedStateHandle(),repo,{day})
        vm.activate("owner"); advanceUntilIdle()
        vm.startCreate(); vm.changeName("Mi rutina")
        first.exercises.forEach(vm::putExercise)
        vm.moveExercise("p1","p2")
        assertEquals(listOf("p2","p1"),vm.uiState.value.draft.exercises.map { it.id })
        vm.putExercise(first.exercises[0].copy(plannedReps=8))
        vm.removeExercise("p2")
        assertTrue(vm.uiState.value.draft.isValid)
        vm.saveRoutine(); vm.saveRoutine(); advanceUntilIdle()
        assertEquals(1,repo.routineCalls)
        assertEquals(8,repo.plans.single().exercises.single().plannedReps)
        assertEquals(TrainingPage.LIBRARY,vm.uiState.value.page)
        vm.clear()
    }

    @Test fun eachValidSeriesSavesAutomaticallyAndBlankWeightIsZero() = runTest {
        val repo = Fake(mutableListOf(first))
        val vm = TrainingViewModel(SavedStateHandle(),repo,{day})
        vm.activate("owner"); advanceUntilIdle()
        vm.requestRoutine(first.id); advanceUntilIdle()
        val exercise = vm.uiState.value.activeSession!!.exercises[0]
        vm.editSeries(exercise.id,1,reps="10")
        advanceTimeBy(699)
        assertTrue(repo.weights.isEmpty())
        advanceUntilIdle()
        assertEquals(BigDecimal.ZERO,repo.weights.single())
        assertEquals("0",vm.uiState.value.inputs["${exercise.id}:1"]!!.weight)
        vm.editSeries(exercise.id,2,weight="22,50",reps="8"); advanceUntilIdle()
        vm.markExercise(exercise.id,"completed"); advanceUntilIdle()
        assertEquals("completed",vm.uiState.value.activeSession!!.exercises[0].completionStatus)
        val skipped = vm.uiState.value.activeSession!!.exercises[1]
        vm.markExercise(skipped.id,"skipped"); advanceUntilIdle()
        assertEquals("skipped",vm.uiState.value.activeSession!!.exercises[1].completionStatus)
        assertTrue(vm.uiState.value.activeSession!!.exercises[1].sets.isEmpty())
        vm.clear()
    }

    @Test fun exerciseStatusCanBeDeselectedAndSwitchedWithoutLosingRecordedSets() = runTest {
        val repo = Fake(mutableListOf(first))
        val vm = TrainingViewModel(SavedStateHandle(), repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.requestRoutine(first.id); advanceUntilIdle()
        val id = vm.uiState.value.activeSession!!.exercises.first().id
        vm.markExercise(id, "skipped"); advanceUntilIdle()
        vm.markExercise(id, "skipped"); advanceUntilIdle()
        assertEquals("pending", repo.sessions.values.single().exercises.first().completionStatus)
        vm.editSeries(id, 1, reps = "10"); advanceUntilIdle()
        vm.editSeries(id, 2, reps = "8"); advanceUntilIdle()
        val recorded = vm.uiState.value.activeSession!!.exercises.first().sets
        vm.markExercise(id, "skipped"); advanceUntilIdle()
        vm.markExercise(id, "completed"); advanceUntilIdle()
        assertEquals("completed", vm.uiState.value.activeSession!!.exercises.first().completionStatus)
        vm.markExercise(id, "completed"); advanceUntilIdle()
        assertEquals("pending", repo.sessions.values.single().exercises.first().completionStatus)
        assertEquals("pending", vm.uiState.value.activeSession!!.exercises.first().completionStatus)
        vm.markExercise(id, "completed"); advanceUntilIdle()
        vm.markExercise(id, "skipped"); advanceUntilIdle()
        assertEquals("skipped", vm.uiState.value.activeSession!!.exercises.first().completionStatus)
        assertEquals(recorded, repo.sessions.values.single().exercises.first().sets)
        vm.clear()
    }

    @Test fun confirmedCompletionFillsOnlyMissingSetsAndZeroRepsSaveNormally() = runTest {
        val repo = Fake(mutableListOf(first))
        val vm = TrainingViewModel(SavedStateHandle(), repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.requestRoutine(first.id); advanceUntilIdle()
        val id = vm.uiState.value.activeSession!!.exercises.first().id
        vm.editSeries(id, 1, weight = "12.5", reps = "8"); advanceUntilIdle()
        repo.failStatus = true
        vm.markExercise(id, "completed"); advanceUntilIdle()
        assertEquals("pending", vm.uiState.value.activeSession!!.exercises.first().completionStatus)
        assertEquals(1, vm.uiState.value.activeSession!!.exercises.first().sets.size)
        repo.failStatus = false
        vm.markExercise(id, "completed"); advanceUntilIdle()
        val completed = vm.uiState.value.activeSession!!.exercises.first()
        assertEquals("completed", completed.completionStatus)
        assertEquals(listOf(8, 0), completed.sets.map { it.reps })
        assertEquals(listOf("12.5", "0"), completed.sets.map { it.weightKg })
        vm.markExercise(id, "completed"); advanceUntilIdle()
        assertEquals(completed.sets, vm.uiState.value.activeSession!!.exercises.first().sets)
        vm.editSeries(id, 2, reps = "0"); advanceUntilIdle()
        assertFalse(vm.uiState.value.pendingSeries)
        assertEquals(0, repo.sessions.values.single().exercises.first().sets.first { it.number == 2 }.reps)
        vm.editSeries(id, 2, reps = "-1"); advanceUntilIdle()
        assertEquals("0", vm.uiState.value.inputs["$id:2"]!!.reps)
        assertNull(vm.uiState.value.inputs["$id:2"]!!.error)
        vm.clear()
    }

    @Test fun seriesEntryRejectsExtraDigitsAndAcceptsBothDecimalSeparators() = runTest {
        val repo = Fake(mutableListOf(first))
        val vm = TrainingViewModel(SavedStateHandle(), repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.requestRoutine(first.id); advanceUntilIdle()
        val id = vm.uiState.value.activeSession!!.exercises.first().id
        val key = "$id:1"
        vm.editSeries(id, 1, weight = "999,99", reps = "999"); advanceUntilIdle()
        assertEquals(BigDecimal("999.99"), repo.weights.single())
        val saved = vm.uiState.value.inputs[key]!!
        for (invalid in listOf("999.999", "1000", "1000.12", "12..3", "-1", "12 kg")) {
            vm.editSeries(id, 1, weight = invalid); advanceUntilIdle()
            assertEquals(saved, vm.uiState.value.inputs[key])
        }
        for (invalid in listOf("1000", "1.5", "-1", "reps")) {
            vm.editSeries(id, 1, reps = invalid); advanceUntilIdle()
            assertEquals(saved, vm.uiState.value.inputs[key])
        }
        assertEquals(1, repo.weights.size)
        vm.editSeries(id, 1, weight = "12.34", reps = "8"); advanceUntilIdle()
        assertEquals(BigDecimal("12.34"), repo.weights.last())
        vm.editSeries(id, 1, weight = "", reps = ""); advanceUntilIdle()
        assertNull(vm.uiState.value.inputs[key]!!.error)
        assertEquals(2, repo.weights.size)
        vm.editSeries(id, 1, weight = ","); advanceUntilIdle()
        assertNull(vm.uiState.value.inputs[key]!!.error)
        assertEquals(2, repo.weights.size)
        vm.clear()
    }

    @Test fun failedDeselectionKeepsConfirmedStatusUntilRetrySucceeds() = runTest {
        val repo = Fake(mutableListOf(first))
        val vm = TrainingViewModel(SavedStateHandle(), repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.requestRoutine(first.id); advanceUntilIdle()
        val id = vm.uiState.value.activeSession!!.exercises.first().id
        vm.markExercise(id, "skipped"); advanceUntilIdle()
        repo.failStatus = true
        vm.markExercise(id, "skipped"); advanceUntilIdle()
        assertEquals("skipped", vm.uiState.value.activeSession!!.exercises.first().completionStatus)
        assertNotNull(vm.uiState.value.error)
        repo.failStatus = false
        vm.markExercise(id, "skipped"); advanceUntilIdle()
        assertEquals("pending", vm.uiState.value.activeSession!!.exercises.first().completionStatus)
        assertNull(vm.uiState.value.error)
        vm.clear()
    }

    @Test fun replacingRecordedRoutineRequiresConfirmationAndRetriesTheSameRequestId() = runTest {
        val repo = Fake(mutableListOf(first,second))
        val vm = TrainingViewModel(SavedStateHandle(),repo,{day})
        vm.activate("owner"); advanceUntilIdle()
        vm.requestRoutine(first.id); advanceUntilIdle()
        val old = vm.uiState.value.activeSession!!
        vm.editSeries(old.exercises[0].id,1,reps="10"); advanceUntilIdle()
        vm.changeRoutine(); vm.requestRoutine(second.id)
        assertEquals(second.id,vm.uiState.value.confirmRoutineId)
        assertEquals(1,repo.selections.size)
        vm.cancelRoutineChange()
        assertNotNull(repo.sessions[old.id])
        vm.requestRoutine(second.id)
        repo.loseSelectionResponse = true
        vm.confirmRoutineChange(); advanceUntilIdle()
        val request = vm.uiState.value.selectionRequest!!
        assertEquals(old.id,request.replaceId)
        assertNotNull(vm.uiState.value.error)
        repo.loseSelectionResponse = false
        vm.retrySelection(); advanceUntilIdle()
        assertEquals(request.requestId,repo.selections.last().first)
        assertEquals(request.requestId,vm.uiState.value.activeSessionId)
        assertNull(repo.sessions[old.id])
        assertEquals(1,repo.sessions.size)
        assertFalse(vm.uiState.value.activeSession!!.hasRecordedData)
        vm.clear()
    }

    @Test fun historyRestorationAndSignOutDoNotMixDatesOrAccounts() = runTest {
        val repo = Fake(mutableListOf(first))
        val handle = SavedStateHandle()
        val vm = TrainingViewModel(handle,repo,{day})
        vm.activate("owner"); advanceUntilIdle()
        vm.startCreate(); vm.changeName("Borrador")
        vm.putExercise(first.exercises[0])
        val restoredHandle = SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) })
        val restored = TrainingViewModel(restoredHandle,repo,{day})
        restored.activate("owner"); advanceUntilIdle()
        assertEquals("Borrador",restored.uiState.value.draft.name)
        assertEquals(TrainingPage.CREATE,restored.uiState.value.page)
        restored.leaveEditor(); advanceUntilIdle()
        restored.selectDate(day.minusDays(1)); advanceUntilIdle()
        restored.requestRoutine(first.id); advanceUntilIdle()
        assertTrue(repo.selections.isEmpty())
        restored.selectDate(day); advanceUntilIdle()
        restored.requestRoutine(first.id); advanceUntilIdle()
        assertEquals(day.toString(),restored.uiState.value.activeSession!!.performedOn)
        restored.selectDate(day.minusDays(1)); advanceUntilIdle()
        assertTrue(restored.uiState.value.sessions.isEmpty())
        restored.clear()
        assertTrue(restored.uiState.value.sessions.isEmpty())
        assertTrue(restored.uiState.value.inputs.isEmpty())
        assertNull(restoredHandle.get<String>("trainingOwner"))
        vm.clear()
    }

    @Test fun editingUsesANewVersionAndPreservesTheActiveWorkout() = runTest {
        val repo = Fake(mutableListOf(first, second))
        val handle = SavedStateHandle()
        val vm = TrainingViewModel(handle, repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.requestRoutine(first.id); advanceUntilIdle()
        val originalSession = vm.uiState.value.activeSession!!
        vm.editSeries(originalSession.exercises.first().id, 1, reps = "10"); advanceUntilIdle()
        val recorded = vm.uiState.value.activeSession
        vm.changeRoutine(); vm.toggleRoutineManagement()
        assertTrue(vm.uiState.value.isManagingRoutines)
        assertFalse(vm.uiState.value.canChooseRoutine)
        vm.startEditRoutine(first.id)
        val draftId = vm.uiState.value.draft.id
        assertNotEquals(first.id, draftId)
        assertTrue(vm.uiState.value.draft.exercises.none { item -> first.exercises.any { it.id == item.id } })
        vm.changeName("Nombre modificado")
        val editedExercise = vm.uiState.value.draft.exercises.first().copy(plannedReps = 15)
        vm.putExercise(editedExercise)
        repo.loseEditResponse = true
        vm.saveRoutine(); advanceUntilIdle()
        assertTrue(vm.uiState.value.draftLocked)
        assertEquals(first.id, vm.uiState.value.editingRoutineId)
        assertEquals(draftId, vm.uiState.value.draft.id)
        repo.loseEditResponse = false
        vm.saveRoutine(); advanceUntilIdle()
        assertEquals(1, repo.edits.size)
        assertEquals(recorded, vm.uiState.value.activeSession)
        assertEquals("Nombre modificado", vm.uiState.value.routines.first { it.id == draftId }.name)
        assertNull(vm.uiState.value.editingRoutineId)
        assertTrue(vm.uiState.value.isManagingRoutines)
        vm.openSession(recorded!!.id)
        assertFalse(vm.uiState.value.isManagingRoutines)
        assertFalse(vm.back())
        vm.clear()
    }

    @Test fun deletionRequiresConfirmationAndRecoversAnUncertainResponseAfterRestoration() = runTest {
        val repo = Fake(mutableListOf(first))
        val handle = SavedStateHandle()
        val vm = TrainingViewModel(handle, repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.requestRoutine(first.id); advanceUntilIdle()
        val originalSession = vm.uiState.value.activeSession!!
        vm.editSeries(originalSession.exercises.first().id, 1, reps = "10"); advanceUntilIdle()
        val recorded = vm.uiState.value.activeSession
        vm.changeRoutine(); vm.toggleRoutineManagement()
        vm.requestArchiveRoutine(first.id)
        vm.cancelArchiveRoutine()
        assertTrue(repo.archiveCalls.isEmpty())
        assertEquals(1, repo.plans.size)
        vm.requestArchiveRoutine(first.id)
        repo.loseArchiveResponse = true
        vm.confirmArchiveRoutine(); advanceUntilIdle()
        assertEquals(first.id, vm.uiState.value.pendingArchiveId)
        val restoredHandle = SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) })
        vm.clear()
        val restored = TrainingViewModel(restoredHandle, repo, { day })
        restored.activate("owner"); advanceUntilIdle()
        assertEquals(first.id, restored.uiState.value.pendingArchiveId)
        assertFalse(restored.uiState.value.canManageRoutines)
        repo.loseArchiveResponse = false
        restored.retryArchiveRoutine(); advanceUntilIdle()
        assertNull(restored.uiState.value.pendingArchiveId)
        assertTrue(restored.uiState.value.routines.isEmpty())
        assertEquals(recorded, restored.uiState.value.activeSession)
        assertEquals(listOf(first.id, first.id), repo.archiveCalls)
        restored.clear()
        assertNull(restoredHandle.get<String>("trainingArchive"))
    }

    @Test fun cancellingAnEditDoesNotModifyTheSavedRoutine() = runTest {
        val repo = Fake(mutableListOf(first))
        val handle = SavedStateHandle()
        val vm = TrainingViewModel(handle, repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.toggleRoutineManagement(); vm.startEditRoutine(first.id)
        vm.changeName("Cambio sin guardar")
        val restoredHandle = SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) })
        vm.clear()
        val restored = TrainingViewModel(restoredHandle, repo, { day })
        restored.activate("owner"); advanceUntilIdle()
        assertEquals(first.id, restored.uiState.value.editingRoutineId)
        assertEquals("Cambio sin guardar", restored.uiState.value.draft.name)
        assertTrue(restored.back())
        assertTrue(restored.uiState.value.confirmDiscard)
        restored.leaveEditor(); advanceUntilIdle()
        assertEquals(first, repo.plans.single())
        assertTrue(repo.edits.isEmpty())
        assertNull(restored.uiState.value.editingRoutineId)
        restored.clear()
    }

    @Test fun viewingARoutineDoesNotStartAWorkout() = runTest {
        val repo = Fake(mutableListOf(first, second))
        val vm = TrainingViewModel(SavedStateHandle(), repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.viewRoutine(first.id)
        assertEquals(TrainingPage.ROUTINE_DETAILS, vm.uiState.value.page)
        assertEquals(first, vm.uiState.value.viewedRoutine)
        assertTrue(repo.selections.isEmpty())
        assertTrue(repo.sessions.isEmpty())
        assertTrue(vm.back())
        assertEquals(TrainingPage.LIBRARY, vm.uiState.value.page)
        assertNull(vm.uiState.value.viewedRoutine)
        vm.viewRoutine(second.id)
        vm.requestRoutine(second.id); advanceUntilIdle()
        assertEquals(TrainingPage.WORKOUT, vm.uiState.value.page)
        assertEquals(second.id, vm.uiState.value.activeSession!!.routineId)
        assertEquals(1, repo.selections.size)
        vm.clear()
    }

    @Test fun chosenRoutineIsRecoveredFromBackendAfterAFreshAppStartWithoutRecordedSets() = runTest {
        val repo = Fake(mutableListOf(first, second))
        val vm = TrainingViewModel(SavedStateHandle(), repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.requestRoutine(second.id); advanceUntilIdle()
        val sessionId = vm.uiState.value.activeSessionId
        assertFalse(vm.uiState.value.activeSession!!.hasRecordedData)
        vm.clear()

        // No SavedStateHandle: el dato decisivo es la sesión persistida, no una preferencia local.
        val reopened = TrainingViewModel(SavedStateHandle(), repo, { day })
        reopened.activate("owner")
        assertTrue(reopened.uiState.value.isLoading)
        advanceUntilIdle()
        assertEquals(TrainingPage.WORKOUT, reopened.uiState.value.page)
        assertEquals(sessionId, reopened.uiState.value.activeSessionId)
        assertEquals(second.id, reopened.uiState.value.activeSession!!.routineId)
        assertEquals(1, repo.selections.size)
        assertFalse(reopened.back())
        assertEquals(TrainingPage.WORKOUT, reopened.uiState.value.page)
        reopened.clear()
    }

    @Test fun returningToRoutinesResumesTheSelectedWorkoutAndDoesNotRestartIt() = runTest {
        val repo = Fake(mutableListOf(first, second))
        val vm = TrainingViewModel(SavedStateHandle(), repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.requestRoutine(first.id); advanceUntilIdle()
        val exercise = vm.uiState.value.activeSession!!.exercises.first()
        vm.editSeries(exercise.id, 1, weight = "12", reps = "10"); advanceUntilIdle()
        val originalId = vm.uiState.value.activeSessionId

        vm.changeRoutine()
        assertTrue(vm.uiState.value.changingRoutine)
        vm.enterRoutines()
        assertEquals(TrainingPage.WORKOUT, vm.uiState.value.page)
        assertFalse(vm.uiState.value.changingRoutine)
        vm.changeRoutine()
        vm.requestRoutine(first.id); advanceUntilIdle()
        assertEquals(originalId, vm.uiState.value.activeSessionId)
        assertEquals(1, repo.selections.size)
        assertEquals(1, vm.uiState.value.activeSession!!.exercises.first().sets.size)
        vm.clear()
    }

    @Test fun returningFromFinishedHistoryResumesTodaysOngoingWorkoutBeforeOpeningTheLibrary() = runTest {
        val repo = Fake(mutableListOf(first))
        val pastDate = day.minusDays(1)
        val past = repo.chooseRoutine(first, pastDate, "past", null)
        repo.finishSession(past.id, pastDate, listOf(first))
        val vm = TrainingViewModel(SavedStateHandle(), repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.requestRoutine(first.id); advanceUntilIdle()
        val ongoingId = vm.uiState.value.activeSessionId
        val exercise = vm.uiState.value.activeSession!!.exercises.first()
        vm.editSeries(exercise.id, 1, weight = "12", reps = "10"); advanceUntilIdle()
        vm.selectDate(pastDate); advanceUntilIdle()
        assertTrue(vm.uiState.value.activeSession!!.isFinished)

        // Orden de eventos al pulsar Rutinas y entrar en la sección desde MainActivity.
        vm.enterRoutines()
        vm.returnToToday()
        vm.enterRoutines()
        advanceUntilIdle()
        assertEquals(day, vm.uiState.value.selectedDate)
        assertEquals(TrainingPage.WORKOUT, vm.uiState.value.page)
        assertEquals(ongoingId, vm.uiState.value.activeSessionId)
        assertFalse(vm.uiState.value.browsingLibrary)
        assertFalse(vm.uiState.value.activeSession!!.isFinished)
        assertEquals(1, vm.uiState.value.activeSession!!.exercises.first().sets.size)
        assertEquals(2, repo.selections.size)

        vm.selectDate(pastDate); advanceUntilIdle()
        vm.openRoutineLibrary(); advanceUntilIdle()
        assertTrue(vm.uiState.value.browsingLibrary)
        vm.enterRoutines(); advanceUntilIdle()
        assertEquals(TrainingPage.WORKOUT, vm.uiState.value.page)
        assertEquals(ongoingId, vm.uiState.value.activeSessionId)
        assertFalse(vm.uiState.value.browsingLibrary)
        vm.clear()
    }

    @Test fun returningToTrainingResetsHistoryAndDoesNotCarryYesterdaysSessionForward() = runTest {
        var current = day
        val repo = Fake(mutableListOf(first))
        val vm = TrainingViewModel(SavedStateHandle(), repo, { current })
        vm.activate("owner"); advanceUntilIdle()
        vm.requestRoutine(first.id); advanceUntilIdle()
        val id = vm.uiState.value.activeSessionId
        vm.selectDate(day.minusDays(2)); advanceUntilIdle()
        vm.returnToToday(); advanceUntilIdle()
        assertEquals(day, vm.uiState.value.selectedDate)
        assertEquals(id, vm.uiState.value.activeSessionId)
        current = day.plusDays(1)
        vm.returnToToday()
        assertNull(vm.uiState.value.activeSession)
        advanceUntilIdle()
        assertEquals(current, vm.uiState.value.selectedDate)
        assertNull(vm.uiState.value.activeSession)
        assertEquals(1, repo.selections.size)
        vm.clear()
    }

    @Test fun returningToTrainingKeepsRoutineDraftAndPendingSeries() = runTest {
        val repo = Fake(mutableListOf(first))
        val vm = TrainingViewModel(SavedStateHandle(), repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.startCreate(); vm.changeName("Conservar borrador")
        vm.returnToToday(); advanceUntilIdle()
        assertEquals(TrainingPage.CREATE, vm.uiState.value.page)
        assertEquals("Conservar borrador", vm.uiState.value.draft.name)
        vm.leaveEditor(); advanceUntilIdle()
        vm.requestRoutine(first.id); advanceUntilIdle()
        val exercise = vm.uiState.value.activeSession!!.exercises.first()
        vm.editSeries(exercise.id, 1, reps = ""); advanceUntilIdle()
        val inputs = vm.uiState.value.inputs
        vm.returnToToday()
        assertEquals(inputs, vm.uiState.value.inputs)
        assertTrue(vm.uiState.value.pendingSeries)
        vm.clear()
    }

    @Test fun explicitFinishRequiresConfirmationKeepsSetsAndUpdatesHomeOnlyAfterRecovery() = runTest {
        val repo = Fake(mutableListOf(first))
        val handle = SavedStateHandle()
        val vm = TrainingViewModel(handle, repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.requestRoutine(first.id); advanceUntilIdle()
        val session = vm.uiState.value.activeSession!!
        val exercise = session.exercises.first()
        vm.editSeries(exercise.id, 1, weight = "30", reps = "8"); advanceUntilIdle()
        vm.finishRoutine(); advanceUntilIdle()
        assertEquals(0, repo.finishCalls)
        assertFalse(vm.uiState.value.todaySessions.single().isFinished)
        repo.loseFinishResponse = true
        vm.finishRoutine(confirmedPending = true); advanceUntilIdle()
        assertFalse(vm.uiState.value.activeSession!!.isFinished)
        assertEquals(session.id, vm.uiState.value.pendingFinishSessionId)
        assertFalse(vm.uiState.value.canChooseRoutine)
        val restoredHandle = SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) })
        vm.clear()
        repo.loseFinishResponse = false
        val restored = TrainingViewModel(restoredHandle, repo, { day })
        restored.activate("owner"); advanceUntilIdle()
        restored.retryFinishRoutine(); advanceUntilIdle()
        val finished = restored.uiState.value.activeSession!!
        assertTrue(finished.isFinished)
        assertTrue(restored.uiState.value.todaySessions.single().isFinished)
        assertNull(restored.uiState.value.pendingFinishSessionId)
        assertEquals(2, repo.finishCalls)
        assertTrue(finished.exercises.all { it.completionStatus == "skipped" })
        assertEquals(listOf(8), finished.exercises.first().sets.map { it.reps })
        assertTrue(finished.exercises[1].sets.isEmpty())
        restored.editSeries(exercise.id, 1, reps = "99")
        restored.markExercise(exercise.id, "completed"); advanceUntilIdle()
        assertEquals(finished, restored.uiState.value.activeSession)
        restored.clear()
    }

    @Test fun finishingWaitsForUnsavedInputsAndDoesNotFinishAutomaticallyWhenAllResolved() = runTest {
        val repo = Fake(mutableListOf(first))
        val vm = TrainingViewModel(SavedStateHandle(), repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.requestRoutine(first.id); advanceUntilIdle()
        val exercise = vm.uiState.value.activeSession!!.exercises.first()
        vm.editSeries(exercise.id, 1, reps = "")
        vm.finishRoutine(true); advanceUntilIdle()
        assertEquals(0, repo.finishCalls)
        vm.discardSeriesEdit(exercise.id, 1)
        vm.uiState.value.activeSession!!.exercises.forEach {
            vm.markExercise(it.id, "skipped"); advanceUntilIdle()
        }
        assertFalse(vm.uiState.value.activeSession!!.isFinished)
        vm.finishRoutine(); advanceUntilIdle()
        assertTrue(vm.uiState.value.activeSession!!.isFinished)
        vm.clear()
    }

    @Test fun previousWeekHistoryLoadsOncePerSessionAndRetriesIndependentlyWithoutCopyingSets() = runTest {
        val repo = Fake(mutableListOf(first))
        val old = repo.chooseRoutine(first, day.minusWeeks(1), "last-week", null)
        repo.saveSet(old.exercises.first().id, 1, BigDecimal("40"), 8)
        val vm = TrainingViewModel(SavedStateHandle(), repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.requestRoutine(first.id); advanceUntilIdle()
        val current = vm.uiState.value.activeSession!!
        val reference = vm.uiState.value.previousWeekHistory["e1"]!!.single()
        assertEquals("last-week", reference.sessionId)
        assertEquals("pending", reference.completionStatus)
        assertEquals(8, reference.set.reps)
        assertEquals(day.minusDays(8), repo.historyRequests.first().second)
        assertEquals(day.minusDays(2), repo.historyRequests.first().third)
        assertTrue(current.exercises.all { it.sets.isEmpty() })
        val calls = repo.historyRequests.size
        vm.editSeries(current.exercises.first().id, 1, reps = "10"); advanceUntilIdle()
        assertEquals(calls, repo.historyRequests.size)
        assertEquals(8, vm.uiState.value.previousWeekHistory["e1"]!!.single().set.reps)

        repo.failHistory = true
        vm.retryPreviousWeekHistory(); advanceUntilIdle()
        assertNotNull(vm.uiState.value.previousWeekError)
        assertNull(vm.uiState.value.error)
        assertFalse(vm.uiState.value.isLoadingPreviousWeek)
        repo.failHistory = false
        vm.retryPreviousWeekHistory(); advanceUntilIdle()
        assertNull(vm.uiState.value.previousWeekError)
        assertEquals(8, vm.uiState.value.previousWeekHistory["e1"]!!.single().set.reps)
        vm.selectDate(day.minusWeeks(1)); advanceUntilIdle()
        assertTrue(vm.uiState.value.previousWeekHistory.values.all { it.isEmpty() })
        vm.clear()
        assertTrue(vm.uiState.value.previousWeekHistory.isEmpty())
    }

    @Test fun directEditOpensTheSelectedRoutineWithoutEnteringManagementOrChangingStoredData() = runTest {
        val repo = Fake(mutableListOf(first, second))
        val vm = TrainingViewModel(SavedStateHandle(), repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.startEditRoutine(second.id)
        assertEquals(TrainingPage.CREATE, vm.uiState.value.page)
        assertEquals(second.id, vm.uiState.value.editingRoutineId)
        assertFalse(vm.uiState.value.isManagingRoutines)
        assertEquals(second.name, vm.uiState.value.draft.name)
        assertEquals(second.exercises.map { it.name }, vm.uiState.value.draft.exercises.map { it.name })
        vm.startEditRoutine(first.id)
        assertEquals(second.id, vm.uiState.value.editingRoutineId)
        vm.leaveEditor(); advanceUntilIdle()
        assertEquals(TrainingPage.LIBRARY, vm.uiState.value.page)
        assertEquals(listOf(first, second), repo.plans)
        vm.selectDate(day.minusDays(1)); advanceUntilIdle()
        vm.startEditRoutine(first.id)
        assertNull(vm.uiState.value.editingRoutineId)
        vm.clear()
    }

    @Test fun weeklyDotsUseEffectiveSetsAndUpdateAfterSavingAndChangingWeeks() = runTest {
        val repo = Fake(mutableListOf(first))
        val yesterday = day.minusDays(1)
        val old = repo.chooseRoutine(first, yesterday, "old", null)
        repo.saveSet(old.exercises.first().id, 1, BigDecimal.ZERO, 8)
        val vm = TrainingViewModel(SavedStateHandle(), repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        assertEquals(setOf(yesterday), vm.uiState.value.recordedDates)

        vm.requestRoutine(first.id); advanceUntilIdle()
        assertFalse(day in vm.uiState.value.recordedDates)
        val exercise = vm.uiState.value.activeSession!!.exercises.first()
        vm.editSeries(exercise.id, 1, reps = "0"); advanceUntilIdle()
        assertFalse(day in vm.uiState.value.recordedDates)
        vm.editSeries(exercise.id, 1, reps = "5"); advanceUntilIdle()
        assertEquals("pending", vm.uiState.value.activeSession!!.exercises.first().completionStatus)
        assertEquals(setOf(yesterday, day), vm.uiState.value.recordedDates)
        vm.editSeries(exercise.id, 1, reps = "0"); advanceUntilIdle()
        assertEquals(setOf(yesterday), vm.uiState.value.recordedDates)

        vm.selectDate(day.minusWeeks(1)); advanceUntilIdle()
        assertTrue(vm.uiState.value.recordedDates.isEmpty())
        vm.selectDate(yesterday); advanceUntilIdle()
        assertEquals(setOf(yesterday), vm.uiState.value.recordedDates)
        vm.clear()
        assertTrue(vm.uiState.value.recordedDates.isEmpty())
    }

    @Test fun confirmedFinishWithoutEffectiveSetsRemainsInHistoryAfterTheDayEnds() = runTest {
        val repo = Fake(mutableListOf(first))
        var today = day
        val vm = TrainingViewModel(SavedStateHandle(), repo, { today })
        vm.activate("owner"); advanceUntilIdle()
        vm.requestRoutine(first.id); advanceUntilIdle()
        assertFalse(day in vm.uiState.value.recordedDates)
        vm.finishRoutine(true); advanceUntilIdle()
        assertTrue(vm.uiState.value.activeSession!!.isFinished)
        assertTrue(day in vm.uiState.value.recordedDates)
        vm.refresh(); advanceUntilIdle()
        assertTrue(day in vm.uiState.value.recordedDates)

        today = day.plusDays(1)
        vm.onClockChanged(); advanceUntilIdle()
        assertEquals(today, vm.uiState.value.today)
        assertTrue(day in vm.uiState.value.recordedDates)
        vm.selectDate(day); advanceUntilIdle()
        assertTrue(day in vm.uiState.value.recordedDates)
        vm.clear()

        val restored = TrainingViewModel(SavedStateHandle(), repo, { today })
        restored.activate("owner"); advanceUntilIdle()
        assertTrue(day in restored.uiState.value.recordedDates)
        restored.clear()
    }

    @Test fun dailySelectionDoesNotCarryOverToTheNextDate() = runTest {
        val repo = Fake(mutableListOf(first))
        val vm = TrainingViewModel(SavedStateHandle(), repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.requestRoutine(first.id); advanceUntilIdle()
        vm.clear()
        val nextDay = TrainingViewModel(SavedStateHandle(), repo, { day.plusDays(1) })
        nextDay.activate("owner"); advanceUntilIdle()
        assertEquals(TrainingPage.LIBRARY, nextDay.uiState.value.page)
        assertNull(nextDay.uiState.value.activeSession)
        assertTrue(nextDay.uiState.value.todaySessions.isEmpty())
        assertEquals(1, repo.selections.size)
        nextDay.clear()
    }

    @Test fun failedSessionRecoveryDoesNotAllowCreatingAnotherDailySelection() = runTest {
        val repo = Fake(mutableListOf(first))
        val existing = repo.chooseRoutine(first, day, "existing", null)
        repo.failSessionLoads = true
        val vm = TrainingViewModel(SavedStateHandle(), repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        assertNotNull(vm.uiState.value.error)
        assertFalse(vm.uiState.value.canChooseRoutine)
        vm.requestRoutine(first.id); advanceUntilIdle()
        assertEquals(1, repo.selections.size)
        repo.failSessionLoads = false
        vm.refresh(); advanceUntilIdle()
        assertEquals(TrainingPage.WORKOUT, vm.uiState.value.page)
        assertEquals(existing.id, vm.uiState.value.activeSessionId)
        assertEquals(1, repo.selections.size)
        vm.clear()
    }

    @Test fun historyKeepsAllRecordedSessionsOfADateAccessible() = runTest {
        val repo = Fake(mutableListOf(first, second))
        val oldDay = day.minusDays(1)
        val a = repo.chooseRoutine(first, oldDay, "old-one", null)
        val b = repo.chooseRoutine(second, oldDay, "old-two", null)
        repo.saveSet(a.exercises.first().id, 1, BigDecimal.ZERO, 10)
        repo.saveSet(b.exercises.first().id, 1, BigDecimal.ZERO, 10)
        val vm = TrainingViewModel(SavedStateHandle(), repo, { day })
        vm.activate("owner"); advanceUntilIdle()
        vm.selectDate(oldDay); advanceUntilIdle()
        assertEquals(TrainingPage.LIBRARY, vm.uiState.value.page)
        assertEquals(2, vm.uiState.value.sessions.size)
        vm.enterRoutines()
        assertEquals(TrainingPage.LIBRARY, vm.uiState.value.page)
        vm.openSession(b.id)
        assertEquals(TrainingPage.WORKOUT, vm.uiState.value.page)
        assertEquals(b.id, vm.uiState.value.activeSessionId)
        vm.clear()
    }
}

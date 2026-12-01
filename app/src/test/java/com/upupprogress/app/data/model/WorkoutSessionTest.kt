package com.upupprogress.app.data.model

import org.junit.Assert.*
import org.junit.Test

class WorkoutSessionTest {
    private fun session(vararg statuses: String) = WorkoutSession(
        "session", "2026-11-25", "routine", "Piernas",
        statuses.mapIndexed { index, status ->
            WorkoutExercise("exercise-$index", "catalog-$index", "Ejercicio", index + 1, 3, 10, status)
        },
    )

    @Test fun emptySessionIsNotFinished() {
        assertFalse(session().isFinished)
        assertEquals(0, session().completedExerciseCount)
    }

    @Test fun resolvingAllExercisesDoesNotReplaceExplicitFinish() {
        val result = session("completed", "skipped", "completed")
        assertFalse(result.isFinished)
        assertEquals(2, result.completedExerciseCount)
        assertEquals(1, result.skippedExerciseCount)
        assertTrue(result.copy(finishedAt = "2026-11-25T12:00:00Z").isFinished)
    }

    @Test fun finishingDoesNotInventCompletedExercisesOrSets() {
        val result = session("completed", "skipped").copy(finishedAt = "2026-11-25T12:00:00Z")
        assertTrue(result.isFinished)
        assertEquals(1, result.completedExerciseCount)
        assertTrue(result.exercises.all { it.sets.isEmpty() })
    }
}

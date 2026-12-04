package com.upupprogress.app.data.model

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class PreviousWeekReferenceTest {
    private fun row(date: String, session: String = "session", number: Int = 1,
        exercise: String = "squat", reps: Int = 8, weight: String = "40",
        execution: String = "execution") = ExerciseSetRecord(
        "owner", session, "routine", LocalDate.parse(date), execution, exercise, "Sentadilla", "pending",
        RecordedTrainingSet("$session-$execution-$number", number, weight, reps),
    )

    @Test fun choosesLatestDateOfPreviousCalendarWeekAndKeepsOriginalSeriesInOrder() {
        val monday = LocalDate.of(2026, 11, 9)
        val first = row("2026-11-08", number = 1, weight = "0", reps = 0)
        val second = row("2026-11-08", number = 2, weight = "42.50", reps = 10)
        val results = previousWeekReference(listOf(
            row("2026-11-02", session = "older"), second, first,
            row("2026-11-09", session = "this-week"),
            row("2026-11-08", exercise = "other"),
            row("2026-11-01", session = "too-old"),
        ), "squat", monday)
        assertEquals(listOf(listOf(first, second)), results)
        assertSame(first, results.single().first())
        assertEquals("42.50", results.single()[1].set.weightKg)
        assertEquals("pending", results.single().first().completionStatus)
    }

    @Test fun sameDaySessionsAndRepeatedExerciseExecutionsAreNeverMerged() {
        val records = listOf(
            row("2026-11-06", session = "a"),
            row("2026-11-06", session = "b"),
            row("2026-11-06", session = "b", execution = "second-execution"),
        )
        val result = previousWeekReference(records, "squat", LocalDate.of(2026, 11, 15))
        assertEquals(3, result.size)
        assertTrue(result.all { it.size == 1 })
        assertEquals(records.toSet(), result.flatten().toSet())
    }

    @Test fun yearBoundaryAndWeeksWithoutRecordsDoNotInventOrCarryForwardData() {
        val january = LocalDate.of(2027, 1, 4)
        val previous = row("2027-01-03")
        assertEquals(listOf(listOf(previous)), previousWeekReference(listOf(
            row("2026-12-27"), previous, row("2027-01-04"),
        ), "squat", january))
        assertTrue(previousWeekReference(listOf(row("2026-12-27")), "squat", january).isEmpty())
        assertTrue(previousWeekReference(emptyList(), "squat", january).isEmpty())
    }
}

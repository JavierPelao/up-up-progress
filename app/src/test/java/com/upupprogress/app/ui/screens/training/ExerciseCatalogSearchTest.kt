package com.upupprogress.app.ui.screens.training

import com.upupprogress.app.data.model.ExerciseCatalogItem
import com.upupprogress.app.data.model.PlannedExercise
import org.junit.Assert.*
import org.junit.Test

class ExerciseCatalogSearchTest {
    private val catalog = listOf(
        ExerciseCatalogItem("incline", "Press inclinado"),
        ExerciseCatalogItem("bench", "[DEMO] Press de banca"),
        ExerciseCatalogItem("row", "Remo con barra"),
        ExerciseCatalogItem("pulldown", "Jalón al pecho"),
        ExerciseCatalogItem("press", "Press"),
    )

    @Test fun searchIgnoresAccentsCaseAndWordOrderAndRanksExactMatchesFirst() {
        assertEquals(listOf("pulldown"), searchExerciseCatalog(catalog, "  JALON  pecho ").map { it.id })
        assertEquals(listOf("bench"), searchExerciseCatalog(catalog, "BANCA press").map { it.id })
        assertEquals(listOf("press", "incline", "bench"), searchExerciseCatalog(catalog, "press").map { it.id })
        assertTrue(searchExerciseCatalog(catalog, "press sentadilla").isEmpty())
        assertTrue(searchExerciseCatalog(catalog, "remo*barra").single().id == "row")
    }

    @Test fun searchRequiresTwoCharactersAndReturnsAllMatchesWithoutDuplicatingIds() {
        assertFalse(canSearchExercises(" a "))
        assertFalse(canSearchExercises(".."))
        assertTrue(searchExerciseCatalog(catalog, "p").isEmpty())
        val many = (1..12).map { ExerciseCatalogItem("press-$it", "Press variante $it") }
        assertEquals(12, searchExerciseCatalog(many + many.first(), "press").size)
    }

    @Test fun explicitSelectionUsesItsIdEvenIfTwoCatalogNamesAreIdentical() {
        val choices = listOf(ExerciseCatalogItem("shared", "Sentadilla"), ExerciseCatalogItem("private", "Sentadilla"))
        val result = routineExerciseFromInput(null, choices, "Sentadilla", "private", 3, 10)
        assertEquals("private", result.exerciseId)
        assertEquals("Sentadilla", result.name)
        assertEquals(3, result.plannedSets)
        assertEquals(10, result.plannedReps)
    }

    @Test fun editingPreservesTheExerciseIdentityEvenWhenItIsMissingFromTheCatalog() {
        val initial = PlannedExercise("planned", "original-exercise", "Sentadilla", 3, 10)
        val result = routineExerciseFromInput(initial, emptyList(), " sentadilla ", initial.exerciseId, 4, 8)
        assertEquals(initial.id, result.id)
        assertEquals(initial.exerciseId, result.exerciseId)
        assertEquals(initial.name, result.name)
        assertEquals(4, result.plannedSets)
        assertEquals(8, result.plannedReps)
    }

    @Test fun manualNameDoesNotReuseAnUnrelatedSelectionAndExactNamesReuseTheCatalog() {
        val manual = routineExerciseFromInput(null, catalog, " Ejercicio propio ", "bench", 2, 12)
        assertNull(manual.exerciseId)
        assertEquals("Ejercicio propio", manual.name)
        val matched = routineExerciseFromInput(null, catalog, " PRESS INCLINADO ", null, 2, 12)
        assertEquals("incline", matched.exerciseId)
        assertEquals("Press inclinado", matched.name)
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidPlannedSetsCannotBeConfirmed() {
        routineExerciseFromInput(null, catalog, "Press", "press", 0, 10)
    }
}

package com.upupprogress.app.ui.screens.training

import com.upupprogress.app.data.model.ExerciseCatalogItem
import com.upupprogress.app.data.model.PlannedExercise
import com.upupprogress.app.data.model.TrainingInputLimits
import java.text.Normalizer
import java.util.Locale
import java.util.UUID

private fun normalizedExerciseText(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()

internal fun canSearchExercises(query: String): Boolean =
    normalizedExerciseText(query).count { !it.isWhitespace() } >= 2

/** El catálogo ya está cargado; escribir no realiza solicitudes ni crea ejercicios. */
internal fun searchExerciseCatalog(catalog: List<ExerciseCatalogItem>, query: String): List<ExerciseCatalogItem> {
    if (!canSearchExercises(query)) return emptyList()
    val term = normalizedExerciseText(query)
    val words = term.split(" ")
    return catalog.distinctBy { it.id }.map { it to normalizedExerciseText(it.name) }
        .filter { (_, name) -> words.all { it in name } }
        .sortedWith(compareBy<Pair<ExerciseCatalogItem, String>> { (_, name) ->
            when {
                name == term -> 0
                name.startsWith(term) -> 1
                name.contains(term) -> 2
                else -> 3
            }
        }.thenBy { it.second }.thenBy { it.first.id })
        .map { it.first }
}

internal fun routineExerciseFromInput(
    initial: PlannedExercise?,
    catalog: List<ExerciseCatalogItem>,
    name: String,
    selectedExerciseId: String?,
    sets: Int,
    reps: Int,
): PlannedExercise {
    val cleanName = name.trim()
    require(cleanName.length in 1..TrainingInputLimits.MAX_NAME)
    require(sets in 1..TrainingInputLimits.MAX_SETS && reps in 1..TrainingInputLimits.MAX_REPS)
    val selected = catalog.firstOrNull { it.id == selectedExerciseId && it.name.equals(cleanName, ignoreCase = true) }
    val unchanged = initial?.takeIf { it.name.equals(cleanName, ignoreCase = true) }
    val exact = catalog.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
    return PlannedExercise(
        id = initial?.id ?: UUID.randomUUID().toString(),
        exerciseId = selected?.id ?: unchanged?.exerciseId ?: exact?.id,
        name = selected?.name ?: unchanged?.name ?: exact?.name ?: cleanName,
        plannedSets = sets,
        plannedReps = reps,
    )
}

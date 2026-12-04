package com.upupprogress.app.ui.screens.training

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.upupprogress.app.data.model.RecordedTrainingSet
import com.upupprogress.app.data.model.WorkoutExercise
import com.upupprogress.app.data.model.WorkoutSession
import com.upupprogress.app.ui.theme.UpUpProgressTheme
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test

/** Navegación con sesiones sintéticas; no abre MainActivity ni consulta el backend. */
class WorkoutNavigationUiTest {
    @get:Rule val compose = createComposeRule()
    private val today = LocalDate.of(2026, 12, 2)
    private val libraryButton = "Volver a la biblioteca de rutinas"

    private fun session(date: LocalDate, finished: Boolean) = WorkoutSession(
        id = date.toString(), performedOn = date.toString(), routineId = "routine",
        routineName = if (finished) "Rutina finalizada" else "Rutina en curso",
        exercises = listOf(WorkoutExercise(
            "exercise", "squat", "Sentadilla", 1, 1, 10, "completed",
            listOf(RecordedTrainingSet("set", 1, "20", 10)),
        )),
        finishedAt = if (finished) "2026-12-01T20:00:00Z" else null,
    )

    @Test fun historicalWorkoutHidesLibraryWhileTodayIsInProgressAndAllowsReturningToToday() {
        val past = session(today.minusDays(1), finished = true)
        val ongoing = session(today, finished = false)
        val state = mutableStateOf(TrainingUiState(
            page = TrainingPage.WORKOUT, today = today, selectedDate = today.minusDays(1),
            sessions = listOf(past), activeSessionId = past.id, todaySessions = listOf(ongoing),
        ))
        compose.setContent {
            UpUpProgressTheme {
                WorkoutScreen(
                    state = state.value,
                    onChangeRoutine = {}, onEditSeries = { _, _, _, _ -> },
                    onRetrySeries = { _, _ -> }, onDiscardSeriesEdit = { _, _ -> },
                    onMarkExercise = { _, _ -> },
                    onDateSelected = { date ->
                        state.value = state.value.copy(
                            selectedDate = date, sessions = listOf(ongoing), activeSessionId = ongoing.id,
                        )
                    },
                )
            }
        }
        compose.onNodeWithText(libraryButton).assertDoesNotExist()
        compose.onNodeWithText("Volver a hoy →").assertIsDisplayed().performClick()
        compose.onNodeWithText("Rutina en curso").assertIsDisplayed()
        compose.onNodeWithText(libraryButton).assertDoesNotExist()
    }

    @Test fun libraryRemainsAvailableWithoutAnOngoingWorkoutTodayAndAfterFinishingToday() {
        val past = session(today.minusDays(1), finished = true)
        val finishedToday = session(today, finished = true)
        val state = mutableStateOf(TrainingUiState(
            page = TrainingPage.WORKOUT, today = today, selectedDate = today.minusDays(1),
            sessions = listOf(past), activeSessionId = past.id,
        ))
        compose.setContent {
            UpUpProgressTheme {
                WorkoutScreen(
                    state = state.value,
                    onChangeRoutine = {}, onEditSeries = { _, _, _, _ -> },
                    onRetrySeries = { _, _ -> }, onDiscardSeriesEdit = { _, _ -> },
                    onMarkExercise = { _, _ -> },
                )
            }
        }
        compose.onNodeWithText(libraryButton).assertIsDisplayed()
        compose.runOnIdle {
            state.value = state.value.copy(
                todaySessions = listOf(finishedToday),
                selectedDate = today, sessions = listOf(finishedToday), activeSessionId = finishedToday.id,
            )
        }
        compose.onNodeWithText(libraryButton).assertIsDisplayed()
    }
}

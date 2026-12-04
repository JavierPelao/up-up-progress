package com.upupprogress.app.ui.screens.nutrition

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.upupprogress.app.ui.theme.UpUpProgressTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.junit.Rule
import org.junit.Test

/** Fechas sintéticas: no abre MainActivity ni consulta registros remotos. */
class WeekHistoryIndicatorsUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun foodHistoryOnlyMarksDaysBeforeToday() = verifyHistory("Con alimentos registrados")

    @Test fun trainingHistoryOnlyMarksDaysBeforeToday() = verifyHistory("Con entrenamiento registrado")

    private fun verifyHistory(description: String) {
        val initialToday = LocalDate.of(2026, 11, 12)
        val today = mutableStateOf(initialToday)
        val dates = setOf(initialToday.minusDays(1), initialToday, initialToday.plusDays(1))
        compose.setContent {
            UpUpProgressTheme {
                NutritionWeekSelector(
                    selectedDate = today.value, today = today.value,
                    onDateSelected = {}, onOpenCalendar = {},
                    recordedDates = dates, recordedDescription = description,
                )
            }
        }

        fun day(date: LocalDate) = compose.onNodeWithContentDescription(date.format(
            DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.forLanguageTag("es-CL")),
        ))
        fun hasState(text: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text)

        day(initialToday.minusDays(1)).assert(hasState(description))
        day(initialToday).assert(hasState("Hoy"))
        day(initialToday.plusDays(1)).assertIsNotEnabled()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))

        compose.runOnIdle { today.value = initialToday.plusDays(1) }
        day(initialToday).assert(hasState(description))
        day(initialToday.plusDays(1)).assert(hasState("Hoy"))
    }
}

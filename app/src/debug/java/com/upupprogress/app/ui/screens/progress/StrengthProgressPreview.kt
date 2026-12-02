package com.upupprogress.app.ui.screens.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.upupprogress.app.data.model.*
import com.upupprogress.app.domain.training.TrainingProgressCalculator
import com.upupprogress.app.ui.theme.UpUpProgressTheme
import java.time.LocalDate
import java.math.BigDecimal

// Fixtures exclusivos de previews de debug: no se conectan a repositorios ni al historial normal.
internal fun previewTrainingRecords(): List<ExerciseSetRecord> {
    fun row(id: String, date: String, kg: String, reps: Int, number: Int = 1) = ExerciseSetRecord(
        "preview", "session-$date", null, LocalDate.parse(date), "we-$date", "squat", "Sentadilla",
        "pending", RecordedTrainingSet(id, number, kg, reps),
    )
    return listOf(
        row("a", "2026-10-05", "60", 8), row("b", "2026-10-12", "65", 6),
        row("c", "2026-10-19", "70", 8), row("d", "2026-11-02", "80", 10),
        row("e", "2026-11-02", "90", 3, 2), row("f", "2026-11-09", "95", 1),
        row("g", "2026-11-09", "80", 12, 2),
        row("h", "2026-10-12", "60.00", 10, 2), row("i", "2026-10-19", "60", 9, 2),
        row("j", "2026-11-02", "60", 12, 3),
    )
}

@Composable
internal fun ProgressPreviewFrame(content: @Composable (Modifier) -> Unit) {
    UpUpProgressTheme {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Text("Vista previa · datos de ejemplo",
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer).padding(12.dp),
                style = MaterialTheme.typography.labelLarge)
            content(Modifier.weight(1f))
        }
    }
}

@Preview(name = "Fuerza · Semanal", showBackground = true, widthDp = 390, heightDp = 850)
@Preview(name = "Fuerza · Compacto", showBackground = true, widthDp = 320, heightDp = 740, fontScale = 1.3f)
@Composable
private fun StrengthProgressPreview() { PreviewStrengthContent(TrainingPeriod.WEEK) }

@Preview(name = "Fuerza · Mensual", showBackground = true, widthDp = 390, heightDp = 850)
@Composable
private fun StrengthMonthlyPreview() { PreviewStrengthContent(TrainingPeriod.MONTH) }

@Composable
private fun PreviewStrengthContent(initialPeriod: TrainingPeriod) {
    val from = LocalDate.of(2026, 10, 5)
    val through = LocalDate.of(2026, 11, 12)
    val records = remember { previewTrainingRecords() }
    var period by remember { mutableStateOf(initialPeriod) }
    var range by remember { mutableStateOf(if (initialPeriod == TrainingPeriod.WEEK) through.withDayOfMonth(1) else through.withDayOfYear(1)) }
    var weight by remember { mutableStateOf(BigDecimal("60")) }
    var selectedPoint by remember { mutableStateOf<StrengthChartPoint?>(null) }
    var repetitionPoint by remember { mutableStateOf<RepetitionsChartPoint?>(null) }
    val base = remember(period, range) {
        val end = if (period == TrainingPeriod.WEEK) range.plusMonths(1).minusDays(1) else range.plusYears(1).minusDays(1)
        TrainingProgressCalculator.calculate(records, "preview", "squat", range, minOf(end, through), period)
    }
    val progress = remember(base, weight) { TrainingProgressCalculator.withSelectedWeight(base, weight) }
    ProgressPreviewFrame { modifier ->
        ProgressScreen(
            state = ProgressUiState(), onAnalyze = {}, onDismissResult = {}, modifier = modifier,
            strengthState = StrengthProgressUiState(
                exercises = listOf(RecordedExercise("squat", "Sentadilla", from)),
                selectedExerciseId = "squat", period = period, selectedRange = range, historyThrough = through,
                progress = progress, selectedPoint = selectedPoint,
                selectedWeightKg = weight, selectedRepetitionsPoint = repetitionPoint,
            ),
            onStrengthPeriodSelected = {
                period = it
                range = if (it == TrainingPeriod.WEEK) maxOf(range.withDayOfMonth(1), from.withDayOfMonth(1)) else range.withDayOfYear(1)
                selectedPoint = null; repetitionPoint = null
            },
            onStrengthRangeSelected = { range = it; selectedPoint = null; repetitionPoint = null },
            onStrengthPointSelected = { selectedPoint = it; repetitionPoint = null },
            onStrengthPointDismiss = { selectedPoint = null },
            onWeightSelected = { weight = it; selectedPoint = null; repetitionPoint = null },
            onRepetitionsPointSelected = { repetitionPoint = it; selectedPoint = null },
            onRepetitionsPointDismiss = { repetitionPoint = null },
        )
    }
}

@Preview(name = "Seleccionar indicador", showBackground = true, backgroundColor = 0xFF666666,
    widthDp = 390, heightDp = 520)
@Preview(name = "Seleccionar indicador compacto", showBackground = true, backgroundColor = 0xFF666666,
    widthDp = 320, heightDp = 640, fontScale = 1.3f)
@Composable
private fun StrengthIndicatorDialogPreview() {
    val date = LocalDate.of(2026, 11, 6)
    val source = ExerciseSetRecord(
        "preview", "preview-session", null, date, "preview-exercise", "curl", "Curl de bíceps",
        "completed", RecordedTrainingSet("preview-set", 3, "19.3", 8),
    )
    val candidates = listOf(
        StrengthChartPoint(date, StrengthMetric.ESTIMATED_ONE_REP_MAX,
            TrainingSetMetric(BigDecimal("24.45"), source)),
        StrengthChartPoint(date, StrengthMetric.MAXIMUM_LOAD,
            TrainingSetMetric(BigDecimal("19.3"), source)),
    )
    UpUpProgressTheme { StrengthIndicatorDialog(candidates, {}, {}) }
}

@Preview(name = "Detalle · Carga real", showBackground = true, backgroundColor = 0xFF666666, widthDp = 390, heightDp = 720)
@Preview(name = "Detalle · Carga real compacto", showBackground = true, backgroundColor = 0xFF666666,
    widthDp = 320, heightDp = 640, fontScale = 1.3f)
@Composable
private fun StrengthPointDetailsPreview() { PreviewStrengthPoint(StrengthMetric.MAXIMUM_LOAD) }

@Preview(name = "Detalle · 1RM estimado", showBackground = true, backgroundColor = 0xFF666666, widthDp = 390, heightDp = 800)
@Preview(name = "Detalle · 1RM estimado compacto", showBackground = true, backgroundColor = 0xFF666666,
    widthDp = 320, heightDp = 640, fontScale = 1.3f)
@Composable
private fun EstimatedStrengthPointDetailsPreview() { PreviewStrengthPoint(StrengthMetric.ESTIMATED_ONE_REP_MAX) }

@Composable
private fun PreviewStrengthPoint(metric: StrengthMetric) {
    val date = LocalDate.of(2026, 11, 6)
    val source = ExerciseSetRecord(
        "preview", "preview-session", null, date, "preview-exercise", "curl", "Curl de bíceps",
        "completed", RecordedTrainingSet("preview-set", 3, "19.3", 8),
    )
    val value = if (metric == StrengthMetric.MAXIMUM_LOAD) BigDecimal("19.3") else BigDecimal("24.45")
    UpUpProgressTheme {
        StrengthPointDetails(StrengthChartPoint(date, metric, TrainingSetMetric(value, source)), {})
    }
}

@Preview(name = "Fuerza · Sin historial", showBackground = true, widthDp = 390, heightDp = 600)
@Composable
private fun StrengthEmptyPreview() {
    ProgressPreviewFrame { ProgressScreen(ProgressUiState(), {}, {}, modifier = it) }
}

@Preview(name = "Fuerza · Error", showBackground = true, widthDp = 390, heightDp = 600)
@Composable
private fun StrengthErrorPreview() {
    ProgressPreviewFrame {
        ProgressScreen(ProgressUiState(), {}, {}, modifier = it,
            strengthState = StrengthProgressUiState(error = "No se pudo cargar tu progreso. Revisa la conexión y vuelve a intentarlo."))
    }
}

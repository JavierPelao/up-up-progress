package com.upupprogress.app.ui.screens.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.PaddingValues
import com.upupprogress.app.data.model.TrainingPeriod
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import com.upupprogress.app.ui.components.AppAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import java.text.BreakIterator
import java.util.Locale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import java.math.BigDecimal
import java.time.LocalDate

internal fun analysisSummarySentences(summary: String): List<String> =
    summary.replace("\r\n", "\n").split('\n').flatMap { line ->
        val text = line.trim()
        if (text.isEmpty()) return@flatMap emptyList()
        val boundaries = BreakIterator.getSentenceInstance(Locale.forLanguageTag("es-CL"))
        boundaries.setText(text)
        buildList {
            var start = boundaries.first()
            var end = boundaries.next()
            while (end != BreakIterator.DONE) {
                text.substring(start, end).trim().takeIf(String::isNotEmpty)?.let(::add)
                start = end
                end = boundaries.next()
            }
        }
    }

private val RefreshProgressIcon = ImageVector.Builder("RefreshProgress", 24.dp, 24.dp, 24f, 24f).apply {
    path(fill = SolidColor(Color.Black)) {
        moveTo(17.65f, 6.35f); arcToRelative(7.95f, 7.95f, 0f, false, false, -5.65f, -2.35f)
        curveTo(7.58f, 4f, 4.01f, 7.58f, 4.01f, 12f)
        reflectiveCurveTo(7.58f, 20f, 12f, 20f)
        curveToRelative(3.73f, 0f, 6.84f, -2.55f, 7.73f, -6f)
        horizontalLineToRelative(-2.08f)
        curveToRelative(-0.82f, 2.33f, -3.04f, 4f, -5.65f, 4f)
        curveToRelative(-3.31f, 0f, -6f, -2.69f, -6f, -6f)
        reflectiveCurveToRelative(2.69f, -6f, 6f, -6f)
        curveToRelative(1.66f, 0f, 3.14f, 0.69f, 4.22f, 1.78f)
        lineTo(13f, 11f); horizontalLineToRelative(7f); verticalLineTo(4f); close()
    }
}.build()

@Composable
fun ProgressScreen(
    state: ProgressUiState,
    onAnalyze: () -> Unit,
    onDismissResult: () -> Unit,
    modifier: Modifier = Modifier,
    strengthState: StrengthProgressUiState = StrengthProgressUiState(),
    onStrengthExerciseSelected: (String) -> Unit = {},
    onStrengthPeriodSelected: (TrainingPeriod) -> Unit = {},
    onStrengthPointSelected: (StrengthChartPoint) -> Unit = {},
    onStrengthPointDismiss: () -> Unit = {},
    onStrengthRefresh: () -> Unit = {},
    onStrengthRangeSelected: (LocalDate) -> Unit = {},
    onWeightSelected: (BigDecimal) -> Unit = {},
    onRepetitionsPointSelected: (RepetitionsChartPoint) -> Unit = {},
    onRepetitionsPointDismiss: () -> Unit = {},
    showRepetitionsChart: Boolean = false, // Oculto temporalmente hasta revisar su presentación.
) {
    LazyColumn(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface), contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            StrengthProgressCard(
                strengthState, onStrengthExerciseSelected, onStrengthPeriodSelected,
                onStrengthPointSelected, onStrengthRefresh,
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp).widthIn(max = 800.dp),
                onRangeSelected = onStrengthRangeSelected,
                header = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primary,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Text("Evolución de fuerza", color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onStrengthRefresh, enabled = !strengthState.isLoading) {
                        Icon(RefreshProgressIcon, contentDescription = "Actualizar progreso",
                            tint = if (strengthState.isLoading) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.5f)
                                else MaterialTheme.colorScheme.onPrimary)
                    }
                }
            }
                },
            )
        }
        if (showRepetitionsChart) item {
            RepetitionsProgressCard(
                strengthState, onWeightSelected, onRepetitionsPointSelected, onStrengthRefresh,
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).widthIn(max = 800.dp),
            )
        }
        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("Análisis de progreso con IA", modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold)
                Text(
                    "La IA analiza tus registros de entrenamiento, alimentación y peso junto con tu objetivo para identificar tendencias y ofrecer sugerencias. Tú decides qué aplicar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onAnalyze,
                    enabled = !state.isLoading,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(if (state.isLoading) "Analizando…" else "Analizar mi progreso con IA")
                }
            }
        }
    }
    strengthState.selectedPoint?.let { StrengthPointDetails(it, onStrengthPointDismiss) }

    if (showRepetitionsChart) {
        strengthState.selectedRepetitionsPoint?.let { RepetitionsPointDetails(it, onRepetitionsPointDismiss) }
    }

    if (state.dialogVisible && strengthState.selectedPoint == null &&
        (!showRepetitionsChart || strengthState.selectedRepetitionsPoint == null)) {
        val analysis = state.analysis
        AppAlertDialog(
            onDismissRequest = onDismissResult,
            title = when {
                state.error != null -> "No se pudo completar el análisis"
                analysis?.status == "no_data" -> "Registros insuficientes"
                else -> "Análisis de progreso"
            },
            text = {
                SelectionContainer {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        state.error?.let { Text(it) }
                        analysis?.let {
                            Text("Resumen de tus registros", style = MaterialTheme.typography.titleSmall)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                analysisSummarySentences(it.summary).forEach { sentence ->
                                    Text(sentence)
                                }
                            }
                            if (it.suggestions.isNotEmpty()) {
                                Text(
                                    if (it.generatedByAi) "Sugerencias de IA" else "Para obtener un análisis",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                it.suggestions.forEachIndexed { index, suggestion ->
                                    Text("${index + 1}. $suggestion")
                                }
                            }
                            it.quota.remaining?.let { remaining ->
                                Text(
                                    "Análisis restantes hoy: $remaining de ${it.quota.limit}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
            },
            confirmText = "Cerrar", onConfirm = onDismissResult, dismissText = null,
        )
    }
}

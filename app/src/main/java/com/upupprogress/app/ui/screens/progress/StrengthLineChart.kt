package com.upupprogress.app.ui.screens.progress

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.upupprogress.app.data.model.TrainingProgress
import com.upupprogress.app.ui.components.AppAlertDialog

internal val EstimatedStrengthColor = Color(0xFF0F766E)
internal data class StrengthPlotPosition(val point: StrengthChartPoint, val offset: Offset)

/** Conserva el contrato de selección de fuerza usando la geometría compartida. */
internal fun hitStrengthPoints(
    positions: List<StrengthPlotPosition>, tap: Offset, radius: Float,
): List<StrengthChartPoint> = hitProgressPoints(positions.map { position ->
    ProgressPlotPosition(ProgressChartEntry(position.point.periodStart, 0, position.point.measurement.value, "", position.point),
        position.offset)
}, tap, radius)

@Composable
internal fun StrengthLineChart(
    progress: TrainingProgress,
    onPointSelected: (StrengthChartPoint) -> Unit,
    modifier: Modifier = Modifier,
) {
    val points = remember(progress) { strengthChartPoints(progress) }
    val entries = remember(points) { points.map { point ->
        ProgressChartEntry(point.periodStart, point.metric.ordinal, point.measurement.value,
            "${point.metric.label}: ${formatProgressNumber(point.measurement.value)} kg", point)
    } }
    var candidates by remember(progress) { mutableStateOf(emptyList<StrengthChartPoint>()) }
    TrainingProgressLineChart(
        progress = progress, entries = entries,
        lines = listOf(ProgressChartLine(MaterialTheme.colorScheme.primary),
            ProgressChartLine(EstimatedStrengthColor, diamond = true, dashed = true)),
        tagPrefix = "strength", modifier = modifier, showPointValues = true,
        onPointsSelected = { found ->
            if (found.size == 1) onPointSelected(found.single())
            else if (found.isNotEmpty()) candidates = found
        },
    )
    if (candidates.isNotEmpty()) StrengthIndicatorDialog(
        candidates = candidates,
        onPointSelected = { point -> candidates = emptyList(); onPointSelected(point) },
        onDismiss = { candidates = emptyList() },
    )
}

@Composable
internal fun StrengthIndicatorDialog(
    candidates: List<StrengthChartPoint>,
    onPointSelected: (StrengthChartPoint) -> Unit,
    onDismiss: () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = "Selecciona el indicador",
        text = {
            Text("Elige el indicador que quieres consultar.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            candidates.forEach { point ->
                val color = if (point.metric == StrengthMetric.MAXIMUM_LOAD)
                    MaterialTheme.colorScheme.primary else EstimatedStrengthColor
                OutlinedCard(
                    onClick = { onPointSelected(point) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Canvas(Modifier.size(20.dp)) {
                            if (point.metric == StrengthMetric.MAXIMUM_LOAD) {
                                drawCircle(color, radius = 6.dp.toPx())
                            } else {
                                val radius = 7.dp.toPx()
                                val diamond = Path().apply {
                                    moveTo(center.x, center.y - radius)
                                    lineTo(center.x + radius, center.y)
                                    lineTo(center.x, center.y + radius)
                                    lineTo(center.x - radius, center.y)
                                    close()
                                }
                                drawPath(diamond, color, style = Stroke(2.dp.toPx()))
                            }
                        }
                        Text(
                            buildAnnotatedString {
                                append("${point.metric.label}: ")
                                withStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold)) {
                                    append("${formatProgressNumber(point.measurement.value)} kg")
                                }
                            },
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Canvas(Modifier.size(16.dp)) {
                            drawPath(Path().apply {
                                moveTo(size.width * 0.35f, size.height * 0.2f)
                                lineTo(size.width * 0.65f, size.height * 0.5f)
                                lineTo(size.width * 0.35f, size.height * 0.8f)
                            }, color, style = Stroke(1.8.dp.toPx()))
                        }
                    }
                }
            }
        },
        confirmText = "Cancelar",
        onConfirm = onDismiss,
        dismissText = null,
    )
}

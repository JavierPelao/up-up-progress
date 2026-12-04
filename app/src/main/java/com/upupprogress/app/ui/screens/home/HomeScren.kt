package com.upupprogress.app.ui.screens.home

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.upupprogress.app.ui.screens.nutrition.BarcodeIcon
import com.upupprogress.app.ui.screens.nutrition.FoodSearchIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.upupprogress.app.data.model.*
import com.upupprogress.app.ui.components.NutritionSummaryCard
import com.upupprogress.app.ui.components.NutritionSummarySkeleton
import com.upupprogress.app.ui.components.SkeletonBar
import com.upupprogress.app.ui.components.skeletonBrush
import com.upupprogress.app.ui.screens.nutrition.FoodDiaryStatus
import com.upupprogress.app.ui.theme.UpUpProgressTheme
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    targets: NutritionTargets,
    diary: FoodDay?,
    isNutritionLoading: Boolean,
    nutritionError: String?,
    onRetryNutrition: () -> Unit,
    onScanFood: () -> Unit,
    onSearchFood: () -> Unit,
    onCreateRoutine: () -> Unit,
    onViewNutrition: () -> Unit,
    modifier: Modifier = Modifier,
    hasRoutines: Boolean = false,
    todaySession: WorkoutSession? = null,
    today: LocalDate = LocalDate.now(),
    isTrainingLoading: Boolean = false,
    trainingError: String? = null,
    onOpenTraining: () -> Unit = onCreateRoutine,
    displayName: String? = null,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentTime by produceState(initialValue = LocalTime.now(), lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                value = LocalTime.now()
                delay((60_000L - System.currentTimeMillis() % 60_000L).milliseconds)
            }
        }
    }
    Column(
        modifier.fillMaxSize().background(Color(0xFFFFF8F3)).verticalScroll(rememberScrollState())
            .padding(vertical = 16.dp),
    ) {
        Column(
            Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = today.format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Locale.forLanguageTag("es-CL"))),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = homeGreeting(displayName, currentTime.hour),
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        ) {
            Crossfade(
                targetState = isTrainingLoading && todaySession == null,
                animationSpec = tween(280),
                label = "Entrenamiento de hoy",
            ) { waiting ->
                if (waiting) WorkoutTodaySkeleton()
                else WorkoutTodayCard(onCreateRoutine, onOpenTraining, hasRoutines, todaySession,
                    isTrainingLoading, trainingError)
            }
            Crossfade(
                targetState = isNutritionLoading && diary == null,
                animationSpec = tween(280),
                label = "Nutrición de hoy",
            ) { waiting ->
                NutritionTodayCard(
                    targets, diary, isNutritionLoading, nutritionError, onRetryNutrition,
                    onScanFood, onSearchFood, onViewNutrition, showSkeleton = waiting,
                )
            }
        }
    }
}

internal fun homeGreeting(displayName: String?, hour: Int): String {
    require(hour in 0..23)
    val greeting = when (hour) {
        in 6..11 -> "Buen día"
        in 12..19 -> "Buenas tardes"
        else -> "Buenas noches"
    }
    val name = displayName?.trim()?.takeIf { it.isNotEmpty() }
    return if (name == null) greeting else "$greeting, $name"
}

@Composable
private fun WorkoutTodaySkeleton() {
    val brush = skeletonBrush(true, Color.White.copy(alpha = 0.45f))
    val primary = MaterialTheme.colorScheme.primary
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 8.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Cargando entrenamiento de hoy" },
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = primary),
        ) {
            Column(
                Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(Color(0xFFD33D0D), primary)))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SkeletonBar(Modifier.width(160.dp).height(16.dp), brush)
                SkeletonBar(Modifier.width(180.dp).height(30.dp), brush)
                SkeletonBar(Modifier.fillMaxWidth().height(14.dp), brush)
                SkeletonBar(Modifier.fillMaxWidth().height(6.dp), brush)
                SkeletonBar(Modifier.fillMaxWidth().height(48.dp), brush)
            }
        }
    }
}

@Composable
private fun WorkoutTodayCard(
    onCreateRoutine: () -> Unit,
    onOpenTraining: () -> Unit,
    hasRoutines: Boolean,
    session: WorkoutSession?,
    isLoading: Boolean = false,
    error: String? = null,
) {
    val primary = MaterialTheme.colorScheme.primary
    val gradient = Brush.horizontalGradient(
        listOf(Color(0xFFD33D0D), primary),
    )
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = primary),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        ) {
            Column(
                Modifier.fillMaxWidth().background(gradient).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("ENTRENAMIENTO DE HOY", modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold, color = Color.White)
                    if (session != null) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (session.isFinished) Color(0xFFE8F5E9) else Color(0xFFFFF3CD),
                            contentColor = if (session.isFinished) Color(0xFF2E7D32) else Color(0xFF947000),
                        ) {
                            Text(
                                if (session.isFinished) "✓ Finalizada" else "En progreso",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                if (session != null) {
                    Text(session.routineName, style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold, color = Color.White)
                    session.routineDescription?.takeIf { it.isNotBlank() }?.let { description ->
                        Text(description, style = MaterialTheme.typography.bodyMedium,
                            color = Color.White)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${session.completedExerciseCount} de ${session.exercises.size} ejercicios completados",
                            style = MaterialTheme.typography.bodyMedium, color = Color.White)
                        LinearProgressIndicator(
                            progress = {
                                if (session.exercises.isEmpty()) 0f
                                else session.completedExerciseCount.toFloat() / session.exercises.size
                            },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.25f),
                            gapSize = 0.dp,
                            drawStopIndicator = {},
                        )
                    }
                } else {
                    Text(
                        when {
                            isLoading -> "Cargando entrenamiento…"
                            error != null -> "No se pudo consultar el entrenamiento de hoy."
                            hasRoutines -> "Selecciona una rutina para realizar hoy."
                            else -> "Crea tu primera rutina para comenzar."
                        },
                        style = MaterialTheme.typography.bodyMedium, color = Color.White,
                    )
                }
                Button(
                    onClick = if (session != null || hasRoutines) onOpenTraining else onCreateRoutine,
                    enabled = session != null || (!isLoading && error == null),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = primary,
                        disabledContainerColor = Color.White.copy(alpha = 0.6f),
                        disabledContentColor = primary,
                    ),
                ) {
                    Text(
                        when {
                            session?.isFinished == true -> "Ver entrenamiento"
                            session != null -> "Continuar entrenamiento"
                            hasRoutines -> "Elegir rutina"
                            else -> "Crear rutina"
                        },
                        modifier = Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center,
                    )
                    if (session != null) {
                        Spacer(Modifier.width(8.dp))
                        Text("→")
                    }
                }
            }
        }
    }
}


@Composable
private fun NutritionTodayCard(
    targets: NutritionTargets,
    diary: FoodDay?,
    isLoading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onScan: () -> Unit,
    onSearch: () -> Unit,
    onViewNutrition: () -> Unit,
    modifier: Modifier = Modifier,
    showSkeleton: Boolean = false,
) {
    val placeholderBrush = skeletonBrush(showSkeleton, MaterialTheme.colorScheme.outlineVariant)
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Nutrición de hoy", Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = MaterialTheme.typography.titleLarge.fontSize * 1.05f,
                    fontWeight = FontWeight.SemiBold)
                VerticalDivider(
                    modifier = Modifier.height(24.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                if (showSkeleton) {
                    SkeletonBar(Modifier.width(92.dp).height(24.dp), placeholderBrush)
                } else {
                    TextButton(
                        onClick = onViewNutrition,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    ) { Text("Ver detalle →") }
                }
            }
            if (showSkeleton) {
                Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                    NutritionSummarySkeleton(showBorder = false)
                }
            } else {
                Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                    NutritionSummaryCard(diary?.consumed, if (diary != null) diary.targets else targets,
                        showBorder = false,
                        singleLineGrams = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp == 360,
                    )
                }
            }
        }
        if (!showSkeleton && (isLoading || error != null)) FoodDiaryStatus(isLoading, error, onRetry)
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (showSkeleton) {
                SkeletonBar(Modifier.weight(1f).height(62.dp), placeholderBrush)
                SkeletonBar(Modifier.weight(1f).height(62.dp), placeholderBrush)
            } else {
                FoodActionButton("Escanear\nalimento", BarcodeIcon, onScan, Modifier.weight(1f), filled = true)
                FoodActionButton("Buscar\nalimentos", FoodSearchIcon, onSearch, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun FoodActionButton(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier,
    filled: Boolean = false,
) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxHeight().heightIn(min = 62.dp),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        border = if (filled) null else BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
            contentColor = if (filled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = if (filled) 2.dp else 0.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                icon, contentDescription = null,
                tint = if (filled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(25.dp),
            )
            Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (filled) FontWeight.SemiBold else FontWeight.Medium)
        }
    }
}


@Preview(name = "Inicio cargando", showBackground = true, backgroundColor = 0xFFFFF7ED, widthDp = 390)
@Preview(name = "Inicio cargando compacto", showBackground = true, backgroundColor = 0xFFFFF7ED, widthDp = 320, fontScale = 1.3f)
@Composable
private fun HomeSkeletonPreview() {
    UpUpProgressTheme {
        Column {
            WorkoutTodaySkeleton()
            NutritionTodayCard(
                targets = NutritionTargets(2200, BigDecimal("140"), BigDecimal("260"), BigDecimal("70")),
                diary = null, isLoading = true, error = null, onRetry = {},
                onScan = {}, onSearch = {}, onViewNutrition = {}, showSkeleton = true,
            )
        }
    }
}

@Preview(name = "Entrenamiento de Inicio", showBackground = true, backgroundColor = 0xFFFFF7ED, widthDp = 390)
@Preview(name = "Entrenamiento de Inicio compacto", showBackground = true, backgroundColor = 0xFFFFF7ED,
    widthDp = 320, fontScale = 1.3f)
@Composable
private fun WorkoutTodayPreview() {
    val day = LocalDate.of(2026, 11, 30)
    val session = WorkoutSession(
        "preview", day.toString(), "routine", "Empuje",
        listOf(
            WorkoutExercise("one", "press", "Press Banca", 1, 3, 10, "completed"),
            WorkoutExercise("two", "incline", "Press inclinado", 2, 3, 10),
            WorkoutExercise("three", "shoulder", "Press militar", 3, 3, 10),
        ),
        "Trabajo de pecho, hombros y tríceps. Mantén una técnica controlada en cada serie.",
    )
    UpUpProgressTheme {
        WorkoutTodayCard({}, {}, true, session)
    }
}

@Preview(name = "Nutrición de Inicio 360 dp", showBackground = true, backgroundColor = 0xFFFFF7ED, widthDp = 360)
@Preview(name = "Nutrición de Inicio", showBackground = true, backgroundColor = 0xFFFFF7ED, widthDp = 390)
@Preview(name = "Nutrición de Inicio compacta", showBackground = true, backgroundColor = 0xFFFFF7ED, widthDp = 320, fontScale = 1.3f)
@Composable
private fun NutritionTodayPreview() {
    UpUpProgressTheme {
        NutritionTodayCard(
            targets = NutritionTargets(2200, BigDecimal("140"), BigDecimal("260"), BigDecimal("70")),
            diary = FoodDay(LocalDate.of(2026, 11, 25), emptyList(),
                NutritionTargets(2200, BigDecimal("140"), BigDecimal("260"), BigDecimal("70"))),
            isLoading = false, error = null, onRetry = {}, onScan = {}, onSearch = {}, onViewNutrition = {},
        )
    }
}

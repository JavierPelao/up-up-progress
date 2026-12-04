package com.upupprogress.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

@Composable
fun skeletonBrush(shimmer: Boolean, base: Color): Brush {
    if (!shimmer) return SolidColor(base)
    val transition = rememberInfiniteTransition(label = "Brillo de carga")
    val position = transition.animateFloat(
        initialValue = -240f,
        targetValue = 800f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
        label = "Posición del brillo",
    )
    return Brush.linearGradient(
        colors = listOf(base, base.copy(alpha = 0.35f), base),
        start = Offset(position.value - 180f, 0f),
        end = Offset(position.value + 180f, 0f),
    )
}

@Composable
fun SkeletonBar(modifier: Modifier, brush: Brush) {
    Spacer(modifier.background(brush, RoundedCornerShape(8.dp)).clearAndSetSemantics { })
}

@Composable
fun NutritionSummarySkeleton(
    modifier: Modifier = Modifier,
    showBorder: Boolean = true,
    shimmer: Boolean = true,
) {
    val brush = skeletonBrush(shimmer, MaterialTheme.colorScheme.outlineVariant)
    val fontScale = LocalDensity.current.fontScale
    val cardHeight = (155f + 200f * (fontScale - 1f).coerceAtLeast(0f)).dp
    Card(
        modifier = modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "Cargando resumen nutricional" },
        shape = RoundedCornerShape(if (showBorder) 22.dp else 0.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = if (showBorder) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Column(Modifier.heightIn(min = cardHeight).padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SkeletonBar(Modifier.width(76.dp).height(16.dp), brush)
                SkeletonBar(Modifier.width(110.dp).height(20.dp), brush)
            }
            SkeletonBar(Modifier.width(150.dp).height(20.dp), brush)
            SkeletonBar(Modifier.fillMaxWidth().height(5.dp), brush)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(3) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SkeletonBar(Modifier.fillMaxWidth().height(14.dp), brush)
                        SkeletonBar(Modifier.fillMaxWidth().height(20.dp), brush)
                        SkeletonBar(Modifier.fillMaxWidth().height(5.dp), brush)
                    }
                }
            }
        }
    }
}

@Composable
fun FoodSearchResultSkeleton(modifier: Modifier = Modifier) {
    val brush = skeletonBrush(true, MaterialTheme.colorScheme.outlineVariant)
    val fontScale = LocalDensity.current.fontScale
    val cardHeight = (88f + 57f * (fontScale - 1f).coerceAtLeast(0f)).dp
    Card(
        modifier = modifier.fillMaxWidth().height(cardHeight).clearAndSetSemantics { },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
            SkeletonBar(Modifier.fillMaxWidth(0.68f).height(17.dp), brush)
            SkeletonBar(Modifier.fillMaxWidth(0.42f).height(14.dp), brush)
            SkeletonBar(Modifier.fillMaxWidth(0.58f).height(13.dp), brush)
        }
    }
}

@Composable
fun FoodEntrySkeleton(modifier: Modifier = Modifier) {
    val brush = skeletonBrush(true, MaterialTheme.colorScheme.outlineVariant)
    val fontScale = LocalDensity.current.fontScale
    val cardHeight = (92f + 225f * (fontScale - 1f).coerceAtLeast(0f)).dp
    Card(
        modifier = modifier.fillMaxWidth().height(cardHeight).clearAndSetSemantics { },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, Color(0xFFFFD8C4)),
    ) {
        Row(
            Modifier.fillMaxSize().padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(72.dp), shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SkeletonBar(Modifier.width(32.dp).height(16.dp), brush)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                SkeletonBar(Modifier.fillMaxWidth(0.78f).height(17.dp), brush)
                if (fontScale > 1.2f) SkeletonBar(Modifier.fillMaxWidth(0.6f).height(14.dp), brush)
                SkeletonBar(Modifier.fillMaxWidth(0.52f).height(14.dp), brush)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(3) { SkeletonBar(Modifier.weight(1f).height(18.dp), brush) }
                }
                if (fontScale > 1.2f) SkeletonBar(Modifier.fillMaxWidth(0.56f).height(18.dp), brush)
            }
        }
    }
}

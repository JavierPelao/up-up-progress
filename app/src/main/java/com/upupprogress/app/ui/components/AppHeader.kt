package com.upupprogress.app.ui.components

import androidx.compose.material3.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.upupprogress.app.R
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.upupprogress.app.ui.theme.UpUpProgressTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppHeader(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onProfile: (() -> Unit)? = null,
    onSignOut: (() -> Unit)? = null,
    isSigningOut: Boolean = false,
    showBrandBanner: Boolean = false,
) {
    var menuExpanded by remember(title) { mutableStateOf(false) }
    val bottomBorderColor = MaterialTheme.colorScheme.primary
    CenterAlignedTopAppBar(
        title = {
            if (showBrandBanner) {
                Image(
                    painter = painterResource(R.drawable.upupprogress_banner),
                    contentDescription = "Up Up Progress",
                    modifier = Modifier.widthIn(max = 220.dp).height(46.dp)
                        .graphicsLayer(scaleX = 1.40f, scaleY = 1.40f),
                    contentScale = ContentScale.Fit,
                )
            } else Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        navigationIcon = {
            onBack?.let { action ->
                IconButton(onClick = action) { Icon(backIcon, contentDescription = "Volver") }
            }
        },
        actions = {
            if (onProfile != null || onSignOut != null) {
                Box {
                    IconButton(onClick = { menuExpanded = true }, enabled = !isSigningOut) {
                        Icon(menuIcon, contentDescription = "Abrir menú")
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        onProfile?.let { action ->
                            DropdownMenuItem(
                                text = { Text("Perfil") },
                                leadingIcon = { Icon(profileIcon, contentDescription = null) },
                                enabled = !isSigningOut,
                                onClick = { menuExpanded = false; action() },
                            )
                        }
                        onSignOut?.let { action ->
                            DropdownMenuItem(
                                text = { Text("Cerrar sesión") },
                                enabled = !isSigningOut,
                                onClick = { menuExpanded = false; action() },
                            )
                        }
                    }
                }
            }
        },
        modifier = modifier.drawWithContent {
            drawContent()
            val borderWidth = 1.dp.toPx()
            val borderY = size.height - borderWidth / 2
            drawLine(
                color = bottomBorderColor,
                start = Offset(0f, borderY),
                end = Offset(size.width, borderY),
                strokeWidth = borderWidth,
            )
        },
        expandedHeight = 46.dp,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
    )
}

private fun headerIcon(name: String, draw: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        path(
            fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        ) { draw() }
    }.build()

private val backIcon = headerIcon("Back") {
    moveTo(20f, 12f)
    horizontalLineTo(4f)
    moveTo(10f, 6f)
    lineTo(4f, 12f)
    lineTo(10f, 18f)
}

private val menuIcon = headerIcon("Menu") {
    moveTo(4f, 6f)
    horizontalLineTo(20f)
    moveTo(4f, 12f)
    horizontalLineTo(20f)
    moveTo(4f, 18f)
    horizontalLineTo(20f)
}

private val profileIcon = headerIcon("Profile") {
    moveTo(16f, 7f)
    curveTo(16f, 9.2f, 14.2f, 11f, 12f, 11f)
    curveTo(9.8f, 11f, 8f, 9.2f, 8f, 7f)
    curveTo(8f, 4.8f, 9.8f, 3f, 12f, 3f)
    curveTo(14.2f, 3f, 16f, 4.8f, 16f, 7f)
    close()
    moveTo(4f, 21f)
    verticalLineTo(19f)
    curveTo(4f, 15.7f, 7.6f, 14f, 12f, 14f)
    curveTo(16.4f, 14f, 20f, 15.7f, 20f, 19f)
    verticalLineTo(21f)
}

@Preview(name = "Barra de Inicio", showBackground = true, widthDp = 390)
@Composable
private fun AppHeaderPreview() {
    UpUpProgressTheme {
        AppHeader(title = "Up Up Progress", onProfile = {}, onSignOut = {}, showBrandBanner = true)
    }
}

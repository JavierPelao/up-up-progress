package com.upupprogress.app.ui.components

import androidx.compose.material3.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.ContentScale
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.unit.Dp
import com.upupprogress.app.R
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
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
    showBottomBorder: Boolean = true,
) {
    var menuExpanded by remember(title) { mutableStateOf(false) }
    val bottomBorderColor = MaterialTheme.colorScheme.primary
    CenterAlignedTopAppBar(
        title = {
            if (showBrandBanner) {
                Row(
                    modifier = Modifier.height(46.dp),
                    horizontalArrangement = Arrangement.spacedBy(0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Ajusta el tamaño y la posición del logo de forma independiente.
                    Image(
                        painter = headerPainter(R.drawable.upupprogress_header_logo, 36.dp),
                        contentDescription = null,
                        modifier = Modifier.size(36.dp).offset(x = 0.dp, y = 0.dp),
                        contentScale = ContentScale.Fit,
                    )
                    // 1f = tamaño original; 1.25f = 25 % más grande, sin cambiar el logo.
                    val headerTextScale = 1.25f
                    Image(
                        painter = headerPainter(R.drawable.upupprogress_header_text, 200.dp),
                        contentDescription = "Up Up Progress",
                        modifier = Modifier.width(160.dp).height(46.dp)
                            .offset(x = (-22).dp, y = 0.dp)
                            .graphicsLayer(
                                scaleX = headerTextScale,
                                scaleY = headerTextScale,
                                transformOrigin = TransformOrigin(0f, 0.5f),
                            ),
                        contentScale = ContentScale.Fit,
                    )
                }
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
            if (!showBottomBorder) return@drawWithContent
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

/** Decodifica al tamaño necesario sin ampliar los PNG de drawable según la densidad. */
@Composable
private fun headerPainter(@DrawableRes id: Int, width: Dp): BitmapPainter {
    val resources = LocalContext.current.resources
    val pixels = with(LocalDensity.current) { width.roundToPx() }
    val bitmap = remember(resources, id, pixels) {
        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            inScaled = false
            inSampleSize = 1
        }
        BitmapFactory.decodeResource(resources, id, options)
        while (options.outWidth / (options.inSampleSize * 2) >= pixels) options.inSampleSize *= 2
        options.inJustDecodeBounds = false
        checkNotNull(BitmapFactory.decodeResource(resources, id, options)).asImageBitmap()
    }
    return remember(bitmap) { BitmapPainter(bitmap) }
}

private fun headerIcon(name: String, strokeWidth: Float = 1.8f, draw: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        path(
            fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = strokeWidth,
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

private val menuIcon = headerIcon("Menu", strokeWidth = 2.6f) {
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

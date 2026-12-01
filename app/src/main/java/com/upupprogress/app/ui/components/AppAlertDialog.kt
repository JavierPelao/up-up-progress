package com.upupprogress.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.upupprogress.app.ui.theme.UpUpProgressTheme

/** Presentación común de avisos; la pantalla conserva la decisión y sus condiciones. */
@Composable
fun AppAlertDialog(
    onDismissRequest: () -> Unit,
    title: String,
    text: @Composable () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    dismissText: String? = "Cancelar",
    confirmEnabled: Boolean = true,
    destructive: Boolean = false,
) {
    // Las vistas previas dibujan el contenido dentro de sus propias dimensiones.
    if (LocalInspectionMode.current) {
        AppAlertContent(onDismissRequest, title, text, confirmText, onConfirm, dismissText,
            confirmEnabled, destructive)
        return
    }
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        AppAlertContent(onDismissRequest, title, text, confirmText, onConfirm, dismissText,
            confirmEnabled, destructive)
    }
}

@Composable
private fun AppAlertContent(
    onDismissRequest: () -> Unit,
    title: String,
    text: @Composable () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    dismissText: String?,
    confirmEnabled: Boolean,
    destructive: Boolean,
) {
    Box(Modifier.fillMaxSize().imePadding().padding(24.dp), contentAlignment = Alignment.Center) {
        Surface(
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().semantics { paneTitle = title },
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column {
                Text(
                    title,
                    modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 20.dp, vertical = 16.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                    textAlign = TextAlign.Center,
                )
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ProvideTextStyle(MaterialTheme.typography.bodyLarge) { text() }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                BoxWithConstraints(Modifier.fillMaxWidth().padding(16.dp)) {
                    val stackButtons = maxWidth < 280.dp || LocalDensity.current.fontScale > 1.2f ||
                        confirmText.length > 18 || (dismissText?.length ?: 0) > 18
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        maxItemsInEachRow = if (stackButtons) 1 else 2,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onConfirm,
                            enabled = confirmEnabled,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (destructive) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.primary,
                                contentColor = if (destructive) MaterialTheme.colorScheme.onError
                                    else MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) { Text(confirmText, textAlign = TextAlign.Center) }
                        dismissText?.let { label ->
                            OutlinedButton(
                                onClick = onDismissRequest,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                            ) { Text(label, textAlign = TextAlign.Center) }
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "Confirmar eliminación", widthDp = 390, heightDp = 400, showBackground = true)
@Preview(name = "Aviso compacto", widthDp = 320, heightDp = 500, fontScale = 1.3f, showBackground = true)
@Composable
private fun AppAlertPreview() {
    UpUpProgressTheme {
        AppAlertContent({}, "Eliminar rutina",
            { Text("¿Deseas eliminar esta rutina? Los entrenamientos ya registrados se conservarán.") },
            "Eliminar", {}, "Cancelar", true, true)
    }
}

@Preview(name = "Aviso con ejercicios pendientes", widthDp = 390, heightDp = 700, showBackground = true)
@Preview(name = "Aviso largo compacto", widthDp = 320, heightDp = 640, fontScale = 1.3f, showBackground = true)
@Composable
private fun AppLongAlertPreview() {
    UpUpProgressTheme {
        AppAlertContent({}, "¿Terminar la rutina?", {
            Text("Todavía tienes ejercicios pendientes. Puede que hayas olvidado completarlos u omitirlos.")
            repeat(8) { Text("• Ejercicio de ejemplo ${it + 1}") }
            Text("Si terminas igualmente, quedarán omitidos. Las series que ya registraste se conservarán.")
        }, "Terminar igualmente", {}, "Volver al entrenamiento", true, false)
    }
}

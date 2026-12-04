package com.upupprogress.app.ui.screens.nutrition

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.graphics.Outline
import android.view.View
import android.view.ViewOutlineProvider
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.TorchState
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.upupprogress.app.ui.theme.UpUpProgressTheme
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.common.Barcode
import com.upupprogress.app.data.model.validFoodBarcode
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun BarcodeScannerDialog(onBarcode: (String) -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val activity = context.findActivity()
    var checks by remember { mutableIntStateOf(0) }
    var requested by rememberSaveable { mutableStateOf(false) }
    var torchController by remember { mutableStateOf<LifecycleCameraController?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    var torchBusy by remember { mutableStateOf(false) }
    var torchError by remember { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        requested = true
        checks++
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) checks++ }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer) }
    }
    // El contador solo dispara la revisión; el permiso se consulta al sistema en cada composición.
    @Suppress("UNUSED_VARIABLE") val checkTrigger = checks
    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    val rationale = activity?.let {
        ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA)
    } == true
    val needsSettings = !granted && requested && !rationale

    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BarcodeScannerContent(
            granted = granted, needsSettings = needsSettings, onCancel = onCancel,
            torchAvailable = torchController != null, torchOn = torchOn, torchBusy = torchBusy,
            torchError = torchError,
            onTorchToggle = {
                val controller = torchController
                if (controller != null && !torchBusy) {
                    torchBusy = true
                    torchError = null
                    val change = controller.enableTorch(!torchOn)
                    change.addListener({
                        if (torchController === controller) {
                            torchBusy = false
                            if (runCatching { change.get() }.isFailure) {
                                torchError = "No se pudo cambiar la linterna."
                            }
                        }
                    }, ContextCompat.getMainExecutor(context))
                }
            },
            onAllow = {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    checks++
                } else if (needsSettings) {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null)))
                } else {
                    launcher.launch(Manifest.permission.CAMERA)
                }
            },
            preview = { modifier ->
                RearBarcodePreview(onBarcode, modifier,
                    onTorchController = { controller ->
                        torchController = controller
                        if (controller == null) {
                            torchOn = false
                            torchBusy = false
                        }
                    },
                    onTorchState = { torchOn = it },
                )
            },
        )
    }
}

@Composable
private fun BarcodeScannerContent(
    granted: Boolean,
    needsSettings: Boolean,
    onAllow: () -> Unit,
    onCancel: () -> Unit,
    torchAvailable: Boolean,
    torchOn: Boolean,
    torchBusy: Boolean,
    torchError: String?,
    onTorchToggle: () -> Unit,
    preview: @Composable (Modifier) -> Unit,
) {
    Box(
        Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column {
                Text(
                    "Escanear alimento",
                    modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primary).padding(16.dp),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                    textAlign = TextAlign.Center,
                )
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Apunta la cámara trasera al código de barras del producto.", textAlign = TextAlign.Center)
                    Surface(
                        modifier = Modifier.fillMaxWidth().height(300.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Box(
                            Modifier.padding(2.dp).clip(RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (granted) {
                                preview(Modifier.fillMaxSize())
                            } else {
                                Column(
                                    Modifier.padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        if (needsSettings) "El permiso de cámara está desactivado. Puedes habilitarlo en Ajustes."
                                        else "Permite el acceso a la cámara para escanear el producto.",
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                    if (granted) {
                        OutlinedIconButton(
                            onClick = onTorchToggle,
                            enabled = torchAvailable && !torchBusy,
                            modifier = Modifier.size(56.dp),
                            shape = CircleShape,
                            border = BorderStroke(
                                1.dp,
                                if (torchAvailable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            colors = IconButtonDefaults.outlinedIconButtonColors(
                                containerColor = if (torchOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                contentColor = if (torchOn) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                            ),
                        ) {
                            Icon(
                                imageVector = ScannerFlashlightIcon,
                                contentDescription = when {
                                    !torchAvailable -> "Linterna no disponible"
                                    torchOn -> "Apagar linterna"
                                    else -> "Encender linterna"
                                },
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        torchError?.let { Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
                    }
                    if (!granted) {
                        Button(onClick = onAllow, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text(if (needsSettings) "Abrir ajustes" else "Permitir cámara")
                        }
                    }
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.fillMaxWidth().padding(top = if (granted) 16.dp else 0.dp).heightIn(min = 48.dp),
                    ) {
                        Text("Cancelar")
                    }
                }
            }
        }
    }
}

private val ScannerFlashlightIcon = ImageVector.Builder("ScannerFlashlight", 24.dp, 24.dp, 24f, 24f).apply {
    path(
        fill = null, stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ) {
        moveTo(7f, 3f); lineTo(17f, 3f); lineTo(15f, 8f); lineTo(9f, 8f); close()
        moveTo(9f, 8f); lineTo(15f, 8f); lineTo(14f, 19f); lineTo(10f, 19f); close()
        moveTo(10f, 22f); lineTo(14f, 22f)
    }
}.build()

@Preview(name = "Escáner sin permiso", widthDp = 390, heightDp = 850, showBackground = true, backgroundColor = 0xFF666666)
@Preview(name = "Escáner compacto", widthDp = 320, heightDp = 640, fontScale = 1.3f, showBackground = true, backgroundColor = 0xFF666666)
@Composable
private fun BarcodeScannerPermissionPreview() {
    UpUpProgressTheme {
        BarcodeScannerContent(false, false, {}, {}, false, false, false, null, {}, preview = {})
    }
}

@Preview(name = "Zona de escaneo", widthDp = 390, heightDp = 850, showBackground = true, backgroundColor = 0xFF666666)
@Preview(name = "Escáner compacto con cámara", widthDp = 320, heightDp = 640, fontScale = 1.3f, showBackground = true, backgroundColor = 0xFF666666)
@Composable
private fun BarcodeScannerAreaPreview() {
    UpUpProgressTheme {
        BarcodeScannerContent(true, false, {}, {}, true, false, false, null, {}, preview = { modifier ->
            Box(modifier, contentAlignment = Alignment.Center) { Text("Vista de cámara simulada") }
        })
    }
}

@Preview(name = "Linterna encendida", widthDp = 390, heightDp = 850, showBackground = true, backgroundColor = 0xFF666666)
@Composable
private fun BarcodeScannerTorchOnPreview() {
    UpUpProgressTheme {
        BarcodeScannerContent(true, false, {}, {}, true, true, false, null, {}, preview = { modifier ->
            Box(modifier, contentAlignment = Alignment.Center) { Text("Vista de cámara simulada") }
        })
    }
}

@Composable
private fun RearBarcodePreview(
    onBarcode: (String) -> Unit,
    modifier: Modifier = Modifier,
    onTorchController: (LifecycleCameraController?) -> Unit,
    onTorchState: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val callback by rememberUpdatedState(onBarcode)
    val torchControllerCallback by rememberUpdatedState(onTorchController)
    val torchStateCallback by rememberUpdatedState(onTorchState)
    var cameraError by remember { mutableStateOf<String?>(null) }
    val view = remember(context) {
        PreviewView(context).apply {
            // TextureView respeta la composición del modal; SurfaceView puede dibujar fuera.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
            // AndroidView necesita también el recorte nativo, además del clip de Compose.
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, 10f * resources.displayMetrics.density)
                }
            }
            clipToOutline = true
        }
    }
    DisposableEffect(view, owner) {
        val active = AtomicBoolean(true)
        val delivered = AtomicBoolean(false)
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val scanner = BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(
            Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A,
            Barcode.FORMAT_UPC_E, Barcode.FORMAT_ITF, Barcode.FORMAT_CODE_128,
        ).build())
        val controller = LifecycleCameraController(context)
        val torchObserver = Observer<Int> { if (active.get()) torchStateCallback(it == TorchState.ON) }
        controller.torchState.observe(owner, torchObserver)
        val streamObserver = Observer<PreviewView.StreamState> { state ->
            if (active.get() && state == PreviewView.StreamState.STREAMING &&
                controller.cameraInfo?.hasFlashUnit() == true) torchControllerCallback(controller)
        }
        view.previewStreamState.observe(owner, streamObserver)
        controller.setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
        controller.setImageAnalysisAnalyzer(mainExecutor, MlKitAnalyzer(
            listOf(scanner), ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED, mainExecutor,
        ) { result ->
            if (active.get()) {
                val code = result.getValue(scanner)?.firstNotNullOfOrNull { it.rawValue?.takeIf(::validFoodBarcode) }
                if (code != null && delivered.compareAndSet(false, true)) callback(code)
            }
        })
        controller.initializationFuture.addListener({
            if (active.get()) {
                try {
                    controller.initializationFuture.get()
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                        cameraError = "El permiso de cámara ya no está disponible."
                    } else if (!controller.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                        cameraError = "Este dispositivo no tiene una cámara trasera disponible."
                    } else {
                        controller.cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
                        view.controller = controller
                        controller.bindToLifecycle(owner)
                        if (controller.cameraInfo?.hasFlashUnit() == true) torchControllerCallback(controller)
                    }
                } catch (_: SecurityException) {
                    cameraError = "El permiso de cámara ya no está disponible."
                } catch (_: Exception) {
                    cameraError = "No se pudo abrir la cámara trasera. Cierra el escáner y vuelve a intentarlo."
                }
            }
        }, mainExecutor)
        onDispose {
            active.set(false)
            controller.torchState.removeObserver(torchObserver)
            view.previewStreamState.removeObserver(streamObserver)
            torchControllerCallback(null)
            if (controller.cameraInfo?.hasFlashUnit() == true) controller.enableTorch(false)
            controller.clearImageAnalysisAnalyzer()
            view.controller = null
            controller.unbind()
            scanner.close()
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        cameraError?.let { message ->
            Surface(Modifier.padding(16.dp)) { Text(message, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
        }
    }
}

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

package dev.pispark.app.pairing

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import dev.pispark.app.BuildConfig
import dev.pispark.app.R
import dev.pispark.app.ui.SystemBarIcons
import java.util.concurrent.Executors

/**
 * The camera, full screen, looking for a PiSpark pairing code. It asks for the camera only now, when the
 * person chose to scan. A code that isn't PiSpark's is ignored; a pairing code goes to [onFound] once.
 */
@Composable
fun Scanner(
    onFound: (PairingLink) -> Unit,
    onType: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var allowed by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var refused by remember { mutableStateOf(false) }
    val ask =
        rememberLauncherForActivityResult(RequestPermission()) { granted ->
            allowed = granted
            refused = !granted
        }
    LaunchedEffect(Unit) { if (!allowed) ask.launch(Manifest.permission.CAMERA) }
    BackHandler(onBack = onClose)
    SystemBarIcons(Color.Black)

    var camera by remember { mutableStateOf<Camera?>(null) }
    var torch by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (allowed) CameraPreview(onFound, onCamera = { camera = it }, onFailed = { refused = true })
        Viewfinder()
        // A soft shade under the words, so they read over any room.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))))
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                IconButton(onClick = onClose) {
                    Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close), tint = Color.White)
                }
                if (camera?.cameraInfo?.hasFlashUnit() == true) {
                    IconButton(onClick = {
                        torch = !torch
                        camera?.cameraControl?.enableTorch(torch)
                    }) {
                        Icon(
                            painterResource(R.drawable.ic_torch),
                            stringResource(if (torch) R.string.torch_off else R.string.torch_on),
                            tint = if (torch) Color(0xFFFFE27A) else Color.White,
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                stringResource(if (refused) R.string.scan_no_camera else R.string.scan_point),
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 36.dp),
            )
            Text(
                stringResource(R.string.scan_where),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 6.dp),
            )
            Spacer(Modifier.height(96.dp))
            Text(
                stringResource(R.string.scan_type_instead),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onType).padding(vertical = 18.dp),
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** A reader that looks for QR codes only. */
fun qrReader() = MultiFormatReader().apply { setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE))) }

/** Four rounded corners around the middle of the screen, where the code should go. */
@Composable
private fun Viewfinder() {
    Canvas(Modifier.fillMaxSize()) {
        val side = size.minDimension * 0.68f
        val topLeft = Offset((size.width - side) / 2, size.height * 0.42f - side / 2)
        val arm = side * 0.14f
        val stroke = Stroke(width = 3.dp.toPx())
        val radius = CornerRadius(14.dp.toPx())
        // The full rounded square, clipped to its four corners.
        listOf(
            Offset(topLeft.x - 4, topLeft.y - 4),
            Offset(topLeft.x + side - arm, topLeft.y - 4),
            Offset(topLeft.x - 4, topLeft.y + side - arm),
            Offset(topLeft.x + side - arm, topLeft.y + side - arm),
        ).forEach { corner ->
            clipRect(corner.x, corner.y, corner.x + arm + 4, corner.y + arm + 4) {
                drawRoundRect(Color.White, topLeft, Size(side, side), radius, style = stroke)
            }
        }
    }
}

@Composable
private fun CameraPreview(
    onFound: (PairingLink) -> Unit,
    onCamera: (Camera) -> Unit,
    onFailed: () -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val found by rememberUpdatedState(onFound)
    val preview = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    DisposableEffect(owner) {
        val executor = Executors.newSingleThreadExecutor()
        val reader = qrReader()
        var done = false
        val analysis =
            ImageAnalysis
                .Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .apply {
                    setAnalyzer(executor) { image ->
                        val link = image.use { read(reader, it) }?.let { parsePairingLink(it, BuildConfig.LOOPBACK_HTTP) }
                        if (link != null && !done) {
                            done = true
                            ContextCompat.getMainExecutor(context).execute { found(link) }
                        }
                    }
                }
        val future = ProcessCameraProvider.getInstance(context)
        var gone = false
        future.addListener({
            // Closed before the camera was ready: nothing to start.
            if (gone) return@addListener
            try {
                val provider = future.get()
                val shown = Preview.Builder().build().apply { surfaceProvider = preview.surfaceProvider }
                provider.unbindAll()
                onCamera(provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, shown, analysis))
            } catch (_: Exception) {
                // No back camera, or another app holds it: the address can still be typed.
                onFailed()
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            gone = true
            if (future.isDone) {
                try {
                    future.get().unbindAll()
                } catch (_: Exception) {
                    // It never started.
                }
            }
            executor.shutdown()
        }
    }
    AndroidView(factory = { preview }, modifier = Modifier.fillMaxSize())
}

/** The text of a QR code in the camera frame, or null. Only the frame's brightness (its first plane) is read. */
private fun read(
    reader: MultiFormatReader,
    image: ImageProxy,
): String? {
    val plane = image.planes[0]
    val buffer = plane.buffer
    val bytes = ByteArray(buffer.remaining()).also { buffer.get(it) }
    return readQr(reader, bytes, plane.rowStride, image.width, image.height)
}

/** The text of a QR code in a frame of brightness bytes, [stride] bytes to a row; null when there is none. */
fun readQr(
    reader: MultiFormatReader,
    bytes: ByteArray,
    stride: Int,
    width: Int,
    height: Int,
): String? {
    val source = PlanarYUVLuminanceSource(bytes, stride, height, 0, 0, width, height, false)
    return try {
        reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
    } catch (_: NotFoundException) {
        null
    } finally {
        reader.reset()
    }
}

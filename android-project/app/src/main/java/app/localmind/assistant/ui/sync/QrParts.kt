package app.localmind.assistant.ui.sync

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import app.localmind.assistant.ui.theme.SlothPalette as P

/** (1.89) [text] as a QR code, black on white with a quiet margin, one pixel per module. */
internal fun qrBitmap(text: String): Bitmap {
    val matrix = QRCodeWriter().encode(
        text, BarcodeFormat.QR_CODE, 0, 0,
        mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 2)
    )
    val w = matrix.width
    val h = matrix.height
    val pixels = IntArray(w * h) { i -> if (matrix.get(i % w, i / w)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
}

/** The pairing QR code, drawn sharp at [size]. */
@Composable
internal fun QrImage(text: String, size: Dp, modifier: Modifier = Modifier) {
    val image = remember(text) { qrBitmap(text).asImageBitmap() }
    Image(
        image, contentDescription = "Pairing code as a QR code",
        filterQuality = FilterQuality.None,
        modifier = modifier.size(size).clip(SlothShapes.Field).background(Color.White).padding(8.dp)
    )
}

/**
 * (1.89) The camera, looking for a QR code: the first one read is handed to [onCode]. Asks for the
 * camera the first time; runs only while on screen. Frames are read in memory and dropped.
 */
@Composable
internal fun QrScanner(onCode: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var allowed by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var asked by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        asked = true
        allowed = ok
    }
    LaunchedEffect(Unit) { if (!allowed && !asked) runCatching { ask.launch(Manifest.permission.CAMERA) } }

    Box(modifier.clip(SlothShapes.Card).background(P.Card), contentAlignment = Alignment.Center) {
        if (!allowed) {
            Text(
                "To read the code, allow the camera, or type the code below.",
                style = SlothType.Body, color = P.Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(20.dp)
            )
            return@Box
        }
        val owner = LocalLifecycleOwner.current
        val found by rememberUpdatedState(onCode)
        val view = remember {
            PreviewView(context).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                scaleType = PreviewView.ScaleType.FILL_CENTER
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            }
        }
        DisposableEffect(owner) {
            val worker = Executors.newSingleThreadExecutor()
            val done = AtomicBoolean(false)
            val reader = QRCodeReader()
            val hints = mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE))
            val preview = Preview.Builder().build()
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            val main = ContextCompat.getMainExecutor(context)
            analysis.setAnalyzer(worker) { image ->
                val text = try {
                    if (done.get()) null else read(reader, hints, image)
                } finally {
                    image.close()
                }
                if (text != null && done.compareAndSet(false, true)) main.execute { found(text) }
            }
            val future = ProcessCameraProvider.getInstance(context)
            var provider: ProcessCameraProvider? = null
            var gone = false
            future.addListener({
                if (gone) return@addListener
                val p = runCatching { future.get() }.getOrNull() ?: return@addListener
                provider = p
                runCatching {
                    preview.setSurfaceProvider(view.surfaceProvider)
                    p.unbind(preview, analysis)
                    val back = runCatching { p.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false)
                    p.bindToLifecycle(owner, if (back) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis)
                }
            }, main)
            onDispose {
                gone = true
                analysis.clearAnalyzer()
                runCatching { provider?.unbind(preview, analysis) }
                worker.shutdown()
            }
        }
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize().semantics { contentDescription = "Camera, looking for the pairing code" })
        Box(Modifier.size(200.dp).border(3.dp, P.Accent, SlothShapes.Card))
    }
}

/** The QR code's text in one camera frame (its brightness plane), or null. */
private fun read(reader: QRCodeReader, hints: Map<DecodeHintType, Any>, image: ImageProxy): String? {
    val plane = image.planes.firstOrNull() ?: return null
    val buffer = plane.buffer.duplicate()
    val data = ByteArray(buffer.remaining()).also { buffer.get(it) }
    val width = image.width
    val height = image.height
    val stride = plane.rowStride
    if (stride < width || data.size < stride * (height - 1) + width) return null
    val source = PlanarYUVLuminanceSource(data, stride, height, 0, 0, width, height, false)
    return try {
        reader.decode(BinaryBitmap(HybridBinarizer(source)), hints).text
    } catch (e: Exception) {
        null
    } finally {
        reader.reset()
    }
}

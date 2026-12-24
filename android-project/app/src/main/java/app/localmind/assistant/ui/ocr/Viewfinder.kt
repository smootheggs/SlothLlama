package app.localmind.assistant.ui.ocr

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Size
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import java.util.concurrent.Executors
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (1.87) The camera inside SlothLlama, for reading text: a live view with corner guides, a shutter,
 * Pick a photo and the light. The picture is handed to [onShot] in memory with the turn it needs
 * to stand upright; nothing is written to storage. The camera runs only while this is on screen
 * and the screen is in front (it's bound to the screen's lifecycle), and the permission is asked
 * the first time it's shown. [onClose], when given, puts a close button where the light would go
 * on a camera without one.
 */
@Composable
internal fun Viewfinder(
    onShot: (Bitmap, Int) -> Unit,
    onPick: () -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null,
    onClose: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var allowed by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var asked by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        asked = true
        allowed = ok
    }
    LaunchedEffect(Unit) {
        if (!allowed && !asked) runCatching { ask.launch(Manifest.permission.CAMERA) }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth().clip(SlothShapes.Card).background(P.Card)) {
            if (allowed) {
                Live(onShot, onPick, note, onClose)
            } else {
                Refused(
                    asked = asked,
                    onAllow = { runCatching { ask.launch(Manifest.permission.CAMERA) } },
                    onPick = onPick,
                    onClose = onClose
                )
            }
        }
    }
}

@Composable
private fun Live(onShot: (Bitmap, Int) -> Unit, onPick: () -> Unit, note: String?, onClose: (() -> Unit)?) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            scaleType = PreviewView.ScaleType.FILL_CENTER
            // A TextureView, so the live view is clipped to the rounded card like everything else.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    // About 5 megapixels, 4:3: sharp enough for small print, and the reader works at 2400 px anyway.
    val capture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(ResolutionStrategy(Size(2560, 1920), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                    .build()
            )
            .build()
    }
    val preview = remember { Preview.Builder().build() }
    val worker = remember { Executors.newSingleThreadExecutor() }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var failed by remember { mutableStateOf(false) }
    var shooting by remember { mutableStateOf(false) }
    var light by remember { mutableStateOf(false) }

    DisposableEffect(owner) {
        val future = ProcessCameraProvider.getInstance(context)
        var gone = false
        var provider: ProcessCameraProvider? = null
        future.addListener({
            if (gone) return@addListener
            val p = runCatching { future.get() }.getOrNull()
            if (p == null) {
                failed = true
                return@addListener
            }
            provider = p
            val back = runCatching { p.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false)
            val selector = if (back) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
            runCatching {
                preview.setSurfaceProvider(view.surfaceProvider)
                // Only this screen's own use cases: another screen's camera is left alone.
                p.unbind(preview, capture)
                camera = p.bindToLifecycle(owner, selector, preview, capture)
            }.onFailure { failed = true }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            gone = true
            runCatching { provider?.unbind(preview, capture) }
            camera = null
            light = false
        }
    }
    DisposableEffect(Unit) { onDispose { worker.shutdown() } }

    val shoot: () -> Unit = shoot@{
        if (shooting || camera == null) return@shoot
        shooting = true
        val main = ContextCompat.getMainExecutor(context)
        runCatching {
            capture.takePicture(worker, object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val rotation = image.imageInfo.rotationDegrees
                    val bitmap = try {
                        runCatching { image.toBitmap() }.getOrNull()
                    } finally {
                        image.close()
                    }
                    main.execute {
                        shooting = false
                        if (bitmap != null) onShot(bitmap, rotation) else failed = true
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    main.execute { shooting = false }
                }
            })
        }.onFailure { shooting = false }
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { view },
                modifier = Modifier.fillMaxSize().semantics { contentDescription = "Camera view" }
            )
            Corners(Modifier.fillMaxSize().padding(24.dp))
            Text(
                if (failed) "The camera couldn't start. Pick a photo instead." else "Fit the words inside the corners",
                style = SlothType.Small, color = P.Text, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp)
                    .background(P.Canvas.copy(alpha = 0.6f), SlothShapes.Field).padding(horizontal = 10.dp, vertical = 4.dp)
            )
            if (shooting) CircularProgressIndicator(Modifier.align(Alignment.Center).size(32.dp), color = P.Accent, strokeWidth = 3.dp)
        }
        Row(
            Modifier.fillMaxWidth().background(P.Canvas).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SquareButton(Icons.Outlined.PhotoLibrary, "Pick a photo or screenshot", onClick = onPick)
            Spacer(Modifier.weight(1f))
            Shutter(enabled = camera != null && !shooting, onClick = shoot)
            Spacer(Modifier.weight(1f))
            val hasLight = camera?.cameraInfo?.hasFlashUnit() == true
            when {
                hasLight -> SquareButton(
                    if (light) Icons.Outlined.FlashlightOn else Icons.Outlined.FlashlightOff,
                    if (light) "Light off" else "Light on",
                    on = light
                ) {
                    light = !light
                    camera?.cameraControl?.enableTorch(light)
                }
                onClose != null -> SquareButton(Icons.Outlined.Close, "Close the camera", onClick = onClose)
                else -> Spacer(Modifier.size(52.dp))
            }
        }
        if (note != null) {
            Text(
                note, style = SlothType.Small, color = P.Faint, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().background(P.Canvas).padding(bottom = 8.dp)
            )
        }
    }
}

/** The four corners the words should sit inside. */
@Composable
private fun Corners(modifier: Modifier) {
    val accent = P.Accent
    Canvas(modifier) {
        val len = 28.dp.toPx()
        val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        val w = size.width
        val h = size.height
        listOf(
            Offset(0f, 0f) to Offset(1f, 1f), Offset(w, 0f) to Offset(-1f, 1f),
            Offset(0f, h) to Offset(1f, -1f), Offset(w, h) to Offset(-1f, -1f)
        ).forEach { (c, d) ->
            drawLine(accent, c, Offset(c.x + d.x * len, c.y), stroke.width, StrokeCap.Round)
            drawLine(accent, c, Offset(c.x, c.y + d.y * len), stroke.width, StrokeCap.Round)
        }
    }
}

@Composable
private fun Shutter(enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(72.dp).clip(CircleShape).border(4.dp, if (enabled) P.Text else P.Faint, CircleShape)
            .clickable(role = Role.Button, enabled = enabled, onClick = onClick)
            .semantics { role = Role.Button; contentDescription = "Take the picture" },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(if (enabled) P.Text else P.Faint))
    }
}

@Composable
private fun SquareButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(52.dp).clip(SlothShapes.Field)
            .background(if (on) P.AccentSoft else P.Card)
            .border(1.dp, if (on) P.Accent else P.BorderStrong, SlothShapes.Field)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { role = Role.Button; contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = if (on) P.Accent else P.Text, modifier = Modifier.size(22.dp))
    }
}

/** No camera permission: why, a way to allow it, and the picker, which needs none. */
@Composable
private fun Refused(asked: Boolean, onAllow: () -> Unit, onPick: () -> Unit, onClose: (() -> Unit)?) {
    Column(
        Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Outlined.PhotoCamera, contentDescription = null, tint = P.Accent, modifier = Modifier.size(28.dp))
        Text(
            if (asked) "SlothLlama can't use the camera. Allow it to take a picture, or pick a photo: that needs no permission."
            else "SlothLlama asks to use the camera so you can take a picture of text. The picture is read on this device and not saved.",
            style = SlothType.Body, color = P.Muted, textAlign = TextAlign.Center
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton("Allow the camera", primary = true, onClick = onAllow)
            PillButton("Pick a photo", onClick = onPick)
        }
        if (onClose != null) PillButton("Close", onClick = onClose)
    }
}

@Composable
internal fun PillButton(text: String, primary: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.clip(SlothShapes.Round)
            .then(if (primary) Modifier.background(P.Accent) else Modifier.border(1.dp, P.BorderStrong, SlothShapes.Round))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { role = Role.Button }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = SlothType.Body, color = if (primary) P.OnAccent else P.Text)
    }
}

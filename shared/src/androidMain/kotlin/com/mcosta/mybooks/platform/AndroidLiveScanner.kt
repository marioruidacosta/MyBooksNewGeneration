package com.mcosta.mybooks.platform

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors

/** How often, at most, the frame's text is read when it shows no barcode. */
private const val TEXT_EVERY_MS = 300L

/**
 * The scanner's live camera: CameraX preview and analysis, ML Kit's barcode scanner (EAN-13) and text recognition from
 * Play services, both on the frame's part of each picture only. Bound to the screen's lifecycle, so it stops in the
 * background and when the screen goes.
 */
class AndroidLiveScanner : LiveScanner {
    @Composable
    override fun Camera(modifier: Modifier, frame: ScanFrame, onRead: (CameraRead) -> Unit, onUnavailable: (String) -> Unit) {
        val context = LocalContext.current
        var granted by remember {
            mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
        }
        val unavailable by rememberUpdatedState(onUnavailable)
        val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            granted = ok
            if (!ok) unavailable("The camera wasn't allowed")
        }
        LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }
        if (!granted) {
            Box(modifier.background(Color.Black))
            return
        }
        val owner = LocalLifecycleOwner.current
        val read by rememberUpdatedState(onRead)
        val preview = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
        Box(modifier) {
            AndroidView(factory = { preview }, modifier = Modifier.fillMaxSize())
            FrameOverlay(frame, Modifier.fillMaxSize())
        }
        DisposableEffect(owner, frame) {
            val main = ContextCompat.getMainExecutor(context)
            val work = Executors.newSingleThreadExecutor()
            val barcodes = BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_EAN_13).build())
            val texts = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            var lastText = 0L
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setResolutionSelector(
                    ResolutionSelector.Builder().setResolutionStrategy(
                        ResolutionStrategy(android.util.Size(1920, 1080), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                    ).build(),
                )
                .build()
            analysis.setAnalyzer(work) { image ->
                try {
                    val crop = frameCrop(image, frame, preview.width, preview.height) ?: return@setAnalyzer
                    val input = InputImage.fromBitmap(crop, 0)
                    val codes = Tasks.await(barcodes.process(input)).mapNotNull { it.rawValue }
                    if (codes.isNotEmpty()) {
                        codes.forEach { code -> main.execute { read(CameraRead.Barcode(code)) } }
                    } else if (System.currentTimeMillis() - lastText >= TEXT_EVERY_MS) {
                        lastText = System.currentTimeMillis()
                        val text = Tasks.await(texts.process(input)).text
                        if (text.isNotBlank()) main.execute { read(CameraRead.Text(text)) }
                    }
                } catch (_: Exception) {
                    // A picture that couldn't be read: the next one is tried.
                } finally {
                    image.close()
                }
            }
            val camera = Preview.Builder().build().also { it.setSurfaceProvider(preview.surfaceProvider) }
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                try {
                    val provider = future.get()
                    provider.unbindAll()
                    provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, camera, analysis)
                } catch (e: Exception) {
                    unavailable(e.message ?: "The camera couldn't be opened")
                }
            }, main)
            onDispose {
                runCatching { future.get().unbindAll() }
                work.shutdown()
                barcodes.close()
                texts.close()
            }
        }
    }
}

/**
 * The frame's part of [image], upright: the preview fills [viewWidth]×[viewHeight] (FILL_CENTER), the frame is centred
 * in it at [ScanFrame.widthFraction] of its width. Null before the view is laid out.
 */
private fun frameCrop(image: ImageProxy, frame: ScanFrame, viewWidth: Int, viewHeight: Int): Bitmap? {
    if (viewWidth <= 0 || viewHeight <= 0) return null
    val raw = image.toBitmap()
    val upright = if (image.imageInfo.rotationDegrees == 0) raw else
        Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(image.imageInfo.rotationDegrees.toFloat()) }, true)
    val viewAspect = viewWidth.toFloat() / viewHeight
    val picAspect = upright.width.toFloat() / upright.height
    var sx = 0f
    var sy = 0f
    var sw = upright.width.toFloat()
    var sh = upright.height.toFloat()
    if (picAspect > viewAspect) { sw = sh * viewAspect; sx = (upright.width - sw) / 2 } else { sh = sw / viewAspect; sy = (upright.height - sh) / 2 }
    val cw = sw * frame.widthFraction
    val ch = (cw / frame.aspect).coerceAtMost(sh)
    val cx = sx + (sw - cw) / 2
    val cy = sy + (sh - ch) / 2
    return Bitmap.createBitmap(upright, cx.toInt(), cy.toInt(), cw.toInt().coerceAtLeast(1), ch.toInt().coerceAtLeast(1))
}

/** The frame drawn over the preview: the rest of the picture dimmed, a yellow outline where to aim. */
@Composable
private fun FrameOverlay(frame: ScanFrame, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width * frame.widthFraction
        val h = (w / frame.aspect).coerceAtMost(size.height * 0.9f)
        val topLeft = Offset((size.width - w) / 2, (size.height - h) / 2)
        val corner = CornerRadius(8.dp.toPx())
        val hole = Path().apply { addRoundRect(RoundRect(topLeft.x, topLeft.y, topLeft.x + w, topLeft.y + h, corner)) }
        clipPath(hole, ClipOp.Difference) { drawRect(Color.Black.copy(alpha = 0.45f)) }
        drawRoundRect(Color(0xFFFFD34D), topLeft, Size(w, h), corner, style = Stroke(3.dp.toPx()))
    }
}

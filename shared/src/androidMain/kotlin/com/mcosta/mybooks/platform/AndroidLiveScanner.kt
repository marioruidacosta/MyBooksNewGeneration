package com.mcosta.mybooks.platform

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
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
import androidx.compose.ui.draw.clipToBounds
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
import com.mcosta.mybooks.data.covers.CoverLine
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** How often, at most, the frame's text is read when it shows no barcode. */
private const val TEXT_EVERY_MS = 300L

/**
 * The scanner's live camera: CameraX preview and analysis, ML Kit's barcode scanner (EAN-13) and text recognition from
 * Play services, both on the frame's part of each picture only. Bound to the screen's lifecycle, so it stops in the
 * background and when the screen goes.
 */
class AndroidLiveScanner : LiveScanner {
    @Composable
    override fun Camera(
        modifier: Modifier,
        frame: ScanFrame,
        onRead: (CameraRead) -> Unit,
        onUnavailable: (String) -> Unit,
        onReady: (CameraHandle?) -> Unit,
    ) {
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
        val ready by rememberUpdatedState(onReady)
        val preview = remember {
            PreviewView(context).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                // The picture is taller than its box. The default mode draws it outside the layout, where nothing can crop
                // it, over the tabs and the list; this one is drawn with the screen, so the box below crops it.
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            }
        }
        Box(modifier.clipToBounds()) {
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
            // A cover is one photo at a time; barcodes and printed ISBNs are read from every picture.
            val still = if (frame == ScanFrame.Cover) ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() else null
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                try {
                    val provider = future.get()
                    provider.unbindAll()
                    if (still != null) {
                        provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, camera, still)
                        ready(CameraHandle { shoot(still, work, frame, preview.width, preview.height, texts) })
                    } else {
                        provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, camera, analysis)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    unavailable("The camera couldn't be opened")
                }
            }, main)
            onDispose {
                ready(null)
                runCatching { future.get().unbindAll() }
                work.shutdown()
                barcodes.close()
                texts.close()
            }
        }
    }
}

/** One photo from [still], cropped to [frame] as the preview shows it, as a JPEG, with its lines and their heights. */
private suspend fun shoot(
    still: ImageCapture,
    work: java.util.concurrent.Executor,
    frame: ScanFrame,
    viewWidth: Int,
    viewHeight: Int,
    texts: com.google.mlkit.vision.text.TextRecognizer,
): FrameShot? {
    val crop = suspendCancellableCoroutine<Bitmap?> { done ->
        still.takePicture(work, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val bitmap = try { frameCrop(image, frame, viewWidth, viewHeight) } catch (_: Exception) { null } finally { image.close() }
                done.resume(bitmap)
            }

            override fun onError(exception: ImageCaptureException) = done.resume(null)
        })
    } ?: return null
    // ML Kit's Tasks.await must not run on the main thread.
    return withContext(Dispatchers.Default) { readShot(crop, texts) }
}

private fun readShot(crop: Bitmap, texts: com.google.mlkit.vision.text.TextRecognizer): FrameShot {
    val lines = try {
        Tasks.await(texts.process(InputImage.fromBitmap(crop, 0))).textBlocks
            .flatMap { it.lines }
            .sortedBy { it.boundingBox?.top ?: 0 }
            .map { CoverLine(it.text, it.boundingBox?.height() ?: 0) }
    } catch (_: Exception) {
        emptyList()
    }
    val jpeg = ByteArrayOutputStream().also { crop.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    return FrameShot(jpeg, lines)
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
    // As the overlay draws it: at most 90% of the height, keeping its shape.
    var cw = sw * frame.widthFraction
    var ch = cw / frame.aspect
    if (ch > sh * 0.9f) { ch = sh * 0.9f; cw = ch * frame.aspect }
    val cx = sx + (sw - cw) / 2
    val cy = sy + (sh - ch) / 2
    return Bitmap.createBitmap(upright, cx.toInt(), cy.toInt(), cw.toInt().coerceAtLeast(1), ch.toInt().coerceAtLeast(1))
}

/** The frame drawn over the preview: the rest of the picture dimmed, a yellow outline where to aim. */
@Composable
private fun FrameOverlay(frame: ScanFrame, modifier: Modifier) {
    Canvas(modifier) {
        var w = size.width * frame.widthFraction
        var h = w / frame.aspect
        if (h > size.height * 0.9f) { h = size.height * 0.9f; w = h * frame.aspect }
        val topLeft = Offset((size.width - w) / 2, (size.height - h) / 2)
        val corner = CornerRadius(8.dp.toPx())
        val hole = Path().apply { addRoundRect(RoundRect(topLeft.x, topLeft.y, topLeft.x + w, topLeft.y + h, corner)) }
        clipPath(hole, ClipOp.Difference) { drawRect(Color.Black.copy(alpha = 0.45f)) }
        drawRoundRect(Color(0xFFFFD34D), topLeft, Size(w, h), corner, style = Stroke(3.dp.toPx()))
    }
}

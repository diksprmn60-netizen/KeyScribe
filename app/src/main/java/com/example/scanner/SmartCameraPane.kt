package com.example.scanner

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.HapticFeedbackConstants
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.delay
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "SmartCameraPane"
private const val AUTO_CAPTURE_HOLD_MS = 950L
private const val AUTO_FOCUS_INTERVAL_MS = 1800L

@OptIn(ExperimentalGetImage::class)
@Composable
fun SmartCameraPane(
    activeMode: ScanMode,
    onModeChange: (ScanMode) -> Unit,
    pageCount: Int,
    lastPageThumbPath: String?,
    onCapturedRawFile: (File, ScanQuad?) -> Unit,
    onBarcodeInsert: (DetectedBarcode) -> Unit,
    onOpenReview: () -> Unit,
    onImportGallery: () -> Unit,
    onFallbackMlKitScanner: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = LocalView.current

    var autoCaptureEnabled by remember { mutableStateOf(true) }
    var torchEnabled by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    var metrics by remember { mutableStateOf(FrameQualityMetrics()) }
    var detectedBarcode by remember { mutableStateOf<DetectedBarcode?>(null) }
    var isCapturing by remember { mutableStateOf(false) }
    var readySinceMs by remember { mutableLongStateOf(0L) }
    var lastAutoFocusMs by remember { mutableLongStateOf(0L) }
    var focusReticle by remember { mutableStateOf<Offset?>(null) }
    var captureError by remember { mutableStateOf<String?>(null) }

    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val edgeAnalyzer = remember { DocumentEdgeAndFocusAnalyzer() }
    val barcodeBusy = remember { AtomicBoolean(false) }
    val captureInFlight = remember { AtomicBoolean(false) }

    DisposableEffect(Unit) {
        onDispose {
            analyzerExecutor.shutdownNow()
        }
    }

    // Hide reticle shortly after tap-to-focus
    LaunchedEffect(focusReticle) {
        if (focusReticle != null) {
            delay(1100L)
            focusReticle = null
        }
    }

    // Toggle torch whenever button changes
    LaunchedEffect(torchEnabled, camera) {
        camera?.cameraControl?.enableTorch(torchEnabled)
    }

    fun triggerCapture() {
        val cap = imageCapture ?: return
        if (!captureInFlight.compareAndSet(false, true)) return
        isCapturing = true
        captureError = null
        val haptic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        view.performHapticFeedback(haptic)

        val outFile = File(context.cacheDir, "scan_raw_${System.currentTimeMillis()}.jpg")
        val opts = ImageCapture.OutputFileOptions.Builder(outFile).build()
        cap.takePicture(
            opts,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    val savedQuad = metrics.detectedQuad
                    readySinceMs = 0L
                    edgeAnalyzer.reset()
                    isCapturing = false
                    captureInFlight.set(false)
                    onCapturedRawFile(outFile, savedQuad)
                }

                override fun onError(exception: ImageCaptureException) {
                    Log.e(TAG, "Capture failed", exception)
                    captureError = exception.localizedMessage ?: "Capture failed"
                    isCapturing = false
                    captureInFlight.set(false)
                }
            },
        )
    }

    fun triggerFocusAtNormalized(nx: Float, ny: Float) {
        val cam = camera ?: return
        val pv = previewViewRef ?: return
        val factory = pv.meteringPointFactory
        val point = factory.createPoint(nx * pv.width, ny * pv.height)
        val action = FocusMeteringAction.Builder(
            point,
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE,
        )
            .setAutoCancelDuration(3, TimeUnit.SECONDS)
            .build()
        runCatching { cam.cameraControl.startFocusAndMetering(action) }
    }

    // Periodic smart autofocus aimed at detected document center when focus isn't yet optimal
    LaunchedEffect(metrics.isFocusOptimized, metrics.detectedQuad, activeMode) {
        if (activeMode == ScanMode.BARCODE) return@LaunchedEffect
        val now = System.currentTimeMillis()
        if (!metrics.isFocusOptimized && now - lastAutoFocusMs > AUTO_FOCUS_INTERVAL_MS) {
            val c = metrics.detectedQuad?.center() ?: android.graphics.PointF(0.5f, 0.5f)
            triggerFocusAtNormalized(c.x, c.y)
            lastAutoFocusMs = now
        }
    }

    // Smooth auto-capture countdown loop when edges are stable & focus is optimized
    var holdFraction by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(metrics.isReadyForAutoCapture, autoCaptureEnabled, activeMode, isCapturing) {
        if (activeMode == ScanMode.BARCODE || !autoCaptureEnabled || !metrics.isReadyForAutoCapture || isCapturing) {
            readySinceMs = 0L
            holdFraction = 0f
            return@LaunchedEffect
        }
        val startMs = System.currentTimeMillis()
        readySinceMs = startMs
        while (true) {
            val elapsed = System.currentTimeMillis() - startMs
            holdFraction = (elapsed.toFloat() / AUTO_CAPTURE_HOLD_MS).coerceIn(0f, 1f)
            if (elapsed >= AUTO_CAPTURE_HOLD_MS) {
                holdFraction = 1f
                triggerCapture()
                break
            }
            delay(40L)
        }
    }

    // Bind CameraX whenever activeMode toggles between Barcode vs Document modes
    LaunchedEffect(activeMode, previewViewRef) {
        val pv = previewViewRef ?: return@LaunchedEffect
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            val provider = runCatching { providerFuture.get() }.getOrNull() ?: return@addListener
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = pv.surfaceProvider
            }
            val capture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .build()
            imageCapture = capture

            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()

            analysis.setAnalyzer(analyzerExecutor) { imageProxy ->
                if (activeMode == ScanMode.BARCODE) {
                    val mediaImage = imageProxy.image
                    if (mediaImage != null && barcodeBusy.compareAndSet(false, true)) {
                        val inputImg = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                        BarcodeScannerHelper.scanFrameCallback(
                            image = inputImg,
                            onResult = { list ->
                                val first = list.firstOrNull()
                                if (first != null && detectedBarcode?.rawValue != first.rawValue) {
                                    detectedBarcode = first
                                    val haptic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                        HapticFeedbackConstants.CONFIRM
                                    } else {
                                        HapticFeedbackConstants.LONG_PRESS
                                    }
                                    view.performHapticFeedback(haptic)
                                }
                            },
                            onComplete = {
                                barcodeBusy.set(false)
                                imageProxy.close()
                            },
                        )
                    } else {
                        imageProxy.close()
                    }
                } else {
                    val result = runCatching { edgeAnalyzer.analyze(imageProxy) }
                        .getOrDefault(FrameQualityMetrics())
                    ContextCompat.getMainExecutor(context).execute {
                        metrics = result
                    }
                    imageProxy.close()
                }
            }

            try {
                provider.unbindAll()
                val cam = provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    capture,
                    analysis,
                )
                camera = cam
                cam.cameraControl.enableTorch(torchEnabled)
            } catch (e: Exception) {
                Log.e(TAG, "CameraX bind failed", e)
                captureError = "Unable to start camera: ${e.localizedMessage}"
            }
        }, ContextCompat.getMainExecutor(context))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // Live CameraX Preview
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    previewViewRef = this
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        focusReticle = offset
                        val pv = previewViewRef ?: return@detectTapGestures
                        if (pv.width > 0 && pv.height > 0) {
                            triggerFocusAtNormalized(offset.x / pv.width, offset.y / pv.height)
                        }
                    }
                },
        )

        // Document Edge Quad + Focus Reticle + Barcode Window Overlay
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (activeMode == ScanMode.BARCODE) {
                val boxSize = size.minDimension * 0.66f
                val left = (size.width - boxSize) / 2f
                val top = (size.height - boxSize) / 2f
                val color = if (detectedBarcode != null) Color(0xFF34D399) else Color(0xFF38BDF8)
                drawRoundRect(
                    color = color,
                    topLeft = Offset(left, top),
                    size = Size(boxSize, boxSize),
                    cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
                    style = Stroke(width = 3.dp.toPx()),
                )
            } else {
                val quad = metrics.detectedQuad
                if (quad != null) {
                    val tl = Offset(quad.topLeft.x * size.width, quad.topLeft.y * size.height)
                    val tr = Offset(quad.topRight.x * size.width, quad.topRight.y * size.height)
                    val br = Offset(quad.bottomRight.x * size.width, quad.bottomRight.y * size.height)
                    val bl = Offset(quad.bottomLeft.x * size.width, quad.bottomLeft.y * size.height)

                    val strokeColor = when {
                        metrics.isReadyForAutoCapture -> Color(0xFF34D399)
                        metrics.isFocusOptimized -> Color(0xFF38BDF8)
                        else -> Color(0xFFFBBF24)
                    }
                    val path = Path().apply {
                        moveTo(tl.x, tl.y)
                        lineTo(tr.x, tr.y)
                        lineTo(br.x, br.y)
                        lineTo(bl.x, bl.y)
                        close()
                    }
                    drawPath(path, color = strokeColor.copy(alpha = 0.16f))
                    drawPath(
                        path,
                        color = strokeColor,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                    listOf(tl, tr, br, bl).forEach { pt ->
                        drawCircle(color = Color.White, radius = 8.dp.toPx(), center = pt)
                        drawCircle(color = strokeColor, radius = 5.dp.toPx(), center = pt)
                    }
                }
            }

            focusReticle?.let { center ->
                drawCircle(
                    color = Color(0xFF38BDF8),
                    radius = 28.dp.toPx(),
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }

        // Top Bar: Back, Status Pill (Focus & Edges), Torch, Auto Toggle
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(Color(0x99050B16))
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onClose, modifier = Modifier.testTag("scanner_close_btn")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close scanner", tint = Color.White)
                }

                // Live Quality Indicator Pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            when {
                                activeMode == ScanMode.BARCODE && detectedBarcode != null -> Color(0xDD065F46)
                                metrics.isReadyForAutoCapture -> Color(0xDD065F46)
                                else -> Color(0xBB0F172A)
                            }
                        )
                        .border(
                            1.dp,
                            if (metrics.isReadyForAutoCapture || detectedBarcode != null) Color(0xFF34D399) else Color(0x6638BDF8),
                            RoundedCornerShape(20.dp),
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (activeMode == ScanMode.BARCODE) Icons.Filled.QrCodeScanner else Icons.Filled.CenterFocusStrong,
                        contentDescription = null,
                        tint = if (metrics.isReadyForAutoCapture || detectedBarcode != null) Color(0xFF34D399) else Color(0xFF38BDF8),
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = if (activeMode == ScanMode.BARCODE) {
                            if (detectedBarcode != null) "${detectedBarcode!!.formatLabel} detected" else "Point at QR or Barcode"
                        } else {
                            metrics.statusHint
                        },
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row {
                    IconButton(onClick = { torchEnabled = !torchEnabled }) {
                        Icon(
                            imageVector = if (torchEnabled) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                            contentDescription = "Toggle flash",
                            tint = if (torchEnabled) Color(0xFFFBBF24) else Color.White,
                        )
                    }
                    if (activeMode != ScanMode.BARCODE) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { autoCaptureEnabled = !autoCaptureEnabled }
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (autoCaptureEnabled) "AUTO" else "MAN",
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (autoCaptureEnabled) Color(0xFF34D399) else Color.LightGray,
                            )
                        }
                    }
                }
            }

            // Sharpness / Focus progress bar for document modes
            if (activeMode != ScanMode.BARCODE) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Focus", fontFamily = MonoFontFamily, fontSize = 9.sp, color = Color(0xFFCBD5E1))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color(0x44FFFFFF)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(metrics.sharpnessScore.coerceIn(0.05f, 1f))
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    if (metrics.isFocusOptimized) Color(0xFF34D399) else Color(0xFFFBBF24)
                                ),
                        )
                    }
                    Text(
                        "${(metrics.sharpnessScore * 100).toInt()}%",
                        fontFamily = MonoFontFamily,
                        fontSize = 9.sp,
                        color = if (metrics.isFocusOptimized) Color(0xFF34D399) else Color.White,
                    )
                }
            }

            captureError?.let { err ->
                Text(
                    text = err,
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    color = Color(0xFFFCA5A5),
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }

        // Barcode / QR Result Card
        AnimatedVisibility(
            visible = activeMode == ScanMode.BARCODE && detectedBarcode != null,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 170.dp, start = 16.dp, end = 16.dp),
        ) {
            detectedBarcode?.let { code ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xEE0F172A))
                        .border(1.25.dp, Color(0xFF34D399), RoundedCornerShape(20.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${code.formatLabel} · ${code.typeLabel}",
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            color = Color(0xFF34D399),
                        )
                        IconButton(onClick = { detectedBarcode = null }) {
                            Icon(Icons.Filled.Close, contentDescription = "Dismiss barcode", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                    Text(
                        text = code.displayValue,
                        fontFamily = DisplayFontFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cb.setPrimaryClip(ClipData.newPlainText("Scanned Code", code.rawValue))
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color.White)
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Copy", color = Color.White, fontSize = 12.sp)
                        }
                        if (code.rawValue.startsWith("http://") || code.rawValue.startsWith("https://")) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(code.rawValue)))
                                    }
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color.White)
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Open", color = Color.White, fontSize = 12.sp)
                            }
                        }
                        Button(
                            onClick = { onBarcodeInsert(code) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                        ) {
                            Text("Use Text", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Bottom Controls: Mode Strip + Shutter + Gallery + Page Stack Thumbnail
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(Color(0xCC050B16))
                .padding(top = 8.dp, bottom = 22.dp, start = 12.dp, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Mode Selector Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ScanMode.entries.forEach { mode ->
                    val selected = activeMode == mode
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) Color(0xFF38BDF8) else Color(0x33FFFFFF))
                            .clickable {
                                detectedBarcode = null
                                readySinceMs = 0L
                                onModeChange(mode)
                            }
                            .padding(horizontal = 14.dp)
                            .testTag("scanner_mode_${mode.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = mode.shortLabel,
                            fontFamily = DisplayFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) Color(0xFF04131D) else Color.White,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x2238BDF8))
                        .border(1.dp, Color(0x6638BDF8), RoundedCornerShape(14.dp))
                        .clickable(onClick = onFallbackMlKitScanner)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(14.dp))
                        Text("ML Kit", fontFamily = MonoFontFamily, fontSize = 10.sp, color = Color(0xFF38BDF8))
                    }
                }
            }

            // Shutter Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                IconButton(
                    onClick = onImportGallery,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color(0x33FFFFFF))
                        .testTag("scanner_gallery_btn"),
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = "Import from photos", tint = Color.White)
                }

                // Shutter Button with Auto-Capture Progress Ring
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .clickable(enabled = !isCapturing && activeMode != ScanMode.BARCODE) {
                            triggerCapture()
                        }
                        .testTag("scanner_shutter_btn"),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            color = Color(0x55FFFFFF),
                            style = Stroke(width = 5.dp.toPx()),
                        )
                        val sweep = holdFraction * 360f
                        if (sweep > 0f) {
                            drawArc(
                                color = Color(0xFF34D399),
                                startAngle = -90f,
                                sweepAngle = sweep,
                                useCenter = false,
                                style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    activeMode == ScanMode.BARCODE -> Color(0xFF38BDF8).copy(alpha = 0.5f)
                                    metrics.isReadyForAutoCapture -> Color(0xFF34D399)
                                    else -> Color.White
                                }
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (activeMode == ScanMode.BARCODE) {
                            Icon(Icons.Filled.QrCodeScanner, contentDescription = "Scanning", tint = Color.Black)
                        } else {
                            Icon(Icons.Filled.DocumentScanner, contentDescription = "Capture page", tint = Color.Black)
                        }
                    }
                }

                // Multi-page thumbnail stack button to jump to Review
                if (pageCount > 0 && lastPageThumbPath != null) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(2.dp, Color(0xFF34D399), RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenReview)
                            .testTag("scanner_open_review_btn"),
                    ) {
                        AsyncImage(
                            model = File(lastPageThumbPath),
                            contentDescription = "Review $pageCount scanned page(s)",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(3.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF34D399))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = "$pageCount",
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.Black,
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.size(56.dp))
                }
            }
        }
    }
}

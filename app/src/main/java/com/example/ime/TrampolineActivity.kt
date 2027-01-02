package com.example.ime

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.ai.DocumentOcrHelper
import com.example.ai.OcrScriptPack
import com.example.data.ClipboardItemType
import com.example.data.ClipboardVaultRepository
import com.example.data.ImeBridgeEvent
import com.example.data.ImeEventBus
import com.example.data.KeyScribeDatabase
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import kotlinx.coroutines.launch

private const val TAG = "TrampolineActivity"

/**
 * Transparent helper Activity used by KeyScribeImeService, overlays, and tiles
 * to safely launch ML Kit Document Scanner, zero-permission Photo Picker, SAF file
 * picker, MediaProjection consent, overlay permission settings, or mic prompts.
 */
class TrampolineActivity : ComponentActivity() {

    private lateinit var clipboardVault: ClipboardVaultRepository

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        ImeEventBus.emit(ImeBridgeEvent.AudioPermissionResult(granted))
        finish()
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        launchScreenCaptureConsent()
    }

    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == RESULT_OK && data != null) {
            ScreenCaptureService.start(this, result.resultCode, data)
        } else {
            ImeEventBus.emit(ImeBridgeEvent.BridgeError("Screen capture cancelled."))
        }
        finish()
    }

    private val scannerLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
            val pageUris = scanResult?.pages?.map { it.imageUri }.orEmpty()
            processUrisAndFinish(pageUris, source = "ML Kit Document Scanner")
        } else {
            ImeEventBus.emit(ImeBridgeEvent.ScanProcessingState(false))
            finish()
        }
    }

    private val photoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            if (intent?.action == ACTION_PICK_CLIPBOARD_IMAGE) {
                importClipboardUriAndFinish(uri, ClipboardItemType.IMAGE)
            } else {
                processUrisAndFinish(listOf(uri), source = "Photo Picker OCR")
            }
        } else {
            ImeEventBus.emit(ImeBridgeEvent.ScanProcessingState(false))
            finish()
        }
    }

    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            importClipboardUriAndFinish(uri, ClipboardItemType.FILE)
        } else {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        clipboardVault = ClipboardVaultRepository(
            this,
            KeyScribeDatabase.getInstance(this).clipboardDao(),
        )
        when (intent?.action) {
            ACTION_REQUEST_AUDIO -> handleAudioPermission()
            ACTION_SCAN_DOCUMENT -> launchDocumentScanner()
            ACTION_CAPTURE_SCREEN -> handleScreenCapture()
            ACTION_REQUEST_OVERLAY -> {
                val overlayIntent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName"),
                )
                runCatching { startActivity(overlayIntent) }
                finish()
            }
            ACTION_PICK_PHOTO, ACTION_PICK_CLIPBOARD_IMAGE -> photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
            ACTION_PICK_CLIPBOARD_FILE -> filePickerLauncher.launch(arrayOf("*/*"))
            else -> finish()
        }
    }

    private fun handleScreenCapture() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasNotif = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasNotif) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        launchScreenCaptureConsent()
    }

    private fun launchScreenCaptureConsent() {
        try {
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            screenCaptureLauncher.launch(mgr.createScreenCaptureIntent())
        } catch (e: Exception) {
            Log.e(TAG, "Failed launching screen capture consent", e)
            ImeEventBus.emit(ImeBridgeEvent.BridgeError("Screen capture unavailable on this device."))
            finish()
        }
    }

    private fun handleAudioPermission() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            ImeEventBus.emit(ImeBridgeEvent.AudioPermissionResult(true))
            finish()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun launchDocumentScanner() {
        val pageLimit = intent?.getIntExtra(EXTRA_PAGE_LIMIT, DEFAULT_PAGE_LIMIT) ?: DEFAULT_PAGE_LIMIT
        val options = buildDocumentScannerOptions(pageLimit = pageLimit)

        ImeEventBus.emit(
            ImeBridgeEvent.ScanProcessingState(
                isProcessing = true,
                message = "Opening ML Kit Document Scanner…",
            )
        )

        GmsDocumentScanning.getClient(options)
            .getStartScanIntent(this)
            .addOnSuccessListener { intentSender ->
                runCatching {
                    scannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                }.onFailure { err ->
                    Log.e(TAG, "Failed launching ML Kit Document Scanner intent sender", err)
                    ImeEventBus.emit(ImeBridgeEvent.ScanProcessingState(false))
                    ImeEventBus.emit(
                        ImeBridgeEvent.BridgeError("Could not launch Document Scanner. Opening Photo Picker.")
                    )
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "ML Kit Document Scanner unavailable; falling back to Photo Picker", e)
                ImeEventBus.emit(ImeBridgeEvent.ScanProcessingState(false))
                ImeEventBus.emit(
                    ImeBridgeEvent.BridgeError(
                        "Document Scanner needs Google Play Services. Opening Photo Picker instead."
                    )
                )
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
    }

    private fun importClipboardUriAndFinish(uri: Uri, type: ClipboardItemType) {
        lifecycleScope.launch {
            val result = clipboardVault.importUri(uri, forcedType = type)
            result.onSuccess { item ->
                ImeEventBus.emit(ImeBridgeEvent.ClipboardItemImported(item))
            }.onFailure { err ->
                ImeEventBus.emit(
                    ImeBridgeEvent.BridgeError(err.localizedMessage ?: "Failed to save clipboard item.")
                )
            }
            finish()
        }
    }

    private fun processUrisAndFinish(uris: List<Uri>, source: String) {
        if (uris.isEmpty()) {
            ImeEventBus.emit(ImeBridgeEvent.ScanProcessingState(false))
            finish()
            return
        }
        val scriptPack = OcrScriptPack.fromName(intent?.getStringExtra(EXTRA_OCR_SCRIPT))
        ImeEventBus.emit(
            ImeBridgeEvent.ScanProcessingState(
                isProcessing = true,
                message = "Extracting text from ${uris.size} page(s)…",
            )
        )
        lifecycleScope.launch {
            try {
                val ocr = DocumentOcrHelper.recognizeFromUris(
                    context = this@TrampolineActivity,
                    uris = uris,
                    scriptPack = scriptPack,
                )
                if (ocr.fullText.isBlank()) {
                    ImeEventBus.emit(ImeBridgeEvent.ScanProcessingState(false))
                    ImeEventBus.emit(
                        ImeBridgeEvent.BridgeError("No readable text detected in the scanned document.")
                    )
                } else {
                    ImeEventBus.emit(
                        ImeBridgeEvent.ScannedTextReady(
                            fullText = ocr.fullText,
                            blocks = ocr.blocks,
                            pageCount = uris.size,
                            source = source,
                        )
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "OCR processing failed", e)
                ImeEventBus.emit(ImeBridgeEvent.ScanProcessingState(false))
                ImeEventBus.emit(
                    ImeBridgeEvent.BridgeError(e.localizedMessage ?: "Failed to read text from image.")
                )
            } finally {
                finish()
            }
        }
    }

    companion object {
        const val ACTION_REQUEST_AUDIO = "com.example.action.REQUEST_AUDIO"
        const val ACTION_SCAN_DOCUMENT = "com.example.action.SCAN_DOCUMENT"
        const val ACTION_CAPTURE_SCREEN = "com.example.action.CAPTURE_SCREEN"
        const val ACTION_REQUEST_OVERLAY = "com.example.action.REQUEST_OVERLAY"
        const val ACTION_PICK_PHOTO = "com.example.action.PICK_PHOTO"
        const val ACTION_PICK_CLIPBOARD_IMAGE = "com.example.action.PICK_CLIPBOARD_IMAGE"
        const val ACTION_PICK_CLIPBOARD_FILE = "com.example.action.PICK_CLIPBOARD_FILE"

        const val EXTRA_OCR_SCRIPT = "extra_ocr_script"
        const val EXTRA_PAGE_LIMIT = "extra_page_limit"
        const val DEFAULT_PAGE_LIMIT = 5
        const val MIN_PAGE_LIMIT = 1
        const val MAX_PAGE_LIMIT = 20

        fun buildDocumentScannerOptions(
            pageLimit: Int = DEFAULT_PAGE_LIMIT,
            allowGalleryImport: Boolean = true,
        ): GmsDocumentScannerOptions {
            val safeLimit = pageLimit.coerceIn(MIN_PAGE_LIMIT, MAX_PAGE_LIMIT)
            return GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(allowGalleryImport)
                .setPageLimit(safeLimit)
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .build()
        }

        fun start(context: Context, action: String) {
            val intent = Intent(context, TrampolineActivity::class.java).apply {
                this.action = action
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            context.startActivity(intent)
        }

        fun startDocumentScanner(
            context: Context,
            scriptPackName: String = OcrScriptPack.LATIN.name,
            pageLimit: Int = DEFAULT_PAGE_LIMIT,
        ) {
            val intent = Intent(context, TrampolineActivity::class.java).apply {
                action = ACTION_SCAN_DOCUMENT
                putExtra(EXTRA_OCR_SCRIPT, scriptPackName)
                putExtra(EXTRA_PAGE_LIMIT, pageLimit.coerceIn(MIN_PAGE_LIMIT, MAX_PAGE_LIMIT))
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            context.startActivity(intent)
        }
    }
}

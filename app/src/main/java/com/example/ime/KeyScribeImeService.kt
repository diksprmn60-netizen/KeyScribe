package com.example.ime

import android.Manifest
import android.content.ClipDescription
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Size
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InlineSuggestion
import android.view.inputmethod.InlineSuggestionsRequest
import android.view.inputmethod.InlineSuggestionsResponse
import android.widget.inline.InlinePresentationSpec
import androidx.annotation.RequiresApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import com.example.MainActivity
import com.example.data.ClipboardItemEntity
import com.example.data.ClipboardItemType
import com.example.data.ClipboardVaultRepository
import com.example.data.HistoryRepository
import com.example.data.ImeBridgeEvent
import com.example.data.ImeEventBus
import com.example.data.KeyScribeDatabase
import com.example.data.KeyboardSettings
import com.example.data.KeyboardThemeMode
import com.example.data.SettingsRepository
import com.example.expression.ExpressionItem
import com.example.expression.ExpressionPackRepository
import com.example.scanner.ScanMode
import com.example.scanner.SmartScannerActivity
import com.example.text.TextPredictionEngine
import com.example.text.TextShortcutsRepository
import com.example.ui.theme.KeyScribeTheme
import androidx.core.content.FileProvider
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class KeyScribeImeService : InputMethodService() {

    private val imeLifecycleOwner = ImeLifecycleOwner()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var historyRepository: HistoryRepository
    private lateinit var clipboardVault: ClipboardVaultRepository
    private lateinit var expressionRepository: ExpressionPackRepository
    private lateinit var shortcutsRepository: TextShortcutsRepository
    private lateinit var predictionEngine: TextPredictionEngine
    private lateinit var peripheralMonitor: PeripheralMonitor

    private var latestSettings by mutableStateOf(KeyboardSettings())
    private var sessionInfo by mutableStateOf(InputSessionInfo(hasEditableFocus = false))
    private var clipboardManager: ClipboardManager? = null
    private val autoSaveClipListener = ClipboardManager.OnPrimaryClipChangedListener {
        if (!latestSettings.clipboardHistoryEnabled ||
            latestSettings.incognitoMode ||
            sessionInfo.isPasswordField ||
            sessionInfo.isIncognitoField
        ) {
            return@OnPrimaryClipChangedListener
        }
        val result = clipboardVault.captureFromSystemClipboardDetailed()
        if (result is com.example.data.ClipboardReadResult.Text) {
            serviceScope.launch {
                clipboardVault.saveTextAuto(
                    rawText = result.value,
                    historyEnabled = latestSettings.clipboardHistoryEnabled && !latestSettings.incognitoMode,
                    isSensitive = false,
                )
            }
        }
    }
    private var initialModeOverride by mutableStateOf<KeyboardMode?>(null)
    private var currentSurfaceMode by mutableStateOf(KeyboardSurfaceMode.FULL)
    private var requestedSurfaceMode by mutableStateOf<KeyboardSurfaceMode?>(null)
    private var inlineChipViews by mutableStateOf<List<View>>(emptyList())
    private var rootComposeView: View? = null
    private var bottomNavPaddingPx by mutableIntStateOf(0)
    private var wordContext by mutableStateOf("" to "")
    private var overlayStartedFromMinimize = false

    private fun refreshWordContext() {
        if (sessionInfo.isPasswordField || sessionInfo.isIncognitoField) {
            wordContext = "" to ""
            return
        }
        val before = currentInputConnection?.getTextBeforeCursor(48, 0)?.toString().orEmpty()
        wordContext = extractWordContext(before)
    }

    private val inputController = object : InputController {
        override fun commitText(text: String) {
            currentInputConnection?.commitText(text, 1)
            refreshWordContext()
        }

        override fun commitRichContent(item: ClipboardItemEntity): Boolean {
            if (item.itemType == ClipboardItemType.TEXT.name) {
                commitText(item.textContent)
                return true
            }
            val ic = currentInputConnection ?: return false
            val editorInfo = currentInputEditorInfo ?: return false
            val uri = clipboardVault.getContentUri(item) ?: return false

            val supportedMimes = EditorInfoCompat.getContentMimeTypes(editorInfo)
            val canCommitMime = supportedMimes.any { pattern ->
                ClipDescription.compareMimeTypes(item.mimeType, pattern)
            }

            if (canCommitMime) {
                val infoCompat = InputContentInfoCompat(
                    uri,
                    ClipDescription(item.title, arrayOf(item.mimeType)),
                    null,
                )
                val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
                    InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION
                } else {
                    0
                }
                val committed = InputConnectionCompat.commitContent(ic, editorInfo, infoCompat, flags, null)
                if (committed) return true
            }

            // Copy to system clipboard safely only when direct commitContent isn't accepted
            return clipboardVault.copyItemToSystemClipboard(item)
        }

        override fun commitSticker(item: ExpressionItem, file: File): Boolean {
            if (!file.exists()) {
                if (item.category == com.example.expression.ExpressionCategory.EMOJI && item.fallbackEmoji.isNotBlank()) {
                    commitText(item.fallbackEmoji)
                    return true
                }
                return false
            }
            val mime = item.mimeType.ifBlank { if (item.animated) "image/gif" else "image/png" }
            val uri = runCatching {
                FileProvider.getUriForFile(
                    this@KeyScribeImeService,
                    "${packageName}.fileprovider",
                    file,
                )
            }.getOrNull() ?: return false

            val ic = currentInputConnection
            val editorInfo = currentInputEditorInfo
            if (ic != null && editorInfo != null) {
                val supportedMimes = EditorInfoCompat.getContentMimeTypes(editorInfo)
                val canCommit = supportedMimes.any { pattern ->
                    ClipDescription.compareMimeTypes(mime, pattern)
                }
                if (canCommit) {
                    val infoCompat = InputContentInfoCompat(
                        uri,
                        ClipDescription(item.display, arrayOf(mime)),
                        null,
                    )
                    val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
                        InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION
                    } else {
                        0
                    }
                    if (InputConnectionCompat.commitContent(ic, editorInfo, infoCompat, flags, null)) {
                        return true
                    }
                }
            }
            // Custom image emoji fallback cleanly to Unicode in plain-text-only inputs
            if (item.category == com.example.expression.ExpressionCategory.EMOJI && item.fallbackEmoji.isNotBlank()) {
                commitText(item.fallbackEmoji)
                return true
            }
            // Fallback: copy sticker URI to system clipboard so user can paste anywhere
            return runCatching {
                val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cb.setPrimaryClip(ClipData.newUri(contentResolver, item.display, uri))
                false
            }.getOrDefault(false)
        }

        override fun setComposingText(text: String) {
            currentInputConnection?.setComposingText(text, 1)
        }

        override fun finishComposingText() {
            currentInputConnection?.finishComposingText()
        }

        override fun deleteBackward(count: Int) {
            val ic = currentInputConnection ?: return
            val selected = ic.getSelectedText(0)
            if (!selected.isNullOrEmpty()) {
                ic.commitText("", 1)
            } else {
                ic.deleteSurroundingText(count, 0)
            }
            refreshWordContext()
        }

        override fun deleteLastWord() {
            val ic = currentInputConnection ?: return
            val before = ic.getTextBeforeCursor(48, 0)?.toString().orEmpty()
            if (before.isEmpty()) return
            val trimmedEnd = before.trimEnd()
            val lastSpace = trimmedEnd.lastIndexOfAny(charArrayOf(' ', '\n', '\t'))
            val charsToDelete = if (lastSpace >= 0) before.length - (lastSpace + 1) else before.length
            ic.deleteSurroundingText(charsToDelete.coerceAtLeast(1), 0)
            refreshWordContext()
        }

        override fun clearCurrentLine() {
            val ic = currentInputConnection ?: return
            val before = ic.getTextBeforeCursor(200, 0)?.toString().orEmpty()
            val lastNewLine = before.lastIndexOf('\n')
            val count = if (lastNewLine >= 0) before.length - lastNewLine - 1 else before.length
            if (count > 0) ic.deleteSurroundingText(count, 0)
            refreshWordContext()
        }

        override fun performEnterOrAction() {
            val ic = currentInputConnection ?: return
            val info = currentInputEditorInfo
            val actionId = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
            val handled = if (actionId != EditorInfo.IME_ACTION_NONE &&
                actionId != EditorInfo.IME_ACTION_UNSPECIFIED &&
                (info?.imeOptions?.and(EditorInfo.IME_FLAG_NO_ENTER_ACTION) ?: 0) == 0
            ) {
                ic.performEditorAction(actionId)
            } else {
                false
            }
            if (!handled) {
                ic.commitText("\n", 1)
            }
            refreshWordContext()
        }

        override fun moveCursor(dxSteps: Int, dySteps: Int, extendSelection: Boolean) {
            val ic = currentInputConnection ?: return
            val meta = if (extendSelection) KeyEvent.META_SHIFT_ON else 0

            repeat(kotlin.math.abs(dxSteps)) {
                val keyCode = if (dxSteps > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
                if (!sendDpadKey(ic, keyCode, meta)) {
                    fallbackHorizontalMove(ic, if (dxSteps > 0) 1 else -1, extendSelection)
                }
            }
            repeat(kotlin.math.abs(dySteps)) {
                val keyCode = if (dySteps > 0) KeyEvent.KEYCODE_DPAD_DOWN else KeyEvent.KEYCODE_DPAD_UP
                sendDpadKey(ic, keyCode, meta)
            }
        }

        override fun moveCursorByWord(directionSteps: Int, extendSelection: Boolean) {
            val ic = currentInputConnection ?: return
            if (directionSteps == 0) return
            val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
            val text = extracted?.text
            if (extracted != null && text != null) {
                val newEnd = PrecisionTrackpadMath.moveByWord(text, extracted.selectionEnd, directionSteps)
                val newStart = if (extendSelection) extracted.selectionStart else newEnd
                ic.setSelection(newStart, newEnd)
                return
            }
            val meta = KeyEvent.META_CTRL_ON or (if (extendSelection) KeyEvent.META_SHIFT_ON else 0)
            val keyCode = if (directionSteps > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
            repeat(kotlin.math.abs(directionSteps)) {
                sendDpadKey(ic, keyCode, meta)
            }
        }

        override fun moveCursorToLineEdge(toEnd: Boolean, extendSelection: Boolean) {
            val ic = currentInputConnection ?: return
            val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
            val text = extracted?.text
            if (extracted != null && text != null) {
                val newEnd = PrecisionTrackpadMath.moveToLineBoundary(text, extracted.selectionEnd, toEnd)
                val newStart = if (extendSelection) extracted.selectionStart else newEnd
                ic.setSelection(newStart, newEnd)
                return
            }
            val meta = if (extendSelection) KeyEvent.META_SHIFT_ON else 0
            val keyCode = if (toEnd) KeyEvent.KEYCODE_MOVE_END else KeyEvent.KEYCODE_MOVE_HOME
            sendDpadKey(ic, keyCode, meta)
        }

        override fun selectWordAtCursor() {
            val ic = currentInputConnection ?: return
            val extracted = ic.getExtractedText(ExtractedTextRequest(), 0) ?: return
            val text = extracted.text ?: return
            val (start, end) = PrecisionTrackpadMath.findWordBounds(text, extracted.selectionEnd)
            if (end > start) {
                ic.setSelection(start, end)
            }
        }

        override fun getSelectionRange(): Pair<Int, Int>? {
            val extracted = currentInputConnection?.getExtractedText(ExtractedTextRequest(), 0) ?: return null
            return extracted.selectionStart to extracted.selectionEnd
        }

        override fun performTrackpadClick() {
            val ic = currentInputConnection ?: return
            val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
            if (extracted != null) {
                ic.setSelection(extracted.selectionEnd, extracted.selectionEnd)
            }
        }

        override fun performContextAction(action: EditContextAction) {
            val ic = currentInputConnection ?: return
            val id = when (action) {
                EditContextAction.SELECT_ALL -> android.R.id.selectAll
                EditContextAction.CUT -> android.R.id.cut
                EditContextAction.COPY -> android.R.id.copy
                EditContextAction.PASTE -> android.R.id.paste
                EditContextAction.UNDO -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) android.R.id.undo else return
                EditContextAction.REDO -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) android.R.id.redo else return
            }
            ic.performContextMenuAction(id)
            if (action != EditContextAction.SELECT_ALL && action != EditContextAction.COPY) {
                refreshWordContext()
            }
        }

        override fun getSelectedOrSurroundingText(): String {
            val ic = currentInputConnection ?: return ""
            val selected = ic.getSelectedText(0)?.toString().orEmpty()
            if (selected.isNotBlank()) return selected
            val before = ic.getTextBeforeCursor(200, 0)?.toString().orEmpty()
            val after = ic.getTextAfterCursor(80, 0)?.toString().orEmpty()
            return (before + after).trim()
        }

        override fun getWordContext(): Pair<String, String> {
            val before = currentInputConnection?.getTextBeforeCursor(48, 0)?.toString().orEmpty()
            return extractWordContext(before)
        }

        override fun getTextBeforeCursor(maxChars: Int): String {
            return currentInputConnection?.getTextBeforeCursor(maxChars.coerceIn(1, 200), 0)?.toString().orEmpty()
        }

        override fun replaceWordBeforeCursor(deleteCount: Int, replacement: String) {
            val ic = currentInputConnection ?: return
            ic.beginBatchEdit()
            try {
                if (deleteCount > 0) {
                    ic.deleteSurroundingText(deleteCount, 0)
                }
                ic.commitText(replacement, 1)
            } finally {
                ic.endBatchEdit()
            }
            refreshWordContext()
        }

        override fun requestScanDocument() {
            TrampolineActivity.startDocumentScanner(
                context = this@KeyScribeImeService,
                scriptPackName = latestSettings.selectedOcrScript,
            )
        }

        override fun requestMlKitDocScan(scriptPackName: String, pageLimit: Int) {
            TrampolineActivity.startDocumentScanner(
                context = this@KeyScribeImeService,
                scriptPackName = scriptPackName,
                pageLimit = pageLimit,
            )
        }

        override fun requestSmartScan(mode: ScanMode) {
            SmartScannerActivity.start(this@KeyScribeImeService, mode)
        }

        override fun requestCaptureScreen() {
            TrampolineActivity.start(this@KeyScribeImeService, TrampolineActivity.ACTION_CAPTURE_SCREEN)
        }

        override fun requestPickPhotoForOcr() {
            TrampolineActivity.start(this@KeyScribeImeService, TrampolineActivity.ACTION_PICK_PHOTO)
        }

        override fun requestAddClipboardImage() {
            TrampolineActivity.start(this@KeyScribeImeService, TrampolineActivity.ACTION_PICK_CLIPBOARD_IMAGE)
        }

        override fun requestAddClipboardFile() {
            TrampolineActivity.start(this@KeyScribeImeService, TrampolineActivity.ACTION_PICK_CLIPBOARD_FILE)
        }

        override fun requestAudioPermission() {
            TrampolineActivity.start(this@KeyScribeImeService, TrampolineActivity.ACTION_REQUEST_AUDIO)
        }

        override fun hasAudioPermission(): Boolean {
            return ContextCompat.checkSelfPermission(
                this@KeyScribeImeService,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        }

        override fun openSettingsApp() {
            ImeEventBus.emit(ImeBridgeEvent.RequestOpenTab("SETTINGS"))
            val intent = Intent(this@KeyScribeImeService, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra("extra_start_tab", "SETTINGS")
            }
            startActivity(intent)
        }

        override fun openLayoutStudio() {
            ImeEventBus.emit(ImeBridgeEvent.RequestOpenTab("SETTINGS"))
            val intent = Intent(this@KeyScribeImeService, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra("extra_start_tab", "SETTINGS")
                putExtra("extra_open_layout_studio", true)
            }
            startActivity(intent)
        }

        override fun requestOverlayPermission() {
            TrampolineActivity.start(this@KeyScribeImeService, TrampolineActivity.ACTION_REQUEST_OVERLAY)
        }

        override fun toggleFloatingOverlay() {
            if (!Settings.canDrawOverlays(this@KeyScribeImeService)) {
                TrampolineActivity.start(this@KeyScribeImeService, TrampolineActivity.ACTION_REQUEST_OVERLAY)
                return
            }
            val active = ImeEventBus.miniWindowState.value.isOverlayActive
            if (active) {
                overlayStartedFromMinimize = false
                FloatingOverlayService.stop(this@KeyScribeImeService)
            } else {
                overlayStartedFromMinimize = false
                FloatingOverlayService.start(this@KeyScribeImeService)
            }
        }

        override fun onSelectVoiceLanguage(tag: String) {
            serviceScope.launch {
                settingsRepository.setActiveVoiceLanguage(tag)
            }
        }

        override fun onSelectHandwritingLanguage(tag: String) {
            serviceScope.launch {
                settingsRepository.setHandwritingLanguage(com.example.data.shortLanguageCode(tag))
            }
        }

        override fun onSelectOcrScript(scriptPackName: String) {
            serviceScope.launch {
                settingsRepository.setSelectedOcrScript(scriptPackName)
            }
        }

        override fun onSurfaceModeChanged(mode: KeyboardSurfaceMode) {
            currentSurfaceMode = mode
            if (mode == KeyboardSurfaceMode.MINI_PILL) {
                if (Settings.canDrawOverlays(this@KeyScribeImeService)) {
                    overlayStartedFromMinimize = true
                    FloatingOverlayService.startDocked(this@KeyScribeImeService)
                }
            } else if (overlayStartedFromMinimize) {
                overlayStartedFromMinimize = false
                FloatingOverlayService.stop(this@KeyScribeImeService)
            }
            rootComposeView?.requestLayout()
        }
    }

    private fun sendDpadKey(
        ic: android.view.inputmethod.InputConnection,
        keyCode: Int,
        metaState: Int,
    ): Boolean {
        val down = KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, keyCode, 0, metaState)
        val up = KeyEvent(0L, 0L, KeyEvent.ACTION_UP, keyCode, 0, metaState)
        return ic.sendKeyEvent(down) && ic.sendKeyEvent(up)
    }

    private fun fallbackHorizontalMove(
        ic: android.view.inputmethod.InputConnection,
        delta: Int,
        extendSelection: Boolean,
    ) {
        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0) ?: return
        val len = extracted.text?.length ?: 0
        val newEnd = (extracted.selectionEnd + delta).coerceIn(0, len)
        val newStart = if (extendSelection) extracted.selectionStart else newEnd
        ic.setSelection(newStart, newEnd)
    }

    override fun onCreate() {
        super.onCreate()
        val db = KeyScribeDatabase.getInstance(this)
        settingsRepository = SettingsRepository(this)
        historyRepository = HistoryRepository(db.historyDao())
        clipboardVault = ClipboardVaultRepository(this, db.clipboardDao())
        expressionRepository = ExpressionPackRepository(this, db.expressionPackDao(), db.recentExpressionDao())
        shortcutsRepository = TextShortcutsRepository(this)
        predictionEngine = TextPredictionEngine(this)
        peripheralMonitor = PeripheralMonitor(this)
        peripheralMonitor.start()
        imeLifecycleOwner.onCreate()

        serviceScope.launch {
            settingsRepository.settingsFlow.collect { s ->
                latestSettings = s
            }
        }
        serviceScope.launch {
            expressionRepository.ensureStarterPacksSeeded()
        }
        serviceScope.launch {
            clipboardVault.sweepOrphansAndStaleCaptures()
        }
        serviceScope.launch {
            ImeEventBus.events.collect { event ->
                if (event is ImeBridgeEvent.RestoreKeyboardMode) {
                    val mode = KeyboardMode.entries.find { it.name == event.modeName } ?: KeyboardMode.QWERTY
                    initialModeOverride = mode
                    requestedSurfaceMode = KeyboardSurfaceMode.FULL
                    if (event.collapseOverlay && overlayStartedFromMinimize) {
                        overlayStartedFromMinimize = false
                        FloatingOverlayService.stop(this@KeyScribeImeService)
                    }
                    runCatching { requestShowSelf(0) }
                }
            }
        }
        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        runCatching { clipboardManager?.addPrimaryClipChangedListener(autoSaveClipListener) }
    }

    override fun onCreateInputView(): View {
        val imeWindow = window?.window
        if (imeWindow != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowCompat.setDecorFitsSystemWindows(imeWindow, false)
        }
        val decorView = imeWindow?.decorView
        if (decorView != null) {
            imeLifecycleOwner.attachTo(decorView)
        }

        val composeView = object : AbstractComposeView(this) {
            @androidx.compose.runtime.Composable
            override fun Content() {
                val settings by settingsRepository.settingsFlow.collectAsState(initial = latestSettings)
                val peripheralState by peripheralMonitor.state.collectAsState()
                val darkTheme = when (settings.themeMode) {
                    KeyboardThemeMode.DARK -> true
                    KeyboardThemeMode.LIGHT -> false
                    KeyboardThemeMode.AUTO -> isSystemInDarkTheme()
                }
                val density = resources.displayMetrics.density.coerceAtLeast(1f)
                val bottomNavDp = (bottomNavPaddingPx / density).dp
                com.example.data.ProvideAppLanguage(language = settings.appLanguage) {
                    KeyScribeTheme(
                        darkTheme = darkTheme,
                        themePreset = settings.themePreset,
                        customTheme = settings.customTheme,
                    ) {
                        KeyScribeKeyboardRoot(
                            controller = inputController,
                            sessionInfo = sessionInfo,
                            settings = settings,
                            historyRepository = historyRepository,
                            clipboardVault = clipboardVault,
                            expressionRepository = expressionRepository,
                            shortcutsRepository = shortcutsRepository,
                            predictionEngine = predictionEngine,
                            wordContext = wordContext,
                            bottomNavPaddingDp = bottomNavDp,
                            peripheralState = peripheralState,
                            inlineSuggestionViews = inlineChipViews,
                            requestedMode = initialModeOverride,
                            onClearRequestedMode = { initialModeOverride = null },
                            requestedSurfaceMode = requestedSurfaceMode,
                            onClearRequestedSurfaceMode = { requestedSurfaceMode = null },
                            onUpdateLayoutMode = null,
                            onToggleClipboardHistory = { enabled ->
                                serviceScope.launch { settingsRepository.setClipboardHistoryEnabled(enabled) }
                            },
                            useTopNotchWhenMinimized = true,
                            editActions = run {
                                val isLandNow = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                                val curProfile = com.example.data.OrientationLayoutProfile(
                                    keyHeightDp = if (isLandNow) settings.landscapeKeyHeightDp else settings.keyHeightDp,
                                    keyboardWidthPercent = if (isLandNow) settings.landscapeKeyboardWidthPercent else settings.keyboardWidthPercent,
                                    toolbarHeightDp = if (isLandNow) settings.landscapeToolbarHeightDp else settings.toolbarHeightDp,
                                    toolbarIconSizeDp = if (isLandNow) settings.landscapeToolbarIconSizeDp else settings.toolbarIconSizeDp,
                                    predictionBarHeightDp = if (isLandNow) settings.landscapePredictionBarHeightDp else settings.predictionBarHeightDp,
                                    keyGapDp = if (isLandNow) settings.landscapeKeyGapDp else settings.keyGapDp,
                                    keyRowGapDp = if (isLandNow) settings.landscapeKeyRowGapDp else settings.keyRowGapDp,
                                    keyCornerRadiusDp = if (isLandNow) settings.landscapeKeyCornerRadiusDp else settings.keyCornerRadiusDp,
                                    keyFontSizeSp = if (isLandNow) settings.landscapeKeyFontSizeSp else settings.keyFontSizeSp,
                                    keyIconSizeDp = if (isLandNow) settings.landscapeKeyIconSizeDp else settings.keyIconSizeDp,
                                    bottomRowScalePercent = if (isLandNow) settings.landscapeBottomRowScalePercent else settings.bottomRowScalePercent,
                                    horizontalOffsetDp = if (isLandNow) settings.landscapeHorizontalOffsetDp else settings.keyboardHorizontalOffsetDp,
                                    verticalOffsetDp = if (isLandNow) settings.landscapeVerticalOffsetDp else settings.keyboardVerticalOffsetDp,
                                    showNumberRow = if (isLandNow) settings.landscapeShowNumberRow else settings.showNumberRow,
                                    stripOrder = if (isLandNow) settings.landscapeStripOrder else settings.stripOrder,
                                )
                                fun saveEdit(transform: (com.example.data.OrientationLayoutProfile) -> com.example.data.OrientationLayoutProfile) {
                                    serviceScope.launch {
                                        settingsRepository.saveOrientationProfile(isLandNow, transform(curProfile))
                                    }
                                }
                                KeyboardLayoutEditActions(
                                    onUpdateStripOrder = { order -> saveEdit { it.copy(stripOrder = order) } },
                                    onUpdateKeyHeightDp = { value -> saveEdit { it.copy(keyHeightDp = value) } },
                                    onUpdateKeyboardWidthPercent = { value -> saveEdit { it.copy(keyboardWidthPercent = value) } },
                                    onUpdateToolbarHeightDp = { value -> saveEdit { it.copy(toolbarHeightDp = value) } },
                                    onUpdateToolbarIconSizeDp = { value -> saveEdit { it.copy(toolbarIconSizeDp = value) } },
                                    onUpdatePredictionBarHeightDp = { value -> saveEdit { it.copy(predictionBarHeightDp = value) } },
                                    onUpdateKeyIconSizeDp = { value -> saveEdit { it.copy(keyIconSizeDp = value) } },
                                    onUpdateBottomExtraGapDp = { value ->
                                        serviceScope.launch { settingsRepository.setBottomExtraGapDp(value) }
                                    },
                                    onUpdateLandscapeBottomExtraGapDp = { value ->
                                        serviceScope.launch { settingsRepository.setLandscapeBottomExtraGapDp(value) }
                                    },
                                    onUpdateHorizontalOffsetDp = { value -> saveEdit { it.copy(horizontalOffsetDp = value) } },
                                    onUpdateVerticalOffsetDp = { value -> saveEdit { it.copy(verticalOffsetDp = value) } },
                                    onResetLayout = {
                                        serviceScope.launch { settingsRepository.resetOrientationLayout(isLandNow) }
                                    },
                                )
                            },
                        )
                    }
                }
            }
        }
        imeLifecycleOwner.attachTo(composeView)
        ViewCompat.setOnApplyWindowInsetsListener(composeView) { _, insets ->
            val navBarVisible = insets.isVisible(WindowInsetsCompat.Type.navigationBars())
            val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val navBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            val tappableBottom = insets.getInsets(WindowInsetsCompat.Type.tappableElement()).bottom
            val nextPad = resolveEffectiveNavBottomInsetPx(
                navigationBarBottomPx = navBottom,
                tappableElementBottomPx = tappableBottom,
                navBarVisible = navBarVisible,
                isLandscape = isLandscape,
            )
            if (nextPad != bottomNavPaddingPx) {
                bottomNavPaddingPx = nextPad
            }
            insets
        }
        ViewCompat.requestApplyInsets(composeView)
        rootComposeView = composeView
        return composeView
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        val parsed = parseEditorInfo(attribute)
        sessionInfo = parsed
        if (parsed.isPasswordField) {
            inlineChipViews = emptyList()
            wordContext = "" to ""
            FloatingOverlayService.stop(this)
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        imeLifecycleOwner.onStart()
        peripheralMonitor.refresh()
        val parsed = parseEditorInfo(info)
        sessionInfo = parsed
        rootComposeView?.let { ViewCompat.requestApplyInsets(it) }
        refreshWordContext()
        if (parsed.isPasswordField) {
            FloatingOverlayService.stop(this)
        }
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        refreshWordContext()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        inlineChipViews = emptyList()
        wordContext = "" to ""
        imeLifecycleOwner.onStop()
    }

    override fun onFinishInput() {
        super.onFinishInput()
        sessionInfo = sessionInfo.copy(hasEditableFocus = false)
        inlineChipViews = emptyList()
    }

    override fun onEvaluateInputViewShown(): Boolean {
        super.onEvaluateInputViewShown()
        // Keep the IME host alive so it can collapse into a sleek corner pill when
        // an external keyboard/mouse is connected instead of disappearing completely.
        return true
    }

    override fun onComputeInsets(outInsets: Insets?) {
        super.onComputeInsets(outInsets)
        if (outInsets == null) return
        val inputView = rootComposeView ?: return
        if (currentSurfaceMode == KeyboardSurfaceMode.MINI_PILL ||
            currentSurfaceMode == KeyboardSurfaceMode.COMPACT_BAR
        ) {
            val measuredH = inputView.height.coerceAtLeast(1)
            val density = resources.displayMetrics.density
            val chromePx = when (currentSurfaceMode) {
                KeyboardSurfaceMode.MINI_PILL -> if (Settings.canDrawOverlays(this)) {
                    // Dynamic Island overlay renders at the top camera cutout; leave bottom nav 100% clear
                    0
                } else {
                    (96 * density).toInt() + bottomNavPaddingPx
                }
                KeyboardSurfaceMode.COMPACT_BAR -> (112 * density).toInt() + bottomNavPaddingPx
                KeyboardSurfaceMode.FULL -> measuredH
            }.coerceAtMost(measuredH)
            val top = (measuredH - chromePx).coerceAtLeast(0)
            outInsets.contentTopInsets = top
            outInsets.visibleTopInsets = top
            outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_VISIBLE
            if (chromePx == 0) {
                outInsets.touchableRegion.setEmpty()
            }
        } else {
            outInsets.contentTopInsets = 0
            outInsets.visibleTopInsets = 0
            outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_CONTENT
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event != null && latestSettings.enableHardwareShortcuts &&
            event.isCtrlPressed && event.isShiftPressed
        ) {
            when (keyCode) {
                KeyEvent.KEYCODE_SPACE -> {
                    requestedSurfaceMode = if (currentSurfaceMode == KeyboardSurfaceMode.MINI_PILL) {
                        KeyboardSurfaceMode.FULL
                    } else {
                        KeyboardSurfaceMode.MINI_PILL
                    }
                    return true
                }
                KeyEvent.KEYCODE_V -> {
                    if (!sessionInfo.isPasswordField) {
                        initialModeOverride = KeyboardMode.VOICE
                        requestedSurfaceMode = KeyboardSurfaceMode.COMPACT_BAR
                        return true
                    }
                }
                KeyEvent.KEYCODE_S -> {
                    if (!sessionInfo.isPasswordField) {
                        inputController.requestCaptureScreen()
                        return true
                    }
                }
                KeyEvent.KEYCODE_M -> {
                    if (!sessionInfo.isPasswordField) {
                        initialModeOverride = KeyboardMode.MATH
                        requestedSurfaceMode = KeyboardSurfaceMode.FULL
                        return true
                    }
                }
                KeyEvent.KEYCODE_T -> {
                    initialModeOverride = KeyboardMode.TRACKPAD
                    requestedSurfaceMode = KeyboardSurfaceMode.FULL
                    return true
                }
                KeyEvent.KEYCODE_C -> {
                    if (!sessionInfo.isPasswordField) {
                        initialModeOverride = KeyboardMode.HISTORY
                        requestedSurfaceMode = KeyboardSurfaceMode.FULL
                        return true
                    }
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    override fun onCreateInlineSuggestionsRequest(uiExtras: Bundle): InlineSuggestionsRequest? {
        if (!latestSettings.enableAutofillInline) return null
        val density = resources.displayMetrics.density
        val heightPx = (40 * density).toInt()
        val minW = (88 * density).toInt()
        val maxW = (240 * density).toInt()
        val spec = InlinePresentationSpec.Builder(Size(minW, heightPx), Size(maxW, heightPx))
            .setStyle(
                Bundle().apply {
                    putInt("backgroundColor", Color.parseColor("#1A2438"))
                }
            )
            .build()
        return InlineSuggestionsRequest.Builder(listOf(spec))
            .setMaxSuggestionCount(4)
            .build()
    }

    @RequiresApi(Build.VERSION_CODES.R)
    override fun onInlineSuggestionsResponse(response: InlineSuggestionsResponse): Boolean {
        val suggestions: List<InlineSuggestion> = response.inlineSuggestions
        if (suggestions.isEmpty()) {
            inlineChipViews = emptyList()
            return false
        }
        val density = resources.displayMetrics.density
        val chipSize = Size(ViewGroup.LayoutParams.WRAP_CONTENT, (40 * density).toInt())
        val inflated = mutableListOf<View>()
        val mainExecutor = ContextCompat.getMainExecutor(this)
        suggestions.take(4).forEach { suggestion ->
            suggestion.inflate(this, chipSize, mainExecutor) { view ->
                if (view != null) {
                    inflated.add(view)
                    inlineChipViews = inflated.toList()
                }
            }
        }
        return true
    }

    override fun onStartStylusHandwriting(): Boolean {
        if (!sessionInfo.isPasswordField && latestSettings.autoSwitchStylus) {
            initialModeOverride = KeyboardMode.HANDWRITING
            requestedSurfaceMode = KeyboardSurfaceMode.FULL
            return true
        }
        return super.onStartStylusHandwriting()
    }

    override fun onDestroy() {
        if (overlayStartedFromMinimize) {
            overlayStartedFromMinimize = false
            FloatingOverlayService.stop(this)
        }
        runCatching { clipboardManager?.removePrimaryClipChangedListener(autoSaveClipListener) }
        peripheralMonitor.stop()
        serviceScope.cancel()
        imeLifecycleOwner.onDestroy()
        super.onDestroy()
    }

    private fun parseEditorInfo(info: EditorInfo?): InputSessionInfo {
        if (info == null) return InputSessionInfo(hasEditableFocus = false)
        val inputType = info.inputType
        val hasEditable = inputType != android.text.InputType.TYPE_NULL
        val variation = inputType and android.text.InputType.TYPE_MASK_VARIATION
        val inputClass = inputType and android.text.InputType.TYPE_MASK_CLASS

        val isPassword = when (inputClass) {
            android.text.InputType.TYPE_CLASS_TEXT -> variation == android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == android.text.InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            android.text.InputType.TYPE_CLASS_NUMBER -> variation == android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }

        val isIncognito = (info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0

        val actionLabel = when (info.imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_SEARCH -> "Search"
            EditorInfo.IME_ACTION_SEND -> "Send"
            EditorInfo.IME_ACTION_GO -> "Go"
            EditorInfo.IME_ACTION_NEXT -> "Next"
            EditorInfo.IME_ACTION_DONE -> "Done"
            else -> "Enter"
        }

        return InputSessionInfo(
            isPasswordField = isPassword,
            isIncognitoField = isIncognito,
            hasEditableFocus = hasEditable,
            imeActionLabel = actionLabel,
        )
    }
}

/**
 * Extracts (previousCompletedWord, currentActiveWord) from text immediately before the cursor.
 */
internal fun extractWordContext(textBeforeCursor: String): Pair<String, String> {
    if (textBeforeCursor.isEmpty()) return "" to ""
    val trailingIsBoundary = textBeforeCursor.last().let { it.isWhitespace() || it in ".,!?;:()[]{}\"'/" }
    val parts = textBeforeCursor
        .split(Regex("[\\s.,!?;:()\\[\\]{}\"'/]+"))
        .filter { it.isNotEmpty() }
    return if (trailingIsBoundary) {
        (parts.lastOrNull().orEmpty()) to ""
    } else {
        val current = parts.lastOrNull().orEmpty()
        val prev = if (parts.size >= 2) parts[parts.size - 2] else ""
        prev to current
    }
}

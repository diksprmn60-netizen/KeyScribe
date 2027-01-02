package com.example.ime

import com.example.data.ClipboardItemEntity
import com.example.expression.ExpressionItem
import com.example.scanner.ScanMode
import java.io.File

enum class EditContextAction {
    SELECT_ALL,
    CUT,
    COPY,
    PASTE,
    UNDO,
    REDO,
}

enum class KeyboardMode(val label: String) {
    QWERTY("Keys"),
    EMOJI("Emoji"),
    TRACKPAD("Pad"),
    HANDWRITING("Ink"),
    MATH("Math"),
    VOICE("Voice"),
    SCAN("Scan"),
    HISTORY("Clips"),
    TRANSLATE("Trans"),
}

enum class KeyboardSurfaceMode {
    FULL,
    COMPACT_BAR,
    MINI_PILL,
}

data class InputSessionInfo(
    val isPasswordField: Boolean = false,
    val isIncognitoField: Boolean = false,
    val hasEditableFocus: Boolean = true,
    val imeActionLabel: String = "Enter",
)

/**
 * Decouples keyboard UI composables from InputMethodService so the exact same
 * AI keyboard runs as the Android system IME and inside the live app Playground.
 */
interface InputController {
    fun commitText(text: String)
    fun commitRichContent(item: ClipboardItemEntity): Boolean = false
    fun commitSticker(item: ExpressionItem, file: File): Boolean = false
    fun setComposingText(text: String)
    fun finishComposingText()
    fun deleteBackward(count: Int = 1)
    fun deleteLastWord()
    fun clearCurrentLine()
    fun performEnterOrAction()
    fun moveCursor(dxSteps: Int, dySteps: Int, extendSelection: Boolean)
    fun moveCursorByWord(directionSteps: Int, extendSelection: Boolean) {
        moveCursor(directionSteps * 5, 0, extendSelection)
    }
    fun moveCursorToLineEdge(toEnd: Boolean, extendSelection: Boolean) {
        moveCursor(if (toEnd) 40 else -40, 0, extendSelection)
    }
    fun selectWordAtCursor() = Unit
    fun getSelectionRange(): Pair<Int, Int>? = null
    fun performTrackpadClick() = Unit
    fun performContextAction(action: EditContextAction)
    fun getSelectedOrSurroundingText(): String
    /** Returns (previousCompletedWord, currentActiveWord) immediately before the cursor. */
    fun getWordContext(): Pair<String, String> = "" to ""
    /** Returns raw text immediately before the cursor (used for prefix macro triggers like /sig). */
    fun getTextBeforeCursor(maxChars: Int = 48): String = ""
    /** Atomically replaces the active word immediately before the cursor. */
    fun replaceWordBeforeCursor(deleteCount: Int, replacement: String) {
        if (deleteCount > 0) deleteBackward(deleteCount)
        commitText(replacement)
    }
    fun requestScanDocument()
    fun requestMlKitDocScan(scriptPackName: String = "LATIN", pageLimit: Int = 5) = requestScanDocument()
    fun requestSmartScan(mode: ScanMode = ScanMode.OCR) = requestScanDocument()
    fun requestCaptureScreen() = Unit
    fun requestPickPhotoForOcr()
    fun requestAddClipboardImage() = Unit
    fun requestAddClipboardFile() = Unit
    fun requestAudioPermission()
    fun hasAudioPermission(): Boolean
    fun openSettingsApp() = Unit
    fun openLayoutStudio() = openSettingsApp()
    fun toggleFloatingOverlay() = Unit
    fun requestOverlayPermission() = Unit
    fun onSelectVoiceLanguage(tag: String) = Unit
    fun onSelectHandwritingLanguage(tag: String) = Unit
    fun onSelectOcrScript(scriptPackName: String) = Unit
    fun onSurfaceModeChanged(mode: KeyboardSurfaceMode) = Unit
}

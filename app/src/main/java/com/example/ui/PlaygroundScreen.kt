package com.example.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ClipboardItemEntity
import com.example.data.ClipboardItemType
import com.example.data.ClipboardVaultRepository
import com.example.data.HistoryRepository
import com.example.data.KeyboardSettings
import com.example.data.formatFileSize
import com.example.ime.EditContextAction
import com.example.ime.InputController
import com.example.ime.InputSessionInfo
import com.example.ime.KeyScribeKeyboardRoot
import com.example.ime.KeyboardLayoutEditActions
import com.example.ime.KeyboardMode
import com.example.ime.extractWordContext
import com.example.expression.ExpressionItem
import com.example.expression.ExpressionPackRepository
import com.example.scanner.ScanMode
import com.example.text.TextPredictionEngine
import com.example.text.TextShortcutsRepository
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import java.io.File

enum class SandboxFieldType(val label: String, val icon: ImageVector) {
    NOTES("Notes", Icons.Filled.NoteAlt),
    MATH("Math", Icons.Filled.Functions),
    PASSWORD("Password", Icons.Filled.Lock),
}

@Composable
fun PlaygroundScreen(
    settings: KeyboardSettings,
    historyRepository: HistoryRepository,
    clipboardVault: ClipboardVaultRepository,
    expressionRepository: ExpressionPackRepository? = null,
    shortcutsRepository: TextShortcutsRepository? = null,
    predictionEngine: TextPredictionEngine? = null,
    editorValue: TextFieldValue,
    onEditorValueChange: (TextFieldValue) -> Unit,
    isImeEnabled: Boolean,
    isImeSelected: Boolean,
    hasMicPermission: Boolean,
    onOpenImeSettings: () -> Unit,
    onShowImePicker: () -> Unit,
    onRequestMic: () -> Unit,
    onRequestScan: () -> Unit,
    onRequestMlKitDocScan: (String, Int) -> Unit = { _, _ -> onRequestScan() },
    onRequestSmartScan: (ScanMode) -> Unit = { onRequestScan() },
    onRequestCaptureScreen: () -> Unit = {},
    onRequestPickPhoto: () -> Unit,
    onRequestAddClipboardImage: () -> Unit,
    onRequestAddClipboardFile: () -> Unit,
    onToggleFloatingOverlay: () -> Unit = {},
    onSelectVoiceLanguage: (String) -> Unit = {},
    onSelectHandwritingLanguage: (String) -> Unit = {},
    onSelectOcrScript: (String) -> Unit = {},
    onOpenSettingsTab: () -> Unit,
    onOpenLayoutStudio: () -> Unit = onOpenSettingsTab,
    requestedKeyboardMode: KeyboardMode?,
    onClearRequestedMode: () -> Unit,
    pendingRichPaste: ClipboardItemEntity? = null,
    onClearPendingRichPaste: () -> Unit = {},
    editActions: KeyboardLayoutEditActions = KeyboardLayoutEditActions.DEFAULT,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var fieldType by remember { mutableStateOf(SandboxFieldType.NOTES) }
    var composingRange by remember { mutableStateOf<TextRange?>(null) }
    var attachedItems by remember { mutableStateOf<List<ClipboardItemEntity>>(emptyList()) }
    val undoStack = remember { ArrayDeque<TextFieldValue>() }
    val redoStack = remember { ArrayDeque<TextFieldValue>() }
    val latestEditorValue by rememberUpdatedState(editorValue)
    val latestOnEditorValueChange by rememberUpdatedState(onEditorValueChange)

    fun pushEditorValue(next: TextFieldValue) {
        val current = latestEditorValue
        if (current.text != next.text) {
            undoStack.addLast(current)
            if (undoStack.size > 40) undoStack.removeFirst()
            redoStack.clear()
        }
        latestOnEditorValueChange(next)
    }

    val sandboxController = remember(context, hasMicPermission, fieldType) {
        object : InputController {
            override fun commitText(text: String) {
                val v = latestEditorValue
                val start = composingRange?.start ?: v.selection.min
                val end = composingRange?.end ?: v.selection.max
                val safeStart = start.coerceIn(0, v.text.length)
                val safeEnd = end.coerceIn(safeStart, v.text.length)
                val updated = v.text.replaceRange(safeStart, safeEnd, text)
                val cursor = safeStart + text.length
                composingRange = null
                pushEditorValue(TextFieldValue(updated, TextRange(cursor)))
            }

            override fun commitRichContent(item: ClipboardItemEntity): Boolean {
                if (item.itemType == ClipboardItemType.TEXT.name) {
                    commitText(item.textContent)
                    return true
                }
                clipboardVault.copyItemToSystemClipboard(item)
                attachedItems = (attachedItems + item).distinctBy { it.id }
                return true
            }

            override fun commitSticker(item: ExpressionItem, file: File): Boolean {
                val fakeEntity = ClipboardItemEntity(
                    id = item.id.hashCode().toLong(),
                    itemType = ClipboardItemType.IMAGE.name,
                    title = "${item.display} (${if (item.animated) "Animated GIF" else "PNG Sticker"})",
                    localPath = file.absolutePath,
                    mimeType = if (item.animated) "image/gif" else "image/png",
                    sizeBytes = file.length(),
                )
                attachedItems = (attachedItems + fakeEntity).distinctBy { it.title }
                return true
            }

            override fun setComposingText(text: String) {
                val v = latestEditorValue
                val start = composingRange?.start ?: v.selection.min
                val end = composingRange?.end ?: v.selection.max
                val safeStart = start.coerceIn(0, v.text.length)
                val safeEnd = end.coerceIn(safeStart, v.text.length)
                val updated = v.text.replaceRange(safeStart, safeEnd, text)
                composingRange = TextRange(safeStart, safeStart + text.length)
                latestOnEditorValueChange(TextFieldValue(updated, TextRange(safeStart + text.length)))
            }

            override fun finishComposingText() {
                composingRange = null
            }

            override fun deleteBackward(count: Int) {
                val v = latestEditorValue
                val min = v.selection.min.coerceIn(0, v.text.length)
                val max = v.selection.max.coerceIn(min, v.text.length)
                if (min != max) {
                    pushEditorValue(TextFieldValue(v.text.removeRange(min, max), TextRange(min)))
                } else if (min > 0) {
                    val delStart = (min - count).coerceAtLeast(0)
                    pushEditorValue(TextFieldValue(v.text.removeRange(delStart, min), TextRange(delStart)))
                }
            }

            override fun deleteLastWord() {
                val v = latestEditorValue
                val pos = v.selection.min.coerceIn(0, v.text.length)
                val before = v.text.substring(0, pos)
                val trimmed = before.trimEnd()
                val idx = trimmed.lastIndexOfAny(charArrayOf(' ', '\n', '\t'))
                val start = if (idx >= 0) idx + 1 else 0
                pushEditorValue(
                    TextFieldValue(v.text.removeRange(start, pos), TextRange(start))
                )
            }

            override fun clearCurrentLine() {
                val v = latestEditorValue
                val pos = v.selection.min.coerceIn(0, v.text.length)
                val lastNl = v.text.substring(0, pos).lastIndexOf('\n')
                val start = if (lastNl >= 0) lastNl + 1 else 0
                pushEditorValue(
                    TextFieldValue(v.text.removeRange(start, pos), TextRange(start))
                )
            }

            override fun performEnterOrAction() {
                commitText("\n")
            }

            override fun moveCursor(dxSteps: Int, dySteps: Int, extendSelection: Boolean) {
                val v = latestEditorValue
                val text = v.text
                var newEnd = v.selection.end
                if (dxSteps != 0) {
                    newEnd = (newEnd + dxSteps).coerceIn(0, text.length)
                }
                if (dySteps != 0) {
                    val approxCols = 32
                    newEnd = (newEnd + dySteps * approxCols).coerceIn(0, text.length)
                }
                val newStart = if (extendSelection) v.selection.start else newEnd
                latestOnEditorValueChange(v.copy(selection = TextRange(newStart, newEnd)))
            }

            override fun moveCursorByWord(directionSteps: Int, extendSelection: Boolean) {
                val v = latestEditorValue
                val newEnd = com.example.ime.PrecisionTrackpadMath.moveByWord(v.text, v.selection.end, directionSteps)
                val newStart = if (extendSelection) v.selection.start else newEnd
                latestOnEditorValueChange(v.copy(selection = TextRange(newStart, newEnd)))
            }

            override fun moveCursorToLineEdge(toEnd: Boolean, extendSelection: Boolean) {
                val v = latestEditorValue
                val newEnd = com.example.ime.PrecisionTrackpadMath.moveToLineBoundary(v.text, v.selection.end, toEnd)
                val newStart = if (extendSelection) v.selection.start else newEnd
                latestOnEditorValueChange(v.copy(selection = TextRange(newStart, newEnd)))
            }

            override fun selectWordAtCursor() {
                val v = latestEditorValue
                val (start, end) = com.example.ime.PrecisionTrackpadMath.findWordBounds(v.text, v.selection.end)
                if (end > start) {
                    latestOnEditorValueChange(v.copy(selection = TextRange(start, end)))
                }
            }

            override fun getSelectionRange(): Pair<Int, Int> {
                val v = latestEditorValue
                return v.selection.start to v.selection.end
            }

            override fun performContextAction(action: EditContextAction) {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val v = latestEditorValue
                val min = v.selection.min.coerceIn(0, v.text.length)
                val max = v.selection.max.coerceIn(min, v.text.length)
                when (action) {
                    EditContextAction.SELECT_ALL -> {
                        latestOnEditorValueChange(v.copy(selection = TextRange(0, v.text.length)))
                    }
                    EditContextAction.COPY -> {
                        val slice = if (min != max) v.text.substring(min, max) else v.text
                        clipboard.setPrimaryClip(ClipData.newPlainText("KeyScribe", slice))
                    }
                    EditContextAction.CUT -> {
                        if (min != max) {
                            clipboard.setPrimaryClip(ClipData.newPlainText("KeyScribe", v.text.substring(min, max)))
                            pushEditorValue(TextFieldValue(v.text.removeRange(min, max), TextRange(min)))
                        }
                    }
                    EditContextAction.PASTE -> {
                        val desc = clipboard.primaryClipDescription
                        val isSensitive = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            desc?.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false) == true
                        if (isSensitive) return
                        val clipData = clipboard.primaryClip
                        if (clipData != null && clipData.itemCount > 0) {
                            val clip = clipData.getItemAt(0).coerceToText(context)?.toString().orEmpty()
                            if (clip.isNotEmpty()) commitText(clip)
                        }
                    }
                    EditContextAction.UNDO -> {
                        if (undoStack.isNotEmpty()) {
                            val prev = undoStack.removeLast()
                            redoStack.addLast(v)
                            latestOnEditorValueChange(prev)
                        }
                    }
                    EditContextAction.REDO -> {
                        if (redoStack.isNotEmpty()) {
                            val next = redoStack.removeLast()
                            undoStack.addLast(v)
                            latestOnEditorValueChange(next)
                        }
                    }
                }
            }

            override fun getSelectedOrSurroundingText(): String {
                val v = latestEditorValue
                val min = v.selection.min.coerceIn(0, v.text.length)
                val max = v.selection.max.coerceIn(min, v.text.length)
                return if (min != max) v.text.substring(min, max) else v.text.takeLast(120)
            }

            override fun getWordContext(): Pair<String, String> {
                val v = latestEditorValue
                val pos = v.selection.min.coerceIn(0, v.text.length)
                return extractWordContext(v.text.substring(0, pos))
            }

            override fun getTextBeforeCursor(maxChars: Int): String {
                val v = latestEditorValue
                val pos = v.selection.min.coerceIn(0, v.text.length)
                val start = (pos - maxChars.coerceIn(1, 200)).coerceAtLeast(0)
                return v.text.substring(start, pos)
            }

            override fun replaceWordBeforeCursor(deleteCount: Int, replacement: String) {
                val v = latestEditorValue
                val pos = v.selection.min.coerceIn(0, v.text.length)
                val delStart = (pos - deleteCount).coerceIn(0, pos)
                val updated = v.text.replaceRange(delStart, pos, replacement)
                val cursor = delStart + replacement.length
                composingRange = null
                pushEditorValue(TextFieldValue(updated, TextRange(cursor)))
            }

            override fun requestScanDocument() = onRequestScan()
            override fun requestMlKitDocScan(scriptPackName: String, pageLimit: Int) =
                onRequestMlKitDocScan(scriptPackName, pageLimit)
            override fun requestSmartScan(mode: ScanMode) = onRequestSmartScan(mode)
            override fun requestCaptureScreen() = onRequestCaptureScreen()
            override fun requestPickPhotoForOcr() = onRequestPickPhoto()
            override fun requestAddClipboardImage() = onRequestAddClipboardImage()
            override fun requestAddClipboardFile() = onRequestAddClipboardFile()
            override fun requestAudioPermission() = onRequestMic()
            override fun hasAudioPermission(): Boolean = hasMicPermission
            override fun openSettingsApp() = onOpenSettingsTab()
            override fun openLayoutStudio() = onOpenLayoutStudio()
            override fun toggleFloatingOverlay() = onToggleFloatingOverlay()
            override fun onSelectVoiceLanguage(tag: String) = onSelectVoiceLanguage(tag)
            override fun onSelectHandwritingLanguage(tag: String) = onSelectHandwritingLanguage(tag)
            override fun onSelectOcrScript(scriptPackName: String) = onSelectOcrScript(scriptPackName)
        }
    }

    androidx.compose.runtime.LaunchedEffect(pendingRichPaste) {
        if (pendingRichPaste != null) {
            sandboxController.commitRichContent(pendingRichPaste)
            onClearPendingRichPaste()
        }
    }

    val sessionInfo = InputSessionInfo(
        isPasswordField = fieldType == SandboxFieldType.PASSWORD,
        isIncognitoField = settings.incognitoMode,
        imeActionLabel = if (fieldType == SandboxFieldType.MATH) "=" else "Enter",
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 720.dp

        if (isWide) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.9f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HeroStatusCard(
                        isImeEnabled = isImeEnabled,
                        isImeSelected = isImeSelected,
                        onOpenImeSettings = onOpenImeSettings,
                        onShowImePicker = onShowImePicker,
                    )
                    SandboxEditorCard(
                        fieldType = fieldType,
                        onFieldTypeChange = { fieldType = it },
                        editorValue = editorValue,
                        onEditorValueChange = onEditorValueChange,
                        attachedItems = attachedItems,
                        onRemoveAttachment = { item -> attachedItems = attachedItems.filterNot { it.id == item.id } },
                        modifier = Modifier.heightIn(min = 240.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1.1f)
                        .padding(top = 16.dp, end = 16.dp, bottom = 16.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .border(1.dp, colors.outlineVariant, RoundedCornerShape(22.dp)),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    KeyScribeKeyboardRoot(
                        controller = sandboxController,
                        sessionInfo = sessionInfo,
                        settings = settings,
                        historyRepository = historyRepository,
                        clipboardVault = clipboardVault,
                        expressionRepository = expressionRepository,
                        shortcutsRepository = shortcutsRepository,
                        predictionEngine = predictionEngine,
                        wordContext = extractWordContext(
                            editorValue.text.substring(0, editorValue.selection.min.coerceIn(0, editorValue.text.length))
                        ),
                        requestedMode = requestedKeyboardMode,
                        onClearRequestedMode = onClearRequestedMode,
                        editActions = editActions,
                    )
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HeroStatusCard(
                        isImeEnabled = isImeEnabled,
                        isImeSelected = isImeSelected,
                        onOpenImeSettings = onOpenImeSettings,
                        onShowImePicker = onShowImePicker,
                    )
                    SandboxEditorCard(
                        fieldType = fieldType,
                        onFieldTypeChange = { fieldType = it },
                        editorValue = editorValue,
                        onEditorValueChange = onEditorValueChange,
                        attachedItems = attachedItems,
                        onRemoveAttachment = { item -> attachedItems = attachedItems.filterNot { it.id == item.id } },
                        modifier = Modifier.heightIn(min = 148.dp),
                    )
                }

                KeyScribeKeyboardRoot(
                    controller = sandboxController,
                    sessionInfo = sessionInfo,
                    settings = settings,
                    historyRepository = historyRepository,
                    clipboardVault = clipboardVault,
                    expressionRepository = expressionRepository,
                    shortcutsRepository = shortcutsRepository,
                    predictionEngine = predictionEngine,
                    wordContext = extractWordContext(
                        editorValue.text.substring(0, editorValue.selection.min.coerceIn(0, editorValue.text.length))
                    ),
                    requestedMode = requestedKeyboardMode,
                    onClearRequestedMode = onClearRequestedMode,
                    editActions = editActions,
                )
            }
        }
    }
}

@Composable
private fun HeroStatusCard(
    isImeEnabled: Boolean,
    isImeSelected: Boolean,
    onOpenImeSettings: () -> Unit,
    onShowImePicker: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_hero_studio)
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(112.dp)
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(20.dp)),
    ) {
        AsyncImage(
            model = R.drawable.img_hero_studio,
            contentDescription = "KeyScribe AI keyboard banner",
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xEE0B1120),
                            Color(0xBB0B1120),
                            Color(0x330B1120),
                        )
                    )
                )
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (isImeSelected) Icons.Filled.CheckCircle else Icons.Filled.Keyboard,
                        contentDescription = null,
                        tint = if (isImeSelected) Color(0xFF34D399) else Color(0xFF38BDF8),
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = when {
                            isImeSelected -> "ACTIVE SYSTEM KEYBOARD"
                            isImeEnabled -> "ENABLED · READY TO SELECT"
                            else -> "LIVE PLAYGROUND READY"
                        },
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        color = if (isImeSelected) Color(0xFF34D399) else Color(0xFF38BDF8),
                    )
                }
                Text(
                    text = "KeyScribe",
                    fontFamily = DisplayFontFamily,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    text = "Scan · Ink · Math AI · Voice · Trackpad",
                    fontSize = 12.sp,
                    color = Color(0xFFCBD5E1),
                )
            }

            if (!isImeSelected) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF38BDF8))
                        .clickable {
                            if (isImeEnabled) onShowImePicker() else onOpenImeSettings()
                        }
                        .padding(horizontal = 12.dp)
                        .testTag("hero_enable_ime_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isImeEnabled) "Select" else "Enable",
                        fontFamily = DisplayFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF052336),
                    )
                }
            }
        }
    }
}

@Composable
private fun SandboxEditorCard(
    fieldType: SandboxFieldType,
    onFieldTypeChange: (SandboxFieldType) -> Unit,
    editorValue: TextFieldValue,
    onEditorValueChange: (TextFieldValue) -> Unit,
    attachedItems: List<ClipboardItemEntity>,
    onRemoveAttachment: (ClipboardItemEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surface)
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(20.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SandboxFieldType.entries.forEach { type ->
                val selected = fieldType == type
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) colors.primaryContainer else colors.surfaceVariant)
                        .clickable { onFieldTypeChange(type) }
                        .padding(horizontal = 10.dp)
                        .testTag("sandbox_mode_${type.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        type.icon,
                        contentDescription = type.label,
                        tint = if (selected) colors.primary else colors.onSurfaceVariant,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = type.label,
                        fontFamily = DisplayFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) colors.primary else colors.onSurfaceVariant,
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            IconButton(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("KeyScribe", editorValue.text))
                },
            ) {
                Icon(
                    Icons.Filled.ContentCopy,
                    contentDescription = "Copy sandbox text",
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = { onEditorValueChange(TextFieldValue("")) },
            ) {
                Icon(
                    Icons.Filled.Clear,
                    contentDescription = "Clear sandbox text",
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        BasicTextField(
            value = editorValue,
            onValueChange = onEditorValueChange,
            visualTransformation = if (fieldType == SandboxFieldType.PASSWORD) {
                PasswordVisualTransformation()
            } else {
                VisualTransformation.None
            },
            cursorBrush = SolidColor(colors.primary),
            textStyle = TextStyle(
                fontFamily = if (fieldType == SandboxFieldType.MATH) MonoFontFamily else DisplayFontFamily,
                fontSize = 16.sp,
                color = colors.onSurface,
                lineHeight = 23.sp,
            ),
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 76.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.background)
                        .padding(12.dp),
                ) {
                    if (editorValue.text.isEmpty()) {
                        Text(
                            text = when (fieldType) {
                                SandboxFieldType.NOTES -> "Type, slide Spacebar for cursor, dictate with Voice, or sketch in Ink & Math..."
                                SandboxFieldType.MATH -> "Switch the keyboard below to Math to draw & solve messy equations here..."
                                SandboxFieldType.PASSWORD -> "Password mode hides AI, voice & history automatically..."
                            },
                            fontSize = 13.sp,
                            color = colors.onSurfaceVariant.copy(alpha = 0.65f),
                        )
                    }
                    innerTextField()
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sandbox_editor_input"),
        )

        if (attachedItems.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "PASTED ATTACHMENTS (${attachedItems.size})",
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = colors.primary,
                )
                attachedItems.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.background)
                            .border(1.dp, colors.outlineVariant, RoundedCornerShape(10.dp))
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (item.itemType == ClipboardItemType.IMAGE.name && item.localPath.isNotBlank()) {
                            AsyncImage(
                                model = File(item.localPath),
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(6.dp)),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                fontFamily = DisplayFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface,
                            )
                            Text(
                                text = "${formatFileSize(item.sizeBytes)} · ${item.mimeType}",
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onRemoveAttachment(item) }) {
                            Icon(
                                Icons.Filled.Clear,
                                contentDescription = "Remove attachment",
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

fun isKeyScribeEnabled(context: Context): Boolean {
    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        ?: return false
    return runCatching {
        imm.enabledInputMethodList.any { it.packageName == context.packageName }
    }.getOrDefault(false)
}

fun isKeyScribeSelected(context: Context): Boolean {
    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        ?: return false
    return runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            imm.currentInputMethodInfo?.packageName == context.packageName
        } else {
            val defaultIme = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.DEFAULT_INPUT_METHOD,
            ).orEmpty()
            defaultIme.contains(context.packageName)
        }
    }.getOrDefault(false)
}

fun showSystemImePicker(context: Context) {
    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
    imm?.showInputMethodPicker()
}

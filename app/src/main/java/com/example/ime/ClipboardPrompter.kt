package com.example.ime

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPasteGo
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily

/**
 * Snapshot of the system primary clipboard text with privacy metadata.
 */
data class ClipboardSnapshot(
    val text: String,
    val signature: String,
    val isSensitive: Boolean = false,
)

/**
 * Pure formatting and state helpers for the mini clipboard prompter.
 */
object ClipboardPrompterHelper {
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun buildSignature(text: String, timestampMs: Long): String =
        "${text.hashCode()}:$timestampMs"

    fun previewText(snapshot: ClipboardSnapshot, maxChars: Int = 56): String {
        if (snapshot.isSensitive) return "Sensitive clip · tap to paste"
        val compact = snapshot.text.replace(WHITESPACE_REGEX, " ").trim()
        if (compact.length <= maxChars) return compact
        return compact.take(maxChars - 1).trimEnd() + "…"
    }

    fun shouldShow(
        snapshot: ClipboardSnapshot?,
        dismissedSignature: String?,
        isPasswordField: Boolean,
    ): Boolean {
        if (snapshot == null || isPasswordField) return false
        if (snapshot.text.isBlank()) return false
        return snapshot.signature != dismissedSignature
    }

    fun readCurrentClip(context: Context): ClipboardSnapshot? = runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return null
        val clip = cm.primaryClip ?: return null
        if (clip.itemCount <= 0) return null
        val raw = clip.getItemAt(0)?.coerceToText(context)?.toString()?.takeIf { it.isNotBlank() }
            ?: return null
        val desc = clip.description
        val isSensitive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            desc?.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false) == true
        } else {
            false
        }
        val ts = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            desc?.timestamp ?: 0L
        } else {
            0L
        }
        ClipboardSnapshot(
            text = raw,
            signature = buildSignature(raw, ts),
            isSensitive = isSensitive,
        )
    }.getOrNull()
}

@Stable
class ClipboardPrompterState(private val context: Context) {
    var latestClip by mutableStateOf<ClipboardSnapshot?>(null)
        private set
    private var dismissedSignature by mutableStateOf<String?>(null)

    fun refresh(): ClipboardSnapshot? {
        val fresh = ClipboardPrompterHelper.readCurrentClip(context)
        latestClip = fresh
        return fresh
    }

    fun visibleClip(isPasswordField: Boolean): ClipboardSnapshot? {
        val snap = latestClip
        return if (ClipboardPrompterHelper.shouldShow(snap, dismissedSignature, isPasswordField)) {
            snap
        } else {
            null
        }
    }

    fun markPasted(signature: String?) {
        if (!signature.isNullOrBlank()) {
            dismissedSignature = signature
        }
    }

    fun dismiss(signature: String?) {
        if (!signature.isNullOrBlank()) {
            dismissedSignature = signature
        }
    }
}

@Composable
fun rememberClipboardPrompterState(
    context: Context,
    isPasswordField: Boolean,
): ClipboardPrompterState {
    val state = remember(context) { ClipboardPrompterState(context) }

    LaunchedEffect(state, isPasswordField) {
        if (!isPasswordField) {
            state.refresh()
        }
    }

    DisposableEffect(context, state) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val listener = ClipboardManager.OnPrimaryClipChangedListener {
            state.refresh()
        }
        runCatching { cm?.addPrimaryClipChangedListener(listener) }
        onDispose {
            runCatching { cm?.removePrimaryClipChangedListener(listener) }
        }
    }

    return state
}

/**
 * Compact one-tap prompter banner above the keyboard displaying the latest copied text.
 * Disappears automatically after pasting or tapping the dismiss button.
 */
@Composable
fun ClipboardMiniPrompterBar(
    snapshot: ClipboardSnapshot,
    barHeight: Dp = 36.dp,
    onPaste: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val effectiveHeight = barHeight.coerceIn(32.dp, 46.dp)
    val preview = remember(snapshot) { ClipboardPrompterHelper.previewText(snapshot) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(effectiveHeight)
            .background(palette.toolbarBackground)
            .border(0.5.dp, palette.accent.copy(alpha = 0.45f))
            .padding(horizontal = 6.dp, vertical = 3.dp)
            .testTag("clipboard_mini_prompter"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Clickable preview chip that pastes immediately on tap
        Row(
            modifier = Modifier
                .weight(1f)
                .height((effectiveHeight - 6.dp).coerceAtLeast(26.dp))
                .clip(RoundedCornerShape(8.dp))
                .background(palette.accent.copy(alpha = 0.14f))
                .border(0.75.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                .clickable(onClick = onPaste)
                .padding(horizontal = 8.dp)
                .testTag("clipboard_prompter_paste_chip"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = if (snapshot.isSensitive) Icons.Filled.Lock else Icons.Filled.ContentPasteGo,
                contentDescription = "Paste copied text",
                tint = palette.accent,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = preview,
                fontFamily = DisplayFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = palette.keyText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = com.example.data.appStr("action_paste", "PASTE"),
                fontFamily = MonoFontFamily,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = palette.accent,
                maxLines = 1,
            )
        }

        // Dismiss button to hide without pasting
        Box(
            modifier = Modifier
                .widthIn(min = 32.dp)
                .height((effectiveHeight - 6.dp).coerceAtLeast(26.dp))
                .clip(RoundedCornerShape(8.dp))
                .background(palette.keySpecial)
                .clickable(onClick = onDismiss)
                .padding(horizontal = 6.dp)
                .testTag("clipboard_prompter_dismiss"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = com.example.data.appStr("prompter_dismiss_cd", "Dismiss clipboard prompt"),
                tint = palette.keySubText,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

/**
 * Always-mounted fixed-height paste bar slot. Shows the live paste chip when a fresh
 * clipboard item is available, or a calm idle bar when empty/paused to prevent layout jumping.
 */
@Composable
fun PersistentClipboardPrompterBar(
    snapshot: ClipboardSnapshot?,
    isPrivateField: Boolean,
    barHeight: Dp,
    onPaste: () -> Unit,
    onDismiss: (String) -> Unit,
    onOpenDrawer: () -> Unit = {},
    drawerOpen: Boolean = false,
    pinnedCount: Int = 0,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val effectiveHeight = barHeight.coerceIn(26.dp, 46.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(effectiveHeight)
            .background(palette.toolbarBackground.copy(alpha = 0.9f))
            .border(0.5.dp, palette.border.copy(alpha = 0.28f))
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // Dedicated Drawer button directly inside the persistent Paste bar
        Row(
            modifier = Modifier
                .height((effectiveHeight - 6.dp).coerceAtLeast(22.dp))
                .clip(RoundedCornerShape(7.dp))
                .background(if (drawerOpen) palette.accent.copy(alpha = 0.24f) else palette.keySpecial)
                .border(
                    width = 0.7.dp,
                    color = if (drawerOpen) palette.accent else palette.border.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(7.dp),
                )
                .clickable(onClick = onOpenDrawer)
                .padding(horizontal = 7.dp)
                .testTag("clipboard_prompter_drawer_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.ContentPasteGo,
                contentDescription = com.example.data.appStr("drawer_open_cd", "Open clipboard history drawer"),
                tint = if (drawerOpen) palette.accent else palette.keyText,
                modifier = Modifier.size(13.dp),
            )
            if (pinnedCount > 0) {
                Text(
                    text = "$pinnedCount",
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.accent,
                    maxLines = 1,
                )
            }
        }

        if (snapshot != null && !isPrivateField) {
            val preview = remember(snapshot) { ClipboardPrompterHelper.previewText(snapshot) }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height((effectiveHeight - 6.dp).coerceAtLeast(22.dp))
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.accent.copy(alpha = 0.14f))
                    .border(0.75.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    .clickable(onClick = onPaste)
                    .padding(horizontal = 8.dp)
                    .testTag("clipboard_prompter_paste_chip"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = if (snapshot.isSensitive) Icons.Filled.Lock else Icons.Filled.ContentPasteGo,
                    contentDescription = "Paste copied text",
                    tint = palette.accent,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = preview,
                    fontFamily = DisplayFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.keyText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = com.example.data.appStr("action_paste", "PASTE"),
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.accent,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .widthIn(min = 28.dp)
                    .height((effectiveHeight - 6.dp).coerceAtLeast(22.dp))
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.keySpecial)
                    .clickable { onDismiss(snapshot.signature) }
                    .padding(horizontal = 5.dp)
                    .testTag("clipboard_prompter_dismiss"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = com.example.data.appStr("prompter_dismiss_cd", "Dismiss clipboard prompt"),
                    tint = palette.keySubText,
                    modifier = Modifier.size(14.dp),
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height((effectiveHeight - 6.dp).coerceAtLeast(22.dp))
                    .clip(RoundedCornerShape(7.dp))
                    .clickable(onClick = onOpenDrawer)
                    .padding(horizontal = 6.dp)
                    .testTag("clipboard_prompter_idle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = if (isPrivateField) Icons.Filled.Lock else Icons.Filled.ContentPasteGo,
                    contentDescription = null,
                    tint = palette.keySubText.copy(alpha = 0.45f),
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = if (isPrivateField) {
                        com.example.data.appStr("prompter_empty_paused", "Clipboard paused")
                    } else {
                        com.example.data.appStr("prompter_empty_idle", "Clipboard empty")
                    },
                    fontFamily = DisplayFontFamily,
                    fontSize = 11.sp,
                    color = palette.keySubText.copy(alpha = 0.65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

package com.example.media

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.ClipboardItemEntity
import com.example.data.ClipboardItemType
import com.example.data.ClipboardVaultRepository
import java.io.File
import java.io.IOException
import java.util.UUID

private const val MAX_INLINE_SHARE_TEXT_BYTES = 192 * 1024

data class NoteAppTarget(
    val packageName: String,
    val displayName: String,
    val shortLabel: String,
)

/**
 * Discovers installed note-taking apps (Google Keep, Samsung Notes, Notion, OneNote, etc.)
 * via explicit manifest <queries> entries and shares clipboard text or attachments through
 * the Android Sharesheet when a direct note-app shortcut is unavailable.
 */
object NoteAppExporter {

    private val KNOWN_NOTE_APPS = listOf(
        NoteAppTarget("com.google.android.keep", "Google Keep", "Keep"),
        NoteAppTarget("com.samsung.android.app.notes", "Samsung Notes", "Samsung"),
        NoteAppTarget("notion.id", "Notion", "Notion"),
        NoteAppTarget("com.microsoft.office.onenote", "OneNote", "OneNote"),
        NoteAppTarget("md.obsidian", "Obsidian", "Obsidian"),
        NoteAppTarget("com.automattic.simplenote", "Simplenote", "Simplenote"),
        NoteAppTarget("com.evernote", "Evernote", "Evernote"),
        NoteAppTarget("com.socialnmobile.dictapps.notepad.color.note", "ColorNote", "ColorNote"),
    )

    fun getInstalledNoteApps(context: Context): List<NoteAppTarget> {
        val pm = context.packageManager
        return KNOWN_NOTE_APPS.filter { target ->
            val probe = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                setPackage(target.packageName)
            }
            val matches = pm.queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY)
            matches.isNotEmpty()
        }
    }

    fun sendToNoteApp(
        context: Context,
        target: NoteAppTarget,
        title: String,
        body: String,
    ): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage(target.packageName)
            putExtra(Intent.EXTRA_SUBJECT, title.trim())
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun openShareSheet(
        context: Context,
        title: String,
        body: String,
    ): Boolean = runCatching {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title.trim())
            putExtra(Intent.EXTRA_TEXT, body)
        }
        val chooser = Intent.createChooser(send, "Save note to app").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        true
    }.getOrDefault(false)

    fun createClipboardShareIntent(
        context: Context,
        title: String,
        items: List<ClipboardItemEntity>,
        clipboardVault: ClipboardVaultRepository,
    ): Result<Intent> {
        return try {
            Result.success(buildClipboardShareIntent(context, title, items, clipboardVault))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun buildClipboardShareIntent(
        context: Context,
        title: String,
        items: List<ClipboardItemEntity>,
        clipboardVault: ClipboardVaultRepository,
    ): Intent {
        require(items.isNotEmpty()) { "Select at least one clipboard item to export." }

        val attachments = items.filter { it.itemType != ClipboardItemType.TEXT.name }
        val mediaUris = attachments.map { item ->
            clipboardVault.getContentUri(item)
                ?: item.savedUri.takeIf(String::isNotBlank)?.let(Uri::parse)
                ?: throw IllegalStateException("The file for \"${item.title}\" is no longer available.")
        }
        require(mediaUris.all { it.scheme == "content" }) {
            "A selected file cannot be shared securely. Re-import it into the Clipboard Vault and try again."
        }

        val shareText = buildClipboardShareText(items)
        val isLargeTextBundle = shareText.toByteArray(Charsets.UTF_8).size > MAX_INLINE_SHARE_TEXT_BYTES
        val textFileUri = if (isLargeTextBundle) {
            createTextBundleUri(context, shareText)
        } else {
            null
        }
        val attachmentUris = mediaUris + listOfNotNull(textFileUri)
        val attachmentMimeTypes = attachments.map { it.mimeType } +
            if (textFileUri != null) listOf("text/plain") else emptyList()
        val textExtra = if (isLargeTextBundle) {
            "The complete clipboard text bundle is attached as a text file."
        } else {
            shareText
        }
        val subject = if (items.size == 1) {
            items.first().title
        } else {
            "KeyScribe Clipboard (${items.size} items)"
        }
        val send = if (attachmentUris.size <= 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = if (attachmentUris.isEmpty()) {
                    "text/plain"
                } else {
                    attachmentMimeTypes.single()
                        .takeIf { it.contains('/') && !it.startsWith("application/octet-stream") }
                        ?: "*/*"
                }
                attachmentUris.singleOrNull()?.let { uri ->
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = ClipData.newUri(context.contentResolver, subject, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
        } else {
            val mimeTypes = attachmentMimeTypes.map { mimeType ->
                mimeType.takeIf { it.contains('/') && !it.startsWith("application/octet-stream") } ?: "*/*"
            }.distinct()
            val shareMimeType = mimeTypes.singleOrNull() ?: "*/*"
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = shareMimeType
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(attachmentUris))
                clipData = ClipData.newUri(context.contentResolver, subject, attachmentUris.first()).apply {
                    attachmentUris.drop(1).forEach { uri -> addItem(ClipData.Item(uri)) }
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }.apply {
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, textExtra)
        }

        return Intent.createChooser(send, "Send clipboard items to a note app").apply {
            if (attachmentUris.isNotEmpty()) {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    private fun createTextBundleUri(context: Context, body: String): Uri {
        val exportDirectory = File(context.cacheDir, "exports")
        if (!exportDirectory.exists() && !exportDirectory.mkdirs()) {
            throw IOException("Could not prepare a temporary clipboard export.")
        }
        val file = File(exportDirectory, "keyscribe_clipboard_export_${UUID.randomUUID()}.txt")
        try {
            file.writeText(body, Charsets.UTF_8)
            return FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }
}

internal fun buildClipboardShareText(items: List<ClipboardItemEntity>): String {
    if (items.size == 1 && items.first().itemType == ClipboardItemType.TEXT.name) {
        return items.first().textContent
    }

    return items.mapIndexed { index, item ->
        val type = ClipboardItemType.entries.find { it.name == item.itemType } ?: ClipboardItemType.FILE
        val title = item.title.trim().ifBlank { "${type.label} ${index + 1}" }
        val body = if (type == ClipboardItemType.TEXT) {
            item.textContent
        } else {
            "[${type.label} attachment · ${item.mimeType} · ${item.sizeBytes} bytes]"
        }
        "$title\n$body"
    }.joinToString("\n\n")
}

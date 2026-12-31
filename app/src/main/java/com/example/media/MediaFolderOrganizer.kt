package com.example.media

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.data.ClipboardItemEntity
import com.example.data.ClipboardItemType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SavedFolderResult(
    val uri: Uri,
    val displayFolderPath: String,
    val monthBucket: String,
    val dateBucket: String,
    val fileName: String,
)

/**
 * Zero-permission systematic folder organizer using:
 *   KeyScribe / Images|Videos|Files|Notes / YYYY-MM / YYYY-MM-DD /
 * Uses MediaStore RELATIVE_PATH on Android 10+ (API 29+) and app-specific external
 * directories on Android 7–9 so no broad storage permissions are ever requested.
 */
object MediaFolderOrganizer {

    private const val ROOT_FOLDER = "KeyScribe"

    fun monthBucket(timestampMs: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM", Locale.US).format(Date(timestampMs))

    fun dateBucket(timestampMs: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestampMs))

    fun typeFolderName(type: ClipboardItemType): String = when (type) {
        ClipboardItemType.IMAGE -> "Images"
        ClipboardItemType.VIDEO -> "Videos"
        ClipboardItemType.FILE -> "Files"
        ClipboardItemType.TEXT -> "Notes"
    }

    fun relativePathFor(
        type: ClipboardItemType,
        timestampMs: Long = System.currentTimeMillis(),
    ): String {
        val month = monthBucket(timestampMs)
        val day = dateBucket(timestampMs)
        return "$ROOT_FOLDER/${typeFolderName(type)}/$month/$day"
    }

    suspend fun saveClipboardMediaToDateFolder(
        context: Context,
        item: ClipboardItemEntity,
        timestampMs: Long = System.currentTimeMillis(),
    ): Result<SavedFolderResult> = withContext(Dispatchers.IO) {
        val type = ClipboardItemType.entries.find { it.name == item.itemType } ?: ClipboardItemType.FILE
        if (type == ClipboardItemType.TEXT) {
            return@withContext saveTextNoteToDateFolder(
                context = context,
                title = item.title,
                content = item.textContent,
                format = "txt",
                timestampMs = timestampMs,
            )
        }
        val sourceFile = File(item.localPath)
        if (!sourceFile.exists() || sourceFile.length() == 0L) {
            return@withContext Result.failure(IllegalStateException("Local cached file not found."))
        }
        saveFileToDateFolder(
            context = context,
            sourceFile = sourceFile,
            type = type,
            displayName = item.title,
            mimeType = item.mimeType.ifBlank { defaultMimeFor(type) },
            timestampMs = timestampMs,
        )
    }

    suspend fun saveFileToDateFolder(
        context: Context,
        sourceFile: File,
        type: ClipboardItemType,
        displayName: String,
        mimeType: String,
        timestampMs: Long = System.currentTimeMillis(),
    ): Result<SavedFolderResult> = withContext(Dispatchers.IO) {
        try {
            val month = monthBucket(timestampMs)
            val day = dateBucket(timestampMs)
            val typeFolder = typeFolderName(type)
            val logicalPath = "$ROOT_FOLDER/$typeFolder/$month/$day"
            val sanitized = sanitizeFileName(displayName, defaultExtFor(type, mimeType))

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val (collection, baseDir) = when (type) {
                    ClipboardItemType.IMAGE -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to Environment.DIRECTORY_PICTURES
                    ClipboardItemType.VIDEO -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to Environment.DIRECTORY_MOVIES
                    ClipboardItemType.FILE, ClipboardItemType.TEXT -> MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to Environment.DIRECTORY_DOCUMENTS
                }
                val relPath = "$baseDir/$logicalPath"
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, sanitized)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(collection, values)
                    ?: return@withContext Result.failure(IllegalStateException("MediaStore rejected file insert."))
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        sourceFile.inputStream().use { input ->
                            input.copyTo(out, bufferSize = 16 * 1024)
                        }
                    } ?: return@withContext Result.failure(IllegalStateException("Could not open MediaStore stream."))

                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    Result.success(
                        SavedFolderResult(
                            uri = uri,
                            displayFolderPath = logicalPath,
                            monthBucket = month,
                            dateBucket = day,
                            fileName = sanitized,
                        )
                    )
                } catch (e: Exception) {
                    runCatching { resolver.delete(uri, null, null) }
                    Result.failure(e)
                }
            } else {
                val baseDir = when (type) {
                    ClipboardItemType.IMAGE -> context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                    ClipboardItemType.VIDEO -> context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                    ClipboardItemType.FILE, ClipboardItemType.TEXT -> context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
                } ?: context.filesDir
                val targetDir = File(baseDir, logicalPath).apply { mkdirs() }
                val dest = uniqueFile(targetDir, sanitized)
                sourceFile.copyTo(dest, overwrite = false)
                MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf(mimeType), null)
                Result.success(
                    SavedFolderResult(
                        uri = Uri.fromFile(dest),
                        displayFolderPath = logicalPath,
                        monthBucket = month,
                        dateBucket = day,
                        fileName = dest.name,
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveTextNoteToDateFolder(
        context: Context,
        title: String,
        content: String,
        format: String = "txt",
        timestampMs: Long = System.currentTimeMillis(),
    ): Result<SavedFolderResult> = withContext(Dispatchers.IO) {
        val ext = if (format.lowercase() == "md") "md" else "txt"
        val mime = if (ext == "md") "text/markdown" else "text/plain"
        val timeStamp = SimpleDateFormat("HHmmss", Locale.US).format(Date(timestampMs))
        val slug = title.ifBlank { content.lines().firstOrNull().orEmpty() }
            .replace(Regex("[^a-zA-Z0-9_-]+"), "_")
            .trim('_')
            .take(32)
            .ifBlank { "note" }
        val fileName = "${slug}_$timeStamp.$ext"
        val tempFile = File(context.cacheDir, "note_$timeStamp.$ext")
        try {
            val payload = if (ext == "md" && title.isNotBlank()) "# $title\n\n$content\n" else "$content\n"
            tempFile.writeText(payload, Charsets.UTF_8)
            saveFileToDateFolder(
                context = context,
                sourceFile = tempFile,
                type = ClipboardItemType.TEXT,
                displayName = fileName,
                mimeType = mime,
                timestampMs = timestampMs,
            )
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private fun uniqueFile(dir: File, name: String): File {
        val candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var idx = 1
        while (true) {
            val next = File(dir, "${base}_$idx$ext")
            if (!next.exists()) return next
            idx++
        }
    }

    private fun sanitizeFileName(raw: String, fallbackExt: String): String {
        val clean = raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").trim('_').take(80)
        val base = clean.ifBlank { "keyscribe_${System.currentTimeMillis()}" }
        return if (base.contains('.')) base else "$base.$fallbackExt"
    }

    private fun defaultMimeFor(type: ClipboardItemType): String = when (type) {
        ClipboardItemType.IMAGE -> "image/jpeg"
        ClipboardItemType.VIDEO -> "video/mp4"
        ClipboardItemType.TEXT -> "text/plain"
        ClipboardItemType.FILE -> "application/octet-stream"
    }

    private fun defaultExtFor(type: ClipboardItemType, mime: String): String = when {
        mime.contains("gif") -> "gif"
        mime.contains("png") -> "png"
        mime.contains("webp") -> "webp"
        mime.contains("webm") -> "webm"
        mime.contains("quicktime") || mime.contains("mov") -> "mov"
        mime.contains("pdf") -> "pdf"
        type == ClipboardItemType.IMAGE -> "jpg"
        type == ClipboardItemType.VIDEO -> "mp4"
        type == ClipboardItemType.TEXT -> "txt"
        else -> "bin"
    }
}

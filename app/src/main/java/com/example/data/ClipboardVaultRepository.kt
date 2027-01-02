package com.example.data

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private const val TAG = "ClipboardVault"
private const val MAX_FILE_COPY_BYTES = 25L * 1024L * 1024L // 25 MB offline vault cap per non-video item
const val MAX_VIDEO_DOWNLOAD_BYTES = 100L * 1024L * 1024L // 100 MB safety cap for direct video downloads
private const val DEFAULT_TOTAL_VAULT_LIMIT_BYTES = 250L * 1024L * 1024L // 250 MB total vault cap
private const val CAPTURE_MAX_AGE_MS = 24L * 60L * 60L * 1000L

/** Pure quota policy kept separate so aggregate-limit edge cases can be unit-tested. */
internal fun canFitVaultQuota(
    currentBytes: Long,
    incomingBytes: Long,
    totalLimitBytes: Long,
    reclaimableBytes: Long,
): Boolean {
    if (incomingBytes < 0L || totalLimitBytes < 0L) return false
    val current = currentBytes.coerceAtLeast(0L)
    val reclaimable = reclaimableBytes.coerceIn(0L, current)
    val remainingBytes = current - reclaimable
    return remainingBytes <= totalLimitBytes && incomingBytes <= totalLimitBytes - remainingBytes
}

sealed interface ClipboardReadResult {
    data class Text(val value: String) : ClipboardReadResult
    data object SensitiveBlocked : ClipboardReadResult
    data object Empty : ClipboardReadResult
}

/**
 * Pure helper controlling Gboard-style clipboard history capture and deduplication.
 * Returns Skip when disabled/sensitive/blank, BumpExisting to promote a duplicate,
 * or InsertNew to persist a fresh snippet.
 */
object ClipboardAutoSavePolicy {
    sealed interface Action {
        data object Skip : Action
        data class BumpExisting(val id: Long) : Action
        data class InsertNew(val cleanText: String) : Action
    }

    fun decide(
        rawText: String,
        historyEnabled: Boolean,
        isSensitive: Boolean,
        existingMatchId: Long?,
    ): Action {
        if (!historyEnabled || isSensitive) return Action.Skip
        val clean = rawText.trim()
        if (clean.isEmpty()) return Action.Skip
        return if (existingMatchId != null && existingMatchId > 0L) {
            Action.BumpExisting(existingMatchId)
        } else {
            Action.InsertNew(clean)
        }
    }
}

class ClipboardVaultRepository(
    private val context: Context,
    private val dao: ClipboardDao,
) {
    val allItems: Flow<List<ClipboardItemEntity>> = dao.observeAll().map { list ->
        list.map(::decryptItem)
    }
    val recentItems: Flow<List<ClipboardItemEntity>> = dao.observeRecent(30).map { list ->
        list.map(::decryptItem)
    }

    private val vaultDir: File
        get() = File(context.filesDir, "clipboard_vault").apply { if (!exists()) mkdirs() }

    private val capturesDir: File
        get() = File(context.cacheDir, "captures").apply { if (!exists()) mkdirs() }

    private fun decryptItem(item: ClipboardItemEntity): ClipboardItemEntity {
        if (item.itemType != ClipboardItemType.TEXT.name || !VaultCrypto.isEncryptedForStorage(item.textContent)) {
            return item
        }
        return item.copy(textContent = VaultCrypto.decryptIfEncrypted(item.textContent))
    }

    private suspend fun findExistingTextMatch(cleanPlainText: String): ClipboardItemEntity? {
        val exact = dao.findLatestByText(cleanPlainText)
        if (exact != null) return exact
        return dao.getAllSnapshot().firstOrNull { entity ->
            entity.itemType == ClipboardItemType.TEXT.name &&
                VaultCrypto.isEncryptedForStorage(entity.textContent) &&
                VaultCrypto.decryptIfEncrypted(entity.textContent) == cleanPlainText
        }
    }

    suspend fun saveText(text: String, title: String = "", pinned: Boolean = false) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val existing = findExistingTextMatch(clean)
        if (existing != null) {
            dao.touchTimestamp(existing.id, System.currentTimeMillis())
            if (pinned && !existing.isPinned) {
                dao.setPinned(existing.id, true)
            }
            return
        }
        dao.insert(
            ClipboardItemEntity(
                itemType = ClipboardItemType.TEXT.name,
                title = title.ifBlank { SmartClipboardClassifier.smartTitle(clean) },
                textContent = VaultCrypto.encryptForStorage(clean),
                mimeType = "text/plain",
                sizeBytes = clean.toByteArray(Charsets.UTF_8).size.toLong(),
                isPinned = pinned,
            )
        )
    }

    suspend fun saveTextAuto(
        rawText: String,
        historyEnabled: Boolean,
        isSensitive: Boolean = false,
    ): Boolean {
        if (!historyEnabled || isSensitive) return false
        val clean = rawText.trim()
        if (clean.isEmpty()) return false
        val existing = findExistingTextMatch(clean)
        return when (
            val action = ClipboardAutoSavePolicy.decide(
                rawText = clean,
                historyEnabled = historyEnabled,
                isSensitive = isSensitive,
                existingMatchId = existing?.id,
            )
        ) {
            ClipboardAutoSavePolicy.Action.Skip -> false
            is ClipboardAutoSavePolicy.Action.BumpExisting -> {
                dao.touchTimestamp(action.id, System.currentTimeMillis())
                true
            }
            is ClipboardAutoSavePolicy.Action.InsertNew -> {
                dao.insert(
                    ClipboardItemEntity(
                        itemType = ClipboardItemType.TEXT.name,
                        title = SmartClipboardClassifier.smartTitle(action.cleanText),
                        textContent = VaultCrypto.encryptForStorage(action.cleanText),
                        mimeType = "text/plain",
                        sizeBytes = action.cleanText.toByteArray(Charsets.UTF_8).size.toLong(),
                        isPinned = false,
                    )
                )
                true
            }
        }
    }

    suspend fun importLocalFile(
        sourceFile: File,
        displayName: String,
        mimeType: String,
        itemType: ClipboardItemType,
        totalLimitMb: Int = 250,
    ): Result<ClipboardItemEntity> = withContext(Dispatchers.IO) {
        try {
            if (!sourceFile.exists()) {
                return@withContext Result.failure(IllegalStateException("Source file missing."))
            }
            val fileSize = sourceFile.length()
            val maxBytes = if (itemType == ClipboardItemType.VIDEO) MAX_VIDEO_DOWNLOAD_BYTES else MAX_FILE_COPY_BYTES
            if (fileSize > maxBytes) {
                return@withContext Result.failure(
                    IllegalArgumentException(
                        if (itemType == ClipboardItemType.VIDEO) {
                            "Video exceeds 100 MB download safety cap."
                        } else {
                            "File exceeds 25 MB offline clipboard limit."
                        }
                    )
                )
            }
            val quotaAvailable = enforceTotalQuota(
                incomingBytes = fileSize,
                totalLimitBytes = totalLimitMb.coerceIn(50, 2000) * 1024L * 1024L,
            )
            if (!quotaAvailable) {
                return@withContext Result.failure(IllegalStateException("Clipboard vault quota is full. Remove an item or increase the quota."))
            }
            val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").takeLast(64)
            val destFile = File(vaultDir, "${UUID.randomUUID().toString().take(8)}_$safeName")
            sourceFile.copyTo(destFile, overwrite = true)
            val entity = ClipboardItemEntity(
                itemType = itemType.name,
                title = displayName,
                localPath = destFile.absolutePath,
                mimeType = mimeType,
                sizeBytes = destFile.length(),
                isPinned = false,
                saveState = ClipboardSaveState.STAGED,
            )
            val id = dao.insert(entity)
            Result.success(entity.copy(id = id))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to import local file into vault", e)
            Result.failure(e)
        }
    }

    suspend fun insertDownloadedMedia(
        vaultFile: File,
        displayName: String,
        mimeType: String,
        itemType: ClipboardItemType,
        sourceUrl: String,
        durationMs: Long = 0L,
        totalLimitMb: Int = 250,
    ): Result<ClipboardItemEntity> = withContext(Dispatchers.IO) {
        try {
            if (!vaultFile.exists()) {
                return@withContext Result.failure(IllegalStateException("Downloaded file missing."))
            }
            val size = vaultFile.length()
            val quotaAvailable = enforceTotalQuota(
                incomingBytes = size,
                totalLimitBytes = totalLimitMb.coerceIn(50, 2000) * 1024L * 1024L,
            )
            if (!quotaAvailable) {
                vaultFile.delete()
                return@withContext Result.failure(IllegalStateException("Clipboard vault quota is full. Remove an item or increase the quota."))
            }
            val entity = ClipboardItemEntity(
                itemType = itemType.name,
                title = displayName,
                localPath = vaultFile.absolutePath,
                mimeType = mimeType,
                sizeBytes = size,
                isPinned = false,
                sourceUrl = sourceUrl,
                saveState = ClipboardSaveState.STAGED,
                durationMs = durationMs,
            )
            val id = dao.insert(entity)
            Result.success(entity.copy(id = id))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to stage downloaded media", e)
            Result.failure(e)
        }
    }

    fun allocateVaultFile(displayName: String): File {
        val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").takeLast(64)
            .ifBlank { "media_${System.currentTimeMillis()}" }
        return File(vaultDir, "${UUID.randomUUID().toString().take(8)}_$safeName")
    }

    suspend fun markSavedToFolder(
        itemId: Long,
        folderPath: String,
        savedUri: String,
        monthBucket: String,
        dateBucket: String,
    ) = withContext(Dispatchers.IO) {
        dao.updateSavedInfo(
            id = itemId,
            folderPath = folderPath,
            savedUri = savedUri,
            monthBucket = monthBucket,
            dateBucket = dateBucket,
            saveState = ClipboardSaveState.SAVED,
        )
    }

    suspend fun importUri(
        sourceUri: Uri,
        forcedType: ClipboardItemType? = null,
        totalLimitMb: Int = 250,
    ): Result<ClipboardItemEntity> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val detectedMime = resolver.getType(sourceUri) ?: "application/octet-stream"
            val itemType = forcedType ?: when {
                detectedMime.startsWith("image/") -> ClipboardItemType.IMAGE
                detectedMime.startsWith("video/") -> ClipboardItemType.VIDEO
                else -> ClipboardItemType.FILE
            }
            val maxBytes = if (itemType == ClipboardItemType.VIDEO) MAX_VIDEO_DOWNLOAD_BYTES else MAX_FILE_COPY_BYTES

            var displayName = when (itemType) {
                ClipboardItemType.IMAGE -> "clipboard_image.jpg"
                ClipboardItemType.VIDEO -> "clipboard_video.mp4"
                else -> "clipboard_file"
            }
            var reportedSize = 0L
            resolver.query(sourceUri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) displayName = cursor.getString(nameIdx)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) reportedSize = cursor.getLong(sizeIdx)
                    }
                }

            if (reportedSize > maxBytes) {
                return@withContext Result.failure(
                    IllegalArgumentException(
                        if (itemType == ClipboardItemType.VIDEO) {
                            "Video exceeds 100 MB safety cap."
                        } else {
                            "File exceeds 25 MB offline clipboard limit."
                        }
                    )
                )
            }

            // Provider-reported sizes are advisory and may be absent or inaccurate.
            // Enforce the aggregate quota again using the actual copied byte count below.
            val destFile = allocateVaultFile(displayName)

            var totalCopied = 0L
            resolver.openInputStream(sourceUri)?.use { input ->
                destFile.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var read = input.read(buffer)
                    while (read != -1) {
                        totalCopied += read
                        if (totalCopied > maxBytes) {
                            destFile.delete()
                            return@withContext Result.failure(
                                IllegalArgumentException(
                                    if (itemType == ClipboardItemType.VIDEO) {
                                        "Video exceeds 100 MB safety cap."
                                    } else {
                                        "File exceeds 25 MB offline clipboard limit."
                                    }
                                )
                            )
                        }
                        output.write(buffer, 0, read)
                        read = input.read(buffer)
                    }
                }
            } ?: return@withContext Result.failure(IllegalStateException("Could not open selected file."))

            val quotaAvailable = enforceTotalQuota(
                incomingBytes = totalCopied,
                totalLimitBytes = totalLimitMb.coerceIn(50, 2000) * 1024L * 1024L,
            )
            if (!quotaAvailable) {
                destFile.delete()
                return@withContext Result.failure(IllegalStateException("Clipboard vault quota is full. Remove an item or increase the quota."))
            }

            val durationMs = if (itemType == ClipboardItemType.VIDEO) {
                readVideoDurationMs(destFile)
            } else {
                0L
            }

            val entity = ClipboardItemEntity(
                itemType = itemType.name,
                title = displayName,
                localPath = destFile.absolutePath,
                mimeType = detectedMime,
                sizeBytes = totalCopied,
                isPinned = false,
                saveState = ClipboardSaveState.STAGED,
                durationMs = durationMs,
            )
            val id = dao.insert(entity)
            Result.success(entity.copy(id = id))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to import URI into offline clipboard vault", e)
            Result.failure(e)
        }
    }

    private fun readVideoDurationMs(file: File): Long = runCatching {
        val retriever = android.media.MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrDefault(0L)

    private suspend fun enforceTotalQuota(
        incomingBytes: Long,
        totalLimitBytes: Long = DEFAULT_TOTAL_VAULT_LIMIT_BYTES,
    ): Boolean {
        val snapshot = dao.getAllSnapshot()
        var currentBytes = snapshot.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        if (currentBytes + incomingBytes <= totalLimitBytes) return true

        // Prune oldest unpinned items first until within quota
        val unpinnedOldest = snapshot
            .filter { !it.isPinned }
            .sortedBy { it.createdAt }

        // Do not evict existing data if even deleting every unpinned item cannot
        // make room for the incoming item (for example, when pinned items fill the vault).
        val reclaimableBytes = unpinnedOldest.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        if (!canFitVaultQuota(currentBytes, incomingBytes, totalLimitBytes, reclaimableBytes)) return false

        for (item in unpinnedOldest) {
            if (currentBytes + incomingBytes <= totalLimitBytes) break
            if (item.localPath.isNotBlank()) {
                runCatching { File(item.localPath).delete() }
            }
            dao.delete(item)
            currentBytes -= item.sizeBytes.coerceAtLeast(0L)
        }
        return currentBytes + incomingBytes <= totalLimitBytes
    }

    suspend fun sweepOrphansAndStaleCaptures() = withContext(Dispatchers.IO) {
        runCatching {
            val activePaths = dao.getAllSnapshot()
                .mapNotNull { it.localPath.takeIf(String::isNotBlank) }
                .toSet()
            vaultDir.listFiles()?.forEach { file ->
                if (file.isFile && file.absolutePath !in activePaths) {
                    file.delete()
                }
            }
            val now = System.currentTimeMillis()
            capturesDir.listFiles()?.forEach { file ->
                if (file.isFile && now - file.lastModified() > CAPTURE_MAX_AGE_MS) {
                    file.delete()
                }
            }
        }
    }

    suspend fun getTotalVaultBytes(): Long = withContext(Dispatchers.IO) {
        dao.getAllSnapshot().sumOf { it.sizeBytes.coerceAtLeast(0L) }
    }

    suspend fun togglePin(item: ClipboardItemEntity) {
        dao.setPinned(item.id, !item.isPinned)
    }

    suspend fun touchClip(id: Long) {
        if (id > 0L) {
            dao.touchTimestamp(id, System.currentTimeMillis())
        }
    }

    suspend fun updateTextSnippet(
        item: ClipboardItemEntity,
        newText: String,
        isPinned: Boolean = item.isPinned,
    ): Boolean = withContext(Dispatchers.IO) {
        val clean = newText.trim()
        if (clean.isEmpty()) return@withContext false
        val updated = item.copy(
            itemType = ClipboardItemType.TEXT.name,
            title = SmartClipboardClassifier.smartTitle(clean),
            textContent = VaultCrypto.encryptForStorage(clean),
            mimeType = "text/plain",
            sizeBytes = clean.toByteArray(Charsets.UTF_8).size.toLong(),
            isPinned = isPinned,
            createdAt = System.currentTimeMillis(),
        )
        dao.insert(updated)
        true
    }

    suspend fun delete(item: ClipboardItemEntity, deleteSavedCopy: Boolean = false) = withContext(Dispatchers.IO) {
        if (item.localPath.isNotBlank()) {
            runCatching { File(item.localPath).delete() }
        }
        if (deleteSavedCopy && item.savedUri.isNotBlank()) {
            runCatching {
                context.contentResolver.delete(Uri.parse(item.savedUri), null, null)
            }
        }
        dao.delete(item)
    }

    suspend fun restore(item: ClipboardItemEntity): Long = withContext(Dispatchers.IO) {
        val secured = if (item.itemType == ClipboardItemType.TEXT.name && item.textContent.isNotEmpty()) {
            item.copy(textContent = VaultCrypto.encryptForStorage(item.textContent))
        } else {
            item
        }
        dao.insert(secured)
    }

    suspend fun clearUnpinned() = withContext(Dispatchers.IO) {
        val snapshot = dao.getAllSnapshot()
        snapshot.filter { !it.isPinned && it.localPath.isNotBlank() }.forEach {
            runCatching { File(it.localPath).delete() }
        }
        dao.clearUnpinned()
        sweepOrphansAndStaleCaptures()
    }

    suspend fun getAllSnapshot(): List<ClipboardItemEntity> = dao.getAllSnapshot().map(::decryptItem)

    fun getContentUri(item: ClipboardItemEntity): Uri? {
        if (item.localPath.isBlank()) return null
        val file = File(item.localPath)
        if (!file.exists()) return null
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
    }

    fun getCaptureContentUri(file: File): Uri? {
        if (!file.exists()) return null
        return runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
    }

    fun copyItemToSystemClipboard(item: ClipboardItemEntity, markSensitive: Boolean = false): Boolean {
        return try {
            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
            val clip = if (item.itemType == ClipboardItemType.TEXT.name) {
                ClipData.newPlainText(item.title, VaultCrypto.decryptIfEncrypted(item.textContent))
            } else {
                val uri = getContentUri(item) ?: return false
                ClipData.newUri(context.contentResolver, item.title, uri)
            }
            if (markSensitive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                clip.description.extras = PersistableBundle().apply {
                    putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                }
            }
            cb.setPrimaryClip(clip)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed copying clipboard vault item to system clipboard", e)
            false
        }
    }

    fun captureFromSystemClipboardDetailed(): ClipboardReadResult {
        return try {
            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return ClipboardReadResult.Empty
            val desc = cb.primaryClipDescription
            if (desc != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val isSensitive = desc.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false) == true
                if (isSensitive) {
                    return ClipboardReadResult.SensitiveBlocked
                }
            }
            val clip = cb.primaryClip ?: return ClipboardReadResult.Empty
            if (clip.itemCount == 0) return ClipboardReadResult.Empty
            val text = clip.getItemAt(0).coerceToText(context)?.toString()?.takeIf { it.isNotBlank() }
            if (text != null) ClipboardReadResult.Text(text) else ClipboardReadResult.Empty
        } catch (_: Exception) {
            ClipboardReadResult.Empty
        }
    }

    fun captureFromSystemClipboard(): String? {
        return when (val r = captureFromSystemClipboardDetailed()) {
            is ClipboardReadResult.Text -> r.value
            else -> null
        }
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format("%.2f MB", mb)
}

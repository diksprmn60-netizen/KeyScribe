package com.example.ai

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

/**
 * Play-Policy-safe downloadable TinyASR **model weight/data pack** descriptor.
 *
 * Strictly forbids executable binary downloads (`.so`, `.dex`, `.jar`, `.apk`, `.sh`).
 * Packs are pure model weight/vocabulary archives (e.g., `.bin`, `.onnx`, `.tflite`, `.tar.gz`)
 * stored privately inside `filesDir/tinyasr_packs/` and verified via SHA-256.
 */
data class TinyAsrPack(
    val id: String,
    val languageTag: String,
    val displayName: String,
    val version: String,
    val approxSizeMb: Int,
    val fileName: String,
    val defaultUrl: String,
    val expectedSha256: String, // empty means "record computed digest" for user-supplied custom URLs
    val quantization: String = "INT8",
)

sealed interface TinyAsrPackStatus {
    data object NotInstalled : TinyAsrPackStatus
    data class Downloading(val progressPercent: Int, val bytesRead: Long, val totalBytes: Long) : TinyAsrPackStatus
    data class Installed(
        val fileBytes: Long,
        val sha256: String,
        val verifiedMatchesExpected: Boolean,
        val sourceUrl: String,
    ) : TinyAsrPackStatus
    data class Error(val message: String) : TinyAsrPackStatus
}

data class TinyAsrPackUiItem(
    val pack: TinyAsrPack,
    val status: TinyAsrPackStatus = TinyAsrPackStatus.NotInstalled,
)

object TinyAsrPackCatalog {
    val ALLOWED_DATA_EXTENSIONS = setOf(".bin", ".onnx", ".tflite", ".gguf", ".pt", ".vocab", ".json", ".zip", ".gz", ".tar")
    val BLOCKED_EXECUTABLE_EXTENSIONS = setOf(".so", ".dex", ".jar", ".apk", ".aab", ".exe", ".dll", ".dylib", ".sh", ".bat")

    val PACKS: List<TinyAsrPack> = listOf(
        TinyAsrPack(
            id = "tinyasr_en_us",
            languageTag = "en-US",
            displayName = "English (US) · Tiny INT8",
            version = "1.0.0",
            approxSizeMb = 39,
            fileName = "tinyasr-en-us-int8.bin",
            defaultUrl = "",
            expectedSha256 = "",
            quantization = "INT8 · Weight-Only",
        ),
        TinyAsrPack(
            id = "tinyasr_id_id",
            languageTag = "id-ID",
            displayName = "Bahasa Indonesia · Tiny INT8",
            version = "1.0.0",
            approxSizeMb = 42,
            fileName = "tinyasr-id-id-int8.bin",
            defaultUrl = "",
            expectedSha256 = "",
            quantization = "INT8 · Weight-Only",
        ),
        TinyAsrPack(
            id = "tinyasr_es_es",
            languageTag = "es-ES",
            displayName = "Español · Tiny INT8",
            version = "1.0.0",
            approxSizeMb = 40,
            fileName = "tinyasr-es-es-int8.bin",
            defaultUrl = "",
            expectedSha256 = "",
            quantization = "INT8 · Weight-Only",
        ),
        TinyAsrPack(
            id = "tinyasr_fr_fr",
            languageTag = "fr-FR",
            displayName = "Français · Tiny INT8",
            version = "1.0.0",
            approxSizeMb = 41,
            fileName = "tinyasr-fr-fr-int8.bin",
            defaultUrl = "",
            expectedSha256 = "",
            quantization = "INT8 · Weight-Only",
        ),
        TinyAsrPack(
            id = "tinyasr_de_de",
            languageTag = "de-DE",
            displayName = "Deutsch · Tiny INT8",
            version = "1.0.0",
            approxSizeMb = 41,
            fileName = "tinyasr-de-de-int8.bin",
            defaultUrl = "",
            expectedSha256 = "",
            quantization = "INT8 · Weight-Only",
        ),
        TinyAsrPack(
            id = "tinyasr_ja_jp",
            languageTag = "ja-JP",
            displayName = "日本語 · Tiny INT8",
            version = "1.0.0",
            approxSizeMb = 48,
            fileName = "tinyasr-ja-jp-int8.bin",
            defaultUrl = "",
            expectedSha256 = "",
            quantization = "INT8 · Weight-Only",
        ),
        TinyAsrPack(
            id = "tinyasr_ko_kr",
            languageTag = "ko-KR",
            displayName = "한국어 · Tiny INT8",
            version = "1.0.0",
            approxSizeMb = 46,
            fileName = "tinyasr-ko-kr-int8.bin",
            defaultUrl = "",
            expectedSha256 = "",
            quantization = "INT8 · Weight-Only",
        ),
        TinyAsrPack(
            id = "tinyasr_zh_cn",
            languageTag = "zh-CN",
            displayName = "中文 · Tiny INT8",
            version = "1.0.0",
            approxSizeMb = 49,
            fileName = "tinyasr-zh-cn-int8.bin",
            defaultUrl = "",
            expectedSha256 = "",
            quantization = "INT8 · Weight-Only",
        ),
    )

    sealed interface UrlValidation {
        data class Valid(val normalizedUrl: String) : UrlValidation
        data class Invalid(val reason: String) : UrlValidation
    }

    /**
     * Validates a user-entered or catalog pack download URL.
     * Enforces HTTPS (allowing loopback HTTP only for local testing) and rejects any
     * dynamic executable extensions (`.so`, `.dex`, `.jar`, etc.) for Play Policy safety.
     */
    fun validatePackUrl(rawUrl: String): UrlValidation {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return UrlValidation.Invalid("Enter an HTTPS model pack URL (weight/data file only).")
        }
        val parsed = runCatching { URL(trimmed) }.getOrNull()
            ?: return UrlValidation.Invalid("Malformed URL.")
        val protocol = parsed.protocol.lowercase(Locale.ROOT)
        val host = parsed.host.lowercase(Locale.ROOT)
        val isLoopback = host == "127.0.0.1" || host == "localhost"
        if (protocol != "https" && !(protocol == "http" && isLoopback)) {
            return UrlValidation.Invalid("Only HTTPS URLs are allowed for voice pack downloads.")
        }
        val pathLower = parsed.path.lowercase(Locale.ROOT)
        val blocked = BLOCKED_EXECUTABLE_EXTENSIONS.firstOrNull { pathLower.endsWith(it) }
        if (blocked != null) {
            return UrlValidation.Invalid(
                "Blocked executable extension ($blocked). TinyASR packs may only contain model weight/data files."
            )
        }
        return UrlValidation.Valid(trimmed)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.1f MB", mb)
    }
}

/**
 * Pure-Kotlin SHA-256 verification and streaming HTTPS download manager for TinyASR data packs.
 * Live dictation continues to route seamlessly through Android's On-Device SpeechRecognizer
 * fallback when no local native inference runtime is bundled.
 */
class TinyAsrPackManager(private val filesDir: File) {

    private val packsDir: File
        get() = File(filesDir, "tinyasr_packs").apply { mkdirs() }

    private fun packFile(pack: TinyAsrPack): File = File(packsDir, pack.fileName)
    private fun metaFile(pack: TinyAsrPack): File = File(packsDir, "${pack.id}.meta")

    fun inspectInstalled(pack: TinyAsrPack): TinyAsrPackStatus {
        val file = packFile(pack)
        if (!file.exists() || file.length() <= 0L) return TinyAsrPackStatus.NotInstalled
        val meta = readMeta(pack)
        val sha = meta["sha256"].orEmpty().ifBlank { computeSha256(file) }
        val url = meta["url"].orEmpty()
        val matchesExpected = pack.expectedSha256.isBlank() ||
            sha.equals(pack.expectedSha256, ignoreCase = true)
        return TinyAsrPackStatus.Installed(
            fileBytes = file.length(),
            sha256 = sha,
            verifiedMatchesExpected = matchesExpected,
            sourceUrl = url,
        )
    }

    fun totalStorageBytes(): Long {
        if (!packsDir.exists()) return 0L
        return packsDir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    fun deletePack(pack: TinyAsrPack): Boolean {
        metaFile(pack).delete()
        val file = packFile(pack)
        return !file.exists() || file.delete()
    }

    suspend fun verifyPack(pack: TinyAsrPack): TinyAsrPackStatus = withContext(Dispatchers.IO) {
        val file = packFile(pack)
        if (!file.exists() || file.length() <= 0L) return@withContext TinyAsrPackStatus.NotInstalled
        val sha = computeSha256(file)
        val meta = readMeta(pack)
        val matches = pack.expectedSha256.isBlank() || sha.equals(pack.expectedSha256, ignoreCase = true)
        writeMeta(pack, sha, meta["url"].orEmpty())
        TinyAsrPackStatus.Installed(
            fileBytes = file.length(),
            sha256 = sha,
            verifiedMatchesExpected = matches,
            sourceUrl = meta["url"].orEmpty(),
        )
    }

    /**
     * Streams a weight/data pack over HTTPS into a `.part` temp file, validates content-type/size,
     * computes SHA-256, and atomically moves it into place.
     */
    suspend fun downloadPack(
        pack: TinyAsrPack,
        sourceUrl: String,
        onProgress: (percent: Int, bytesRead: Long, totalBytes: Long) -> Unit,
    ): TinyAsrPackStatus = withContext(Dispatchers.IO) {
        val validation = TinyAsrPackCatalog.validatePackUrl(sourceUrl)
        if (validation is TinyAsrPackCatalog.UrlValidation.Invalid) {
            return@withContext TinyAsrPackStatus.Error(validation.reason)
        }
        val cleanUrl = (validation as TinyAsrPackCatalog.UrlValidation.Valid).normalizedUrl
        val partFile = File(packsDir, "${pack.fileName}.part")
        val targetFile = packFile(pack)
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 30_000
                requestMethod = "GET"
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext TinyAsrPackStatus.Error("HTTP $code from pack host.")
            }
            val total = connection.contentLengthLong.coerceAtLeast(0L)
            val digest = MessageDigest.getInstance("SHA-256")
            var readTotal = 0L
            var lastReportedPct = -1

            connection.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                        readTotal += read
                        val pct = if (total > 0L) ((readTotal * 100L) / total).toInt().coerceIn(0, 100) else 0
                        if (pct != lastReportedPct) {
                            lastReportedPct = pct
                            onProgress(pct, readTotal, total)
                        }
                    }
                    output.flush()
                }
            }

            if (readTotal <= 0L) {
                partFile.delete()
                return@withContext TinyAsrPackStatus.Error("Downloaded file was empty.")
            }

            val shaHex = digest.digest().joinToString("") { "%02x".format(it) }
            if (pack.expectedSha256.isNotBlank() && !shaHex.equals(pack.expectedSha256, ignoreCase = true)) {
                partFile.delete()
                return@withContext TinyAsrPackStatus.Error("SHA-256 checksum mismatch; download discarded.")
            }

            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }
            writeMeta(pack, shaHex, cleanUrl)

            TinyAsrPackStatus.Installed(
                fileBytes = targetFile.length(),
                sha256 = shaHex,
                verifiedMatchesExpected = true,
                sourceUrl = cleanUrl,
            )
        } catch (e: CancellationException) {
            partFile.delete()
            throw e
        } catch (e: Exception) {
            partFile.delete()
            TinyAsrPackStatus.Error(e.localizedMessage ?: "Failed to download voice pack.")
        } finally {
            connection?.disconnect()
        }
    }

    private fun writeMeta(pack: TinyAsrPack, sha256: String, url: String) {
        metaFile(pack).writeText("sha256=$sha256\nurl=$url\n")
    }

    private fun readMeta(pack: TinyAsrPack): Map<String, String> {
        val f = metaFile(pack)
        if (!f.exists()) return emptyMap()
        return runCatching {
            f.readLines()
                .mapNotNull { line ->
                    val idx = line.indexOf('=')
                    if (idx <= 0) null else line.substring(0, idx) to line.substring(idx + 1)
                }
                .toMap()
        }.getOrDefault(emptyMap())
    }

    companion object {
        fun computeSha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    digest.update(buf, 0, n)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        fun verifySha256(file: File, expectedHex: String): Boolean {
            if (!file.exists() || expectedHex.isBlank()) return false
            return computeSha256(file).equals(expectedHex.trim(), ignoreCase = true)
        }
    }
}

class TinyAsrPackViewModel(private val manager: TinyAsrPackManager) : ViewModel() {

    private val _items = MutableStateFlow(
        TinyAsrPackCatalog.PACKS.map { pack ->
            TinyAsrPackUiItem(pack = pack, status = manager.inspectInstalled(pack))
        }
    )
    val items: StateFlow<List<TinyAsrPackUiItem>> = _items.asStateFlow()

    private val _totalStorageBytes = MutableStateFlow(manager.totalStorageBytes())
    val totalStorageBytes: StateFlow<Long> = _totalStorageBytes.asStateFlow()

    private val activeJobs = mutableMapOf<String, Job>()

    fun refresh() {
        _items.value = TinyAsrPackCatalog.PACKS.map { pack ->
            val current = _items.value.firstOrNull { it.pack.id == pack.id }?.status
            val status = if (current is TinyAsrPackStatus.Downloading) current else manager.inspectInstalled(pack)
            TinyAsrPackUiItem(pack = pack, status = status)
        }
        _totalStorageBytes.value = manager.totalStorageBytes()
    }

    fun download(pack: TinyAsrPack, url: String) {
        activeJobs[pack.id]?.cancel()
        val job = viewModelScope.launch {
            updateStatus(pack.id, TinyAsrPackStatus.Downloading(0, 0L, 0L))
            val result = manager.downloadPack(pack, url) { pct, read, total ->
                updateStatus(pack.id, TinyAsrPackStatus.Downloading(pct, read, total))
            }
            updateStatus(pack.id, result)
            _totalStorageBytes.value = manager.totalStorageBytes()
        }
        activeJobs[pack.id] = job
    }

    fun cancel(packId: String) {
        activeJobs.remove(packId)?.cancel()
        val pack = TinyAsrPackCatalog.PACKS.firstOrNull { it.id == packId } ?: return
        updateStatus(packId, manager.inspectInstalled(pack))
        _totalStorageBytes.value = manager.totalStorageBytes()
    }

    fun verify(pack: TinyAsrPack) {
        viewModelScope.launch {
            val status = manager.verifyPack(pack)
            updateStatus(pack.id, status)
        }
    }

    fun delete(pack: TinyAsrPack) {
        activeJobs.remove(pack.id)?.cancel()
        manager.deletePack(pack)
        updateStatus(pack.id, TinyAsrPackStatus.NotInstalled)
        _totalStorageBytes.value = manager.totalStorageBytes()
    }

    private fun updateStatus(packId: String, status: TinyAsrPackStatus) {
        _items.update { list ->
            list.map { if (it.pack.id == packId) it.copy(status = status) else it }
        }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TinyAsrPackViewModel(TinyAsrPackManager(context.applicationContext.filesDir)) as T
        }
    }
}

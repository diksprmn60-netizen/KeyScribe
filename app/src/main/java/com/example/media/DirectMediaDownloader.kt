package com.example.media

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.example.data.ClipboardItemEntity
import com.example.data.ClipboardItemType
import com.example.data.ClipboardVaultRepository
import com.example.data.MAX_VIDEO_DOWNLOAD_BYTES
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URL

private const val MAX_IMAGE_OR_FILE_BYTES = 25L * 1024L * 1024L
private const val MAX_REDIRECTS = 4

sealed interface MediaDownloadState {
    data object Idle : MediaDownloadState
    data class Downloading(
        val url: String,
        val bytesRead: Long,
        val totalBytes: Long,
        val detectedType: ClipboardItemType?,
    ) : MediaDownloadState {
        val progress: Float?
            get() = if (totalBytes > 0L) (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
    }
    data class Completed(val item: ClipboardItemEntity, val autoSavedFolder: String? = null) : MediaDownloadState
    data object Cancelled : MediaDownloadState
    data class Error(val message: String) : MediaDownloadState
}

/**
 * Play-compliant direct HTTPS media downloader (images, GIFs, videos) that streams
 * validated files straight into KeyScribe's Clipboard Vault staging area.
 * Does NOT support DRM or social/streaming platform scraping.
 */
class DirectMediaDownloader(
    private val context: Context,
    private val vault: ClipboardVaultRepository,
) {
    private val _state = MutableStateFlow<MediaDownloadState>(MediaDownloadState.Idle)
    val state: StateFlow<MediaDownloadState> = _state.asStateFlow()

    fun reset() {
        _state.value = MediaDownloadState.Idle
    }

    suspend fun downloadToVault(
        rawUrl: String,
        autoSaveToFolder: Boolean = false,
        totalLimitMb: Int = 250,
    ): Result<ClipboardItemEntity> = withContext(Dispatchers.IO) {
        val cleanUrl = rawUrl.trim()
        val parsed = runCatching { Uri.parse(cleanUrl) }.getOrNull()
        if (parsed == null || parsed.scheme?.lowercase() != "https" || parsed.host.isNullOrBlank()) {
            val msg = "Enter a valid direct https:// image or video link."
            _state.value = MediaDownloadState.Error(msg)
            return@withContext Result.failure(IllegalArgumentException(msg))
        }

        _state.value = MediaDownloadState.Downloading(
            url = cleanUrl,
            bytesRead = 0L,
            totalBytes = -1L,
            detectedType = guessTypeFromUrl(cleanUrl),
        )

        var conn: HttpURLConnection? = null
        var tempFile: File? = null
        try {
            var currentUrl = cleanUrl
            var redirects = 0
            while (true) {
                currentCoroutineContext().ensureActive()
                val targetUrl = validatePublicHttpsUrl(currentUrl)
                    ?: throw IllegalArgumentException("Blocked link targeting a private or local network address.")
                conn?.disconnect()
                conn = (targetUrl.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 20_000
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                    setRequestProperty("Accept", "image/*,video/*,*/*;q=0.5")
                    setRequestProperty("User-Agent", "KeyScribe-MediaVault/1.0")
                }
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location").orEmpty()
                    if (location.isBlank() || redirects >= MAX_REDIRECTS) {
                        throw IllegalStateException("Too many redirects while fetching media.")
                    }
                    val nextUrl = URL(targetUrl, location).toString()
                    if (!nextUrl.startsWith("https://", ignoreCase = true)) {
                        throw IllegalStateException("Blocked insecure redirect to non-HTTPS link.")
                    }
                    currentUrl = nextUrl
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    throw IllegalStateException("Server returned HTTP $code.")
                }
                break
            }

            val finalConn = conn ?: throw IllegalStateException("Connection failed.")
            val contentTypeHeader = finalConn.contentType
                ?.substringBefore(';')
                ?.trim()
                ?.lowercase()
                .orEmpty()

            if (contentTypeHeader.startsWith("text/html") || contentTypeHeader.startsWith("application/json")) {
                throw IllegalArgumentException(
                    "That link points to a web page, not a direct image or video file."
                )
            }

            val contentLength = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                finalConn.contentLengthLong
            } else {
                finalConn.contentLength.toLong()
            }

            val tentativeType = detectItemType(contentTypeHeader, currentUrl)
            val maxAllowed = if (tentativeType == ClipboardItemType.VIDEO) {
                MAX_VIDEO_DOWNLOAD_BYTES
            } else {
                MAX_IMAGE_OR_FILE_BYTES
            }

            if (contentLength > maxAllowed) {
                val capMb = if (tentativeType == ClipboardItemType.VIDEO) 100 else 25
                throw IllegalArgumentException("File exceeds $capMb MB safety cap.")
            }

            val displayName = deriveFileName(currentUrl, contentTypeHeader, tentativeType)
            tempFile = vault.allocateVaultFile(displayName)

            var bytesRead = 0L
            finalConn.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var read = input.read(buffer)
                    var lastReport = 0L
                    while (read != -1) {
                        currentCoroutineContext().ensureActive()
                        bytesRead += read
                        if (bytesRead > maxAllowed) {
                            val capMb = if (tentativeType == ClipboardItemType.VIDEO) 100 else 25
                            throw IllegalArgumentException("Download exceeded $capMb MB safety cap.")
                        }
                        output.write(buffer, 0, read)
                        if (bytesRead - lastReport >= 64 * 1024 || read == 0) {
                            lastReport = bytesRead
                            _state.value = MediaDownloadState.Downloading(
                                url = cleanUrl,
                                bytesRead = bytesRead,
                                totalBytes = contentLength,
                                detectedType = tentativeType,
                            )
                        }
                        read = input.read(buffer)
                    }
                }
            }

            if (bytesRead <= 0L) {
                throw IllegalStateException("Downloaded file is empty.")
            }

            // Validate magic bytes so spoofed HTML or non-media files are rejected safely
            val sniffedMime = sniffMediaMime(tempFile)
            val finalMime = when {
                sniffedMime != null -> sniffedMime
                contentTypeHeader.startsWith("image/") || contentTypeHeader.startsWith("video/") -> contentTypeHeader
                else -> throw IllegalArgumentException(
                    "Unsupported file format. Only direct images (JPG/PNG/WebP/GIF) and videos (MP4/WebM/MOV) are supported."
                )
            }
            val finalType = if (finalMime.startsWith("video/")) {
                ClipboardItemType.VIDEO
            } else {
                ClipboardItemType.IMAGE
            }
            val durationMs = if (finalType == ClipboardItemType.VIDEO) {
                readVideoDurationMs(tempFile)
            } else {
                0L
            }

            val finalName = ensureMatchingExtension(displayName, finalMime)
            val staged = vault.insertDownloadedMedia(
                vaultFile = tempFile,
                displayName = finalName,
                mimeType = finalMime,
                itemType = finalType,
                sourceUrl = cleanUrl,
                durationMs = durationMs,
                totalLimitMb = totalLimitMb,
            ).getOrThrow()

            // Temp file is now owned by the vault row; don't delete in catch
            tempFile = null

            var savedFolder: String? = null
            if (autoSaveToFolder) {
                MediaFolderOrganizer.saveClipboardMediaToDateFolder(context, staged).onSuccess { saved ->
                    vault.markSavedToFolder(
                        itemId = staged.id,
                        folderPath = saved.displayFolderPath,
                        savedUri = saved.uri.toString(),
                        monthBucket = saved.monthBucket,
                        dateBucket = saved.dateBucket,
                    )
                    savedFolder = saved.displayFolderPath
                }
            }

            val finalEntity = if (savedFolder != null) {
                staged.copy(
                    savedFolderPath = savedFolder.orEmpty(),
                    monthBucket = MediaFolderOrganizer.monthBucket(),
                    dateBucket = MediaFolderOrganizer.dateBucket(),
                    saveState = com.example.data.ClipboardSaveState.SAVED,
                )
            } else {
                staged
            }
            _state.value = MediaDownloadState.Completed(finalEntity, savedFolder)
            Result.success(finalEntity)
        } catch (e: CancellationException) {
            tempFile?.delete()
            _state.value = MediaDownloadState.Cancelled
            throw e
        } catch (e: Exception) {
            tempFile?.delete()
            val msg = e.localizedMessage ?: "Download failed."
            _state.value = MediaDownloadState.Error(msg)
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    private fun readVideoDurationMs(file: File): Long = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrDefault(0L)

    companion object {
        private val SUPPORTED_IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp", "gif")
        private val SUPPORTED_VIDEO_EXT = setOf("mp4", "webm", "mov", "m4v")

        /**
         * Parses an HTTPS URL and ensures its resolved IP addresses are all public
         * (blocking loopback, private LAN, link-local, multicast, CGNAT, and IPv6 ULA).
         */
        fun validatePublicHttpsUrl(rawUrl: String): URL? {
            val url = runCatching { URL(rawUrl) }.getOrNull() ?: return null
            if (!url.protocol.equals("https", ignoreCase = true)) return null
            val host = url.host?.trim()?.lowercase().orEmpty()
            if (host.isBlank() || host == "localhost" || host.endsWith(".local")) return null
            val addresses = runCatching { InetAddress.getAllByName(host) }.getOrNull()
            if (addresses.isNullOrEmpty()) return null
            val allPublic = addresses.all { addr -> isPublicAddress(addr) }
            return if (allPublic) url else null
        }

        private fun isPublicAddress(addr: InetAddress): Boolean {
            if (addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isSiteLocalAddress ||
                addr.isLinkLocalAddress || addr.isMulticastAddress
            ) return false
            val bytes = addr.address
            // Block RFC 6598 Carrier-Grade NAT 100.64.0.0/10
            if (bytes.size == 4) {
                val b0 = bytes[0].toInt() and 0xFF
                val b1 = bytes[1].toInt() and 0xFF
                if (b0 == 100 && b1 in 64..127) return false
                if (b0 == 0) return false
            }
            // Block IPv6 Unique Local Address fc00::/7
            if (addr is Inet6Address && bytes.size == 16) {
                val b0 = bytes[0].toInt() and 0xFF
                if ((b0 and 0xFE) == 0xFC) return false
            }
            return true
        }

        fun looksLikeDirectMediaUrl(text: String): Boolean {
            val t = text.trim()
            if (!t.startsWith("https://", ignoreCase = true) || t.contains('\n') || t.contains(' ')) return false
            val path = Uri.parse(t).path?.lowercase().orEmpty()
            val ext = path.substringAfterLast('.', "")
            return ext in SUPPORTED_IMAGE_EXT || ext in SUPPORTED_VIDEO_EXT
        }

        fun guessTypeFromUrl(url: String): ClipboardItemType? {
            val ext = Uri.parse(url).path?.lowercase()?.substringAfterLast('.', "").orEmpty()
            return when {
                ext in SUPPORTED_VIDEO_EXT -> ClipboardItemType.VIDEO
                ext in SUPPORTED_IMAGE_EXT -> ClipboardItemType.IMAGE
                else -> null
            }
        }

        private fun detectItemType(mime: String, url: String): ClipboardItemType = when {
            mime.startsWith("video/") -> ClipboardItemType.VIDEO
            mime.startsWith("image/") -> ClipboardItemType.IMAGE
            guessTypeFromUrl(url) == ClipboardItemType.VIDEO -> ClipboardItemType.VIDEO
            else -> ClipboardItemType.IMAGE
        }

        private fun deriveFileName(url: String, mime: String, type: ClipboardItemType): String {
            val lastSeg = Uri.parse(url).lastPathSegment?.substringBefore('?')?.trim().orEmpty()
            val cleaned = lastSeg.replace(Regex("[^a-zA-Z0-9._-]"), "_").takeLast(64)
            if (cleaned.isNotBlank() && cleaned.contains('.')) return cleaned
            val ext = extForMime(mime, type)
            val prefix = if (type == ClipboardItemType.VIDEO) "video" else "image"
            return "${prefix}_${System.currentTimeMillis()}.$ext"
        }

        private fun ensureMatchingExtension(name: String, mime: String): String {
            val currentExt = name.substringAfterLast('.', "").lowercase()
            val targetExt = extForMime(mime, if (mime.startsWith("video/")) ClipboardItemType.VIDEO else ClipboardItemType.IMAGE)
            if (currentExt in SUPPORTED_IMAGE_EXT || currentExt in SUPPORTED_VIDEO_EXT) return name
            val base = name.substringBeforeLast('.')
            return "$base.$targetExt"
        }

        private fun extForMime(mime: String, type: ClipboardItemType): String = when (mime) {
            "image/png" -> "png"
            "image/gif" -> "gif"
            "image/webp" -> "webp"
            "image/jpeg" -> "jpg"
            "video/webm" -> "webm"
            "video/quicktime" -> "mov"
            "video/mp4" -> "mp4"
            else -> if (type == ClipboardItemType.VIDEO) "mp4" else "jpg"
        }

        private fun sniffMediaMime(file: File): String? {
            val header = ByteArray(16)
            val n = runCatching { file.inputStream().use { it.read(header) } }.getOrDefault(0)
            if (n < 4) return null
            // PNG
            if (header[0] == 0x89.toByte() && header[1] == 0x50.toByte() &&
                header[2] == 0x4E.toByte() && header[3] == 0x47.toByte()
            ) return "image/png"
            // JPEG
            if (header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()) {
                return "image/jpeg"
            }
            // GIF87a / GIF89a
            if (header[0] == 'G'.code.toByte() && header[1] == 'I'.code.toByte() && header[2] == 'F'.code.toByte()) {
                return "image/gif"
            }
            // WebP (RIFF....WEBP)
            if (n >= 12 &&
                header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
                header[2] == 'F'.code.toByte() && header[3] == 'F'.code.toByte() &&
                header[8] == 'W'.code.toByte() && header[9] == 'E'.code.toByte() &&
                header[10] == 'B'.code.toByte() && header[11] == 'P'.code.toByte()
            ) return "image/webp"
            // WebM (EBML)
            if (header[0] == 0x1A.toByte() && header[1] == 0x45.toByte() &&
                header[2] == 0xDF.toByte() && header[3] == 0xA3.toByte()
            ) return "video/webm"
            // MP4 / MOV (....ftyp)
            if (n >= 8 &&
                header[4] == 'f'.code.toByte() && header[5] == 't'.code.toByte() &&
                header[6] == 'y'.code.toByte() && header[7] == 'p'.code.toByte()
            ) {
                val brand = if (n >= 12) String(header, 8, 4, Charsets.US_ASCII) else ""
                return if (brand.startsWith("qt")) "video/quicktime" else "video/mp4"
            }
            return null
        }
    }
}

package com.example.data

import android.content.Context
import android.os.Build
import android.speech.SpeechRecognizer
import android.util.Log
import com.example.BuildConfig
import com.example.media.DirectMediaDownloader
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection

private const val TAG = "UpdateCenter"
const val AUTO_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L // 6 hours

object ToolVersionStatus {
    const val INSTALLED = "INSTALLED"
    const val UPDATE_AVAILABLE = "UPDATE_AVAILABLE"
    const val NOT_INSTALLED = "NOT_INSTALLED"
    const val OPTIONAL_ONLINE = "OPTIONAL_ONLINE"
    const val REFERENCE = "REFERENCE"
}

data class UpdateCheckSummary(
    val checkedAtMs: Long,
    val toolsChecked: Int,
    val updatesFound: Int,
    val remoteFeedStatus: String,
    val usedRemoteFeed: Boolean,
)

/**
 * Tracks versions of all KeyScribe databases, offline ML models, and tools.
 * Performs authentic local runtime checks (ML Kit RemoteModelManager, SpeechRecognizer,
 * Room schema, app BuildConfig) and an optional remote JSON manifest check if configured.
 */
class UpdateCenterRepository(
    private val context: Context,
    private val toolVersionDao: ToolVersionDao,
    private val settingsRepository: SettingsRepository,
) {
    val toolVersions: Flow<List<ToolVersionEntity>> = toolVersionDao.observeAll()

    suspend fun checkAllUpdates(
        onlineAiEnabled: Boolean,
        customFeedUrl: String,
        handwritingLang: String = "en-US",
    ): UpdateCheckSummary = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val localItems = buildLocalRegistry(onlineAiEnabled, handwritingLang, now).toMutableMap()

        var remoteFeedStatus = "Checked GitHub Releases · up to date"
        var usedRemote = false

        val githubUpdateResult = AppUpdateManager.checkForAppUpdate(
            context = context,
            installedVersionName = BuildConfig.VERSION_NAME,
            installedVersionCode = BuildConfig.VERSION_CODE,
            notifyUser = true,
        )
        githubUpdateResult.onSuccess { update ->
            usedRemote = true
            if (update != null) {
                val core = localItems["app_core"]
                if (core != null) {
                    localItems["app_core"] = core.copy(
                        latestVersion = update.versionName,
                        status = ToolVersionStatus.UPDATE_AVAILABLE,
                        notes = "${update.releaseTitle} ready — tap Download & Install.",
                        lastCheckedAt = now,
                    )
                }
                remoteFeedStatus = "Update available: v${update.versionName} (${update.releaseTitle})"
            }
        }.onFailure { err ->
            remoteFeedStatus = "GitHub Releases unreachable (${err.localizedMessage ?: "offline"}) — using local registry"
        }

        if (customFeedUrl.startsWith("https://")) {
            val remoteResult = fetchRemoteManifest(customFeedUrl)
            remoteResult.onSuccess { remoteVersions ->
                usedRemote = true
                var matched = 0
                remoteVersions.forEach { (key, latestVer) ->
                    val existing = localItems[key]
                    if (existing != null) {
                        matched++
                        val isNewer = compareSemVer(latestVer, existing.installedVersion) > 0
                        localItems[key] = existing.copy(
                            latestVersion = latestVer,
                            status = if (isNewer && existing.status == ToolVersionStatus.INSTALLED) {
                                ToolVersionStatus.UPDATE_AVAILABLE
                            } else {
                                existing.status
                            },
                            lastCheckedAt = now,
                        )
                    }
                }
                remoteFeedStatus = "$remoteFeedStatus · Custom manifest checked ($matched tools)"
            }.onFailure { err ->
                remoteFeedStatus = "Remote manifest unreachable (${err.localizedMessage ?: "offline"}) — using local registry"
            }
        }

        val finalList = localItems.values.toList()
        toolVersionDao.upsertAll(finalList)
        settingsRepository.setLastUpdateCheckMs(now)

        val updates = finalList.count {
            it.status == ToolVersionStatus.UPDATE_AVAILABLE || it.status == ToolVersionStatus.NOT_INSTALLED
        }
        UpdateCheckSummary(
            checkedAtMs = now,
            toolsChecked = finalList.size,
            updatesFound = updates,
            remoteFeedStatus = remoteFeedStatus,
            usedRemoteFeed = usedRemote,
        )
    }

    private suspend fun buildLocalRegistry(
        onlineAiEnabled: Boolean,
        handwritingLang: String,
        now: Long,
    ): Map<String, ToolVersionEntity> {
        val inkDownloaded = isDigitalInkDownloaded(handwritingLang)
        val onDeviceSpeechAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)

        val entries = listOf(
            ToolVersionEntity(
                toolKey = "app_core",
                displayName = "KeyScribe App",
                category = "Core",
                installedVersion = BuildConfig.VERSION_NAME,
                latestVersion = BuildConfig.VERSION_NAME,
                status = ToolVersionStatus.INSTALLED,
                sizeLabel = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                notes = "IME (${BuildConfig.BUILD_TYPE}), Precision Trackpad, Doc Scanner, Offline Math, Voice & Playground",
                lastCheckedAt = now,
            ),
            ToolVersionEntity(
                toolKey = "offline_db",
                displayName = "Offline Room Database",
                category = "Data",
                installedVersion = "${KeyScribeDatabase.CURRENT_SCHEMA_VERSION}.0.0",
                latestVersion = "${KeyScribeDatabase.CURRENT_SCHEMA_VERSION}.0.0",
                status = ToolVersionStatus.INSTALLED,
                sizeLabel = "SQLite WAL",
                notes = "History, Clipboard Vault (media + folders), Custom Packs & 44 Expression Packs (Schema v${KeyScribeDatabase.CURRENT_SCHEMA_VERSION})",
                lastCheckedAt = now,
            ),
            ToolVersionEntity(
                toolKey = "expression_packs_catalog",
                displayName = "Emoji, Sticker & Emoticon Packs",
                category = "Data",
                installedVersion = BuildConfig.VERSION_NAME.substringBefore("-"),
                latestVersion = BuildConfig.VERSION_NAME.substringBefore("-"),
                status = ToolVersionStatus.INSTALLED,
                sizeLabel = "44 packs",
                notes = "13 Emoji, 18 Stickers (incl. Nano Banana ID GIF) & 13 Kaomoji packs + contextual bar",
                lastCheckedAt = now,
            ),
            ToolVersionEntity(
                toolKey = "on_device_math",
                displayName = "Offline Math Solver Engine",
                category = "Offline Models",
                installedVersion = BuildConfig.VERSION_NAME.substringBefore("-"),
                latestVersion = BuildConfig.VERSION_NAME.substringBefore("-"),
                status = ToolVersionStatus.INSTALLED,
                sizeLabel = "Built-in",
                notes = "Local messy-handwriting normalizer, candidate ranking & arithmetic/algebra solver",
                lastCheckedAt = now,
            ),
            ToolVersionEntity(
                toolKey = "mlkit_ink_$handwritingLang",
                displayName = "Digital Ink ($handwritingLang)",
                category = "Offline Models",
                installedVersion = if (inkDownloaded) "19.0.0" else "0.0.0",
                latestVersion = "19.0.0",
                status = if (inkDownloaded) ToolVersionStatus.INSTALLED else ToolVersionStatus.NOT_INSTALLED,
                sizeLabel = "~20 MB",
                notes = if (inkDownloaded) "Downloaded on device for offline handwriting & ink math" else "Tap Download to enable offline ink recognition",
                lastCheckedAt = now,
            ),
            ToolVersionEntity(
                toolKey = "mlkit_ocr",
                displayName = "ML Kit OCR (Latin)",
                category = "Offline Models",
                installedVersion = "16.0.1",
                latestVersion = "16.0.1",
                status = ToolVersionStatus.INSTALLED,
                sizeLabel = "Bundled",
                notes = "On-device text extraction for scanned documents and photos",
                lastCheckedAt = now,
            ),
            ToolVersionEntity(
                toolKey = "mlkit_doc_scanner",
                displayName = "ML Kit Document Scanner",
                category = "Tools",
                installedVersion = "16.0.0",
                latestVersion = "16.0.0",
                status = ToolVersionStatus.INSTALLED,
                sizeLabel = "Play Services",
                notes = "Zero-permission edge detection, crop & shadow removal inside keyboard",
                lastCheckedAt = now,
            ),
            ToolVersionEntity(
                toolKey = "on_device_speech",
                displayName = "On-Device Speech (ID & EN + Packs)",
                category = "Offline Models",
                installedVersion = if (onDeviceSpeechAvailable) "System" else "Fallback",
                latestVersion = "System",
                status = if (onDeviceSpeechAvailable) ToolVersionStatus.INSTALLED else ToolVersionStatus.NOT_INSTALLED,
                sizeLabel = "OS Managed",
                notes = if (onDeviceSpeechAvailable) {
                    "Built-in EN/ID voice commands ready; extra offline language packs downloadable via + Lang"
                } else {
                    "Falls back to default SpeechRecognizer service; download packs via + Lang"
                },
                lastCheckedAt = now,
            ),
            ToolVersionEntity(
                toolKey = "online_gemini_ai",
                displayName = "Online Gemini Math & Doc AI",
                category = "Optional Online",
                installedVersion = com.example.ai.GeminiModelRegistry.primaryModel(),
                latestVersion = com.example.ai.GeminiModelRegistry.DEFAULT_PRIMARY_MODEL,
                status = ToolVersionStatus.OPTIONAL_ONLINE,
                sizeLabel = "Cloud API",
                notes = if (onlineAiEnabled) {
                    "Active chain: ${com.example.ai.GeminiModelRegistry.activeSummaryLabel()}"
                } else {
                    "Disabled (Offline-First mode · fallback chain: ${com.example.ai.GeminiModelRegistry.activeSummaryLabel()})"
                },
                lastCheckedAt = now,
            ),
            ToolVersionEntity(
                toolKey = "tinyasr_bridge",
                displayName = "TinyASR Native Spec",
                category = "Tools",
                installedVersion = "0.1.0",
                latestVersion = "0.1.0",
                status = ToolVersionStatus.REFERENCE,
                sizeLabel = "30–38 MiB/lang",
                notes = "dkaraush/tinyasr Rust INT4 Zipformer JNI integration guide",
                lastCheckedAt = now,
            ),
        )
        return entries.associateBy { it.toolKey }
    }

    private suspend fun isDigitalInkDownloaded(languageTag: String): Boolean {
        return try {
            val id = DigitalInkRecognitionModelIdentifier.fromLanguageTag(languageTag) ?: return false
            val model = DigitalInkRecognitionModel.builder(id).build()
            RemoteModelManager.getInstance().isModelDownloaded(model).awaitTask()
        } catch (_: Exception) {
            false
        }
    }

    private fun fetchRemoteManifest(urlString: String): Result<Map<String, String>> {
        var conn: HttpURLConnection? = null
        return try {
            val safeUrl = DirectMediaDownloader.validatePublicHttpsUrl(urlString)
                ?: return Result.failure(IllegalArgumentException("Blocked manifest URL targeting a non-public address."))
            conn = (safeUrl.openConnection() as HttpURLConnection).apply {
                connectTimeout = 6_000
                readTimeout = 6_000
                requestMethod = "GET"
                instanceFollowRedirects = false
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                return Result.failure(IllegalStateException("HTTP $code"))
            }
            val maxBytes = 256 * 1024
            val buffer = ByteArray(4096)
            val out = java.io.ByteArrayOutputStream()
            conn.inputStream.use { input ->
                var read = input.read(buffer)
                while (read != -1) {
                    if (out.size() + read > maxBytes) {
                        return Result.failure(IllegalStateException("Manifest exceeds 256 KB limit"))
                    }
                    out.write(buffer, 0, read)
                    read = input.read(buffer)
                }
            }
            val body = out.toString(Charsets.UTF_8.name())
            val root = JSONObject(body)
            val result = mutableMapOf<String, String>()
            val tools = root.optJSONArray("tools") ?: JSONArray()
            for (i in 0 until tools.length()) {
                val obj = tools.optJSONObject(i) ?: continue
                val key = obj.optString("key")
                val ver = obj.optString("version")
                if (key.isNotBlank() && ver.isNotBlank()) result[key] = ver
            }
            Result.success(result)
        } catch (e: Exception) {
            Log.w(TAG, "Optional remote manifest fetch failed", e)
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun buildBackupJson(
        historyRepository: HistoryRepository,
        clipboardVault: ClipboardVaultRepository,
    ): String = withContext(Dispatchers.IO) {
        val root = JSONObject()
        root.put("app", "KeyScribe")
        root.put("appVersion", BuildConfig.VERSION_NAME)
        root.put("schemaVersion", KeyScribeDatabase.CURRENT_SCHEMA_VERSION)
        root.put("exportedAt", System.currentTimeMillis())

        val historyArr = JSONArray()
        historyRepository.getAllSnapshot().forEach { h ->
            historyArr.put(
                JSONObject()
                    .put("type", h.type)
                    .put("title", h.title)
                    .put("content", h.content)
                    .put("secondaryText", h.secondaryText)
                    .put("createdAt", h.createdAt)
            )
        }
        root.put("history", historyArr)

        val clipArr = JSONArray()
        clipboardVault.getAllSnapshot().forEach { c ->
            clipArr.put(
                JSONObject()
                    .put("itemType", c.itemType)
                    .put("title", c.title)
                    .put("textContent", c.textContent)
                    .put("mimeType", c.mimeType)
                    .put("sizeBytes", c.sizeBytes)
                    .put("isPinned", c.isPinned)
                    .put("createdAt", c.createdAt)
            )
        }
        root.put("clipboard", clipArr)

        val toolArr = JSONArray()
        toolVersionDao.getAllSnapshot().forEach { t ->
            toolArr.put(
                JSONObject()
                    .put("toolKey", t.toolKey)
                    .put("installedVersion", t.installedVersion)
                    .put("latestVersion", t.latestVersion)
                    .put("status", t.status)
            )
        }
        root.put("toolVersions", toolArr)
        root.toString(2)
    }

    private fun compareSemVer(a: String, b: String): Int {
        val pa = a.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val pb = b.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val len = maxOf(pa.size, pb.size)
        for (i in 0 until len) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }
}

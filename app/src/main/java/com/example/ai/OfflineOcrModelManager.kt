package com.example.ai

import android.content.Context
import android.util.Log
import com.example.data.awaitTask
import com.google.android.gms.common.moduleinstall.InstallStatusListener
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "OfflineOcrModels"

/**
 * Supported on-device OCR script packs.
 * Latin is bundled directly in the app (always ready offline).
 * CJK and Devanagari are lightweight Play Services dynamic modules downloaded on demand.
 */
enum class OcrScriptPack(
    val displayName: String,
    val subtitle: String,
    val approxSizeLabel: String,
    val isBuiltIn: Boolean,
) {
    LATIN(
        displayName = "Latin Print (Built In)",
        subtitle = "English, Indonesian, European scripts, numbers & receipts",
        approxSizeLabel = "Bundled",
        isBuiltIn = true,
    ),
    CHINESE(
        displayName = "Chinese (Simplified & Trad.)",
        subtitle = "Printed Chinese documents & mixed English text",
        approxSizeLabel = "~18 MB",
        isBuiltIn = false,
    ),
    JAPANESE(
        displayName = "Japanese",
        subtitle = "Kanji, Hiragana, Katakana & mixed English scans",
        approxSizeLabel = "~18 MB",
        isBuiltIn = false,
    ),
    KOREAN(
        displayName = "Korean",
        subtitle = "Hangul printed pages, signs & mixed English",
        approxSizeLabel = "~16 MB",
        isBuiltIn = false,
    ),
    DEVANAGARI(
        displayName = "Devanagari",
        subtitle = "Hindi, Marathi, Nepali & Sanskrit print OCR",
        approxSizeLabel = "~14 MB",
        isBuiltIn = false,
    );

    companion object {
        fun fromName(name: String?): OcrScriptPack =
            entries.find { it.name.equals(name, ignoreCase = true) } ?: LATIN
    }
}

enum class OfflinePackStatus {
    BUILT_IN,
    READY_OFFLINE,
    NOT_DOWNLOADED,
    DOWNLOADING,
    ERROR,
}

data class ScriptPackState(
    val pack: OcrScriptPack,
    val status: OfflinePackStatus,
    val progressFraction: Float = 0f,
    val errorMessage: String? = null,
)

data class HandwritingPackDescriptor(
    val languageTag: String,
    val label: String,
    val approxSizeLabel: String,
)

data class HandwritingPackState(
    val descriptor: HandwritingPackDescriptor,
    val status: OfflinePackStatus,
    val errorMessage: String? = null,
)

/**
 * Manages downloadable offline AI OCR script packs (Play Services ModuleInstall)
 * and offline handwriting recognition models (ML Kit Digital Ink RemoteModelManager).
 */
object OfflineOcrModelManager {
    val HANDWRITING_CATALOG: List<HandwritingPackDescriptor> = listOf(
        HandwritingPackDescriptor("en-US", "English Handwriting", "~20 MB"),
        HandwritingPackDescriptor("id", "Indonesian Handwriting", "~18 MB"),
        HandwritingPackDescriptor("es", "Spanish Handwriting", "~18 MB"),
        HandwritingPackDescriptor("fr", "French Handwriting", "~18 MB"),
        HandwritingPackDescriptor("de", "German Handwriting", "~18 MB"),
        HandwritingPackDescriptor("pt", "Portuguese Handwriting", "~18 MB"),
        HandwritingPackDescriptor("ja", "Japanese Handwriting", "~24 MB"),
        HandwritingPackDescriptor("ko", "Korean Handwriting", "~22 MB"),
        HandwritingPackDescriptor("zh-Hani", "Chinese Handwriting", "~26 MB"),
        HandwritingPackDescriptor("ar", "Arabic Handwriting", "~19 MB"),
        HandwritingPackDescriptor("hi", "Hindi Handwriting", "~20 MB"),
    )

    private val _scriptStates = MutableStateFlow(
        OcrScriptPack.entries.map { pack ->
            ScriptPackState(
                pack = pack,
                status = if (pack.isBuiltIn) OfflinePackStatus.BUILT_IN else OfflinePackStatus.NOT_DOWNLOADED,
            )
        }
    )
    val scriptStates: StateFlow<List<ScriptPackState>> = _scriptStates.asStateFlow()

    private val _handwritingStates = MutableStateFlow(
        HANDWRITING_CATALOG.map { HandwritingPackState(it, OfflinePackStatus.NOT_DOWNLOADED) }
    )
    val handwritingStates: StateFlow<List<HandwritingPackState>> = _handwritingStates.asStateFlow()

    private val remoteModelManager by lazy { RemoteModelManager.getInstance() }

    fun buildRecognizer(pack: OcrScriptPack): TextRecognizer {
        return when (pack) {
            OcrScriptPack.LATIN -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            OcrScriptPack.CHINESE -> TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
            OcrScriptPack.JAPANESE -> TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
            OcrScriptPack.KOREAN -> TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
            OcrScriptPack.DEVANAGARI -> TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
        }
    }

    fun isScriptReadyLocally(pack: OcrScriptPack): Boolean {
        if (pack.isBuiltIn) return true
        val state = _scriptStates.value.find { it.pack == pack }
        return state?.status == OfflinePackStatus.READY_OFFLINE || state?.status == OfflinePackStatus.BUILT_IN
    }

    suspend fun refreshAllStatuses(context: Context) {
        val moduleInstallClient = runCatching { ModuleInstall.getClient(context) }.getOrNull()
        val updatedScripts = OcrScriptPack.entries.map { pack ->
            if (pack.isBuiltIn) {
                ScriptPackState(pack, OfflinePackStatus.BUILT_IN, 1f)
            } else if (moduleInstallClient == null) {
                ScriptPackState(pack, OfflinePackStatus.NOT_DOWNLOADED)
            } else {
                val recognizer = runCatching { buildRecognizer(pack) }.getOrNull()
                val installed = if (recognizer != null) {
                    try {
                        moduleInstallClient.areModulesAvailable(recognizer).awaitTask().areModulesAvailable()
                    } catch (e: Exception) {
                        Log.w(TAG, "Availability check failed for ${pack.name}", e)
                        false
                    } finally {
                        runCatching { recognizer.close() }
                    }
                } else {
                    false
                }
                ScriptPackState(
                    pack = pack,
                    status = if (installed) OfflinePackStatus.READY_OFFLINE else OfflinePackStatus.NOT_DOWNLOADED,
                    progressFraction = if (installed) 1f else 0f,
                )
            }
        }
        _scriptStates.value = updatedScripts

        val updatedHw = HANDWRITING_CATALOG.map { desc ->
            val downloaded = runCatching {
                val id = DigitalInkRecognitionModelIdentifier.fromLanguageTag(desc.languageTag)
                    ?: return@runCatching false
                val model = DigitalInkRecognitionModel.builder(id).build()
                remoteModelManager.isModelDownloaded(model).awaitTask()
            }.getOrDefault(false)
            HandwritingPackState(
                descriptor = desc,
                status = if (downloaded) OfflinePackStatus.READY_OFFLINE else OfflinePackStatus.NOT_DOWNLOADED,
            )
        }
        _handwritingStates.value = updatedHw
    }

    suspend fun downloadScriptPack(context: Context, pack: OcrScriptPack): Result<Unit> {
        if (pack.isBuiltIn) return Result.success(Unit)
        updateScriptState(pack, OfflinePackStatus.DOWNLOADING, 0.1f, null)
        val recognizer = try {
            buildRecognizer(pack)
        } catch (e: Exception) {
            updateScriptState(pack, OfflinePackStatus.ERROR, 0f, e.localizedMessage ?: "Recognizer unavailable")
            return Result.failure(e)
        }
        return try {
            val client = ModuleInstall.getClient(context)
            val already = client.areModulesAvailable(recognizer).awaitTask().areModulesAvailable()
            if (already) {
                updateScriptState(pack, OfflinePackStatus.READY_OFFLINE, 1f, null)
                return Result.success(Unit)
            }

            val listener = InstallStatusListener { update: ModuleInstallStatusUpdate ->
                when (update.installState) {
                    ModuleInstallStatusUpdate.InstallState.STATE_DOWNLOADING -> {
                        val info = update.progressInfo
                        val frac = if (info != null && info.totalBytesToDownload > 0L) {
                            (info.bytesDownloaded.toFloat() / info.totalBytesToDownload.toFloat()).coerceIn(0.05f, 0.95f)
                        } else {
                            0.45f
                        }
                        updateScriptState(pack, OfflinePackStatus.DOWNLOADING, frac, null)
                    }
                    ModuleInstallStatusUpdate.InstallState.STATE_INSTALLING -> {
                        updateScriptState(pack, OfflinePackStatus.DOWNLOADING, 0.96f, null)
                    }
                    ModuleInstallStatusUpdate.InstallState.STATE_COMPLETED -> {
                        updateScriptState(pack, OfflinePackStatus.READY_OFFLINE, 1f, null)
                    }
                    ModuleInstallStatusUpdate.InstallState.STATE_FAILED,
                    ModuleInstallStatusUpdate.InstallState.STATE_CANCELED,
                    -> {
                        updateScriptState(pack, OfflinePackStatus.ERROR, 0f, "Download failed or canceled. Check connection.")
                    }
                    else -> Unit
                }
            }

            val request = ModuleInstallRequest.newBuilder()
                .addApi(recognizer)
                .setListener(listener)
                .build()

            val response = client.installModules(request).awaitTask()
            if (response.areModulesAlreadyInstalled()) {
                updateScriptState(pack, OfflinePackStatus.READY_OFFLINE, 1f, null)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Script pack download failed for ${pack.name}", e)
            val msg = e.localizedMessage ?: "Download requires Google Play Services and internet."
            updateScriptState(pack, OfflinePackStatus.ERROR, 0f, msg)
            Result.failure(e)
        } finally {
            runCatching { recognizer.close() }
        }
    }

    suspend fun downloadHandwritingPack(
        languageTag: String,
        requireWifi: Boolean = false,
    ): Result<Unit> {
        updateHwState(languageTag, OfflinePackStatus.DOWNLOADING, null)
        return try {
            val id = DigitalInkRecognitionModelIdentifier.fromLanguageTag(languageTag)
                ?: throw IllegalStateException("No offline handwriting model for $languageTag")
            val model = DigitalInkRecognitionModel.builder(id).build()
            val conditions = DownloadConditions.Builder()
                .apply { if (requireWifi) requireWifi() }
                .build()
            remoteModelManager.download(model, conditions).awaitTask()
            updateHwState(languageTag, OfflinePackStatus.READY_OFFLINE, null)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Handwriting download failed for $languageTag", e)
            updateHwState(languageTag, OfflinePackStatus.ERROR, e.localizedMessage ?: "Download failed.")
            Result.failure(e)
        }
    }

    suspend fun deleteHandwritingPack(languageTag: String): Result<Unit> {
        return try {
            val id = DigitalInkRecognitionModelIdentifier.fromLanguageTag(languageTag)
                ?: return Result.success(Unit)
            val model = DigitalInkRecognitionModel.builder(id).build()
            remoteModelManager.deleteDownloadedModel(model).awaitTask()
            updateHwState(languageTag, OfflinePackStatus.NOT_DOWNLOADED, null)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Handwriting delete failed for $languageTag", e)
            Result.failure(e)
        }
    }

    private fun updateScriptState(
        pack: OcrScriptPack,
        status: OfflinePackStatus,
        progress: Float,
        error: String?,
    ) {
        _scriptStates.value = _scriptStates.value.map {
            if (it.pack == pack) it.copy(status = status, progressFraction = progress, errorMessage = error) else it
        }
    }

    private fun updateHwState(
        languageTag: String,
        status: OfflinePackStatus,
        error: String?,
    ) {
        _handwritingStates.value = _handwritingStates.value.map {
            if (it.descriptor.languageTag == languageTag) it.copy(status = status, errorMessage = error) else it
        }
    }
}

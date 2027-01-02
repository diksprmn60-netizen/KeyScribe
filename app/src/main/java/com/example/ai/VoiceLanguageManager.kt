package com.example.ai

import android.content.Context
import android.content.Intent
import android.os.Build
import android.speech.ModelDownloadListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.Executors

private const val TAG = "VoiceLanguageManager"

enum class VoicePackStatus(val label: String) {
    UNKNOWN("Checking…"),
    INSTALLED_OFFLINE("Offline Ready"),
    AVAILABLE_TO_DOWNLOAD("Downloadable"),
    DOWNLOADING("Downloading…"),
    ONLINE_ONLY("Online Only"),
    SYSTEM_MANAGED("System Managed"),
    UNSUPPORTED("Unavailable"),
}

data class VoiceLanguageOption(
    val tag: String,
    val displayName: String,
    val nativeName: String,
    val isCoreDefault: Boolean = false,
)

data class VoiceLanguageStatus(
    val option: VoiceLanguageOption,
    val status: VoicePackStatus = VoicePackStatus.UNKNOWN,
    val progressPercent: Int? = null,
    val message: String? = null,
)

/**
 * Curated selective voice language catalog. Never bulk-downloads packs —
 * Indonesian (id-ID) and English (en-US) are enabled by default for immediate
 * on-device dictation, while all other languages download individually on demand
 * via Android 13+ checkRecognitionSupport() / triggerModelDownload().
 */
object VoiceLanguageCatalog {
    val CORE_TAGS: Set<String> = setOf("id-ID", "en-US")

    val ALL: List<VoiceLanguageOption> = listOf(
        VoiceLanguageOption("en-US", "English (US)", "English", isCoreDefault = true),
        VoiceLanguageOption("id-ID", "Indonesian", "Bahasa Indonesia", isCoreDefault = true),
        VoiceLanguageOption("en-GB", "English (UK)", "English"),
        VoiceLanguageOption("es-ES", "Spanish", "Español"),
        VoiceLanguageOption("fr-FR", "French", "Français"),
        VoiceLanguageOption("de-DE", "German", "Deutsch"),
        VoiceLanguageOption("ja-JP", "Japanese", "日本語"),
        VoiceLanguageOption("ko-KR", "Korean", "한국어"),
        VoiceLanguageOption("zh-CN", "Chinese (Simplified)", "简体中文"),
        VoiceLanguageOption("ar-SA", "Arabic", "العربية"),
        VoiceLanguageOption("pt-BR", "Portuguese (Brazil)", "Português"),
        VoiceLanguageOption("hi-IN", "Hindi", "हिन्दी"),
    )

    fun isCoreLanguage(tag: String): Boolean {
        val norm = tag.replace('_', '-').lowercase()
        return CORE_TAGS.any { it.lowercase() == norm }
    }

    fun coreLanguages(): List<VoiceLanguageOption> = ALL.filter { it.isCoreDefault }

    fun downloadableLanguages(): List<VoiceLanguageOption> = ALL.filter { !it.isCoreDefault }

    fun labelFor(tag: String): String =
        ALL.firstOrNull { it.tag.equals(tag, ignoreCase = true) }?.displayName ?: tag
}

class VoiceLanguageManager(private val context: Context) {
    private val executor = Executors.newSingleThreadExecutor()

    private val _statuses = MutableStateFlow<Map<String, VoiceLanguageStatus>>(
        VoiceLanguageCatalog.ALL.associate { opt ->
            opt.tag to VoiceLanguageStatus(
                option = opt,
                status = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    VoicePackStatus.UNKNOWN
                } else {
                    VoicePackStatus.SYSTEM_MANAGED
                },
            )
        }
    )
    val statuses: StateFlow<Map<String, VoiceLanguageStatus>> = _statuses.asStateFlow()

    fun checkLanguageStatus(languageTag: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            updateStatus(languageTag, VoicePackStatus.SYSTEM_MANAGED, message = "Managed by Android Speech settings")
            return
        }
        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            updateStatus(languageTag, VoicePackStatus.ONLINE_ONLY, message = "Device lacks on-device recognizer")
            return
        }
        val intent = buildIntentFor(languageTag)
        var recognizer: SpeechRecognizer? = null
        try {
            recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            recognizer.checkRecognitionSupport(
                intent,
                executor,
                object : RecognitionSupportCallback {
                    override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                        val installed = recognitionSupport.installedOnDeviceLanguages
                        val supported = recognitionSupport.supportedOnDeviceLanguages
                        val pending = recognitionSupport.pendingOnDeviceLanguages
                        val online = recognitionSupport.onlineLanguages

                        val matchInstalled = installed.any { localeMatches(it, languageTag) }
                        val matchPending = pending.any { localeMatches(it, languageTag) }
                        val matchSupported = supported.any { localeMatches(it, languageTag) }
                        val matchOnline = online.any { localeMatches(it, languageTag) }

                        when {
                            matchInstalled -> updateStatus(languageTag, VoicePackStatus.INSTALLED_OFFLINE)
                            matchPending -> updateStatus(languageTag, VoicePackStatus.DOWNLOADING)
                            matchSupported -> updateStatus(languageTag, VoicePackStatus.AVAILABLE_TO_DOWNLOAD)
                            matchOnline -> updateStatus(languageTag, VoicePackStatus.ONLINE_ONLY)
                            else -> updateStatus(languageTag, VoicePackStatus.UNSUPPORTED)
                        }
                        recognizer.destroy()
                    }

                    override fun onError(error: Int) {
                        updateStatus(
                            languageTag,
                            VoicePackStatus.SYSTEM_MANAGED,
                            message = "Check unavailable (code $error)",
                        )
                        recognizer.destroy()
                    }
                },
            )
        } catch (e: Exception) {
            Log.w(TAG, "checkRecognitionSupport failed for $languageTag", e)
            recognizer?.destroy()
            updateStatus(languageTag, VoicePackStatus.SYSTEM_MANAGED, message = e.localizedMessage)
        }
    }

    fun checkSelectedLanguages(tags: Set<String>) {
        tags.forEach { checkLanguageStatus(it) }
    }

    /**
     * Downloads ONLY the single requested offline speech pack.
     */
    fun downloadLanguagePack(languageTag: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            updateStatus(languageTag, VoicePackStatus.SYSTEM_MANAGED, message = "Download via Android Speech Settings")
            return
        }
        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            updateStatus(languageTag, VoicePackStatus.ONLINE_ONLY, message = "On-device packs unavailable")
            return
        }
        updateStatus(languageTag, VoicePackStatus.DOWNLOADING, progress = 0, message = "Starting download…")
        val intent = buildIntentFor(languageTag)
        var recognizer: SpeechRecognizer? = null
        try {
            recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                recognizer.triggerModelDownload(
                    intent,
                    ContextCompat.getMainExecutor(context),
                    object : ModelDownloadListener {
                        override fun onProgress(completedPercent: Int) {
                            updateStatus(
                                languageTag,
                                VoicePackStatus.DOWNLOADING,
                                progress = completedPercent.coerceIn(0, 100),
                                message = "Downloading $completedPercent%",
                            )
                        }

                        override fun onSuccess() {
                            updateStatus(
                                languageTag,
                                VoicePackStatus.INSTALLED_OFFLINE,
                                progress = 100,
                                message = "Installed for offline dictation",
                            )
                            recognizer.destroy()
                        }

                        override fun onScheduled() {
                            updateStatus(
                                languageTag,
                                VoicePackStatus.DOWNLOADING,
                                message = "Scheduled by Android system",
                            )
                            recognizer.destroy()
                        }

                        override fun onError(error: Int) {
                            updateStatus(
                                languageTag,
                                VoicePackStatus.AVAILABLE_TO_DOWNLOAD,
                                message = "Download failed (code $error)",
                            )
                            recognizer.destroy()
                        }
                    },
                )
            } else {
                recognizer.triggerModelDownload(intent)
                updateStatus(
                    languageTag,
                    VoicePackStatus.DOWNLOADING,
                    message = "Requested via Android Speech service",
                )
                recognizer.destroy()
            }
        } catch (e: Exception) {
            Log.e(TAG, "triggerModelDownload failed for $languageTag", e)
            recognizer?.destroy()
            updateStatus(
                languageTag,
                VoicePackStatus.AVAILABLE_TO_DOWNLOAD,
                message = e.localizedMessage ?: "Download failed",
            )
        }
    }

    fun close() {
        executor.shutdownNow()
    }

    private fun buildIntentFor(languageTag: String): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
    }

    private fun localeMatches(providerTag: String, requestedTag: String): Boolean {
        val normA = providerTag.replace('_', '-').lowercase()
        val normB = requestedTag.replace('_', '-').lowercase()
        return normA == normB || normA.substringBefore('-') == normB.substringBefore('-')
    }

    private fun updateStatus(
        tag: String,
        status: VoicePackStatus,
        progress: Int? = null,
        message: String? = null,
    ) {
        val option = VoiceLanguageCatalog.ALL.firstOrNull { it.tag == tag }
            ?: VoiceLanguageOption(tag, tag, tag)
        _statuses.update { map ->
            map + (tag to VoiceLanguageStatus(option, status, progress, message))
        }
    }
}

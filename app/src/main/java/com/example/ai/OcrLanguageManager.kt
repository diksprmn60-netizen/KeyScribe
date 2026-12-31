package com.example.ai

import android.content.Context
import com.example.data.awaitTask
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.common.moduleinstall.InstallStatusListener
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Script-specific OCR clients backed by Google Play services' unbundled models.
 * The small client libraries are packaged in the APK; OCR model payloads are
 * installed on demand by Google Play services and are not bundled in the APK.
 */
enum class OcrScript(val label: String, val detail: String) {
    LATIN("Latin", "Indonesian, English, and other Latin-script text"),
    CHINESE("Chinese", "Simplified and Traditional Chinese"),
    DEVANAGARI("Devanagari", "Hindi and other Devanagari-script text"),
    JAPANESE("Japanese", "Japanese text"),
    KOREAN("Korean", "Korean text");

    companion object {
        fun fromStorageTag(tag: String): OcrScript = entries.firstOrNull { it.name == tag.uppercase() } ?: LATIN
    }
}

object OcrLanguageManager {
    fun createRecognizer(script: OcrScript): TextRecognizer = when (script) {
        OcrScript.LATIN -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        OcrScript.CHINESE -> TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
        OcrScript.DEVANAGARI -> TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
        OcrScript.JAPANESE -> TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
        OcrScript.KOREAN -> TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
    }

    suspend fun isAvailable(context: Context, script: OcrScript): Boolean {
        val recognizer = createRecognizer(script)
        return try {
            ModuleInstall.getClient(context)
                .areModulesAvailable(recognizer)
                .awaitTask()
                .areModulesAvailable()
        } finally {
            recognizer.close()
        }
    }

    /**
     * Installs only the requested script model via Google Play services.
     * Returns false if Play services is missing, unavailable, or the install fails.
     */
    suspend fun download(context: Context, script: OcrScript): Boolean {
        val recognizer = createRecognizer(script)
        return try {
            val client = ModuleInstall.getClient(context)
            val available = client.areModulesAvailable(recognizer).awaitTask().areModulesAvailable()
            if (available) return true

            val completed = CompletableDeferred<Boolean>()
            val listener = object : InstallStatusListener {
                override fun onInstallStatusUpdated(update: ModuleInstallStatusUpdate) {
                    when (update.installState) {
                        ModuleInstallStatusUpdate.InstallState.STATE_COMPLETED -> completed.complete(true)
                        ModuleInstallStatusUpdate.InstallState.STATE_FAILED,
                        ModuleInstallStatusUpdate.InstallState.STATE_CANCELED -> completed.complete(false)
                    }
                }
            }
            val response = client.installModules(
                ModuleInstallRequest.newBuilder()
                    .addApi(recognizer)
                    .setListener(listener)
                    .build()
            ).awaitTask()

            if (response.areModulesAlreadyInstalled()) return true
            try {
                val installed = withTimeoutOrNull(180_000L) { completed.await() } ?: false
                installed && client.areModulesAvailable(recognizer).awaitTask().areModulesAvailable()
            } finally {
                runCatching { client.unregisterListener(listener).awaitTask() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        } finally {
            recognizer.close()
        }
    }
}

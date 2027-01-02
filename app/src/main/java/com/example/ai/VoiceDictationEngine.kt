package com.example.ai

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.example.data.ImeEventBus
import com.example.data.MiniWindowTool
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

private const val TAG = "VoiceDictation"

data class TinyAsrBridgeInfo(
    val repoUrl: String = "https://github.com/dkaraush/tinyasr",
    val modelFormat: String = "Quantized INT4 Zipformer (~30–38 MiB/lang, ~46 MB RAM)",
    val buildNote: String = "Cross-compile libtinyasr.so via cargo-ndk (arm64-v8a/x86_64) with JNI bridge when exporting outside the cloud build container.",
)

data class VoiceUiState(
    val isListening: Boolean = false,
    val isOnDevice: Boolean = false,
    val languageTag: String = "en-US",
    val partialText: String = "",
    val finalText: String = "",
    val rmsLevel: Float = 0f,
    val statusMessage: String = "Tap mic to dictate",
    val errorMessage: String? = null,
)

class VoiceDictationEngine(
    private val context: Context,
    private val onPartialResult: (String) -> Unit,
    private val onFinalResult: (String) -> Unit,
    private val onVoiceCommand: (VoiceCommand) -> Unit,
) {
    enum class VoiceCommand {
        NEW_LINE,
        DELETE_LAST_WORD,
        CLEAR_LINE,
        SEND,
        PERIOD,
        COMMA,
        QUESTION_MARK,
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var activeLanguageTag: String = Locale.getDefault().toLanguageTag()

    private val _state = MutableStateFlow(VoiceUiState())
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    private fun isOnDeviceSupported(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
    }

    fun startListening(languageTag: String = Locale.getDefault().toLanguageTag()) {
        activeLanguageTag = languageTag.ifBlank { Locale.getDefault().toLanguageTag() }
        mainHandler.post {
            try {
                stopInternal()
                val useOnDevice = isOnDeviceSupported()
                val available = useOnDevice || SpeechRecognizer.isRecognitionAvailable(context)
                if (!available) {
                    val msg = "Speech recognition service unavailable on this device."
                    _state.value = VoiceUiState(
                        isListening = false,
                        languageTag = activeLanguageTag,
                        errorMessage = msg,
                        statusMessage = "Speech service unavailable",
                    )
                    syncMiniWindow(_state.value)
                    return@post
                }

                speechRecognizer = if (useOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                } else {
                    SpeechRecognizer.createSpeechRecognizer(context)
                }

                speechRecognizer?.setRecognitionListener(createListener(useOnDevice))

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                    )
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, activeLanguageTag)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, activeLanguageTag)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                }

                _state.value = VoiceUiState(
                    isListening = true,
                    isOnDevice = useOnDevice,
                    languageTag = activeLanguageTag,
                    statusMessage = if (useOnDevice) "Listening · $activeLanguageTag (Offline)" else "Listening · $activeLanguageTag",
                    errorMessage = null,
                )
                syncMiniWindow(_state.value)
                speechRecognizer?.startListening(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start SpeechRecognizer", e)
                _state.value = VoiceUiState(
                    isListening = false,
                    languageTag = activeLanguageTag,
                    errorMessage = e.localizedMessage ?: "Unable to start microphone.",
                    statusMessage = "Mic error",
                )
                syncMiniWindow(_state.value)
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {
            }
            _state.value = _state.value.copy(
                isListening = false,
                rmsLevel = 0f,
                statusMessage = "Stopped",
            )
            syncMiniWindow(_state.value)
        }
    }

    fun cancelImmediately() {
        mainHandler.post {
            stopInternal()
            _state.value = _state.value.copy(
                isListening = false,
                rmsLevel = 0f,
                partialText = "",
                statusMessage = "Paused",
            )
            syncMiniWindow(_state.value)
        }
    }

    private fun stopInternal() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    fun destroy() {
        mainHandler.post { stopInternal() }
    }

    private fun syncMiniWindow(ui: VoiceUiState) {
        ImeEventBus.updateMiniWindow { prev ->
            prev.copy(
                activeTool = if (ui.isListening) MiniWindowTool.TRANSCRIBE else prev.activeTool,
                voiceLanguageTag = ui.languageTag,
                isListening = ui.isListening,
                rmsLevel = ui.rmsLevel,
                partialText = ui.partialText,
                finalText = ui.finalText.ifBlank { prev.finalText },
                statusMessage = ui.statusMessage,
                errorMessage = ui.errorMessage,
            )
        }
    }

    private fun createListener(useOnDevice: Boolean) = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _state.value = _state.value.copy(
                isListening = true,
                isOnDevice = useOnDevice,
                statusMessage = if (useOnDevice) "Speak now · Offline ($activeLanguageTag)" else "Speak now ($activeLanguageTag)",
                errorMessage = null,
            )
            syncMiniWindow(_state.value)
        }

        override fun onBeginningOfSpeech() {
            _state.value = _state.value.copy(statusMessage = "Transcribing…")
            syncMiniWindow(_state.value)
        }

        override fun onRmsChanged(rmsdB: Float) {
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            _state.value = _state.value.copy(rmsLevel = normalized)
            syncMiniWindow(_state.value)
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            _state.value = _state.value.copy(
                isListening = false,
                rmsLevel = 0f,
                statusMessage = "Finalizing…",
            )
            syncMiniWindow(_state.value)
        }

        override fun onError(error: Int) {
            val message = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                SpeechRecognizer.ERROR_CLIENT -> "Recognizer reset — tap mic to retry"
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required"
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during recognition"
                SpeechRecognizer.ERROR_NO_MATCH -> "No speech detected — tap mic to retry"
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Recognizer busy, try again"
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech heard"
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "Offline pack unavailable for $activeLanguageTag — tap + Lang to download"
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "Offline speech pack not installed for $activeLanguageTag — tap + Lang to download"
                SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "Too many requests — pause briefly"
                else -> "Speech error ($error)"
            }
            _state.value = _state.value.copy(
                isListening = false,
                rmsLevel = 0f,
                statusMessage = "Tap mic to retry",
                errorMessage = message,
            )
            syncMiniWindow(_state.value)
        }

        override fun onResults(results: Bundle?) {
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val transcript = matches?.firstOrNull()?.trim().orEmpty()
            _state.value = _state.value.copy(
                isListening = false,
                rmsLevel = 0f,
                partialText = "",
                finalText = transcript,
                statusMessage = if (transcript.isNotEmpty()) "Inserted" else "Tap mic to dictate",
            )
            syncMiniWindow(_state.value)
            if (transcript.isNotEmpty()) {
                handleTranscriptOrCommand(transcript)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (partial.isNotEmpty()) {
                _state.value = _state.value.copy(partialText = partial)
                syncMiniWindow(_state.value)
                onPartialResult(partial)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun handleTranscriptOrCommand(text: String) {
        val cmd = parseVoiceCommand(text)
        if (cmd != null) {
            onVoiceCommand(cmd)
        } else {
            onFinalResult(text)
        }
    }

    companion object {
        /**
         * Parses spoken English and Bahasa Indonesia dictation control commands.
         * Returns `null` when the phrase is ordinary text to be inserted directly.
         */
        fun parseVoiceCommand(text: String): VoiceCommand? {
            val normalized = text
                .trim()
                .lowercase(Locale.ROOT)
                .trimEnd('.', '!', '?')
                .replace(Regex("""\s+"""), " ")
            return when (normalized) {
                "new line", "next line", "enter", "baris baru", "ganti baris" -> VoiceCommand.NEW_LINE
                "delete last word", "backspace", "undo word", "hapus kata", "hapus kata terakhir" -> VoiceCommand.DELETE_LAST_WORD
                "clear line", "delete all", "hapus baris", "bersihkan baris" -> VoiceCommand.CLEAR_LINE
                "send", "submit", "kirim" -> VoiceCommand.SEND
                "period", "full stop", "titik" -> VoiceCommand.PERIOD
                "comma", "koma" -> VoiceCommand.COMMA
                "question mark", "tanda tanya" -> VoiceCommand.QUESTION_MARK
                else -> null
            }
        }
    }
}

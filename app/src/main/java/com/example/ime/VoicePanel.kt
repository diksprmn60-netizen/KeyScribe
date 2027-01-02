package com.example.ime

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ai.KeyScribeAiRepository
import com.example.ai.VoiceDictationEngine
import com.example.ai.VoiceLanguageCatalog
import com.example.ai.VoiceLanguageManager
import com.example.ai.VoicePackStatus
import com.example.data.HistoryRepository
import com.example.data.HistoryType
import com.example.data.KeyboardSettings
import com.example.data.VoiceEngineMode
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

@Composable
fun VoicePanel(
    controller: InputController,
    settings: KeyboardSettings,
    sessionInfo: InputSessionInfo,
    aiRepository: KeyScribeAiRepository,
    historyRepository: HistoryRepository,
    autoStart: Boolean = false,
    onAutoStartConsumed: () -> Unit = {},
    onSwitchToCompactBar: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Fresh references eliminate stale-closure privacy leaks when settings/focus change mid-session
    val latestSettings by rememberUpdatedState(settings)
    val latestSession by rememberUpdatedState(sessionInfo)
    val latestController by rememberUpdatedState(controller)

    var lastRawTranscript by remember { mutableStateOf("") }
    var isPolishing by remember { mutableStateOf(false) }
    var polishError by remember { mutableStateOf<String?>(null) }
    var showDownloadDrawer by remember { mutableStateOf(false) }

    val voiceLangManager = remember(context) { VoiceLanguageManager(context.applicationContext) }
    val voiceLangStatuses by voiceLangManager.statuses.collectAsState()

    DisposableEffect(voiceLangManager) {
        onDispose { voiceLangManager.close() }
    }

    val voiceEngine = remember(context) {
        VoiceDictationEngine(
            context = context,
            onPartialResult = { partial ->
                if (!latestSession.isPasswordField) {
                    latestController.setComposingText(partial)
                }
            },
            onFinalResult = { transcript ->
                val activeSession = latestSession
                val activeSettings = latestSettings
                if (activeSession.isPasswordField) {
                    latestController.finishComposingText()
                    return@VoiceDictationEngine
                }
                lastRawTranscript = transcript
                val canSaveHistory = !activeSession.isPasswordField &&
                    !activeSession.isIncognitoField &&
                    !activeSettings.incognitoMode

                if (activeSettings.onlineAiEnabled && activeSettings.voiceEngineMode == VoiceEngineMode.AI_POLISHED_SPEECH) {
                    // Replace composing span once with raw text, then polish only if AI succeeds
                    latestController.commitText("$transcript ")
                    isPolishing = true
                    polishError = null
                    scope.launch {
                        var polished = ""
                        try {
                            aiRepository.polishVoiceStream(transcript)
                                .catch { err ->
                                    if (err is CancellationException) throw err
                                    polishError = err.localizedMessage
                                }
                                .collect { accumulated ->
                                    polished = accumulated
                                }
                            if (canSaveHistory) {
                                historyRepository.save(
                                    HistoryType.VOICE_TRANSCRIPT,
                                    "Voice (AI · ${activeSettings.activeVoiceLanguageTag})",
                                    polished.ifBlank { transcript },
                                )
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } finally {
                            isPolishing = false
                        }
                    }
                } else {
                    // Single atomic commit replaces active composing span — prevents duplicate text
                    latestController.commitText("$transcript ")
                    if (canSaveHistory) {
                        scope.launch {
                            historyRepository.save(
                                HistoryType.VOICE_TRANSCRIPT,
                                "Voice (${activeSettings.activeVoiceLanguageTag})",
                                transcript,
                            )
                        }
                    }
                }
            },
            onVoiceCommand = { cmd ->
                latestController.commitText("")
                when (cmd) {
                    VoiceDictationEngine.VoiceCommand.NEW_LINE -> latestController.commitText("\n")
                    VoiceDictationEngine.VoiceCommand.DELETE_LAST_WORD -> latestController.deleteLastWord()
                    VoiceDictationEngine.VoiceCommand.CLEAR_LINE -> latestController.clearCurrentLine()
                    VoiceDictationEngine.VoiceCommand.SEND -> latestController.performEnterOrAction()
                    VoiceDictationEngine.VoiceCommand.PERIOD -> latestController.commitText(". ")
                    VoiceDictationEngine.VoiceCommand.COMMA -> latestController.commitText(", ")
                    VoiceDictationEngine.VoiceCommand.QUESTION_MARK -> latestController.commitText("? ")
                }
            },
        )
    }

    // Immediately cancel dictation if entering a password field
    LaunchedEffect(sessionInfo.isPasswordField) {
        if (sessionInfo.isPasswordField) {
            voiceEngine.cancelImmediately()
        }
    }

    DisposableEffect(voiceEngine) {
        onDispose { voiceEngine.destroy() }
    }

    val voiceState by voiceEngine.state.collectAsState()
    val hasMic = controller.hasAudioPermission()

    // Auto-start offline dictation immediately when opened via the dedicated QWERTY mic key.
    LaunchedEffect(autoStart, hasMic, sessionInfo.isPasswordField) {
        if (autoStart) {
            onAutoStartConsumed()
            if (hasMic && !sessionInfo.isPasswordField && !voiceState.isListening) {
                voiceEngine.startListening(settings.activeVoiceLanguageTag)
            }
        }
    }

    // Lazily inspect downloadable language availability only when the user opens the drawer.
    LaunchedEffect(showDownloadDrawer) {
        if (showDownloadDrawer) {
            voiceLangManager.checkSelectedLanguages(
                VoiceLanguageCatalog.ALL.map { it.tag }.toSet()
            )
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "micPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(tween(720), RepeatMode.Reverse),
        label = "micPulseScale",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Engine indicator, selective language switcher & mini-window controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.accentVoice.copy(alpha = 0.14f))
                        .border(1.dp, palette.accentVoice.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = if (settings.onlineAiEnabled && settings.voiceEngineMode == VoiceEngineMode.AI_POLISHED_SPEECH) {
                            "OFFLINE + AI"
                        } else {
                            "OFFLINE SPEECH"
                        },
                        fontFamily = MonoFontFamily,
                        fontSize = 9.sp,
                        color = palette.accentVoice,
                    )
                }

                // Core Indonesian & English pills always available + any downloaded/selected languages
                val activeTags = (VoiceLanguageCatalog.CORE_TAGS + settings.activeLanguages + settings.selectedVoiceLanguages)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinctBy { com.example.data.shortLanguageCode(it) }
                    .sortedWith(
                        compareBy(
                            { if (VoiceLanguageCatalog.isCoreLanguage(it)) 0 else 1 },
                            { it },
                        )
                    )
                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        Icons.Filled.Language,
                        contentDescription = "Active voice languages",
                        tint = palette.accent,
                        modifier = Modifier.size(13.dp),
                    )
                    activeTags.forEach { tag ->
                        val isActive = com.example.data.shortLanguageCode(tag) ==
                            com.example.data.shortLanguageCode(settings.activeVoiceLanguageTag)
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isActive) palette.accent.copy(alpha = 0.22f) else palette.keySpecial)
                                .border(
                                    0.75.dp,
                                    if (isActive) palette.accent else palette.border,
                                    RoundedCornerShape(8.dp),
                                )
                                .clickable { controller.onSelectVoiceLanguage(tag) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("ime_voice_lang_${com.example.data.shortLanguageCode(tag)}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = com.example.data.languagePillBadge(tag),
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                color = if (isActive) palette.accent else palette.keyText,
                            )
                        }
                    }

                    val moreLangCd = stringResource(R.string.voice_more_langs_cd)
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (showDownloadDrawer) palette.accentMath.copy(alpha = 0.22f) else palette.keySpecial)
                            .border(
                                0.75.dp,
                                if (showDownloadDrawer) palette.accentMath else palette.border,
                                RoundedCornerShape(8.dp),
                            )
                            .clickable { showDownloadDrawer = !showDownloadDrawer }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .semantics { contentDescription = moreLangCd }
                            .testTag("ime_voice_more_langs_btn"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(if (showDownloadDrawer) R.string.voice_hide_langs else R.string.voice_more_langs),
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (showDownloadDrawer) palette.accentMath else palette.accent,
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onSwitchToCompactBar,
                    modifier = Modifier.testTag("ime_voice_compact_bar"),
                ) {
                    Icon(
                        Icons.Filled.UnfoldLess,
                        contentDescription = "Compact live bar",
                        tint = palette.keySubText,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = { controller.toggleFloatingOverlay() },
                    modifier = Modifier.testTag("ime_voice_popout_overlay"),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Pop out floating mini-window",
                        tint = palette.accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // Downloadable Offline Voice Packs Drawer (Indonesian & English built-in; others download on demand)
        AnimatedVisibility(visible = showDownloadDrawer) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.toolbarBackground)
                    .border(0.75.dp, palette.border.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("ime_voice_download_drawer"),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.voice_downloadable_header),
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = palette.keySubText,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    VoiceLanguageCatalog.downloadableLanguages().forEach { opt ->
                        val statusObj = voiceLangStatuses[opt.tag]
                        val status = statusObj?.status ?: VoicePackStatus.UNKNOWN
                        val isActive = com.example.data.shortLanguageCode(opt.tag) ==
                            com.example.data.shortLanguageCode(settings.activeVoiceLanguageTag)
                        val isInstalled = status == VoicePackStatus.INSTALLED_OFFLINE
                        val badgeText = when (status) {
                            VoicePackStatus.INSTALLED_OFFLINE -> stringResource(R.string.voice_pack_ready)
                            VoicePackStatus.DOWNLOADING -> "${statusObj?.progressPercent ?: 0}%"
                            VoicePackStatus.AVAILABLE_TO_DOWNLOAD -> stringResource(R.string.voice_download_pack)
                            VoicePackStatus.SYSTEM_MANAGED -> stringResource(R.string.voice_pack_system)
                            VoicePackStatus.ONLINE_ONLY -> "Online"
                            VoicePackStatus.UNSUPPORTED -> "N/A"
                            VoicePackStatus.UNKNOWN -> "…"
                        }
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    when {
                                        isActive -> palette.accent.copy(alpha = 0.2f)
                                        isInstalled -> palette.accentVoice.copy(alpha = 0.14f)
                                        else -> palette.keySpecial
                                    }
                                )
                                .border(
                                    0.75.dp,
                                    when {
                                        isActive -> palette.accent
                                        isInstalled -> palette.accentVoice.copy(alpha = 0.55f)
                                        else -> palette.border.copy(alpha = 0.6f)
                                    },
                                    RoundedCornerShape(10.dp),
                                )
                                .clickable {
                                    when (status) {
                                        VoicePackStatus.AVAILABLE_TO_DOWNLOAD -> {
                                            voiceLangManager.downloadLanguagePack(opt.tag)
                                            controller.onSelectVoiceLanguage(opt.tag)
                                        }
                                        VoicePackStatus.DOWNLOADING -> Unit
                                        else -> {
                                            controller.onSelectVoiceLanguage(opt.tag)
                                            showDownloadDrawer = false
                                        }
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("ime_voice_pack_${opt.tag.lowercase().replace('-', '_')}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            when (status) {
                                VoicePackStatus.DOWNLOADING -> CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 2.dp,
                                    color = palette.accent,
                                )
                                VoicePackStatus.INSTALLED_OFFLINE -> Icon(
                                    Icons.Filled.CheckCircle,
                                    contentDescription = "Offline ready",
                                    tint = palette.accentVoice,
                                    modifier = Modifier.size(14.dp),
                                )
                                VoicePackStatus.AVAILABLE_TO_DOWNLOAD -> Icon(
                                    Icons.Filled.Download,
                                    contentDescription = "Download ${opt.displayName}",
                                    tint = palette.accent,
                                    modifier = Modifier.size(14.dp),
                                )
                                else -> Unit
                            }
                            Column {
                                Text(
                                    text = opt.nativeName,
                                    fontFamily = DisplayFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.keyText,
                                )
                                Text(
                                    text = "${opt.tag} · $badgeText",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 9.sp,
                                    color = if (isInstalled) palette.accentVoice else palette.keySubText,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (settings.onlineAiEnabled && lastRawTranscript.isNotBlank() && !isPolishing) {
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.accent.copy(alpha = 0.18f))
                    .clickable {
                        isPolishing = true
                        polishError = null
                        scope.launch {
                            try {
                                var out = ""
                                aiRepository.polishVoiceStream(lastRawTranscript)
                                    .collect { out = it }
                                if (out.isNotBlank()) {
                                    controller.commitText(" $out")
                                    lastRawTranscript = out
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                polishError = e.localizedMessage
                            } finally {
                                isPolishing = false
                            }
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = "AI polish transcript", tint = palette.accent, modifier = Modifier.size(14.dp))
                Text("AI Polish Last Clip", fontFamily = DisplayFontFamily, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = palette.accent)
            }
        }

        // Animated Waveform Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val weights = listOf(0.35f, 0.6f, 0.85f, 1.0f, 0.72f, 0.95f, 0.68f, 0.9f, 0.55f, 0.78f, 0.4f)
            weights.forEach { w ->
                val barHeight = if (voiceState.isListening) {
                    (8f + 24f * w * voiceState.rmsLevel.coerceAtLeast(0.18f)).dp
                } else {
                    6.dp
                }
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .width(4.dp)
                        .height(barHeight)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (voiceState.isListening) palette.accentVoice
                            else palette.keySubText.copy(alpha = 0.35f)
                        )
                )
            }
        }

        // Live Partial / Status Text
        Text(
            text = when {
                isPolishing -> "Polishing punctuation & grammar…"
                voiceState.partialText.isNotBlank() -> voiceState.partialText
                voiceState.errorMessage != null -> voiceState.errorMessage.orEmpty()
                polishError != null -> polishError.orEmpty()
                else -> voiceState.statusMessage
            },
            fontFamily = DisplayFontFamily,
            fontSize = 13.sp,
            color = if (voiceState.errorMessage != null || polishError != null) {
                MaterialTheme.colorScheme.error
            } else {
                palette.keyText
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        // Primary Mic Action Button
        Box(contentAlignment = Alignment.Center) {
            if (voiceState.isListening) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .background(palette.accentVoice.copy(alpha = 0.2f))
                )
            }
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            !hasMic -> palette.accentMath
                            voiceState.isListening -> palette.accentVoice
                            else -> palette.accent
                        }
                    )
                    .clickable {
                        if (!hasMic) {
                            controller.requestAudioPermission()
                        } else if (voiceState.isListening) {
                            voiceEngine.stopListening()
                        } else {
                            voiceEngine.startListening(settings.activeVoiceLanguageTag)
                        }
                    }
                    .testTag("ime_voice_mic_button"),
                contentAlignment = Alignment.Center,
            ) {
                if (isPolishing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Icon(
                        imageVector = if (voiceState.isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = if (voiceState.isListening) "Stop dictation" else "Start dictation",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
        }

        AnimatedVisibility(visible = !hasMic) {
            Text(
                text = "Tap button above to allow Microphone access",
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                color = palette.accentMath,
            )
        }

        // Quick Voice Command Hints / Manual Triggers (localized for ID vs EN)
        val isIndonesian = com.example.data.shortLanguageCode(settings.activeVoiceLanguageTag) == "id"
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CommandChip(if (isIndonesian) stringResource(R.string.voice_cmd_new_line_id) else "New line") {
                controller.commitText("\n")
            }
            CommandChip(if (isIndonesian) stringResource(R.string.voice_cmd_del_word_id) else "Del word") {
                controller.deleteLastWord()
            }
            CommandChip(if (isIndonesian) stringResource(R.string.voice_cmd_period_id) else "Period") {
                controller.commitText(". ")
            }
            CommandChip(if (isIndonesian) stringResource(R.string.voice_cmd_comma_id) else "Comma") {
                controller.commitText(", ")
            }
            CommandChip("?") { controller.commitText("? ") }
            CommandChip(if (isIndonesian) stringResource(R.string.voice_cmd_send_id) else "Send") {
                controller.performEnterOrAction()
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
    }
}

@Composable
private fun CommandChip(label: String, onClick: () -> Unit) {
    val palette = LocalKeyboardPalette.current
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.keySpecial)
            .border(0.75.dp, palette.border.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 11.sp,
            color = palette.keySubText,
        )
    }
}

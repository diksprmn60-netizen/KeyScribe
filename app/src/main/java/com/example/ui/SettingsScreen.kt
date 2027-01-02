package com.example.ui

import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.HandwritingRecognizer
import com.example.ai.TinyAsrBridgeInfo
import com.example.ai.VoiceLanguageManager
import com.example.data.AppUpdateManager
import com.example.data.ClipboardVaultRepository
import com.example.data.HistoryRepository
import com.example.data.ImeEventBus
import com.example.data.KeyboardSettings
import com.example.data.SettingsRepository
import com.example.data.UpdateCenterRepository
import com.example.expression.ExpressionPackCatalog
import com.example.expression.ExpressionPackRepository
import com.example.text.TextShortcutsRepository
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Calm, deck-organized Settings hub. Tapping any setup deck opens a focused view with
 * quick pill switching across decks and BackHandler support to return to the hub.
 */
@Composable
fun SettingsScreen(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    updateCenter: UpdateCenterRepository,
    historyRepository: HistoryRepository,
    clipboardVault: ClipboardVaultRepository,
    expressionRepository: ExpressionPackRepository? = null,
    shortcutsRepository: TextShortcutsRepository? = null,
    isImeEnabled: Boolean,
    isImeSelected: Boolean,
    hasMicPermission: Boolean,
    onOpenImeSettings: () -> Unit,
    onShowImePicker: () -> Unit,
    onRequestMic: () -> Unit,
    openUpdatesDirectly: Boolean = false,
    onClearOpenUpdatesDirectly: () -> Unit = {},
    openLayoutStudioDirectly: Boolean = false,
    onClearOpenLayoutStudioDirectly: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val tinyAsrInfo = remember { TinyAsrBridgeInfo() }
    val voiceLangManager = remember(context) { VoiceLanguageManager(context) }
    val effectiveShortcutsRepo = remember(shortcutsRepository, context) {
        shortcutsRepository ?: TextShortcutsRepository(context)
    }
    val voiceLangStatuses by voiceLangManager.statuses.collectAsState()
    val miniWindowState by ImeEventBus.miniWindowState.collectAsState()
    val toolVersions by updateCenter.toolVersions.collectAsState(initial = emptyList())
    val availableAppUpdate by AppUpdateManager.availableUpdate.collectAsStateWithLifecycle()

    DisposableEffect(voiceLangManager) {
        onDispose { voiceLangManager.close() }
    }

    LaunchedEffect(settings.selectedVoiceLanguages) {
        voiceLangManager.checkSelectedLanguages(settings.selectedVoiceLanguages)
    }

    var activeDeckName by rememberSaveable { mutableStateOf<String?>(null) }
    var activeSubPageName by rememberSaveable { mutableStateOf<String?>(null) }
    var showThemeBuilder by rememberSaveable { mutableStateOf(false) }
    val activeDeck = remember(activeDeckName) {
        activeDeckName?.let { name -> SettingsDeck.entries.find { it.name == name } }
    }
    val activeSubPage = remember(activeSubPageName, activeDeck) {
        activeSubPageName?.let { name ->
            SettingsSubPage.entries.find { it.name == name && it.parentDeck == activeDeck }
        }
    }

    LaunchedEffect(openUpdatesDirectly) {
        if (openUpdatesDirectly) {
            activeDeckName = SettingsDeck.STORAGE.name
            activeSubPageName = SettingsSubPage.STORAGE_UPDATES_MODELS.name
            onClearOpenUpdatesDirectly()
        }
    }

    LaunchedEffect(openLayoutStudioDirectly) {
        if (openLayoutStudioDirectly) {
            activeDeckName = SettingsDeck.STYLE.name
            activeSubPageName = SettingsSubPage.STYLE_LAYOUT_STUDIO.name
            onClearOpenLayoutStudioDirectly()
        }
    }

    BackHandler(enabled = (activeSubPage != null || activeDeck != null) && !showThemeBuilder) {
        if (activeSubPage != null) {
            activeSubPageName = null
        } else {
            activeDeckName = null
        }
    }

    var isCheckingUpdates by remember { mutableStateOf(false) }
    var isDownloadingModel by remember { mutableStateOf(false) }
    var updateStatusBanner by remember { mutableStateOf<String?>(null) }
    var feedUrlDraft by remember(settings.updateFeedUrl) { mutableStateOf(settings.updateFeedUrl) }
    var backupBanner by remember { mutableStateOf<String?>(null) }
    var overlayNotice by remember { mutableStateOf<String?>(null) }
    var showPacksDialog by remember { mutableStateOf(false) }
    var packsNotice by remember { mutableStateOf<String?>(null) }
    val hasOverlayPermission = Settings.canDrawOverlays(context)
    val packStates = if (expressionRepository != null) {
        expressionRepository.packStates.collectAsState(initial = emptyList()).value
    } else {
        emptyList()
    }

    var pendingFullExportPassphrase by remember { mutableStateOf<String?>(null) }
    var showFullExportPassDialog by remember { mutableStateOf(false) }
    var pendingFullImportPayload by remember { mutableStateOf<String?>(null) }
    var fullPassphraseDraft by remember { mutableStateOf("") }
    var fullPassphraseError by remember { mutableStateOf<String?>(null) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = updateCenter.buildBackupJson(
                        historyRepository = historyRepository,
                        clipboardVault = clipboardVault,
                        shortcutsRepository = effectiveShortcutsRepo,
                    )
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open destination file.")
                }.onSuccess {
                    backupBanner = "Offline JSON backup (macros + vault) exported."
                }.onFailure { err ->
                    backupBanner = "Backup failed: ${err.localizedMessage}"
                }
            }
        }
    }

    val exportEncryptedBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        val pass = pendingFullExportPassphrase
        pendingFullExportPassphrase = null
        if (uri != null && !pass.isNullOrEmpty()) {
            scope.launch {
                runCatching {
                    val json = updateCenter.buildBackupJson(
                        historyRepository = historyRepository,
                        clipboardVault = clipboardVault,
                        shortcutsRepository = effectiveShortcutsRepo,
                    )
                    val encrypted = com.example.data.VaultCrypto.encryptBackupWithPassphrase(json, pass).getOrThrow()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(encrypted.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open destination file.")
                }.onSuccess {
                    backupBanner = "Encrypted .ksb backup exported successfully."
                }.onFailure { err ->
                    backupBanner = "Encrypted export failed: ${err.localizedMessage}"
                }
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val content = context.contentResolver.openInputStream(uri)?.use { inp ->
                        inp.readBytes().toString(Charsets.UTF_8)
                    } ?: error("Unable to read selected backup.")
                    if (com.example.data.VaultCrypto.isEncryptedBackup(content)) {
                        fullPassphraseDraft = ""
                        fullPassphraseError = null
                        pendingFullImportPayload = content
                    } else {
                        val summary = com.example.data.KeyScribeBackupManager.importPayload(
                            rawContent = content,
                            passphrase = null,
                            shortcutsRepository = effectiveShortcutsRepo,
                            clipboardVault = clipboardVault,
                        ).getOrThrow()
                        backupBanner = "Imported ${summary.shortcutsImported} macros, ${summary.autoCorrectImported} rules, ${summary.clipboardImported} clips."
                    }
                }.onFailure { err ->
                    backupBanner = "Import failed: ${err.localizedMessage}"
                }
            }
        }
    }

    val lastCheckText = remember(settings.lastUpdateCheckMs) {
        if (settings.lastUpdateCheckMs <= 0L) "Never checked"
        else SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(settings.lastUpdateCheckMs))
    }

    val readyCount = listOf(isImeEnabled, isImeSelected, hasMicPermission).count { it }

    fun deckSummary(deck: SettingsDeck): String = when (deck) {
        SettingsDeck.SETUP -> if (readyCount == 3) "3/3 ready · ${settings.appLanguage.shortBadge}" else "${3 - readyCount} step left · ${settings.appLanguage.shortBadge}"
        SettingsDeck.STYLE -> "${settings.stylePreset.label} · ${settings.keyHeightDp}dp"
        SettingsDeck.THEME -> if (settings.customTheme.enabled) {
            "Custom: ${settings.customTheme.name}"
        } else {
            "${settings.themePreset.label} · ${settings.keyboardWidthMode.label}"
        }
        SettingsDeck.TYPING -> {
            val langCount = settings.activeLanguages.size
            if (settings.showPredictionBar) {
                if (settings.onlineAiEnabled) "$langCount langs · AI ON" else "$langCount langs · Offline"
            } else {
                if (settings.onlineAiEnabled) "AI ON" else "Minimal"
            }
        }
        SettingsDeck.HAPTICS -> if (settings.hapticsEnabled) "On · ${settings.hapticPreset.label}" else "Off"
        SettingsDeck.TOOLBAR -> "${settings.visibleToolbarModes.size} tools · ${ExpressionPackCatalog.ALL_PACKS.size} packs"
        SettingsDeck.VOICE -> "${settings.activeVoiceLanguageTag} · ${settings.voiceEngineMode.label}"
        SettingsDeck.STORAGE -> if (availableAppUpdate != null) {
            "Update v${availableAppUpdate?.versionName} ready!"
        } else {
            "${settings.totalVaultLimitMb} MB · ${if (settings.autoCheckUpdates) "Auto" else "Manual"}"
        }
    }

    AnimatedContent(
        targetState = showThemeBuilder,
        transitionSpec = {
            if (targetState) {
                (fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                    slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 18 }) togetherWith
                    fadeOut(tween(150))
            } else {
                fadeIn(tween(200, easing = FastOutSlowInEasing)) togetherWith
                    (fadeOut(tween(180)) +
                        slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { it / 20 })
            }
        },
        modifier = modifier.fillMaxSize(),
        label = "themeBuilderTransition",
    ) { inBuilder ->
        if (inBuilder) {
            ThemeBuilderScreen(
                settings = settings,
                settingsRepository = settingsRepository,
                onBack = { showThemeBuilder = false },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val deckColumnCount = if (maxWidth >= 900.dp) 3 else 2
        AnimatedContent(
            targetState = activeDeck,
            transitionSpec = {
                fadeIn(animationSpec = tween(160)) togetherWith fadeOut(animationSpec = tween(120))
            },
            modifier = Modifier.fillMaxSize(),
            label = "settingsDeckTransition",
        ) { deck ->
        if (deck == null) {
            // Calm Card-Deck Hub
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = androidx.compose.ui.res.stringResource(com.example.R.string.nav_settings),
                            fontFamily = DisplayFontFamily,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.onBackground,
                        )
                        Text(
                            text = "Tap any setup deck to customize",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (readyCount == 3) colors.tertiaryContainer else colors.secondaryContainer)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "$readyCount/3 Ready",
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (readyCount == 3) colors.tertiary else colors.onSecondaryContainer,
                        )
                    }
                }

                // Compact quick readiness strip (1 tap to fix missing setup step)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ReadinessPill(
                        label = "IME",
                        done = isImeEnabled,
                        onClick = onOpenImeSettings,
                        modifier = Modifier.weight(1f),
                        testTag = "deck_quick_enable_ime",
                    )
                    ReadinessPill(
                        label = "Active",
                        done = isImeSelected,
                        onClick = onShowImePicker,
                        modifier = Modifier.weight(1f),
                        testTag = "deck_quick_select_ime",
                    )
                    ReadinessPill(
                        label = "Mic",
                        done = hasMicPermission,
                        onClick = onRequestMic,
                        modifier = Modifier.weight(1f),
                        testTag = "deck_quick_mic",
                    )
                }

                // 2-column stacked Setup Decks Grid
                val rows = SettingsDeck.entries.chunked(deckColumnCount)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    rows.forEach { rowDecks ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rowDecks.forEach { item ->
                                SettingsDeckCard(
                                    deck = item,
                                    summary = deckSummary(item),
                                    needsAttention = (item == SettingsDeck.SETUP && readyCount < 3) ||
                                        (item == SettingsDeck.STORAGE && availableAppUpdate != null),
                                    onClick = {
                                        activeSubPageName = null
                                        activeDeckName = item.name
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(deckColumnCount - rowDecks.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
                // In-App Version & Build Identity Card (taps through to Storage & Updates)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surfaceVariant.copy(alpha = 0.65f))
                        .border(1.dp, colors.outlineVariant, RoundedCornerShape(16.dp))
                        .clickable {
                            activeDeckName = SettingsDeck.STORAGE.name
                            activeSubPageName = SettingsSubPage.STORAGE_UPDATES_MODELS.name
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("settings_hub_version_card"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "KeyScribe v${com.example.BuildConfig.VERSION_NAME} · Code ${com.example.BuildConfig.VERSION_CODE}",
                            fontFamily = MonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                        )
                        Text(
                            text = "${com.example.BuildConfig.BUILD_TYPE} · ${com.example.BuildConfig.APPLICATION_ID}",
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Open version and updates",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        } else {
            // Focused Deck / Sub-Setting View with breadcrumb header & quick horizontal deck flipper
            val currentSubPage = activeSubPage
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = {
                            if (currentSubPage != null) {
                                activeSubPageName = null
                            } else {
                                activeDeckName = null
                            }
                        },
                        modifier = Modifier.testTag(
                            if (currentSubPage != null) "settings_subpage_back" else "settings_deck_back"
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (currentSubPage != null) {
                                "Back to ${deck.title}"
                            } else {
                                "Back to Settings decks"
                            },
                            tint = colors.onBackground,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        if (currentSubPage != null) {
                            Text(
                                text = deck.title,
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(currentSubPage.titleRes),
                                fontFamily = DisplayFontFamily,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            Text(
                                text = deck.title,
                                fontFamily = DisplayFontFamily,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = deck.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Horizontal deck switcher strip so users can flip smoothly between decks
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(SettingsDeck.entries) { item ->
                        val selected = item == deck
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (selected) colors.primary else colors.surfaceVariant)
                                .border(
                                    1.dp,
                                    if (selected) colors.primary else colors.outlineVariant,
                                    RoundedCornerShape(999.dp),
                                )
                                .clickable {
                                    activeSubPageName = null
                                    activeDeckName = item.name
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("deck_tab_${item.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = null,
                                tint = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = item.shortLabel,
                                fontFamily = DisplayFontFamily,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }

                val triggerCheckUpdates: () -> Unit = {
                    isCheckingUpdates = true
                    updateStatusBanner = null
                    scope.launch {
                        settingsRepository.setUpdateFeedUrl(feedUrlDraft)
                        val summary = updateCenter.checkAllUpdates(
                            onlineAiEnabled = settings.onlineAiEnabled,
                            customFeedUrl = feedUrlDraft.trim(),
                            handwritingLang = settings.handwritingLanguageTag,
                        )
                        updateStatusBanner = summary.remoteFeedStatus +
                            if (summary.updatesFound > 0) " · ${summary.updatesFound} pack(s) need attention" else " · All up to date"
                        isCheckingUpdates = false
                    }
                }

                val triggerDownloadInkModel: () -> Unit = {
                    isDownloadingModel = true
                    scope.launch {
                        val rec = HandwritingRecognizer()
                        val ok = rec.ensureModelDownloaded(settings.handwritingLanguageTag)
                        rec.close()
                        updateStatusBanner = if (ok) {
                            "Downloaded Digital Ink pack (${settings.handwritingLanguageTag})"
                        } else {
                            "Digital Ink download failed. Check network connection."
                        }
                        updateCenter.checkAllUpdates(
                            settings.onlineAiEnabled,
                            settings.updateFeedUrl,
                            settings.handwritingLanguageTag,
                        )
                        isDownloadingModel = false
                    }
                }

                AnimatedContent(
                    targetState = currentSubPage,
                    transitionSpec = {
                        if (targetState != null && initialState == null) {
                            (fadeIn(tween(180)) + slideInHorizontally(tween(200)) { it / 12 }) togetherWith
                                (fadeOut(tween(120)) + slideOutHorizontally(tween(160)) { -it / 16 })
                        } else if (targetState == null && initialState != null) {
                            (fadeIn(tween(180)) + slideInHorizontally(tween(200)) { -it / 12 }) togetherWith
                                (fadeOut(tween(120)) + slideOutHorizontally(tween(160)) { it / 16 })
                        } else {
                            fadeIn(tween(160)) togetherWith fadeOut(tween(120))
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    label = "settingsSubPageTransition",
                ) { subPage ->
                    key(deck, subPage) {
                        if (subPage == SettingsSubPage.STYLE_LAYOUT_STUDIO) {
                            KeyboardLayoutStudioScreen(
                                settings = settings,
                                settingsRepository = settingsRepository,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            val openSubPage: (SettingsSubPage) -> Unit = { target ->
                                activeSubPageName = target.name
                            }
                            if (subPage == null) {
                                when (deck) {
                                    SettingsDeck.SETUP -> SetupAndPrivacyDeckPanel(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                        isImeEnabled = isImeEnabled,
                                        isImeSelected = isImeSelected,
                                        hasMicPermission = hasMicPermission,
                                        onOpenImeSettings = onOpenImeSettings,
                                        onShowImePicker = onShowImePicker,
                                        onRequestMic = onRequestMic,
                                        scope = scope,
                                    )
                                    SettingsDeck.STYLE -> KeyboardLayoutTweaksSection(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                        onOpenSubPage = openSubPage,
                                    )
                                    SettingsDeck.THEME -> KeypadAppearanceSettingsSection(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                        onOpenThemeBuilder = { showThemeBuilder = true },
                                        onOpenSubPage = openSubPage,
                                    )
                                    SettingsDeck.TYPING -> TypingAndAiDeckPanel(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                        updateCenter = updateCenter,
                                        onOpenSubPage = openSubPage,
                                        scope = scope,
                                    )
                                    SettingsDeck.HAPTICS -> HapticsSettingsSection(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                        onOpenSubPage = openSubPage,
                                    )
                                    SettingsDeck.TOOLBAR -> ToolbarAndPacksDeckPanel(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                        packStates = packStates,
                                        onOpenSubPage = openSubPage,
                                        scope = scope,
                                    )
                                    SettingsDeck.VOICE -> VoiceAndMiniDeckPanel(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                        miniWindowState = miniWindowState,
                                        onOpenSubPage = openSubPage,
                                        scope = scope,
                                    )
                                    SettingsDeck.STORAGE -> StorageAndUpdatesDeckPanel(
                                        settings = settings,
                                        toolVersions = toolVersions,
                                        lastCheckText = lastCheckText,
                                        isCheckingUpdates = isCheckingUpdates,
                                        onCheckUpdates = triggerCheckUpdates,
                                        updateStatusBanner = updateStatusBanner,
                                        backupBanner = backupBanner,
                                        onExportBackup = { exportBackupLauncher.launch("keyscribe_backup_v${com.example.data.KeyScribeDatabase.CURRENT_SCHEMA_VERSION}.json") },
                                        onOpenSubPage = openSubPage,
                                    )
                                }
                            } else {
                                when (subPage) {
                                    SettingsSubPage.STYLE_LAYOUT_STUDIO -> Unit
                                    SettingsSubPage.STYLE_TOOLBAR_STRIP -> StyleToolbarStripSubPage(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                    )
                                    SettingsSubPage.STYLE_KEYS_SPACING -> StyleKeysGeometrySubPage(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                    )
                                    SettingsSubPage.THEME_POSITION -> ThemePositionSubPage(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                    )
                                    SettingsSubPage.TYPING_LANGUAGES_AUTOCORRECT -> MultiLanguageAndAutocorrectSection(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                    )
                                    SettingsSubPage.TYPING_SHORTCUTS -> TextShortcutsSettingsSection(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                        shortcutsRepository = effectiveShortcutsRepo,
                                    )
                                    SettingsSubPage.TYPING_AI_KEYS -> TypingAiAndKeysSubPage(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                        updateCenter = updateCenter,
                                        scope = scope,
                                    )
                                    SettingsSubPage.TYPING_TRACKPAD_OCR -> TypingTrackpadOcrSubPage(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                        scope = scope,
                                    )
                                    SettingsSubPage.TYPING_GESTURES -> TypingSwipeGesturesSubPage(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                        scope = scope,
                                    )
                                    SettingsSubPage.TYPING_USER_DICTIONARY -> UserDictionarySubPage(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                        shortcutsRepository = effectiveShortcutsRepo,
                                    )
                                    SettingsSubPage.HAPTICS_PER_KEY -> HapticsPerKeySubPage(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                    )
                                    SettingsSubPage.TOOLBAR_FEATURES_ORDER -> ToolbarFeaturesOrderSubPage(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                        scope = scope,
                                    )
                                    SettingsSubPage.TOOLBAR_EXPRESSION_PACKS -> ToolbarExpressionPacksSubPage(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                        expressionRepository = expressionRepository,
                                        packStates = packStates,
                                        packsNotice = packsNotice,
                                        onOpenPacksDialog = { showPacksDialog = true },
                                        onPacksNotice = { packsNotice = it },
                                        scope = scope,
                                    )
                                    SettingsSubPage.TOOLBAR_UTILITY_CLIPBOARD -> ToolbarUtilityClipboardSubPage(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                        scope = scope,
                                    )
                                    SettingsSubPage.VOICE_TINYASR_PACKS -> VoiceTinyAsrSubPage(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                        tinyAsrInfo = tinyAsrInfo,
                                    )
                                    SettingsSubPage.VOICE_LANGUAGES -> VoiceLanguagesSubPage(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                        voiceLangManager = voiceLangManager,
                                        voiceLangStatuses = voiceLangStatuses,
                                        scope = scope,
                                    )
                                    SettingsSubPage.VOICE_NOTCH_OVERLAY -> VoiceNotchOverlaySubPage(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                        miniWindowState = miniWindowState,
                                        hasOverlayPermission = hasOverlayPermission,
                                        overlayNotice = overlayNotice,
                                        onOverlayNotice = { overlayNotice = it },
                                        scope = scope,
                                    )
                                    SettingsSubPage.VOICE_HARDWARE_SHORTCUTS -> VoiceHardwareShortcutsSubPage(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                        scope = scope,
                                    )
                                    SettingsSubPage.STORAGE_VAULT_EXPORT -> StorageVaultExportSubPage(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                        backupBanner = backupBanner,
                                        onExportBackup = { exportBackupLauncher.launch("keyscribe_backup_v${com.example.data.BackupPayload.BACKUP_FORMAT_VERSION}.json") },
                                        onExportEncryptedBackup = {
                                            fullPassphraseDraft = ""
                                            fullPassphraseError = null
                                            showFullExportPassDialog = true
                                        },
                                        onImportBackup = {
                                            importBackupLauncher.launch(arrayOf("application/json", "application/octet-stream", "*/*"))
                                        },
                                        scope = scope,
                                    )
                                    SettingsSubPage.STORAGE_UPDATES_MODELS -> StorageUpdatesModelsSubPage(
                                        settings = settings,
                                        settingsRepository = settingsRepository,
                                        toolVersions = toolVersions,
                                        lastCheckText = lastCheckText,
                                        feedUrlDraft = feedUrlDraft,
                                        onFeedUrlChange = { feedUrlDraft = it },
                                        isCheckingUpdates = isCheckingUpdates,
                                        onCheckUpdates = triggerCheckUpdates,
                                        isDownloadingModel = isDownloadingModel,
                                        onDownloadInkModel = triggerDownloadInkModel,
                                        updateStatusBanner = updateStatusBanner,
                                        scope = scope,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                        }
                    }
                }
            }
        }
    }
    }
        }
    }

    if (showPacksDialog && expressionRepository != null) {
        ExpressionPacksDialog(
            expressionRepo = expressionRepository,
            onDismiss = { showPacksDialog = false },
        )
    }

    if (showFullExportPassDialog) {
        BackupPassphraseDialog(
            title = androidx.compose.ui.res.stringResource(com.example.R.string.backup_passphrase_title),
            description = androidx.compose.ui.res.stringResource(com.example.R.string.backup_passphrase_export_desc),
            confirmLabel = "Continue",
            passphrase = fullPassphraseDraft,
            error = fullPassphraseError,
            onPassphraseChange = {
                fullPassphraseDraft = it
                fullPassphraseError = null
            },
            onDismiss = { showFullExportPassDialog = false },
            onConfirm = {
                if (fullPassphraseDraft.length < com.example.data.VaultCrypto.MIN_PASSPHRASE_LENGTH) {
                    fullPassphraseError = "Use at least ${com.example.data.VaultCrypto.MIN_PASSPHRASE_LENGTH} characters."
                } else {
                    pendingFullExportPassphrase = fullPassphraseDraft
                    showFullExportPassDialog = false
                    exportEncryptedBackupLauncher.launch("keyscribe_backup_v${com.example.data.BackupPayload.BACKUP_FORMAT_VERSION}.ksb")
                }
            },
        )
    }

    val encryptedFullImport = pendingFullImportPayload
    if (encryptedFullImport != null) {
        BackupPassphraseDialog(
            title = androidx.compose.ui.res.stringResource(com.example.R.string.backup_passphrase_title),
            description = androidx.compose.ui.res.stringResource(com.example.R.string.backup_passphrase_import_desc),
            confirmLabel = "Unlock & Import",
            passphrase = fullPassphraseDraft,
            error = fullPassphraseError,
            onPassphraseChange = {
                fullPassphraseDraft = it
                fullPassphraseError = null
            },
            onDismiss = { pendingFullImportPayload = null },
            onConfirm = {
                scope.launch {
                    com.example.data.KeyScribeBackupManager.importPayload(
                        rawContent = encryptedFullImport,
                        passphrase = fullPassphraseDraft,
                        shortcutsRepository = effectiveShortcutsRepo,
                        clipboardVault = clipboardVault,
                    ).onSuccess { summary ->
                        pendingFullImportPayload = null
                        backupBanner = "Unlocked & imported ${summary.shortcutsImported} macros, ${summary.autoCorrectImported} rules, ${summary.clipboardImported} clips."
                    }.onFailure {
                        fullPassphraseError = "Wrong passphrase or corrupted .ksb file."
                    }
                }
            },
        )
    }
}

@Composable
private fun ReadinessPill(
    label: String,
    done: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (done) colors.tertiaryContainer.copy(alpha = 0.7f) else colors.surfaceVariant)
            .border(
                1.dp,
                if (done) colors.tertiary.copy(alpha = 0.55f) else colors.outlineVariant,
                RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = if (done) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
            contentDescription = if (done) "$label ready" else "$label needs setup",
            tint = if (done) colors.tertiary else colors.secondary,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface,
            maxLines = 1,
        )
    }
}

@Composable
private fun SettingsDeckCard(
    deck: SettingsDeck,
    summary: String,
    needsAttention: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    // Subtle stacked-card deck silhouette using surface layering
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .align(Alignment.BottomCenter)
                .padding(horizontal = 6.dp)
                .clip(RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp))
                .background(if (needsAttention) colors.secondary.copy(alpha = 0.25f) else colors.outlineVariant.copy(alpha = 0.45f)),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp)
                .heightIn(min = 112.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.surface)
                .border(
                    1.dp,
                    if (needsAttention) colors.secondary.copy(alpha = 0.65f) else colors.outlineVariant,
                    RoundedCornerShape(18.dp),
                )
                .clickable(onClick = onClick)
                .padding(14.dp)
                .testTag("settings_deck_${deck.name.lowercase()}"),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (needsAttention) colors.secondaryContainer else colors.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = deck.icon,
                        contentDescription = null,
                        tint = if (needsAttention) colors.secondary else colors.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Open ${deck.title}",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = deck.title,
                    fontFamily = DisplayFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = summary,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = if (needsAttention) colors.secondary else colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun SectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surface)
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
            Text(
                text = title,
                fontFamily = DisplayFontFamily,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
            )
        }
        content()
    }
}

@Composable
internal fun OptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.primaryContainer else colors.surfaceVariant)
            .border(
                1.dp,
                if (selected) colors.primary else colors.outlineVariant,
                RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) colors.primary else colors.onSurfaceVariant,
        )
    }
}

@Composable
internal fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
